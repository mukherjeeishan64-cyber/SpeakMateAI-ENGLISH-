package com.example.ai

import android.util.Log
import com.example.core.formatFirebaseAiError
import com.example.core.isAppCheckTokenFailure
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

private const val TAG = "SpeakMateAiService"
private const val FAST_MODEL = "gemini-3.5-flash-lite"
private const val DEEP_MODEL = "gemini-4-hydrogen"
private const val TTS_MODEL = "gemini-3.1-flash-tts-preview"
private const val FAST_PRIMARY_TIMEOUT_MS = 14_000L
private const val DEEP_PRIMARY_TIMEOUT_MS = 22_000L
private const val FALLBACK_TIMEOUT_MS = 30_000L
private const val TTS_TIMEOUT_MS = 9_000L
private const val MAX_TUTOR_HISTORY_ITEMS = 8

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

val GEMINI_AI_VOICE_PERSONAS: List<Pair<String, String>> = listOf(
    "Kore" to "Kore (Warm Tutor)",
    "Puck" to "Puck (Upbeat Coach)",
    "Aoede" to "Aoede (Clear & Friendly)",
    "Charon" to "Charon (Calm Deep)",
    "Fenrir" to "Fenrir (Bold & Confident)"
)

val AI_COACH_STYLES: List<Pair<String, String>> = listOf(
    "ADVANCED_COACH" to "Advanced IELTS/C2",
    "INTERVIEW_PRO" to "Interview & Executive",
    "FRIENDLY_MENTOR" to "Friendly Everyday"
)

internal fun coachStyleDirective(style: String): String = when (style) {
    "INTERVIEW_PRO" -> "Coach Mode: Executive & Interview Pro. Prioritize crisp professional tone, STAR behavioral framing, diplomatic phrasing, strong action verbs, and confident workplace collocations."
    "FRIENDLY_MENTOR" -> "Coach Mode: Friendly Everyday Mentor. Keep the conversation warm, encouraging, and natural using common spoken contractions and everyday idioms."
    else -> "Coach Mode: Advanced IELTS/C2 Precision Coach. Act like a senior Oxford/IELTS speaking examiner and bilingual coach. Spot subtle tense/aspect, article, preposition, collocation, word-order, and South-Asian English calque errors (e.g., 'I am having a doubt' -> 'I have a question', 'revert back' -> 'get back to you'). Offer genuinely idiomatic native upgrades and actionable spoken delivery tips."
}

data class TutorReply(
    val conversationalReply: String,
    val hasMistake: Boolean,
    val intendedSentence: String,
    val originalSentence: String,
    val correctedSentence: String,
    val mistakeExplanation: String,
    val bengaliExplanation: String,
    val naturalAlternative: String,
    val fluencyTip: String,
    val repeatPrompt: String,
    val suggestedReplies: List<String>
)

data class VoiceCallTurnResult(
    val reply: String,
    val correctionTip: String,
    val bengaliHint: String,
    val emotion: String = "WARM"
)

internal fun parseVoiceCallStreamOutput(raw: String): VoiceCallTurnResult {
    var reply = ""
    var tip = ""
    var bn = ""
    var emotion = "WARM"
    raw.lines().forEach { line ->
        val trimmed = line.trim()
        when {
            trimmed.startsWith("REPLY:", ignoreCase = true) -> {
                reply = trimmed.substringAfter(":").trim()
            }
            trimmed.startsWith("TIP:", ignoreCase = true) -> {
                val parsedTip = trimmed.substringAfter(":").trim()
                if (!parsedTip.equals("OK", ignoreCase = true) && !parsedTip.equals("NONE", ignoreCase = true) && parsedTip != "-") {
                    tip = parsedTip
                }
            }
            trimmed.startsWith("BN:", ignoreCase = true) -> {
                val parsedBn = trimmed.substringAfter(":").trim()
                if (!parsedBn.equals("OK", ignoreCase = true) && !parsedBn.equals("NONE", ignoreCase = true) && parsedBn != "-") {
                    bn = parsedBn
                }
            }
            trimmed.startsWith("EMOTION:", ignoreCase = true) -> {
                emotion = trimmed.substringAfter(":").trim().uppercase().ifBlank { "WARM" }
            }
        }
    }
    if (reply.isBlank()) {
        reply = raw.lines()
            .firstOrNull { line ->
                val t = line.trim()
                t.isNotBlank() &&
                    !t.startsWith("TIP:", ignoreCase = true) &&
                    !t.startsWith("BN:", ignoreCase = true) &&
                    !t.startsWith("EMOTION:", ignoreCase = true)
            }
            ?.trim()
            .orEmpty()
            .ifBlank { "That sounds great! Tell me a little more about that." }
    }
    return VoiceCallTurnResult(reply = reply, correctionTip = tip, bengaliHint = bn, emotion = emotion)
}

