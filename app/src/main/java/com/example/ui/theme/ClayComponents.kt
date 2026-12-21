package com.example.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog

/**
 * Renders a genuine sculpted 3D Claymorphism surface with:
 * - Soft multi-layer ambient outer drop shadow
 * - Subtle convex top-left -> bottom-right gradient fill
 * - Bright top-left specular inner rim & soft bottom-right shadow bevel
 */
@Composable
fun Modifier.claySurface(
    containerColor: Color = MaterialTheme.colorScheme.surface,
    cornerRadius: Dp = 24.dp,
    shadowElevation: Dp = 10.dp,
    rimAlphaScale: Float = 1f
): Modifier {
    val isDarkTheme = MaterialTheme.colorScheme.background.luminance() < 0.35f
    val isDarkContainer = isDarkTheme || containerColor.luminance() < 0.22f
    val topColor = if (isDarkContainer) {
        lerp(containerColor, Color.White, 0.11f)
    } else {
        lerp(containerColor, Color.White, 0.55f)
    }
    val bottomColor = if (isDarkContainer) {
        lerp(containerColor, Color.Black, 0.16f)
    } else {
        lerp(containerColor, Color(0xFF9FB4D6), 0.10f)
    }
    val outerShadowColor = if (isDarkTheme) {
        Color.Black.copy(alpha = 0.48f)
    } else {
        Color(0xFF7D93B8).copy(alpha = 0.24f)
    }
    val outerHighlightColor = if (isDarkTheme) {
        Color.White.copy(alpha = 0.05f * rimAlphaScale)
    } else {
        Color.White.copy(alpha = 0.85f * rimAlphaScale)
    }
    val innerTopRim = if (isDarkContainer) {
        Color.White.copy(alpha = 0.18f * rimAlphaScale)
    } else {
        Color.White.copy(alpha = 0.92f * rimAlphaScale)
    }
    val innerBottomRim = if (isDarkContainer) {
        Color.Black.copy(alpha = 0.38f * rimAlphaScale)
    } else {
        Color(0xFF8EA4C8).copy(alpha = 0.28f * rimAlphaScale)
    }

    val shape = RoundedCornerShape(cornerRadius)

    return this
        .drawBehind {
            val radiusPx = cornerRadius.toPx()
            val elev = shadowElevation.toPx()

            // Top-left soft ambient light bloom
            drawRoundRect(
                color = outerHighlightColor,
                topLeft = Offset(-elev * 0.35f, -elev * 0.35f),
                size = size,
                cornerRadius = CornerRadius(radiusPx, radiusPx)
            )

            // Multi-step soft bottom-right clay drop shadow
            for (layer in 3 downTo 1) {
                val spread = elev * (layer / 3f)
                val alphaFactor = (4 - layer) * 0.28f
                drawRoundRect(
                    color = outerShadowColor.copy(alpha = outerShadowColor.alpha * alphaFactor),
                    topLeft = Offset(spread * 0.45f, spread * 0.65f),
                    size = Size(size.width + spread * 0.22f, size.height + spread * 0.22f),
                    cornerRadius = CornerRadius(radiusPx + spread * 0.25f, radiusPx + spread * 0.25f)
                )
            }
        }
        .clip(shape)
        .background(
            brush = Brush.linearGradient(
                colors = listOf(topColor, containerColor, bottomColor)
            ),
            shape = shape
        )
        .drawWithContent {
            drawContent()
            val radiusPx = cornerRadius.toPx()
            val strokePx = 1.6.dp.toPx()
            // Tactile 3D clay specular rim (top-left bright, bottom-right shaded)
            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        innerTopRim,
                        Color.Transparent,
                        innerBottomRim
                    ),
                    start = Offset.Zero,
                    end = Offset(size.width, size.height)
                ),
                topLeft = Offset(strokePx / 2f, strokePx / 2f),
                size = Size(size.width - strokePx, size.height - strokePx),
                cornerRadius = CornerRadius(radiusPx, radiusPx),
                style = Stroke(width = strokePx)
            )
        }
}

