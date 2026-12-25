package com.example.voice

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

private const val TAG = "VoiceEngine"
private const val DEFAULT_PCM_SAMPLE_RATE = 24000
private val SAMPLE_RATE_REGEX = Regex("rate=(\\d+)", RegexOption.IGNORE_CASE)

internal enum class SpeechScript {
    LATIN,
    BENGALI,
    DEVANAGARI
}

internal fun containsBengaliScript(text: String): Boolean =
    text.any { ch -> ch in '\u0980'..'\u09FF' }

internal fun containsDevanagariScript(text: String): Boolean =
    text.any { ch -> ch in '\u0900'..'\u097F' }

internal fun splitMultilingualSpeechSegments(text: String): List<Pair<String, SpeechScript>> {
    if (text.isBlank()) return emptyList()
    val segments = mutableListOf<Pair<String, SpeechScript>>()
    val current = StringBuilder()
    var currentScript: SpeechScript? = null

    fun flush() {
        val part = current.toString().trim()
        val script = currentScript
        if (part.isNotEmpty() && script != null) {
            segments.add(part to script)
        }
        current.clear()
    }

    text.forEach { ch ->
        val nextScript = when {
            ch in '\u0980'..'\u09FF' -> SpeechScript.BENGALI
            ch in '\u0900'..'\u097F' -> SpeechScript.DEVANAGARI
            (ch in 'A'..'Z') || (ch in 'a'..'z') -> SpeechScript.LATIN
            else -> null
        }
        when {
            nextScript != null -> {
                if (currentScript != null && currentScript != nextScript) {
                    flush()
                }
                currentScript = nextScript
                current.append(ch)
            }
            else -> {
                if (currentScript == null) currentScript = SpeechScript.LATIN
                current.append(ch)
            }
        }
    }
    flush()
    return segments
}

internal fun splitBilingualSpeechSegments(text: String): List<Pair<String, Boolean>> =
    splitMultilingualSpeechSegments(text).map { (seg, script) -> seg to (script == SpeechScript.BENGALI) }

data class VoiceOption(
    val name: String,
    val displayLabel: String,
    val localeTag: String
)