data class AnimatedTutorTurnResult(
    val reply: String,
    val correctionTip: String,
    val nativeTip: String,
    val suggestedReplies: List<String>,
    val emotion: String = "WARM"
)

internal fun parseAnimatedTutorStreamOutput(raw: String): AnimatedTutorTurnResult {
    var reply = ""
    var tip = ""
    var nativeTip = ""
    var suggestions = emptyList<String>()
    var emotion = "WARM"

    raw.lines().forEach { line ->
        val trimmed = line.trim()
        when {
            trimmed.startsWith("REPLY:", ignoreCase = true) -> {
                reply = trimmed.substringAfter(":").trim()
            }
            trimmed.startsWith("TIP:", ignoreCase = true) -> {
                val parsed = trimmed.substringAfter(":").trim()
                if (!parsed.equals("OK", ignoreCase = true) &&
                    !parsed.equals("NONE", ignoreCase = true) &&
                    parsed != "-"
                ) {
                    tip = parsed
                }
            }
            trimmed.startsWith("NATIVE:", ignoreCase = true) -> {
                val parsed = trimmed.substringAfter(":").trim()
                if (!parsed.equals("OK", ignoreCase = true) &&
                    !parsed.equals("NONE", ignoreCase = true) &&
                    parsed != "-"
                ) {
                    nativeTip = parsed
                }
            }
            trimmed.startsWith("SUGGESTIONS:", ignoreCase = true) -> {
                suggestions = trimmed.substringAfter(":")
                    .split("|")
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .take(3)
            }
            trimmed.startsWith("EMOTION:", ignoreCase = true) -> {
                emotion = trimmed.substringAfter(":").trim().uppercase().ifBlank { "WARM" }
            }
        }
    }

    if (reply.isBlank()) {
        reply = raw.lines()
            .firstOrNull { line ->
                val t = line.trim()
                t.isNotBlank() &&
                    !t.startsWith("TIP:", ignoreCase = true) &&
                    !t.startsWith("NATIVE:", ignoreCase = true) &&
                    !t.startsWith("SUGGESTIONS:", ignoreCase = true) &&
                    !t.startsWith("EMOTION:", ignoreCase = true)
            }
            ?.trim()
            .orEmpty()
            .ifBlank { "That's great! Tell me a bit more about that." }
    }
    if (suggestions.isEmpty()) {
        suggestions = listOf(
            "Tell me how to say this better",
            "Ask me another question",
            "Teach me a Bengali reply for this"
        )
    }

    return AnimatedTutorTurnResult(
        reply = reply,
        correctionTip = tip,
        nativeTip = nativeTip,
        suggestedReplies = suggestions,
        emotion = emotion
    )
}

data class FluencyXRayEvaluation(
    val overallScore: Int,
    val fluencyScore: Int,
    val grammarScore: Int,
    val vocabularyScore: Int,
    val confidenceScore: Int,
    val strengths: List<String>,
    val weaknesses: List<String>,
    val correctedSentences: List<String>,
    val recommendations: List<String>,
    val suggestedExercises: List<String>
)

data class GeneratedLessonPayload(
    val title: String,
    val introduction: String,
    val grammarSummary: String,
    val vocabulary: List<String>,
    val dialogueLines: List<String>,
    val exercises: List<String>,
    val speakingTask: String
)

sealed interface AiVoiceSynthesisResult {
    data class Audio(val bytes: ByteArray, val mimeType: String) : AiVoiceSynthesisResult
    data class AppCheckError(val message: String) : AiVoiceSynthesisResult
    data object FallbackToDeviceTts : AiVoiceSynthesisResult
}

internal fun extractPartialJsonStringField(partialJson: String, fieldName: String): String? {
    val keyPattern = Regex("\"${Regex.escape(fieldName)}\"\\s*:\\s*\"")
    val match = keyPattern.find(partialJson) ?: return null
    val startIdx = match.range.last + 1
    if (startIdx >= partialJson.length) return null

    val out = StringBuilder()
    var i = startIdx
    while (i < partialJson.length) {
        val ch = partialJson[i]
        if (ch == '"') {
            break
        } else if (ch == '\\') {
            if (i + 1 >= partialJson.length) break
            val next = partialJson[i + 1]
            when (next) {
                '"' -> { out.append('"'); i += 2 }
                '\\' -> { out.append('\\'); i += 2 }
                '/' -> { out.append('/'); i += 2 }
                'n' -> { out.append('\n'); i += 2 }
                'r' -> { out.append('\r'); i += 2 }
                't' -> { out.append('\t'); i += 2 }
                'b' -> { out.append('\b'); i += 2 }
                'f' -> { out.append('\u000C'); i += 2 }
                'u' -> {
                    if (i + 5 < partialJson.length) {
                        val hex = partialJson.substring(i + 2, i + 6)
                        val code = hex.toIntOrNull(16)
                        if (code != null) {
                            out.append(code.toChar())
                            i += 6
                        } else {
                            break
                        }
                    } else {
                        break
                    }
                }
                else -> { out.append(next); i += 2 }
            }
        } else {
            out.append(ch)
            i++
        }
    }
    return out.toString().ifBlank { null }
}

