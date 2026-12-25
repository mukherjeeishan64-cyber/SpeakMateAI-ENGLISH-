package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R

val NunitoDisplayFont = FontFamily(
    Font(R.font.nunito, FontWeight.Normal),
    Font(R.font.nunito, FontWeight.SemiBold),
    Font(R.font.nunito, FontWeight.Bold),
    Font(R.font.nunito, FontWeight.ExtraBold)
)

val JakartaBodyFont = FontFamily(
    Font(R.font.plus_jakarta_sans, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans, FontWeight.Bold)
)

val NotoSansBengaliFont = FontFamily(
    Font(R.font.noto_sans_bengali, FontWeight.Normal),
    Font(R.font.noto_sans_bengali, FontWeight.Medium),
    Font(R.font.noto_sans_bengali, FontWeight.SemiBold),
    Font(R.font.noto_sans_bengali, FontWeight.Bold)
)

val NotoSansDevanagariFont = FontFamily(
    Font(R.font.noto_sans_devanagari, FontWeight.Normal),
    Font(R.font.noto_sans_devanagari, FontWeight.Medium),
    Font(R.font.noto_sans_devanagari, FontWeight.SemiBold),
    Font(R.font.noto_sans_devanagari, FontWeight.Bold)
)

val SpeakMateTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = NunitoDisplayFont,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 36.sp,
        lineHeight = 42.sp,
        letterSpacing = (-0.5).sp
    ),
    headlineLarge = TextStyle(
        fontFamily = NunitoDisplayFont,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.25).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = NunitoDisplayFont,
        fontWeight = FontWeight.Bold,
        fontSize = 23.sp,
        lineHeight = 29.sp
    ),
    titleLarge = TextStyle(
        fontFamily = NunitoDisplayFont,
        fontWeight = FontWeight.Bold,
        fontSize = 19.sp,
        lineHeight = 25.sp
    ),
    titleMedium = TextStyle(
        fontFamily = NunitoDisplayFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.1.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = JakartaBodyFont,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.15.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = JakartaBodyFont,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.2.sp
    ),
    labelLarge = TextStyle(
        fontFamily = JakartaBodyFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp
    ),
    labelMedium = TextStyle(
        fontFamily = JakartaBodyFont,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.4.sp
    )
)

fun typographyForLanguage(languageCode: String): Typography {
    val indicFont = when {
        languageCode.startsWith("bn", ignoreCase = true) -> NotoSansBengaliFont
        languageCode.startsWith("hi", ignoreCase = true) -> NotoSansDevanagariFont
        else -> return SpeakMateTypography
    }
    return Typography(
        displayLarge = SpeakMateTypography.displayLarge.copy(fontFamily = indicFont, lineHeight = 48.sp, letterSpacing = 0.sp),
        headlineLarge = SpeakMateTypography.headlineLarge.copy(fontFamily = indicFont, lineHeight = 40.sp, letterSpacing = 0.sp),
        headlineMedium = SpeakMateTypography.headlineMedium.copy(fontFamily = indicFont, lineHeight = 34.sp, letterSpacing = 0.sp),
        titleLarge = SpeakMateTypography.titleLarge.copy(fontFamily = indicFont, lineHeight = 29.sp, letterSpacing = 0.sp),
        titleMedium = SpeakMateTypography.titleMedium.copy(fontFamily = indicFont, lineHeight = 26.sp, letterSpacing = 0.sp),
        bodyLarge = SpeakMateTypography.bodyLarge.copy(fontFamily = indicFont, lineHeight = 27.sp, letterSpacing = 0.sp),
        bodyMedium = SpeakMateTypography.bodyMedium.copy(fontFamily = indicFont, lineHeight = 23.sp, letterSpacing = 0.sp),
        labelLarge = SpeakMateTypography.labelLarge.copy(fontFamily = indicFont, lineHeight = 23.sp, letterSpacing = 0.sp),
        labelMedium = SpeakMateTypography.labelMedium.copy(fontFamily = indicFont, lineHeight = 19.sp, letterSpacing = 0.sp)
    )
}
