package com.example.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaPlayer
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

private const val TAG = "StartupSoundPlayer"
private const val SAMPLE_RATE = 44100

/**
 * Generates clean, studio-style harmonic chimes natively in PCM16 and routes via
 * USAGE_MEDIA so startup and onboarding sound effects play reliably on all Android OEMs.
 */
object StartupSoundPlayer {
    private val soundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val generationCounter = AtomicLong(0L)
    private val trackLock = Any()

    private var activeJob: Job? = null
    private var activeTrack: AudioTrack? = null
    private var activeMediaPlayer: MediaPlayer? = null

    fun playStartupChime(context: Context, enabled: Boolean = true) {
        if (!enabled || !canPlayMediaAudio(context)) return
        playSynthesizedPcm(context.applicationContext) { buildStartupChimePcm() }
    }

    fun playSlideChime(context: Context, enabled: Boolean = true) {
        if (!enabled || !canPlayMediaAudio(context)) return
        playSynthesizedPcm(context.applicationContext) { buildSlideChimePcm() }
    }

    fun playSuccessChime(context: Context, enabled: Boolean = true) {
        if (!enabled || !canPlayMediaAudio(context)) return
        playSynthesizedPcm(context.applicationContext) { buildSuccessChimePcm() }
    }

    fun playCallDialTone(context: Context, enabled: Boolean = true) {
        if (!enabled || !canPlayMediaAudio(context)) return
        playSynthesizedPcm(context.applicationContext) { buildCallConnectChimePcm() }
    }

    fun playCallEndTone(context: Context, enabled: Boolean = true) {
        if (!enabled || !canPlayMediaAudio(context)) return
        playSynthesizedPcm(context.applicationContext) { buildCallEndTonePcm() }
    }

    fun stop() {
        generationCounter.incrementAndGet()
        activeJob?.cancel()
        activeJob = null
        releasePlayers()
    }

    private fun canPlayMediaAudio(context: Context): Boolean {
        return try {
            val am = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            if (am == null) return true
            // Only skip if media volume is explicitly 0; do NOT block when phone ringer is on Vibrate.
            am.getStreamVolume(AudioManager.STREAM_MUSIC) > 0
        } catch (_: Exception) {
            true
        }
    }

    private fun playSynthesizedPcm(appContext: Context, builder: () -> ByteArray) {
        val genId = generationCounter.incrementAndGet()
        activeJob?.cancel()
        releasePlayers()

        activeJob = soundScope.launch {
            try {
                val pcmBytes = builder()
                if (pcmBytes.isEmpty() || !isActive || generationCounter.get() != genId) return@launch

                val playedViaTrack = playWithAudioTrackStream(genId, pcmBytes)
                if (!playedViaTrack && isActive && generationCounter.get() == genId) {
                    playWithWavFallback(appContext, genId, pcmBytes)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.d(TAG, "Sound effect playback skipped: ${e.message}")
            } finally {
                if (generationCounter.get() == genId) {
                    releasePlayers()
                }
            }
        }
    }

    private suspend fun playWithAudioTrackStream(genId: Long, pcmBytes: ByteArray): Boolean {
        val minBuffer = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(8192)
        val bufferSize = maxOf(minBuffer, 16384)

        val track = try {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(bufferSize)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        } catch (e: Exception) {
            Log.w(TAG, "AudioTrack builder failed: ${e.message}")
            return false
        }

        if (track.state != AudioTrack.STATE_INITIALIZED) {
            runCatching { track.release() }
            return false
        }

        synchronized(trackLock) {
            if (generationCounter.get() != genId) {
                runCatching { track.release() }
                return false
            }
            activeTrack = track
        }

        return try {
            track.play()
            var offset = 0
            val chunkSize = 4096
            while (offset < pcmBytes.size && generationCounter.get() == genId) {
                val count = minOf(chunkSize, pcmBytes.size - offset)
                val written = track.write(pcmBytes, offset, count)
                if (written <= 0) break
                offset += written
            }
            // Wait slightly so tail buffer drains cleanly from hardware output
            if (generationCounter.get() == genId) {
                delay(280L)
            }
            offset > 0
        } catch (e: Exception) {
            Log.w(TAG, "AudioTrack stream failed: ${e.message}")
            false
        } finally {
            synchronized(trackLock) {
                if (activeTrack === track) {
                    activeTrack = null
                }
            }
            runCatching { track.stop() }
            runCatching { track.release() }
        }
    }

    private suspend fun playWithWavFallback(appContext: Context, genId: Long, pcmBytes: ByteArray) {
        val wavFile = File(appContext.cacheDir, "speakmate_fx_$genId.wav")
        try {
            writeWavFile(wavFile, pcmBytes, SAMPLE_RATE)
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setDataSource(wavFile.absolutePath)
                prepare()
            }
            synchronized(trackLock) {
                if (generationCounter.get() != genId) {
                    runCatching { player.release() }
                    return
                }
                activeMediaPlayer = player
            }
            player.start()
            val durationMs = ((pcmBytes.size / 2f) / SAMPLE_RATE * 1000f).toLong() + 180L
            delay(durationMs)
        } catch (e: Exception) {
            Log.w(TAG, "MediaPlayer WAV fallback failed: ${e.message}")
        } finally {
            runCatching { wavFile.delete() }
        }
    }