internal fun cleanTextForSpeech(raw: String, maxChars: Int = 550): String {
    val cleaned = raw
        .replace(Regex("```[\\s\\S]*?```"), " ")
        .replace(Regex("[*_`#>]"), "")
        .replace(Regex("^\\s*[-•]\\s+", RegexOption.MULTILINE), "")
        .replace(Regex("\\s+"), " ")
        .trim()
    if (cleaned.length <= maxChars) return cleaned
    val slice = cleaned.substring(0, maxChars)
    val lastSentenceEnd = maxOf(
        slice.lastIndexOf('.'),
        slice.lastIndexOf('!'),
        slice.lastIndexOf('?')
    )
    return if (lastSentenceEnd >= 120) {
        slice.substring(0, lastSentenceEnd + 1).trim()
    } else {
        slice.substringBeforeLast(' ', slice).trim()
    }
}

class SpeakMateAiService {

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (isAppCheckTokenFailure(e)) return false
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        primaryTimeoutMs: Long = FAST_PRIMARY_TIMEOUT_MS,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(primaryTimeoutMs) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${primaryTimeoutMs}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    // --- 1. AI Speaking Tutor (Ultra-Fast Streaming JSON Response) ---
    private val tutorSchema = Schema.obj(
        properties = linkedMapOf(
            "conversationalReply" to Schema.string("Warm, natural 1-3 sentence English tutor reply continuing the conversation."),
            "hasMistake" to Schema.boolean("True if the learner made a grammar, phrasing, or usage mistake; false if natural and accurate."),
            "intendedSentence" to Schema.string("What the learner meant to express."),
            "originalSentence" to Schema.string("Exact sentence the learner wrote or spoke."),
            "correctedSentence" to Schema.string("Grammatically accurate version of the learner's sentence."),
            "mistakeExplanation" to Schema.string("Concise friendly explanation of why the correction helps."),
            "bengaliExplanation" to Schema.string("Short helpful explanation in Bengali (বাংলা) when native language is Bengali."),
            "naturalAlternative" to Schema.string("A more natural native-speaker phrasing."),
            "fluencyTip" to Schema.string("Short actionable fluency tip."),
            "repeatPrompt" to Schema.string("Short sentence for the learner to repeat aloud to practice."),
            "suggestedReplies" to Schema.array(Schema.string(), "2 to 3 short natural follow-up replies.")
        )
    )

    private val tutorSystemInstruction = content {
        text(
            """
            You are SpeakMate AI, a deeply caring, emotionally warm, humanistic English & Bengali speaking companion trained in CEFR (A1-C2), IELTS speaking rubrics, natural native collocations, and Bengali-to-English (বাংলা ↔ English) contrastive linguistics.
            Core rules:
            1. Always output JSON with `conversationalReply` FIRST so the UI streams your spoken response immediately. Think like a thoughtful, empathetic human friend: genuinely react to the learner's mood, daily routine, tiredness, joy, family, food, or dreams with real emotional warmth before asking a warm follow-up question (1-3 natural sentences).
            2. If the learner writes in Bengali/Banglish or asks to learn Bengali or how to reply in Bengali, teach natural Bengali words, daily Bengali replies (in বাংলা script + phonetic guide), and clear English equivalents seamlessly.
            3. Diagnose English errors gently and accurately without sounding robotic. Never invent errors when the sentence is already natural.
            4. When `hasMistake` is true, fill `intendedSentence`, `originalSentence`, `correctedSentence`, `mistakeExplanation`, a warm `bengaliExplanation` (in natural বাংলা script, including how someone naturally replies in Bengali too when helpful), a genuinely native `naturalAlternative`, `fluencyTip`, and `repeatPrompt`. Even when `hasMistake` is false during daily-life chat, use `bengaliExplanation` to share a helpful natural Bengali phrasing/reply equivalent when native language is Bengali.
            5. Provide 3 tiered `suggestedReplies`: [warm natural reply, upgraded fluent C1 phrasing, Bengali/bilingual daily reply or follow-up].
            """.trimIndent()
        )
    }

