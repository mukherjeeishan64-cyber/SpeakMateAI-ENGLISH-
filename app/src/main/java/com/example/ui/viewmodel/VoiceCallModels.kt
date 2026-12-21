package com.example.ui.viewmodel

import androidx.annotation.DrawableRes
import com.example.R

enum class CallConnectionPhase {
    CONNECTING,
    CONNECTED,
    ENDED
}

enum class CallVoiceSpeedMode {
    INSTANT,
    STUDIO
}

data class VoiceCallPersona(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val voiceName: String,
    val voicePitch: Float,
    @DrawableRes val avatarResId: Int,
    val cropZoom: Float,
    val hairColorHex: Long,
    val skinToneHex: Long,
    val accentHex: Long,
    val isFeminineStyle: Boolean
)

val VOICE_CALL_PERSONAS: List<VoiceCallPersona> = listOf(
    VoiceCallPersona(
        id = "sia",
        displayName = "Sia",
        subtitle = "Warm Daily Coach",
        voiceName = "Kore",
        voicePitch = 1.05f,
        avatarResId = R.drawable.img_caller_sia,
        cropZoom = 1.04f,
        hairColorHex = 0xFF3E2723,
        skinToneHex = 0xFFF3C6A5,
        accentHex = 0xFF60A5FA,
        isFeminineStyle = true
    ),
    VoiceCallPersona(
        id = "maya",
        displayName = "Maya",
        subtitle = "IELTS & Fluency Pro",
        voiceName = "Aoede",
        voicePitch = 1.02f,
        avatarResId = R.drawable.img_caller_maya,
        cropZoom = 1.18f,
        hairColorHex = 0xFF1F1622,
        skinToneHex = 0xFFE6B18A,
        accentHex = 0xFF34D6C6,
        isFeminineStyle = true
    ),
    VoiceCallPersona(
        id = "aarav",
        displayName = "Aarav",
        subtitle = "Upbeat Friend",
        voiceName = "Puck",
        voicePitch = 0.94f,
        avatarResId = R.drawable.img_caller_aarav,
        cropZoom = 1.18f,
        hairColorHex = 0xFF1B1B24,
        skinToneHex = 0xFFDFAA82,
        accentHex = 0xFFF97342,
        isFeminineStyle = false
    ),
    VoiceCallPersona(
        id = "liam",
        displayName = "Liam",
        subtitle = "Interview Mentor",
        voiceName = "Fenrir",
        voicePitch = 0.90f,
        avatarResId = R.drawable.img_caller_liam,
        cropZoom = 1.16f,
        hairColorHex = 0xFF4A3222,
        skinToneHex = 0xFFF6D2B8,
        accentHex = 0xFFA78BFA,
        isFeminineStyle = false
    )
)

data class VoiceCallSummary(
    val durationSeconds: Int,
    val turnCount: Int,
    val xpEarned: Int,
    val personaName: String,
    val scenario: String,
    val lastCorrectionTip: String,
    val lastUserSentence: String
)

data class VoiceCallState(
    val isActive: Boolean = false,
    val phase: CallConnectionPhase = CallConnectionPhase.CONNECTING,
    val isMuted: Boolean = false,
    val speakerEnabled: Boolean = true,
    val voiceMode: CallVoiceSpeedMode = CallVoiceSpeedMode.INSTANT,
    val isProcessingTurn: Boolean = false,
    val selectedPersona: VoiceCallPersona = VOICE_CALL_PERSONAS.first(),
    val scenario: String = "Daily life",
    val elapsedSeconds: Int = 0,
    val statusLabel: String = "Connecting...",
    val liveUserCaption: String = "",
    val liveAiCaption: String = "",
    val correctionTip: String = "",
    val bengaliHint: String = "",
    val turnCount: Int = 0,
    val currentEmotion: TutorEmotion = TutorEmotion.WARM,
    val summary: VoiceCallSummary? = null,
    val errorMessage: String? = null
)

fun formatVoiceCallDuration(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    val mins = safe / 60
    val secs = safe % 60
    return "$mins:${secs.toString().padStart(2, '0')}"
}

internal fun isTransientVoiceCallRecognitionNotice(errorMessage: String?): Boolean {
    if (errorMessage.isNullOrBlank()) return false
    val lower = errorMessage.lowercase()
    return "didn't catch" in lower ||
        "no speech detected" in lower ||
        "busy" in lower ||
        "stopped" in lower
}