    private fun releasePlayers() {
        val trackToRelease: AudioTrack?
        val mpToRelease: MediaPlayer?
        synchronized(trackLock) {
            trackToRelease = activeTrack
            activeTrack = null
            mpToRelease = activeMediaPlayer
            activeMediaPlayer = null
        }
        trackToRelease?.let {
            runCatching { it.pause() }
            runCatching { it.flush() }
            runCatching { it.stop() }
            runCatching { it.release() }
        }
        mpToRelease?.let {
            runCatching { if (it.isPlaying) it.stop() }
            runCatching { it.release() }
        }
    }

    private fun writeWavFile(file: File, pcmBytes: ByteArray, sampleRate: Int) {
        val totalAudioLen = pcmBytes.size
        val totalDataLen = totalAudioLen + 36
        val byteRate = sampleRate * 2 // 16-bit mono
        val header = byteArrayOf(
            'R'.code.toByte(), 'I'.code.toByte(), 'F'.code.toByte(), 'F'.code.toByte(),
            (totalDataLen and 0xff).toByte(),
            ((totalDataLen shr 8) and 0xff).toByte(),
            ((totalDataLen shr 16) and 0xff).toByte(),
            ((totalDataLen shr 24) and 0xff).toByte(),
            'W'.code.toByte(), 'A'.code.toByte(), 'V'.code.toByte(), 'E'.code.toByte(),
            'f'.code.toByte(), 'm'.code.toByte(), 't'.code.toByte(), ' '.code.toByte(),
            16, 0, 0, 0, // PCM chunk size
            1, 0,       // PCM format
            1, 0,       // Mono
            (sampleRate and 0xff).toByte(),
            ((sampleRate shr 8) and 0xff).toByte(),
            ((sampleRate shr 16) and 0xff).toByte(),
            ((sampleRate shr 24) and 0xff).toByte(),
            (byteRate and 0xff).toByte(),
            ((byteRate shr 8) and 0xff).toByte(),
            ((byteRate shr 16) and 0xff).toByte(),
            ((byteRate shr 24) and 0xff).toByte(),
            2, 0,       // Block align
            16, 0,      // Bits per sample
            'd'.code.toByte(), 'a'.code.toByte(), 't'.code.toByte(), 'a'.code.toByte(),
            (totalAudioLen and 0xff).toByte(),
            ((totalAudioLen shr 8) and 0xff).toByte(),
            ((totalAudioLen shr 16) and 0xff).toByte(),
            ((totalAudioLen shr 24) and 0xff).toByte()
        )
        FileOutputStream(file).use { out ->
            out.write(header)
            out.write(pcmBytes)
        }
    }

    internal fun buildStartupChimePcm(): ByteArray {
        // Warm, studio-loud Major-9th chime: C4 warm pad + C5 -> E5 -> G5 -> B5 -> D6 sparkle
        val notes = listOf(
            NoteSpec(freqHz = 261.63, startSec = 0.00, decaySec = 1.35, gain = 0.34),
            NoteSpec(freqHz = 523.25, startSec = 0.00, decaySec = 0.90, gain = 0.44),
            NoteSpec(freqHz = 659.25, startSec = 0.12, decaySec = 0.95, gain = 0.42),
            NoteSpec(freqHz = 783.99, startSec = 0.24, decaySec = 1.05, gain = 0.42),
            NoteSpec(freqHz = 987.77, startSec = 0.36, decaySec = 1.15, gain = 0.38),
            NoteSpec(freqHz = 1174.66, startSec = 0.50, decaySec = 1.30, gain = 0.44)
        )
        return mixNotesToPcm16(totalDurationSec = 1.85, notes = notes)
    }