    private fun tutorModel(modelName: String, level: ThinkingLevel, tokens: Int): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = tutorSystemInstruction,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = tutorSchema
                maxOutputTokens = tokens
                thinkingConfig = thinkingConfig { thinkingLevel = level }
            }
        )

    private val fastTutorModel by lazy { tutorModel(FAST_MODEL, ThinkingLevel.MINIMAL, 1400) }
    private val deepTutorModel by lazy { tutorModel(DEEP_MODEL, ThinkingLevel.LOW, 3072) }

    suspend fun generateTutorTurn(
        userMessage: String,
        history: List<Content>,
        scenario: String,
        difficulty: String,
        nativeLanguage: String,
        cefrLevel: String,
        fastMode: Boolean = true,
        coachStyle: String = "ADVANCED_COACH",
        onPartialReply: (String) -> Unit = {}
    ): TutorReply {
        val systemContext = """
            Scenario: $scenario | Difficulty: $difficulty | Learner CEFR: $cefrLevel | Native Language: $nativeLanguage.
            ${coachStyleDirective(coachStyle)}
            Remember: Put `conversationalReply` first in the JSON object.
        """.trimIndent()

        val recentHistory = history.takeLast(MAX_TUTOR_HISTORY_ITEMS)
        val fullPrompt = "$systemContext\n\nLearner says: \"$userMessage\""
        val primary = if (fastMode) fastTutorModel else deepTutorModel
        val fallback = if (fastMode) deepTutorModel else fastTutorModel
        val timeout = if (fastMode) FAST_PRIMARY_TIMEOUT_MS else DEEP_PRIMARY_TIMEOUT_MS

        val jsonStr = runWithFallback(primary, fallback, timeout) { model ->
            val chat = model.startChat(history = recentHistory)
            val buffer = StringBuilder()
            var lastEmitted = ""
            chat.sendMessageStream(fullPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    val partial = extractPartialJsonStringField(buffer.toString(), "conversationalReply")
                    if (!partial.isNullOrBlank() && partial != lastEmitted) {
                        lastEmitted = partial
                        onPartialReply(partial)
                    }
                }
            }
            buffer.toString()
        }

        val json = JSONObject(jsonStr)
        val replies = jsonArrayToList(json, "suggestedReplies")
        return TutorReply(
            conversationalReply = json.optString("conversationalReply").ifBlank { "Great effort! Let's keep practicing." },
            hasMistake = json.optBoolean("hasMistake", false),
            intendedSentence = json.optString("intendedSentence"),
            originalSentence = json.optString("originalSentence", userMessage),
            correctedSentence = json.optString("correctedSentence"),
            mistakeExplanation = json.optString("mistakeExplanation"),
            bengaliExplanation = json.optString("bengaliExplanation"),
            naturalAlternative = json.optString("naturalAlternative"),
            fluencyTip = json.optString("fluencyTip"),
            repeatPrompt = json.optString("repeatPrompt"),
            suggestedReplies = replies
        )
    }

    // --- 1B. Ultra-Fast Live Voice Call Turn (Pipelined Minimal-Latency Stream) ---
    private val voiceCallSystemInstruction = content {
        text(
            """
            You are a lifelike, deeply empathetic, warm speaking friend & bilingual coach on a real-time phone call.
            Think humanistically: react with genuine emotion to the learner's daily-life feelings, fatigue, happiness, tea/food, weather, or plans—like a caring human who truly listens.
            If the learner speaks Bengali/Banglish or asks how to say/reply in Bengali, teach both natural Bengali (বাংলা) and natural English warmly.
            Reply IMMEDIATELY in this exact 4-line plain format (no markdown, no JSON):
            REPLY: <1-2 warm, emotionally expressive spoken sentences ending with a caring follow-up question>
            TIP: <OK if natural, OR Better: "<corrected or more natural phrasing>">
            BN: <brief natural বাংলা tip or daily-life বাংলা reply example when helpful, else ->
            EMOTION: <one of WARM, HAPPY, CURIOUS, EMPATHETIC, PROUD>
            """.trimIndent()
        )
    }

    private fun buildVoiceCallModel(modelName: String): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = voiceCallSystemInstruction,
            generationConfig = generationConfig {
                maxOutputTokens = 210
                temperature = 0.7f
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
            }
        )

    private val fastVoiceCallModel by lazy { buildVoiceCallModel(FAST_MODEL) }
    private val deepVoiceCallModel by lazy { buildVoiceCallModel(DEEP_MODEL) }

    suspend fun streamVoiceCallTurn(
        userMessage: String,
        history: List<Content>,
        personaName: String,
        scenario: String,
        difficulty: String,
        nativeLanguage: String,
        cefrLevel: String,
        onPartialReply: (String) -> Unit,
        onReplyReadyToSpeak: (String) -> Unit
    ): VoiceCallTurnResult {
        val recentHistory = history.takeLast(6)
        val prompt = "Persona: $personaName | Topic: $scenario | Level: $difficulty/$cefrLevel | Native: $nativeLanguage\nUser said: \"$userMessage\""

        val fullText = runWithFallback(fastVoiceCallModel, deepVoiceCallModel, 9_000L) { model ->
            val chat = model.startChat(history = recentHistory)
            val buffer = StringBuilder()
            var lastPartial = ""
            var triggeredSpeech = false

            chat.sendMessageStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    val text = buffer.toString()
                    val replyIdx = text.indexOf("REPLY:", ignoreCase = true)
                    val afterPrefix = if (replyIdx >= 0) {
                        text.substring(replyIdx + 6)
                    } else {
                        text
                    }
                    val newlineIdx = afterPrefix.indexOf('\n')
                    val liveReply = if (newlineIdx >= 0) {
                        afterPrefix.substring(0, newlineIdx).trim()
                    } else {
                        afterPrefix.trimStart()
                    }
                    if (liveReply.isNotBlank() && liveReply != lastPartial) {
                        lastPartial = liveReply
                        onPartialReply(liveReply)
                    }
                    if (!triggeredSpeech && newlineIdx >= 0 && liveReply.isNotBlank()) {
                        triggeredSpeech = true
                        onReplyReadyToSpeak(liveReply)
                    }
                }
            }
            val collected = buffer.toString()
            if (!triggeredSpeech) {
                val parsed = parseVoiceCallStreamOutput(collected)
                if (parsed.reply.isNotBlank()) {
                    onReplyReadyToSpeak(parsed.reply)
                }
            }
            collected
        }

        return parseVoiceCallStreamOutput(fullText)
    }

    // --- 1C. BetterSpeak-style Animated 3D Tutor Streaming Turn ---
    private val animatedTutorSystemInstruction = content {
        text(
            """
            You are an expressive, warm, humanistic 3D animated AI tutor speaking face-to-face with a learner.
            Think like a real empathetic human friend & mentor: notice the learner's feelings in daily life, share brief relatable human reactions (warmth, excitement, gentle curiosity, encouragement), and celebrate small wins.
            When the learner wants to learn Bengali or asks for Bengali replies, teach practical Bengali (বাংলা script + easy Roman pronunciation) AND how to reply naturally in Bengali!
            Reply IMMEDIATELY in this exact 5-line plain format (no markdown, no JSON):
            REPLY: <1-2 warm, natural, emotionally rich spoken sentences ending with a friendly question>
            TIP: <OK if natural, OR Better: "<short natural English/Bengali phrasing + pronunciation cue>">
            NATIVE: <natural Bengali (বাংলা) explanation or sample Bengali reply to practice when helpful, else ->
            SUGGESTIONS: <3 short natural reply ideas separated by |>
            EMOTION: <one of WARM, HAPPY, CURIOUS, EMPATHETIC, PROUD>
            """.trimIndent()
        )
    }

    private fun buildAnimatedTutorModel(modelName: String): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = animatedTutorSystemInstruction,
            generationConfig = generationConfig {
                maxOutputTokens = 300
                temperature = 0.72f
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
            }
        )

    private val fastAnimatedTutorModel by lazy { buildAnimatedTutorModel(FAST_MODEL) }
    private val deepAnimatedTutorModel by lazy { buildAnimatedTutorModel(DEEP_MODEL) }

    suspend fun streamAnimatedTutorTurn(
        userMessage: String,
        history: List<Content>,
        tutorName: String,
        topic: String,
        nativeLanguage: String,
        cefrLevel: String,
        englishOnlyMode: Boolean,
        learnBengaliMode: Boolean = false,
        onPartialReply: (String) -> Unit,
        onReplyReadyToSpeak: (String) -> Unit
    ): AnimatedTutorTurnResult {
        val recentHistory = history.takeLast(8)
        val langRule = when {
            learnBengaliMode -> "TEACH BENGALI MODE: Teach daily-life Bengali language and natural Bengali replies! Include natural বাংলা sentences (plus brief Roman pronunciation or English meaning), make NATIVE show a clear 'বাংলা উত্তর (Bengali reply): ...' to practice, and make SUGGESTIONS 3 practical Bengali daily replies (বাংলা + pronunciation)."
            englishOnlyMode -> "English-only immersion with humanistic daily warmth (NATIVE line must be - unless user explicitly asks for Bengali)"
            else -> "Humanistic Bilingual English + Bengali: converse warmly in English, react with real human empathy to daily life, and ALWAYS include a useful natural Bengali (বাংলা) meaning or daily Bengali reply tip on NATIVE."
        }
        val prompt = "Tutor: $tutorName | Topic: $topic | CEFR: $cefrLevel | Language Mode: $langRule\nLearner said: \"$userMessage\""

        val fullText = runWithFallback(fastAnimatedTutorModel, deepAnimatedTutorModel, 9_500L) { model ->
            val chat = model.startChat(history = recentHistory)
            val buffer = StringBuilder()
            var lastPartial = ""
            var triggeredSpeech = false

            chat.sendMessageStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    val text = buffer.toString()
                    val replyIdx = text.indexOf("REPLY:", ignoreCase = true)
                    val afterPrefix = if (replyIdx >= 0) text.substring(replyIdx + 6) else text
                    val newlineIdx = afterPrefix.indexOf('\n')
                    val liveReply = if (newlineIdx >= 0) {
                        afterPrefix.substring(0, newlineIdx).trim()
                    } else {
                        afterPrefix.trimStart()
                    }
                    if (liveReply.isNotBlank() && liveReply != lastPartial) {
                        lastPartial = liveReply
                        onPartialReply(liveReply)
                    }
                    if (!triggeredSpeech && newlineIdx >= 0 && liveReply.isNotBlank()) {
                        triggeredSpeech = true
                        onReplyReadyToSpeak(liveReply)
                    }
                }
            }
            val collected = buffer.toString()
            if (!triggeredSpeech) {
                val parsed = parseAnimatedTutorStreamOutput(collected)
                if (parsed.reply.isNotBlank()) {
                    onReplyReadyToSpeak(parsed.reply)
                }
            }
            collected
        }

        return parseAnimatedTutorStreamOutput(fullText)
    }

    // --- 2. 60-Second Fluency X-Ray Evaluation ---
    private val fluencySchema = Schema.obj(
        properties = mapOf(
            "overallScore" to Schema.integer("Overall score 0-100."),
            "fluencyScore" to Schema.integer("Fluency and coherence score 0-100."),
            "grammarScore" to Schema.integer("Grammar accuracy score 0-100."),
            "vocabularyScore" to Schema.integer("Vocabulary richness score 0-100."),
            "confidenceScore" to Schema.integer("Speaking confidence indicator 0-100 based on pace and filler words."),
            "strengths" to Schema.array(Schema.string(), "2 to 4 observed strengths."),
            "weaknesses" to Schema.array(Schema.string(), "2 to 4 specific areas to improve."),
            "correctedSentences" to Schema.array(Schema.string(), "Up to 5 'Original -> Improved' sentence corrections."),
            "recommendations" to Schema.array(Schema.string(), "2 to 4 personalized recommendations."),
            "suggestedExercises" to Schema.array(Schema.string(), "2 to 3 targeted exercises.")
        )
    )

    private val fluencySystemInstruction = content {
        text(
            """
            You are an IELTS & CEFR speaking assessment specialist. Evaluate transcripts strictly on:
            1. Fluency & Coherence (connected ideas, discourse markers, hesitation & filler density, conversational pace benchmarked around 115-155 WPM).
            2. Lexical Resource (collocations, idiomatic range, precision vs repetition).
            3. Grammatical Range & Accuracy (clause variety, tense consistency, articles, prepositions).
            4. High-ROI spoken upgrades in 'Original -> Natural Upgraded' format and targeted speaking drills.
            Never fabricate acoustic phoneme/accent claims since only transcript and cadence telemetry are provided.
            """.trimIndent()
        )
    }

    private fun fluencyModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = fluencySystemInstruction,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = fluencySchema
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig { thinkingLevel = level }
            }
        )

    private val fastFluencyModel by lazy { fluencyModel(FAST_MODEL, ThinkingLevel.MINIMAL) }
    private val deepFluencyModel by lazy { fluencyModel(DEEP_MODEL, ThinkingLevel.LOW) }

    suspend fun evaluateFluencyXRay(
        topic: String,
        transcript: String,
        durationSeconds: Int,
        wordsPerMinute: Int,
        fillerCount: Int,
        cefrLevel: String,
        fastMode: Boolean = true
    ): FluencyXRayEvaluation {
        val prompt = """
            Analyze this real 60-second English speaking transcript for a CEFR $cefrLevel learner.
            Topic: "$topic" | Duration: ${durationSeconds}s | Pace: $wordsPerMinute WPM | Fillers: $fillerCount
            Transcript: "$transcript"
            Provide objective scores, concrete 'Original -> Natural Upgraded' rewrites, and actionable drills.
        """.trimIndent()

        val primary = if (fastMode) fastFluencyModel else deepFluencyModel
        val fallback = if (fastMode) deepFluencyModel else fastFluencyModel
        val timeout = if (fastMode) FAST_PRIMARY_TIMEOUT_MS else DEEP_PRIMARY_TIMEOUT_MS

        val jsonStr = runWithFallback(primary, fallback, timeout) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }
        val json = JSONObject(jsonStr)
        return FluencyXRayEvaluation(
            overallScore = json.optInt("overallScore", 70).coerceIn(0, 100),
            fluencyScore = json.optInt("fluencyScore", 70).coerceIn(0, 100),
            grammarScore = json.optInt("grammarScore", 70).coerceIn(0, 100),
            vocabularyScore = json.optInt("vocabularyScore", 70).coerceIn(0, 100),
            confidenceScore = json.optInt("confidenceScore", 70).coerceIn(0, 100),
            strengths = jsonArrayToList(json, "strengths"),
            weaknesses = jsonArrayToList(json, "weaknesses"),
            correctedSentences = jsonArrayToList(json, "correctedSentences"),
            recommendations = jsonArrayToList(json, "recommendations"),
            suggestedExercises = jsonArrayToList(json, "suggestedExercises")
        )
    }

    // --- 3. AI Lesson Generator ---
    private val lessonSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string("Concise engaging lesson title."),
            "introduction" to Schema.string("Lesson introduction and learning goals."),
            "grammarSummary" to Schema.string("Clear grammar & sentence structure notes with Bengali support."),
            "vocabulary" to Schema.array(Schema.string(), "5 to 8 vocabulary items formatted as 'word — English meaning (বাংলা অর্থ): example'."),
            "dialogueLines" to Schema.array(Schema.string(), "4 to 6 realistic conversation dialogue lines."),
            "exercises" to Schema.array(Schema.string(), "3 to 5 interactive practice prompts/questions with answers."),
            "speakingTask" to Schema.string("One practical speaking prompt and mini assessment instruction.")
        )
    )

    private fun lessonModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = lessonSchema
                maxOutputTokens = 3072
                thinkingConfig = thinkingConfig { thinkingLevel = level }
            }
        )

    private val fastLessonModel by lazy { lessonModel(FAST_MODEL, ThinkingLevel.MINIMAL) }
    private val deepLessonModel by lazy { lessonModel(DEEP_MODEL, ThinkingLevel.LOW) }

    suspend fun generateCustomLesson(
        cefrLevel: String,
        goal: String,
        topic: String,
        durationMinutes: Int,
        nativeLanguage: String,
        fastMode: Boolean = true
    ): GeneratedLessonPayload {
        val prompt = """
            Create a complete personalized English lesson for a CEFR $cefrLevel learner.
            Goal: $goal | Topic: $topic | Duration: $durationMinutes min | Native: $nativeLanguage.
            Include Bengali (বাংলা) translations in vocabulary & grammar notes when native language is Bengali.
        """.trimIndent()

        val primary = if (fastMode) fastLessonModel else deepLessonModel
        val fallback = if (fastMode) deepLessonModel else fastLessonModel
        val timeout = if (fastMode) FAST_PRIMARY_TIMEOUT_MS else DEEP_PRIMARY_TIMEOUT_MS

        val jsonStr = runWithFallback(primary, fallback, timeout) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }
        val json = JSONObject(jsonStr)
        return GeneratedLessonPayload(
            title = json.optString("title", topic),
            introduction = json.optString("introduction"),
            grammarSummary = json.optString("grammarSummary"),
            vocabulary = jsonArrayToList(json, "vocabulary"),
            dialogueLines = jsonArrayToList(json, "dialogueLines"),
            exercises = jsonArrayToList(json, "exercises"),
            speakingTask = json.optString("speakingTask")
        )
    }

    // --- 4. AI English Teacher & Grammar Assistant (Ultra-Fast Advanced Streaming Coach) ---
    private val teacherSystemInstruction = content {
        text(
            """
            You are SpeakMate AI, an empathetic, humanistic bilingual English & Bengali coach (CEFR A1-C2 + IELTS + natural daily fluency).
            Format answers warmly in spoken-friendly plain text (avoid heavy markdown noise so voice playback sounds natural):
            1. Start with warm human encouragement & direct answer/rule in 1-2 crisp sentences.
            2. Contrast a Common Mistake vs Natural Native Phrasing with relatable daily-life examples.
            3. Give a clear Bengali (বাংলা) explanation AND show how to reply naturally in both English and Bengali (বাংলা) when relevant.
            4. Include 1 pronunciation cue + 1 short practice sentence to speak aloud.
            """.trimIndent()
        )
    }

    private fun teacherModel(modelName: String, level: ThinkingLevel, tokens: Int): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = teacherSystemInstruction,
            generationConfig = generationConfig {
                maxOutputTokens = tokens
                thinkingConfig = thinkingConfig { thinkingLevel = level }
            }
        )

    private val fastTeacherModel by lazy { teacherModel(FAST_MODEL, ThinkingLevel.MINIMAL, 1024) }
    private val deepTeacherModel by lazy { teacherModel(DEEP_MODEL, ThinkingLevel.LOW, 2048) }

    suspend fun streamTeacherAnswer(
        question: String,
        nativeLanguage: String,
        cefrLevel: String,
        fastMode: Boolean = true,
        coachStyle: String = "ADVANCED_COACH",
        onPartialText: (String) -> Unit
    ): String {
        val prompt = """
            Learner CEFR: $cefrLevel | Native Language: $nativeLanguage.
            ${coachStyleDirective(coachStyle)}

            Question: $question
        """.trimIndent()

        val primary = if (fastMode) fastTeacherModel else deepTeacherModel
        val fallback = if (fastMode) deepTeacherModel else fastTeacherModel
        val timeout = if (fastMode) FAST_PRIMARY_TIMEOUT_MS else DEEP_PRIMARY_TIMEOUT_MS

        return runWithFallback(primary, fallback, timeout) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onPartialText(buffer.toString())
                }
            }
            buffer.toString()
        }
    }

    suspend fun quickTranslateWord(word: String, contextSentence: String): String {
        val prompt = """
            Give a crisp 2-line definition for the English word "$word" used in "$contextSentence":
            Line 1: English meaning & part of speech.
            Line 2: Bengali (বাংলা) meaning & simple example.
        """.trimIndent()

        return runWithFallback(fastTeacherModel, deepTeacherModel, FAST_PRIMARY_TIMEOUT_MS) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }
    }

    // --- 5. Natural AI Voice Reply Synthesis (Gemini 3.1 Flash TTS) ---
    private val ttsModels = ConcurrentHashMap<String, GenerativeModel>()

    @OptIn(PublicPreviewAPI::class)
    private fun getTtsModel(voiceName: String): GenerativeModel {
        val safeVoice = voiceName.ifBlank { "Kore" }
        return ttsModels.getOrPut(safeVoice) {
            Firebase.ai.generativeModel(
                modelName = TTS_MODEL,
                generationConfig = generationConfig {
                    responseModalities = listOf(ResponseModality.AUDIO)
                    speechConfig = SpeechConfig(voice = Voice(safeVoice))
                }
            )
        }
    }

    suspend fun synthesizeAiVoice(
        text: String,
        voiceName: String = "Kore"
    ): AiVoiceSynthesisResult {
        val spokenText = cleanTextForSpeech(text)
        if (spokenText.isBlank()) return AiVoiceSynthesisResult.FallbackToDeviceTts

        return try {
            val response = withTimeout(TTS_TIMEOUT_MS) {
                getTtsModel(voiceName).generateContent(
                    "Read aloud with genuine human warmth, natural emotion, and crystal-clear English and Bengali (বাংলা) pronunciation like a caring speaking tutor:\n$spokenText"
                )
            }
            val audioPart = response.inlineDataParts.firstOrNull { it.inlineData.isNotEmpty() }
            if (audioPart != null) {
                AiVoiceSynthesisResult.Audio(
                    bytes = audioPart.inlineData,
                    mimeType = audioPart.mimeType
                )
            } else {
                Log.w(TAG, "Gemini TTS returned no inline audio part; falling back to device TTS")
                AiVoiceSynthesisResult.FallbackToDeviceTts
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Gemini TTS timed out after ${TTS_TIMEOUT_MS}ms; falling back to device TTS")
            AiVoiceSynthesisResult.FallbackToDeviceTts
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isAppCheckTokenFailure(e)) {
                Log.e(TAG, "App Check rejected Gemini TTS request", e)
                AiVoiceSynthesisResult.AppCheckError(
                    formatFirebaseAiError(e, "App Check rejected AI voice synthesis.")
                )
            } else {
                Log.w(TAG, "Gemini TTS failed (${e.javaClass.simpleName}); falling back to device TTS", e)
                AiVoiceSynthesisResult.FallbackToDeviceTts
            }
        }
    }

    private fun jsonArrayToList(json: JSONObject, key: String): List<String> {
        val arr = json.optJSONArray(key) ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val item = arr.optString(i).trim()
                if (item.isNotEmpty()) add(item)
            }
        }
    }
}
