package com.example.ui.viewmodel

import com.example.ai.AnimatedTutorTurnResult

enum class TutorEmotion(
    val emoji: String,
    val badgeLabel: String
) {
    WARM("💛", "Warm & Caring"),
    HAPPY("😊", "Cheerful"),
    CURIOUS("🤔", "Curious"),
    EMPATHETIC("🤗", "Empathetic"),
    PROUD("🌟", "Proud of you");

    companion object {
        fun fromTag(raw: String?): TutorEmotion {
            val upper = raw.orEmpty().trim().uppercase()
            return when {
                "HAPPY" in upper || "EXCITED" in upper || "JOY" in upper -> HAPPY
                "CURIOUS" in upper || "INTEREST" in upper || "THOUGHTFUL" in upper -> CURIOUS
                "EMPATHETIC" in upper || "CARING" in upper || "SUPPORT" in upper || "SAD" in upper -> EMPATHETIC
                "PROUD" in upper || "ENCOURAG" in upper || "GREAT" in upper -> PROUD
                else -> WARM
            }
        }
    }
}

enum class AnimatedTutorLanguageMode(
    val chipLabel: String,
    val flagEmoji: String,
    val nativeLanguageName: String,
    val description: String
) {
    ENGLISH_ONLY("English", "🇬🇧", "English", "English-to-English immersion"),
    BENGALI_BRIDGE("বাংলা + EN", "🇧🇩", "Bengali", "English with বাংলা coaching & replies"),
    LEARN_BENGALI("Learn বাংলা", "🇧🇩", "Bengali", "Learn Bengali language & daily replies"),
    LEARN_HINDI("Learn हिन्दी", "🇮🇳", "Hindi", "Learn Hindi with explanations in your language"),
    HINDI_BRIDGE("हिन्दी + EN", "🇮🇳", "Hindi", "English + हिन्दी coaching"),
    SPANISH_BRIDGE("Español", "🇪🇸", "Spanish", "English + Español coaching"),
    ARABIC_BRIDGE("العربية", "🇸🇦", "Arabic", "English + العربية coaching"),
    FRENCH_BRIDGE("Français", "🇫🇷", "French", "English + Français coaching")
}

data class AnimatedTutorAvatar(
    val id: String,
    val displayName: String,
    val roleTitle: String,
    val voiceName: String,
    val voicePitch: Float,
    val hairPrimaryHex: Long,
    val hairHighlightHex: Long,
    val skinBaseHex: Long,
    val skinShadowHex: Long,
    val eyeIrisHex: Long,
    val lipColorHex: Long,
    val outfitPrimaryHex: Long,
    val outfitAccentHex: Long,
    val backdropTopHex: Long,
    val backdropBottomHex: Long,
    val hasLongWavyHair: Boolean,
    val hasGlasses: Boolean,
    val hasNecklace: Boolean
)

val ANIMATED_TUTOR_AVATARS: List<AnimatedTutorAvatar> = listOf(
    AnimatedTutorAvatar(
        id = "clara",
        displayName = "Clara",
        roleTitle = "Warm 3D Speaking Coach",
        voiceName = "Kore",
        voicePitch = 1.04f,
        hairPrimaryHex = 0xFF9C3515,
        hairHighlightHex = 0xFFE57536,
        skinBaseHex = 0xFFFAD2BE,
        skinShadowHex = 0xFFE2A187,
        eyeIrisHex = 0xFF6B4226,
        lipColorHex = 0xFFD9646B,
        outfitPrimaryHex = 0xFF0E7C66,
        outfitAccentHex = 0xFFF5D08A,
        backdropTopHex = 0xFF0A0E1E,
        backdropBottomHex = 0xFF192242,
        hasLongWavyHair = true,
        hasGlasses = false,
        hasNecklace = true
    ),
    AnimatedTutorAvatar(
        id = "aria",
        displayName = "Aria",
        roleTitle = "Friendly Daily Mentor",
        voiceName = "Aoede",
        voicePitch = 1.02f,
        hairPrimaryHex = 0xFF281A20,
        hairHighlightHex = 0xFF5D3F4B,
        skinBaseHex = 0xFFF0BE9C,
        skinShadowHex = 0xFFC98B68,
        eyeIrisHex = 0xFF2D6A4F,
        lipColorHex = 0xFFCF5E69,
        outfitPrimaryHex = 0xFF0F6B7A,
        outfitAccentHex = 0xFF7CE7DC,
        backdropTopHex = 0xFF081421,
        backdropBottomHex = 0xFF113144,
        hasLongWavyHair = true,
        hasGlasses = false,
        hasNecklace = true
    ),
    AnimatedTutorAvatar(
        id = "leo",
        displayName = "Leo",
        roleTitle = "IELTS & Interview Pro",
        voiceName = "Puck",
        voicePitch = 0.94f,
        hairPrimaryHex = 0xFF1E2230,
        hairHighlightHex = 0xFF47526E,
        skinBaseHex = 0xFFEAC0A2,
        skinShadowHex = 0xFFC58D6B,
        eyeIrisHex = 0xFF334155,
        lipColorHex = 0xFFB86B63,
        outfitPrimaryHex = 0xFF254B8F,
        outfitAccentHex = 0xFF60A5FA,
        backdropTopHex = 0xFF0B1120,
        backdropBottomHex = 0xFF1B2747,
        hasLongWavyHair = false,
        hasGlasses = true,
        hasNecklace = false
    ),
    AnimatedTutorAvatar(
        id = "zara",
        displayName = "Zara",
        roleTitle = "Fluency & Bengali Coach",
        voiceName = "Kore",
        voicePitch = 1.06f,
        hairPrimaryHex = 0xFF4A2511,
        hairHighlightHex = 0xFF975127,
        skinBaseHex = 0xFFF6C7AA,
        skinShadowHex = 0xFFD49574,
        eyeIrisHex = 0xFF4A5D23,
        lipColorHex = 0xFFD46275,
        outfitPrimaryHex = 0xFF6D28D9,
        outfitAccentHex = 0xFFF9A8D4,
        backdropTopHex = 0xFF120C21,
        backdropBottomHex = 0xFF2A1947,
        hasLongWavyHair = true,
        hasGlasses = false,
        hasNecklace = true
    )
)

data class AnimatedTutorMessage(
    val id: String,
    val fromUser: Boolean,
    val text: String,
    val correctionTip: String = "",
    val nativeTip: String = "",
    val emotion: TutorEmotion = TutorEmotion.WARM,
    val showLanguageChoices: Boolean = false,
    val suggestedReplies: List<String> = emptyList()
)

data class AnimatedTutorUiState(
    val isActive: Boolean = false,
    val selectedAvatar: AnimatedTutorAvatar = ANIMATED_TUTOR_AVATARS.first(),
    val languageMode: AnimatedTutorLanguageMode? = null,
    val topic: String = "Daily conversation",
    val messages: List<AnimatedTutorMessage> = emptyList(),
    val streamingReply: String = "",
    val isProcessing: Boolean = false,
    val isSpeakingEnabled: Boolean = true,
    val fastMode: Boolean = true,
    val currentEmotion: TutorEmotion = TutorEmotion.WARM,
    val micLanguageTag: String = "en-US",
    val activeHint: String = "",
    val quickSuggestions: List<String> = listOf(
        "My day was pretty good, how about yours?",
        "Teach me a natural Bengali daily reply",
        "Let's chat about coffee or evening plans"
    ),
    val errorMessage: String? = null
)

internal fun AnimatedTutorTurnResult.toSuggestedList(): List<String> =
    suggestedReplies.filter { it.isNotBlank() }.take(3)