    internal fun buildSlideChimePcm(): ByteArray {
        val notes = listOf(
            NoteSpec(freqHz = 659.25, startSec = 0.00, decaySec = 0.22, gain = 0.34),
            NoteSpec(freqHz = 880.00, startSec = 0.05, decaySec = 0.26, gain = 0.32)
        )
        return mixNotesToPcm16(totalDurationSec = 0.32, notes = notes)
    }

    internal fun buildSuccessChimePcm(): ByteArray {
        val notes = listOf(
            NoteSpec(freqHz = 587.33, startSec = 0.00, decaySec = 0.32, gain = 0.38),
            NoteSpec(freqHz = 880.00, startSec = 0.09, decaySec = 0.42, gain = 0.40),
            NoteSpec(freqHz = 1174.66, startSec = 0.18, decaySec = 0.60, gain = 0.42)
        )
        return mixNotesToPcm16(totalDurationSec = 0.85, notes = notes)
    }

    internal fun buildCallConnectChimePcm(): ByteArray {
        val notes = listOf(
            NoteSpec(freqHz = 440.00, startSec = 0.00, decaySec = 0.18, gain = 0.34),
            NoteSpec(freqHz = 587.33, startSec = 0.00, decaySec = 0.18, gain = 0.24),
            NoteSpec(freqHz = 523.25, startSec = 0.22, decaySec = 0.24, gain = 0.36),
            NoteSpec(freqHz = 659.25, startSec = 0.22, decaySec = 0.28, gain = 0.32)
        )
        return mixNotesToPcm16(totalDurationSec = 0.56, notes = notes)
    }

    internal fun buildCallEndTonePcm(): ByteArray {
        val notes = listOf(
            NoteSpec(freqHz = 587.33, startSec = 0.00, decaySec = 0.14, gain = 0.34),
            NoteSpec(freqHz = 440.00, startSec = 0.10, decaySec = 0.18, gain = 0.30)
        )
        return mixNotesToPcm16(totalDurationSec = 0.30, notes = notes)
    }

    private data class NoteSpec(
        val freqHz: Double,
        val startSec: Double,
        val decaySec: Double,
        val gain: Double
    )

    private fun mixNotesToPcm16(totalDurationSec: Double, notes: List<NoteSpec>): ByteArray {
        val totalSamples = (SAMPLE_RATE * totalDurationSec).toInt().coerceAtLeast(1)
        val rawSamples = DoubleArray(totalSamples)
        val attackSec = 0.012
        val tailFadeSec = 0.10
        var peak = 0.0

        for (i in 0 until totalSamples) {
            val t = i.toDouble() / SAMPLE_RATE
            var mixed = 0.0
            for (n in notes) {
                val localT = t - n.startSec
                if (localT >= 0.0) {
                    val attackEnv = (localT / attackSec).coerceIn(0.0, 1.0)
                    val decayEnv = exp(-localT / (n.decaySec * 0.46))
                    val fundamental = sin(2.0 * PI * n.freqHz * localT)
                    val harmonic2 = 0.28 * sin(2.0 * PI * (n.freqHz * 2.0) * localT)
                    val harmonic3 = 0.09 * sin(2.0 * PI * (n.freqHz * 3.0) * localT)
                    mixed += (fundamental + harmonic2 + harmonic3) * attackEnv * decayEnv * n.gain
                }
            }
            val remaining = totalDurationSec - t
            val endFade = if (remaining < tailFadeSec) (remaining / tailFadeSec).coerceIn(0.0, 1.0) else 1.0
            val v = mixed * endFade
            rawSamples[i] = v
            val absV = kotlin.math.abs(v)
            if (absV > peak) peak = absV
        }

        // Normalize cleanly to ~0.88 peak so chimes are bright and clear without clipping
        val scale = if (peak > 0.001) (0.88 / peak).coerceAtMost(2.2) else 1.0
        val out = ByteArray(totalSamples * 2)
        for (i in 0 until totalSamples) {
            val sample = (rawSamples[i] * scale).coerceIn(-0.95, 0.95)
            val pcmVal = (sample * Short.MAX_VALUE).toInt().toShort()
            out[i * 2] = (pcmVal.toInt() and 0xFF).toByte()
            out[i * 2 + 1] = ((pcmVal.toInt() shr 8) and 0xFF).toByte()
        }
        return out
    }
}