@Composable
fun ClayCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    cornerRadius: Dp = 24.dp,
    shadowElevation: Dp = 9.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val baseModifier = modifier.claySurface(
        containerColor = containerColor,
        cornerRadius = cornerRadius,
        shadowElevation = shadowElevation
    )
    val finalModifier = if (onClick != null) {
        baseModifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = ripple(),
            onClick = onClick
        )
    } else {
        baseModifier
    }

    Column(
        modifier = finalModifier,
        content = content
    )
}

@Composable
fun ClayIconOrb(
    icon: ImageVector,
    contentDescription: String?,
    accentColor: Color,
    modifier: Modifier = Modifier,
    size: Dp = 46.dp,
    iconTint: Color = Color.White
) {
    val topOrb = lerp(accentColor, Color.White, 0.34f)
    val bottomOrb = lerp(accentColor, Color.Black, 0.16f)

    Box(
        modifier = modifier
            .size(size)
            .drawBehind {
                val elev = 6.dp.toPx()
                drawCircle(
                    color = accentColor.copy(alpha = 0.28f),
                    radius = this.size.minDimension / 2f,
                    center = Offset(center.x + elev * 0.35f, center.y + elev * 0.55f)
                )
            }
            .clip(CircleShape)
            .background(
                Brush.linearGradient(
                    colors = listOf(topOrb, accentColor, bottomOrb),
                    start = Offset.Zero,
                    end = Offset(140f, 140f)
                )
            )
            .drawWithContent {
                drawContent()
                drawCircle(
                    brush = Brush.linearGradient(
                        listOf(Color.White.copy(alpha = 0.65f), Color.Transparent)
                    ),
                    radius = this.size.minDimension / 2f - 1.5.dp.toPx(),
                    style = Stroke(width = 1.8.dp.toPx())
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconTint,
            modifier = Modifier.size(size * 0.5f)
        )
    }
}

@Composable
fun ClayPillBadge(
    text: String,
    accentColor: Color,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    onClick: (() -> Unit)? = null
) {
    val base = modifier.claySurface(
        containerColor = containerColor,
        cornerRadius = 50.dp,
        shadowElevation = 5.dp
    )
    val interactive = if (onClick != null) {
        base.clickable(onClick = onClick)
    } else {
        base
    }
    Row(
        modifier = interactive.padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(5.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = accentColor
        )
    }
}

@Composable
fun ClaySectionHeader(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onBackground
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun ClayChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accentColor: Color = Teal500,
    icon: ImageVector? = null
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.35f || isSystemInDarkTheme()
    val container = when {
        selected -> accentColor
        isDark -> Midnight700
        else -> MaterialTheme.colorScheme.surface
    }
    val contentColor = when {
        selected -> Color.White
        else -> MaterialTheme.colorScheme.onSurface
    }
    Row(
        modifier = modifier
            .claySurface(
                containerColor = container,
                cornerRadius = 50.dp,
                shadowElevation = if (selected) 8.dp else 4.dp
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(),
                onClick = onClick
            )
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) Color.White else accentColor,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
            color = contentColor,
            maxLines = 1
        )
    }
}

@Composable
fun ClayButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color = Teal500,
    contentColor: Color = Color.White,
    icon: ImageVector? = null,
    height: Dp = 50.dp
) {
    val effectiveContainer = if (enabled) containerColor else MaterialTheme.colorScheme.surfaceVariant
    val effectiveContent = if (enabled) contentColor else MaterialTheme.colorScheme.onSurfaceVariant

    Box(
        modifier = modifier
            .height(height)
            .claySurface(
                containerColor = effectiveContainer,
                cornerRadius = 50.dp,
                shadowElevation = if (enabled) 10.dp else 3.dp
            )
            .then(
                if (enabled) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(),
                        onClick = onClick
                    )
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = effectiveContent,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = effectiveContent,
                maxLines = 1
            )
        }
    }
}

@Composable
fun ClayDialog(
    onDismissRequest: () -> Unit,
    title: String,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(onDismissRequest = onDismissRequest) {
        ClayCard(
            containerColor = containerColor,
            cornerRadius = 30.dp,
            shadowElevation = 16.dp,
            modifier = modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                content()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (dismissButton != null) {
                        dismissButton()
                        Spacer(Modifier.width(8.dp))
                    }
                    confirmButton()
                }
            }
        }
    }
}