class VoiceEngine(context: Context) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val audioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var speechRate = 1.0f
    private var selectedVoiceName: String = ""
    private var defaultEnglishVoice: Voice? = null
    private var defaultBengaliVoice: Voice? = null
    private var bengaliLocaleSupported: Boolean = false
    private var defaultHindiVoice: Voice? = null
    private var hindiLocaleSupported: Boolean = false

    private var speechRecognizer: SpeechRecognizer? = null
    private var continuousMode = false
    private var fastEndpointMode = false
    private var recognizerLanguageTag = "en-US"
    private var userRequestedStop = false
    private val accumulatedSegments = StringBuilder()

    private var audioFocusRequest: AudioFocusRequest? = null
    private var aiAudioJob: Job? = null
    private var activeAudioTrack: AudioTrack? = null
    private var activeMediaPlayer: MediaPlayer? = null
    private val playbackLock = Any()

    private val _availableVoices = MutableStateFlow<List<VoiceOption>>(emptyList())
    val availableVoices: StateFlow<List<VoiceOption>> = _availableVoices.asStateFlow()

    private val _isSynthesizingAiVoice = MutableStateFlow(false)
    val isSynthesizingAiVoice: StateFlow<Boolean> = _isSynthesizingAiVoice.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _activeUtteranceId = MutableStateFlow<String?>(null)
    val activeUtteranceId: StateFlow<String?> = _activeUtteranceId.asStateFlow()

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _rmsLevel = MutableStateFlow(0f)
    val rmsLevel: StateFlow<Float> = _rmsLevel.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    private val _finalTranscript = MutableStateFlow("")
    val finalTranscript: StateFlow<String> = _finalTranscript.asStateFlow()

    private val _voiceError = MutableStateFlow<String?>(null)
    val voiceError: StateFlow<String?> = _voiceError.asStateFlow()

    val isSpeechRecognitionAvailable: Boolean
        get() = SpeechRecognizer.isRecognitionAvailable(appContext)

    val isBengaliTtsAvailable: Boolean
        get() = defaultBengaliVoice != null || bengaliLocaleSupported

    val isHindiTtsAvailable: Boolean
        get() = defaultHindiVoice != null || hindiLocaleSupported

    init {
        initTts()
    }

    private fun initTts() {
        tts = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                ttsReady = true
                tts?.language = Locale.US
                tts?.setSpeechRate(speechRate)
                val allVoices = tts?.voices.orEmpty()
                val allEnglishVoices = allVoices.filter { it.locale.language == "en" }
                val sortedVoices = allEnglishVoices
                    .sortedWith(
                        compareByDescending<Voice> { it.quality }
                            .thenBy { it.isNetworkConnectionRequired }
                            .thenBy { it.name }
                    )
                val bengaliVoices = allVoices
                    .filter { it.locale.language == "bn" }
                    .sortedWith(
                        compareByDescending<Voice> { it.locale.country.equals("BD", ignoreCase = true) }
                            .thenByDescending { it.quality }
                            .thenBy { it.isNetworkConnectionRequired }
                    )
                defaultBengaliVoice = bengaliVoices.firstOrNull()
                val bnBdAvail = tts?.isLanguageAvailable(Locale.forLanguageTag("bn-BD")) ?: TextToSpeech.LANG_NOT_SUPPORTED
                val bnInAvail = tts?.isLanguageAvailable(Locale.forLanguageTag("bn-IN")) ?: TextToSpeech.LANG_NOT_SUPPORTED
                bengaliLocaleSupported = bnBdAvail >= TextToSpeech.LANG_AVAILABLE || bnInAvail >= TextToSpeech.LANG_AVAILABLE

                val hindiVoices = allVoices
                    .filter { it.locale.language == "hi" }
                    .sortedWith(
                        compareByDescending<Voice> { it.locale.country.equals("IN", ignoreCase = true) }
                            .thenByDescending { it.quality }
                            .thenBy { it.isNetworkConnectionRequired }
                    )
                defaultHindiVoice = hindiVoices.firstOrNull()
                val hiInAvail = tts?.isLanguageAvailable(Locale.forLanguageTag("hi-IN")) ?: TextToSpeech.LANG_NOT_SUPPORTED
                hindiLocaleSupported = hiInAvail >= TextToSpeech.LANG_AVAILABLE

                // Prefer the highest-quality English voice automatically if none chosen yet
                defaultEnglishVoice = sortedVoices.firstOrNull()
                if (selectedVoiceName.isBlank()) {
                    defaultEnglishVoice?.let { best ->
                        tts?.voice = best
                    }
                }
                _availableVoices.value = sortedVoices
                    .take(15)
                    .map { v ->
                        val kind = if (v.isNetworkConnectionRequired) "HD" else "Offline"
                        VoiceOption(
                            name = v.name,
                            displayLabel = "${v.locale.displayCountry.ifBlank { v.locale.language }} • $kind • ${v.name.substringAfterLast("-").take(10)}",
                            localeTag = v.locale.toLanguageTag()
                        )
                    }
                if (selectedVoiceName.isNotBlank()) {
                    applyVoiceByName(selectedVoiceName)
                }
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        _isSpeaking.value = true
                        _activeUtteranceId.value = utteranceId
                    }

                    override fun onDone(utteranceId: String?) {
                        if (_activeUtteranceId.value == utteranceId) {
                            _isSpeaking.value = false
                            _activeUtteranceId.value = null
                            abandonAudioFocus()
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        if (_activeUtteranceId.value == utteranceId) {
                            _isSpeaking.value = false
                            _activeUtteranceId.value = null
                            abandonAudioFocus()
                        }
                    }
                })
            } else {
                Log.e(TAG, "TextToSpeech initialization failed with status=$status")
            }
        }
    }

    fun setSpeechRate(rate: Float) {
        speechRate = rate.coerceIn(0.5f, 2.0f)
        tts?.setSpeechRate(speechRate)
    }

    fun setVoice(voiceName: String) {
        selectedVoiceName = voiceName
        applyVoiceByName(voiceName)
    }

    fun setSynthesizingAiVoice(synthesizing: Boolean) {
        _isSynthesizingAiVoice.value = synthesizing
    }

    private fun applyVoiceByName(voiceName: String) {
        if (!ttsReady || voiceName.isBlank()) return
        val match: Voice? = tts?.voices?.firstOrNull { it.name == voiceName }
        if (match != null) {
            if (match.locale.language == "en") {
                defaultEnglishVoice = match
            }
            tts?.voice = match
        }
    }

    private fun applyLanguageVoice(script: SpeechScript) {
        val engine = tts ?: return
        when (script) {
            SpeechScript.BENGALI -> {
                val bnVoice = defaultBengaliVoice
                if (bnVoice != null) {
                    engine.voice = bnVoice
                } else {
                    val bd = Locale.forLanguageTag("bn-BD")
                    val res = engine.setLanguage(bd)
                    if (res < TextToSpeech.LANG_AVAILABLE) {
                        engine.setLanguage(Locale.forLanguageTag("bn-IN"))
                    }
                }
            }
            SpeechScript.DEVANAGARI -> {
                val hiVoice = defaultHindiVoice
                if (hiVoice != null) {
                    engine.voice = hiVoice
                } else {
                    engine.setLanguage(Locale.forLanguageTag("hi-IN"))
                }
            }
            SpeechScript.LATIN -> {
                val enVoice = selectedVoiceName.takeIf { it.isNotBlank() }?.let { name ->
                    engine.voices?.firstOrNull { it.name == name }
                } ?: defaultEnglishVoice
                if (enVoice != null) {
                    engine.voice = enVoice
                } else {
                    engine.language = Locale.US
                }
            }
        }
    }

    internal fun speak(
        text: String,
        utteranceId: String = "utt_${System.currentTimeMillis()}",
        pitch: Float = 1.0f,
        rateOverride: Float? = null,
        preferBengali: Boolean = false,
        preferredScript: SpeechScript? = null
    ) {
        if (!ttsReady || text.isBlank()) return
        stopAiAudioPlaybackOnly()
        if (_isListening.value) {
            stopListening()
        }
        requestAudioFocus()
        tts?.setPitch(pitch.coerceIn(0.75f, 1.35f))
        tts?.setSpeechRate((rateOverride ?: speechRate).coerceIn(0.5f, 2.0f))

        val segments = splitMultilingualSpeechSegments(text)
        if (segments.size <= 1) {
            val detected = segments.firstOrNull()?.second
            val script = when {
                detected == SpeechScript.BENGALI || detected == SpeechScript.DEVANAGARI -> detected
                preferBengali -> SpeechScript.BENGALI
                preferredScript != null -> preferredScript
                else -> SpeechScript.LATIN
            }
            applyLanguageVoice(script)
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        } else {
            segments.forEachIndexed { idx, (segmentText, segScript) ->
                val resolvedScript = when {
                    segScript == SpeechScript.BENGALI || segScript == SpeechScript.DEVANAGARI -> segScript
                    preferBengali -> SpeechScript.BENGALI
                    preferredScript != null -> preferredScript
                    else -> SpeechScript.LATIN
                }
                applyLanguageVoice(resolvedScript)
                val queueMode = if (idx == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
                val segUtteranceId = if (idx == segments.lastIndex) utteranceId else "${utteranceId}_seg_$idx"
                tts?.speak(segmentText, queueMode, null, segUtteranceId)
            }
        }
    }

    fun playAiAudio(
        audioBytes: ByteArray,
        mimeType: String,
        utteranceId: String = "ai_${System.currentTimeMillis()}",
        onFallbackNeeded: () -> Unit = {}
    ) {
        if (audioBytes.isEmpty()) {
            onFallbackNeeded()
            return
        }
        stopSpeaking()
        if (_isListening.value) {
            stopListening()
        }
        requestAudioFocus()
        _isSpeaking.value = true
        _activeUtteranceId.value = utteranceId

        aiAudioJob = audioScope.launch {
            try {
                if (isContainerAudio(audioBytes, mimeType)) {
                    playContainerAudio(audioBytes, mimeType, utteranceId)
                } else {
                    val sampleRate = parseSampleRateHz(mimeType)
                    playRawPcm16Mono(audioBytes, sampleRate, utteranceId)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "AI audio playback failed (${e.localizedMessage}); falling back to device TTS", e)
                withContext(Dispatchers.Main) {
                    if (_activeUtteranceId.value == utteranceId) {
                        _isSpeaking.value = false
                        _activeUtteranceId.value = null
                        abandonAudioFocus()
                    }
                    onFallbackNeeded()
                }
            }
        }
    }

    private fun isContainerAudio(bytes: ByteArray, mimeType: String): Boolean {
        val lowerMime = mimeType.lowercase(Locale.US)
        if ("wav" in lowerMime || "mpeg" in lowerMime || "mp3" in lowerMime ||
            "ogg" in lowerMime || "aac" in lowerMime || "mp4" in lowerMime || "flac" in lowerMime
        ) {
            return true
        }
        if (bytes.size >= 4) {
            val header = String(bytes, 0, 4, Charsets.US_ASCII)
            if (header == "RIFF" || header == "OggS" || header == "fLaC" || header.startsWith("ID3")) {
                return true
            }
            if ((bytes[0].toInt() and 0xFF) == 0xFF && (bytes[1].toInt() and 0xE0) == 0xE0) {
                return true
            }
        }
        return false
    }

    private fun parseSampleRateHz(mimeType: String): Int {
        val rate = SAMPLE_RATE_REGEX.find(mimeType)?.groupValues?.getOrNull(1)?.toIntOrNull()
        return rate?.takeIf { it in 8000..48000 } ?: DEFAULT_PCM_SAMPLE_RATE
    }

    private suspend fun playRawPcm16Mono(
        pcmBytes: ByteArray,
        sampleRateHz: Int,
        utteranceId: String
    ) {
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRateHz,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRateHz)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(minBuf)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        synchronized(playbackLock) {
            activeAudioTrack = track
        }

        try {
            try {
                if (speechRate != 1.0f) {
                    track.playbackParams = PlaybackParams().setSpeed(speechRate)
                }
            } catch (e: Exception) {
                Log.d(TAG, "PlaybackParams speed adjustment skipped: ${e.message}")
            }

            track.play()
            var offset = 0
            val chunkSize = minBuf
            while (offset < pcmBytes.size && audioScope.isActive && _activeUtteranceId.value == utteranceId) {
                val toWrite = minOf(chunkSize, pcmBytes.size - offset)
                val written = track.write(pcmBytes, offset, toWrite)
                if (written <= 0) break
                offset += written
            }
            // Allow final buffered frames to drain cleanly
            val estDrainMs = ((minBuf.toFloat() / (sampleRateHz * 2f)) * 1000f).toLong().coerceIn(80L, 450L)
            if (_activeUtteranceId.value == utteranceId) {
                delay(estDrainMs)
            }
        } finally {
            try {
                track.stop()
            } catch (_: Exception) {
            }
            try {
                track.release()
            } catch (_: Exception) {
            }
            synchronized(playbackLock) {
                if (activeAudioTrack === track) activeAudioTrack = null
            }
            if (_activeUtteranceId.value == utteranceId) {
                _isSpeaking.value = false
                _activeUtteranceId.value = null
                abandonAudioFocus()
            }
        }
    }

    private suspend fun playContainerAudio(
        audioBytes: ByteArray,
        mimeType: String,
        utteranceId: String
    ) {
        val ext = when {
            "wav" in mimeType.lowercase(Locale.US) -> "wav"
            "ogg" in mimeType.lowercase(Locale.US) -> "ogg"
            else -> "mp3"
        }
        val cacheFile = File(appContext.cacheDir, "speakmate_ai_voice.$ext")
        cacheFile.writeBytes(audioBytes)

        val doneLatch = kotlinx.coroutines.CompletableDeferred<Boolean>()
        withContext(Dispatchers.Main) {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setDataSource(cacheFile.absolutePath)
                setOnCompletionListener {
                    doneLatch.complete(true)
                }
                setOnErrorListener { _, _, _ ->
                    doneLatch.complete(false)
                    true
                }
                prepare()
                try {
                    if (speechRate != 1.0f) {
                        playbackParams = PlaybackParams().setSpeed(speechRate)
                    }
                } catch (_: Exception) {
                }
                start()
            }
            synchronized(playbackLock) {
                activeMediaPlayer = mp
            }
        }

        try {
            val ok = doneLatch.await()
            if (!ok) throw IllegalStateException("MediaPlayer error playing AI audio")
        } finally {
            withContext(Dispatchers.Main) {
                synchronized(playbackLock) {
                    activeMediaPlayer?.let { mp ->
                        try { if (mp.isPlaying) mp.stop() } catch (_: Exception) {}
                        try { mp.release() } catch (_: Exception) {}
                    }
                    activeMediaPlayer = null
                }
                if (_activeUtteranceId.value == utteranceId) {
                    _isSpeaking.value = false
                    _activeUtteranceId.value = null
                    abandonAudioFocus()
                }
            }
        }
    }

    private fun stopAiAudioPlaybackOnly() {
        aiAudioJob?.cancel()
        aiAudioJob = null
        synchronized(playbackLock) {
            activeAudioTrack?.let { track ->
                try { track.pause() } catch (_: Exception) {}
                try { track.flush() } catch (_: Exception) {}
                try { track.stop() } catch (_: Exception) {}
                try { track.release() } catch (_: Exception) {}
            }
            activeAudioTrack = null
            activeMediaPlayer?.let { mp ->
                try { if (mp.isPlaying) mp.stop() } catch (_: Exception) {}
                try { mp.release() } catch (_: Exception) {}
            }
            activeMediaPlayer = null
        }
    }

    fun stopSpeaking() {
        _isSynthesizingAiVoice.value = false
        stopAiAudioPlaybackOnly()
        tts?.stop()
        _isSpeaking.value = false
        _activeUtteranceId.value = null
        abandonAudioFocus()
    }

    fun clearError() {
        _voiceError.value = null
    }

    fun clearTranscript() {
        accumulatedSegments.clear()
        _partialTranscript.value = ""
        _finalTranscript.value = ""
    }

    fun startListening(
        continuous: Boolean = false,
        fastEndpoint: Boolean = false,
        languageTag: String = "en-US"
    ) {
        if (_isSpeaking.value || _isSynthesizingAiVoice.value) {
            stopSpeaking()
        }
        _voiceError.value = null
        if (!isSpeechRecognitionAvailable) {
            _voiceError.value = "Speech recognition service is not available on this device. Please use text input."
            return
        }
        continuousMode = continuous
        fastEndpointMode = fastEndpoint
        recognizerLanguageTag = languageTag.ifBlank { "en-US" }
        userRequestedStop = false
        if (!continuous) {
            accumulatedSegments.clear()
            _partialTranscript.value = ""
            _finalTranscript.value = ""
        }
        mainHandler.post {
            startRecognizerInternal()
        }
    }

    private fun startRecognizerInternal() {
        if (userRequestedStop) return
        try {
            speechRecognizer?.destroy()
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(appContext).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        _isListening.value = true
                    }

                    override fun onBeginningOfSpeech() {}

                    override fun onRmsChanged(rmsdB: Float) {
                        val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                        _rmsLevel.value = normalized
                    }

                    override fun onBufferReceived(buffer: ByteArray?) {}

                    override fun onEndOfSpeech() {
                        _rmsLevel.value = 0f
                    }

                    override fun onError(error: Int) {
                        _rmsLevel.value = 0f
                        if (userRequestedStop) {
                            _isListening.value = false
                            return
                        }
                        if (continuousMode && (error == SpeechRecognizer.ERROR_NO_MATCH ||
                                    error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT)
                        ) {
                            mainHandler.postDelayed({ startRecognizerInternal() }, 180L)
                            return
                        }
                        _isListening.value = false
                        _voiceError.value = mapSpeechError(error)
                    }

                    override fun onResults(results: Bundle?) {
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val best = matches?.firstOrNull().orEmpty().trim()
                        if (best.isNotEmpty()) {
                            if (continuousMode) {
                                if (accumulatedSegments.isNotEmpty()) accumulatedSegments.append(" ")
                                accumulatedSegments.append(best)
                                _finalTranscript.value = accumulatedSegments.toString()
                                _partialTranscript.value = _finalTranscript.value
                            } else {
                                _finalTranscript.value = best
                                _partialTranscript.value = best
                            }
                        }
                        if (continuousMode && !userRequestedStop) {
                            mainHandler.postDelayed({ startRecognizerInternal() }, 150L)
                        } else {
                            _isListening.value = false
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val partial = partialResults
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()
                            .orEmpty()
                            .trim()
                        if (partial.isNotEmpty()) {
                            _partialTranscript.value = if (continuousMode && accumulatedSegments.isNotEmpty()) {
                                "${accumulatedSegments} $partial"
                            } else {
                                partial
                            }
                        }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })
            }

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, recognizerLanguageTag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                if (fastEndpointMode) {
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 580L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 450L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 350L)
                }
            }
            speechRecognizer?.startListening(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start SpeechRecognizer", e)
            _isListening.value = false
            _voiceError.value = "Unable to start microphone listener. Please check microphone permissions."
        }
    }

    fun stopListening() {
        userRequestedStop = true
        continuousMode = false
        fastEndpointMode = false
        _isListening.value = false
        _rmsLevel.value = 0f
        mainHandler.post {
            try {
                speechRecognizer?.stopListening()
                speechRecognizer?.destroy()
                speechRecognizer = null
            } catch (_: Exception) {
            }
        }
    }

    private fun mapSpeechError(code: Int): String = when (code) {
        SpeechRecognizer.ERROR_AUDIO -> "Audio recording error. Please check your microphone."
        SpeechRecognizer.ERROR_CLIENT -> "Speech recognizer stopped."
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required."
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
            "Network interruption during speech recognition. Check your connection or type your message."
        SpeechRecognizer.ERROR_NO_MATCH -> "Didn't catch that clearly. Please tap the mic and try again."
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech recognizer is busy. Retrying in a moment."
        SpeechRecognizer.ERROR_SERVER -> "Speech service temporarily unavailable."
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected. Tap the mic when ready."
        else -> "Speech recognition interrupted (code $code)."
    }

    private fun requestAudioFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .build()
            audioFocusRequest = req
            audioManager.requestAudioFocus(req)
        }
    }

    private fun abandonAudioFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
            audioFocusRequest = null
        }
    }

    fun release() {
        stopListening()
        stopSpeaking()
        audioScope.cancel()
        tts?.shutdown()
        tts = null
    }
}
