package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val SpeakMateLightColors = lightColorScheme(
    primary = Teal500,
    onPrimary = Color.White,
    primaryContainer = ClayMintPastel,
    onPrimaryContainer = Teal950,
    secondary = Sapphire800,
    onSecondary = Color.White,
    secondaryContainer = ClaySkyPastel,
    onSecondaryContainer = Sapphire950,
    tertiary = Coral500,
    onTertiary = Color.White,
    tertiaryContainer = ClayPeachPastel,
    onTertiaryContainer = Coral950,
    background = ClayCanvasLight,
    onBackground = Sapphire950,
    surface = ClaySurfaceLight,
    onSurface = Sapphire950,
    surfaceVariant = ClaySurfaceVariantLight,
    onSurfaceVariant = Slate600,
    outline = Slate200,
    error = Rose500,
    onError = Color.White
)

private val SpeakMateDarkColors = darkColorScheme(
    primary = Teal400,
    onPrimary = Teal950,
    primaryContainer = Color(0xFF124646),
    onPrimaryContainer = Teal100,
    secondary = Color(0xFF93C5FD),
    onSecondary = Sapphire950,
    secondaryContainer = Color(0xFF213659),
    onSecondaryContainer = Color(0xFFDBEAFE),
    tertiary = Coral400,
    onTertiary = Coral950,
    tertiaryContainer = Color(0xFF562819),
    onTertiaryContainer = Coral100,
    background = Midnight900,
    onBackground = Color(0xFFF3F6FC),
    surface = Midnight800,
    onSurface = Color(0xFFF3F6FC),
    surfaceVariant = Midnight700,
    onSurfaceVariant = Slate400,
    outline = Color(0xFF334B72),
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A)
)

// Extra-rounded pillowy shapes tailored for Claymorphism
val SpeakMateShapes = Shapes(
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(34.dp)
)

@Composable
fun SpeakMateTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    languageCode: String = "en",
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> SpeakMateDarkColors
        else -> SpeakMateLightColors
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = typographyForLanguage(languageCode),
        shapes = SpeakMateShapes,
        content = content
    )
}
