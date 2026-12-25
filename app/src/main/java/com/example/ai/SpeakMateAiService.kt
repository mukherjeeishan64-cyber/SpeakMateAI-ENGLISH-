package com.example.ai

import android.util.Base64
import android.util.Log
import com.example.data.remote.FamGatewayApiClient
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = "SpeakMateAiService"
private const val MAX_TUTOR_HISTORY_ITEMS = 8

data class AiChatMessage(
    val role: String,
    val text: String
)

data class AiDailyUsage(
    val dateUtc: String,
    val used: Int,
    val limit: Int?,
    val remaining: Int?,
    val isAdmin: Boolean = false,
    val tier: String = ""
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

/**
 * All SpeakMate AI requests route through the authenticated Cloudflare Workers proxy
 * (`/ai/...`), where Firebase ID tokens, active subscription entitlements, admin access,
 * and atomic UTC daily fair-use limits are enforced server-side.
 *
 * Direct client-side Firebase AI Logic / Gemini SDK calls have been removed.
 */
class SpeakMateAiService {

    private fun historyToJsonArray(history: List<AiChatMessage>, maxItems: Int): JSONArray {
        val arr = JSONArray()
        history.takeLast(maxItems).forEach { msg ->
            if (msg.text.isNotBlank()) {
                arr.put(
                    JSONObject()
                        .put("role", if (msg.role.equals("model", ignoreCase = true)) "model" else "user")
                        .put("text", msg.text)
                )
            }
        }
        return arr
    }

    suspend fun getDailyAiUsage(): Result<AiDailyUsage> = runCatching {
        val res = FamGatewayApiClient.getAuthedAiJson("ai/usage")
        val u = res.getJSONObject("usage")
        AiDailyUsage(
            dateUtc = u.optString("dateUtc"),
            used = u.optInt("used", 0),
            limit = if (u.isNull("limit")) null else u.optInt("limit"),
            remaining = if (u.isNull("remaining")) null else u.optInt("remaining"),
            isAdmin = u.optBoolean("isAdmin", false),
            tier = u.optString("tier")
        )
    }

    // --- 1. AI Speaking Tutor ---
    suspend fun generateTutorTurn(
        userMessage: String,
        history: List<AiChatMessage>,
        scenario: String,
        difficulty: String,
        nativeLanguage: String,
        cefrLevel: String,
        fastMode: Boolean = true,
        coachStyle: String = "ADVANCED_COACH",
        learningLanguage: String = "English",
        onPartialReply: (String) -> Unit = {}
    ): TutorReply {
        val body = JSONObject()
            .put("userMessage", userMessage)
            .put("history", historyToJsonArray(history, MAX_TUTOR_HISTORY_ITEMS))
            .put("scenario", scenario)
            .put("difficulty", difficulty)
            .put("nativeLanguage", nativeLanguage)
            .put("learningLanguage", learningLanguage)
            .put("cefrLevel", cefrLevel)
            .put("fastMode", fastMode)
            .put("coachStyle", coachStyle)

        val res = FamGatewayApiClient.postAuthedAiJson("ai/tutor", body)
        val json = res.getJSONObject("data")
        val reply = json.optString("conversationalReply").ifBlank { "Great effort! Let's keep practicing." }
        onPartialReply(reply)

        return TutorReply(
            conversationalReply = reply,
            hasMistake = json.optBoolean("hasMistake", false),
            intendedSentence = json.optString("intendedSentence"),
            originalSentence = json.optString("originalSentence", userMessage),
            correctedSentence = json.optString("correctedSentence"),
            mistakeExplanation = json.optString("mistakeExplanation"),
            bengaliExplanation = json.optString("bengaliExplanation"),
            naturalAlternative = json.optString("naturalAlternative"),
            fluencyTip = json.optString("fluencyTip"),
            repeatPrompt = json.optString("repeatPrompt"),
            suggestedReplies = jsonArrayToList(json, "suggestedReplies")
        )
    }

    // --- 1B. Live Voice Call Turn ---
    suspend fun streamVoiceCallTurn(
        userMessage: String,
        history: List<AiChatMessage>,
        personaName: String,
        scenario: String,
        difficulty: String,
        nativeLanguage: String,
        cefrLevel: String,
        learningLanguage: String = "English",
        onPartialReply: (String) -> Unit,
        onReplyReadyToSpeak: (String) -> Unit
    ): VoiceCallTurnResult {
        val body = JSONObject()
            .put("userMessage", userMessage)
            .put("history", historyToJsonArray(history, 6))
            .put("personaName", personaName)
            .put("scenario", scenario)
            .put("difficulty", difficulty)
            .put("nativeLanguage", nativeLanguage)
            .put("learningLanguage", learningLanguage)
            .put("cefrLevel", cefrLevel)

        val res = FamGatewayApiClient.postAuthedAiJson("ai/voice-call", body)
        val data = res.getJSONObject("data")
        val reply = data.optString("reply").ifBlank { "That sounds great! Tell me a little more about that." }
        onPartialReply(reply)
        onReplyReadyToSpeak(reply)

        return VoiceCallTurnResult(
            reply = reply,
            correctionTip = data.optString("correctionTip"),
            bengaliHint = data.optString("bengaliHint"),
            emotion = data.optString("emotion", "WARM").ifBlank { "WARM" }
        )
    }

    // --- 1C. Animated 3D Tutor Turn ---
    suspend fun streamAnimatedTutorTurn(
        userMessage: String,
        history: List<AiChatMessage>,
        tutorName: String,
        topic: String,
        nativeLanguage: String,
        cefrLevel: String,
        englishOnlyMode: Boolean,
        learnBengaliMode: Boolean = false,
        learningLanguage: String = "English",
        onPartialReply: (String) -> Unit,
        onReplyReadyToSpeak: (String) -> Unit
    ): AnimatedTutorTurnResult {
        val body = JSONObject()
            .put("userMessage", userMessage)
            .put("history", historyToJsonArray(history, 8))
            .put("tutorName", tutorName)
            .put("topic", topic)
            .put("nativeLanguage", nativeLanguage)
            .put("learningLanguage", learningLanguage)
            .put("cefrLevel", cefrLevel)
            .put("englishOnlyMode", englishOnlyMode)
            .put("learnBengaliMode", learnBengaliMode)

        val res = FamGatewayApiClient.postAuthedAiJson("ai/animated-tutor", body)
        val data = res.getJSONObject("data")
        val reply = data.optString("reply").ifBlank { "That's great! Tell me a bit more about that." }
        onPartialReply(reply)
        onReplyReadyToSpeak(reply)

        val suggestions = jsonArrayToList(data, "suggestedReplies").ifEmpty {
            listOf(
                "Tell me how to say this better",
                "Ask me another question",
                "Teach me a Bengali reply for this"
            )
        }
        return AnimatedTutorTurnResult(
            reply = reply,
            correctionTip = data.optString("correctionTip"),
            nativeTip = data.optString("nativeTip"),
            suggestedReplies = suggestions,
            emotion = data.optString("emotion", "WARM").ifBlank { "WARM" }
        )
    }

    // --- 2. 60-Second Fluency X-Ray Evaluation ---
    suspend fun evaluateFluencyXRay(
        topic: String,
        transcript: String,
        durationSeconds: Int,
        wordsPerMinute: Int,
        fillerCount: Int,
        cefrLevel: String,
        fastMode: Boolean = true,
        nativeLanguage: String = "English",
        learningLanguage: String = "English"
    ): FluencyXRayEvaluation {
        val body = JSONObject()
            .put("topic", topic)
            .put("transcript", transcript)
            .put("durationSeconds", durationSeconds)
            .put("wordsPerMinute", wordsPerMinute)
            .put("fillerCount", fillerCount)
            .put("cefrLevel", cefrLevel)
            .put("nativeLanguage", nativeLanguage)
            .put("learningLanguage", learningLanguage)
            .put("fastMode", fastMode)

        val res = FamGatewayApiClient.postAuthedAiJson("ai/fluency-xray", body)
        val json = res.getJSONObject("data")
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
    suspend fun generateCustomLesson(
        cefrLevel: String,
        goal: String,
        topic: String,
        durationMinutes: Int,
        nativeLanguage: String,
        fastMode: Boolean = true,
        learningLanguage: String = "English"
    ): GeneratedLessonPayload {
        val body = JSONObject()
            .put("cefrLevel", cefrLevel)
            .put("goal", goal)
            .put("topic", topic)
            .put("durationMinutes", durationMinutes)
            .put("nativeLanguage", nativeLanguage)
            .put("learningLanguage", learningLanguage)
            .put("fastMode", fastMode)

        val res = FamGatewayApiClient.postAuthedAiJson("ai/lesson-generator", body)
        val json = res.getJSONObject("data")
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

    // --- 4. AI English Teacher & Grammar Assistant ---
    suspend fun streamTeacherAnswer(
        question: String,
        nativeLanguage: String,
        cefrLevel: String,
        fastMode: Boolean = true,
        coachStyle: String = "ADVANCED_COACH",
        learningLanguage: String = "English",
        onPartialText: (String) -> Unit
    ): String {
        val body = JSONObject()
            .put("question", question)
            .put("nativeLanguage", nativeLanguage)
            .put("learningLanguage", learningLanguage)
            .put("cefrLevel", cefrLevel)
            .put("fastMode", fastMode)
            .put("coachStyle", coachStyle)

        val res = FamGatewayApiClient.postAuthedAiJson("ai/teacher", body)
        val answer = res.getJSONObject("data").optString("answer")
        if (answer.isNotBlank()) onPartialText(answer)
        return answer
    }

    suspend fun quickTranslateWord(
        word: String,
        contextSentence: String,
        targetLanguage: String = "Bengali",
        learningLanguage: String = "English"
    ): String {
        val body = JSONObject()
            .put("word", word)
            .put("contextSentence", contextSentence)
            .put("targetLanguage", targetLanguage)
            .put("learningLanguage", learningLanguage)

        val res = FamGatewayApiClient.postAuthedAiJson("ai/translate", body)
        return res.getJSONObject("data").optString("meaning")
    }

    // --- 5. Natural AI Voice Reply Synthesis (via Authenticated Proxy) ---
    suspend fun synthesizeAiVoice(
        text: String,
        voiceName: String = "Kore",
        learningLanguage: String = "English"
    ): AiVoiceSynthesisResult {
        val spokenText = cleanTextForSpeech(text)
        if (spokenText.isBlank()) return AiVoiceSynthesisResult.FallbackToDeviceTts

        return try {
            val body = JSONObject()
                .put("text", spokenText)
                .put("voiceName", voiceName.ifBlank { "Kore" })
                .put("learningLanguage", learningLanguage)

            val res = FamGatewayApiClient.postAuthedAiJson("ai/tts", body)
            val data = res.getJSONObject("data")
            val b64 = data.optString("audioBase64")
            val mimeType = data.optString("mimeType", "audio/wav")
            if (b64.isNotBlank()) {
                val bytes = Base64.decode(b64, Base64.DEFAULT)
                if (bytes.isNotEmpty()) {
                    AiVoiceSynthesisResult.Audio(bytes = bytes, mimeType = mimeType)
                } else {
                    AiVoiceSynthesisResult.FallbackToDeviceTts
                }
            } else {
                AiVoiceSynthesisResult.FallbackToDeviceTts
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: FamGatewayApiClient.AiProxyException) {
            if (e.httpCode == 401 || e.httpCode == 403 || e.httpCode == 429) {
                Log.w(TAG, "AI TTS blocked by server policy (HTTP ${e.httpCode})")
                AiVoiceSynthesisResult.AppCheckError(e.message)
            } else {
                Log.w(TAG, "AI TTS proxy transient failure (HTTP ${e.httpCode}); falling back to device TTS")
                AiVoiceSynthesisResult.FallbackToDeviceTts
            }
        } catch (e: Exception) {
            Log.w(TAG, "AI TTS proxy failed (${e.javaClass.simpleName}); falling back to device TTS")
            AiVoiceSynthesisResult.FallbackToDeviceTts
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
