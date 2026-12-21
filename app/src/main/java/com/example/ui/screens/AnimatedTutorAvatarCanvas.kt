package com.example.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import com.example.ui.viewmodel.AnimatedTutorAvatar
import com.example.ui.viewmodel.TutorEmotion
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun AnimatedTutorAvatarCanvas(
    avatar: AnimatedTutorAvatar,
    isSpeaking: Boolean,
    isListening: Boolean,
    isThinking: Boolean,
    rmsLevel: Float,
    emotion: TutorEmotion = TutorEmotion.WARM,
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "tutor3dRig")

    // Gentle organic breathing & head sway
    val breathPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "breath"
    )

    // Drifting studio bokeh light cycle
    val bokehPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 7600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "bokeh"
    )

    // Fast dual-harmonic speech phase for realistic lip-sync motion
    val speechPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 520, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "speechLip"
    )

    // Natural eye-blink cycle
    var blinkTarget by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(avatar.id) {
        while (true) {
            delay(2800L)
            blinkTarget = 1f
            delay(130L)
            blinkTarget = 0f
            delay(900L)
            if ((System.currentTimeMillis() % 3L) == 0L) {
                blinkTarget = 1f
                delay(110L)
                blinkTarget = 0f
            }
        }
    }
    val blinkAmount by animateFloatAsState(
        targetValue = blinkTarget,
        animationSpec = tween(durationMillis = 95, easing = FastOutSlowInEasing),
        label = "blink"
    )

    val speechEnergy by animateFloatAsState(
        targetValue = if (isSpeaking) 1f else 0f,
        animationSpec = tween(durationMillis = 160),
        label = "speechEnergy"
    )

    val listenEnergy by animateFloatAsState(
        targetValue = if (isListening) (0.4f + rmsLevel * 0.6f).coerceIn(0f, 1f) else 0f,
        animationSpec = tween(durationMillis = 120),
        label = "listenEnergy"
    )

    val happyBlend by animateFloatAsState(
        targetValue = if (emotion == TutorEmotion.HAPPY || emotion == TutorEmotion.PROUD) 1f else 0f,
        animationSpec = tween(durationMillis = 360),
        label = "happyBlend"
    )

    val curiousBlend by animateFloatAsState(
        targetValue = if (emotion == TutorEmotion.CURIOUS) 1f else 0f,
        animationSpec = tween(durationMillis = 360),
        label = "curiousBlend"
    )

    val empatheticBlend by animateFloatAsState(
        targetValue = if (emotion == TutorEmotion.EMPATHETIC) 1f else 0f,
        animationSpec = tween(durationMillis = 360),
        label = "empatheticBlend"
    )

    val hairPrimary = Color(avatar.hairPrimaryHex)
    val hairHighlight = Color(avatar.hairHighlightHex)
    val skinBase = Color(avatar.skinBaseHex)
    val skinShadow = Color(avatar.skinShadowHex)
    val eyeIris = Color(avatar.eyeIrisHex)
    val lipColor = Color(avatar.lipColorHex)
    val outfitPrimary = Color(avatar.outfitPrimaryHex)
    val outfitAccent = Color(avatar.outfitAccentHex)
    val bgTop = Color(avatar.backdropTopHex)
    val bgBottom = Color(avatar.backdropBottomHex)

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val unit = minOf(w * 0.85f, h * 0.98f)
        val cx = w * 0.5f
        val headY = h * 0.43f

        val breathY = sin(breathPhase) * unit * 0.008f
        val emotionTiltOffset = curiousBlend * 3.8f - empatheticBlend * 2.4f + happyBlend * sin(breathPhase * 2f) * 1.1f
        val headTilt = when {
            isSpeaking -> sin(breathPhase * 2f) * 2.4f + emotionTiltOffset * 0.45f
            isListening -> -2.0f + sin(breathPhase) * 0.8f
            isThinking -> 3.2f + sin(breathPhase) * 0.6f
            else -> sin(breathPhase) * 1.3f + emotionTiltOffset
        }
        val nodY = if (isSpeaking) abs(sin(speechPhase * 0.5f)) * unit * 0.006f else 0f
        val mouthOpen = if (speechEnergy > 0.02f) {
            val syllable = 0.42f + 0.38f * sin(speechPhase * 2f) + 0.20f * sin(speechPhase * 3.3f + 0.7f)
            (syllable.coerceIn(0.08f, 1.0f)) * speechEnergy
        } else {
            0f
        }

        // Rich Studio backdrop
        drawRect(
            brush = Brush.verticalGradient(listOf(bgTop, bgBottom))
        )

        // Emotion-tinted studio spotlight & volumetric rim aura behind character
        val emotionAuraColor = when (emotion) {
            TutorEmotion.HAPPY, TutorEmotion.PROUD -> Color(0xFFFBBF24)
            TutorEmotion.CURIOUS -> Color(0xFF818CF8)
            TutorEmotion.EMPATHETIC -> Color(0xFFFB7185)
            TutorEmotion.WARM -> outfitAccent
        }
        val auraColor = when {
            isSpeaking -> emotionAuraColor.copy(alpha = 0.30f)
            isListening -> Color(0xFF34D399).copy(alpha = 0.28f)
            isThinking -> Color(0xFF818CF8).copy(alpha = 0.25f)
            else -> emotionAuraColor.copy(alpha = 0.19f)
        }
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(auraColor, emotionAuraColor.copy(alpha = 0.05f), Color.Transparent),
                center = Offset(cx, headY + unit * 0.03f),
                radius = unit * (0.62f + listenEnergy * 0.07f + speechEnergy * 0.05f)
            ),
            radius = unit * 0.66f,
            center = Offset(cx, headY + unit * 0.03f)
        )

        // Soft drifting studio bokeh lights for attractive depth
        drawStudioBokehLights(
            w = w,
            h = h,
            unit = unit,
            bokehPhase = bokehPhase,
            accent = emotionAuraColor,
            secondary = outfitAccent
        )

        // Torso & shoulders (stay grounded with subtle breathing)
        drawTorsoAndNeck(
            cx = cx,
            headY = headY + breathY * 0.6f,
            unit = unit,
            skinBase = skinBase,
            skinShadow = skinShadow,
            outfitPrimary = outfitPrimary,
            outfitAccent = outfitAccent,
            hasNecklace = avatar.hasNecklace
        )

        // Head + Hair + Face with gentle organic head tilt & nod
        withTransform({
            rotate(degrees = headTilt, pivot = Offset(cx, headY + unit * 0.20f))
            translate(top = breathY + nodY)
        }) {
            // Back hair layer
            drawBackHair(
                cx = cx,
                headY = headY,
                unit = unit,
                hairPrimary = hairPrimary,
                hairHighlight = hairHighlight,
                longWavy = avatar.hasLongWavyHair,
                sway = sin(breathPhase) * unit * 0.01f
            )

            // Ears
            val earW = unit * 0.036f
            val earH = unit * 0.068f
            val earY = headY + unit * 0.015f
            listOf(-1f, 1f).forEach { dir ->
                drawOval(
                    brush = Brush.radialGradient(
                        colors = listOf(skinBase, skinShadow),
                        center = Offset(cx + dir * unit * 0.165f, earY),
                        radius = earH
                    ),
                    topLeft = Offset(cx + dir * unit * 0.165f - earW * 0.5f, earY - earH * 0.5f),
                    size = Size(earW, earH)
                )
            }

            // 3D Sculpted Face
            val faceW = unit * 0.33f
            val faceH = unit * 0.40f
            val facePath = Path().apply {
                moveTo(cx, headY - faceH * 0.50f)
                cubicTo(
                    cx + faceW * 0.55f, headY - faceH * 0.48f,
                    cx + faceW * 0.54f, headY + faceH * 0.08f,
                    cx + faceW * 0.34f, headY + faceH * 0.36f
                )
                cubicTo(
                    cx + faceW * 0.18f, headY + faceH * 0.52f,
                    cx - faceW * 0.18f, headY + faceH * 0.52f,
                    cx - faceW * 0.34f, headY + faceH * 0.36f
                )
                cubicTo(
                    cx - faceW * 0.54f, headY + faceH * 0.08f,
                    cx - faceW * 0.55f, headY - faceH * 0.48f,
                    cx, headY - faceH * 0.50f
                )
                close()
            }
            drawPath(
                path = facePath,
                brush = Brush.radialGradient(
                    colors = listOf(
                        skinBase,
                        skinBase,
                        skinShadow.copy(alpha = 0.92f)
                    ),
                    center = Offset(cx - unit * 0.028f, headY - unit * 0.045f),
                    radius = unit * 0.28f
                )
            )

            // Warm soft blush on cheeks (brighter when happy, proud, or empathetic)
            val blushAlpha = 0.22f + happyBlend * 0.14f + empatheticBlend * 0.10f
            listOf(-1f, 1f).forEach { dir ->
                val cheekCenter = Offset(cx + dir * unit * 0.095f, headY + unit * 0.055f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFFFF7A8A).copy(alpha = blushAlpha), Color.Transparent),
                        center = cheekCenter,
                        radius = unit * 0.056f
                    ),
                    radius = unit * 0.056f,
                    center = cheekCenter
                )
                // Soft 3D specular cheekbone highlight
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.White.copy(alpha = 0.16f), Color.Transparent),
                        center = Offset(cheekCenter.x - dir * unit * 0.008f, cheekCenter.y - unit * 0.018f),
                        radius = unit * 0.032f
                    ),
                    radius = unit * 0.032f,
                    center = Offset(cheekCenter.x - dir * unit * 0.008f, cheekCenter.y - unit * 0.018f)
                )
            }

            // Expressive Eyes + Emotion-Driven Eyebrows
            val eyeSpacing = unit * 0.068f
            val eyeY = headY - unit * 0.015f
            val baseBrowLift = when {
                isListening -> -unit * 0.010f
                isSpeaking -> -unit * 0.006f * abs(sin(breathPhase * 2f))
                else -> 0f
            } - happyBlend * unit * 0.007f
            val gazeX = when {
                isThinking -> unit * 0.008f
                curiousBlend > 0.3f -> unit * 0.005f
                else -> sin(breathPhase * 0.5f) * unit * 0.003f
            }

            listOf(-1f, 1f).forEach { dir ->
                val ex = cx + dir * eyeSpacing
                drawAnimatedEye(
                    ex = ex,
                    ey = eyeY,
                    unit = unit,
                    irisColor = eyeIris,
                    skinBase = skinBase,
                    skinShadow = skinShadow,
                    blinkAmount = blinkAmount,
                    gazeOffsetX = gazeX,
                    happySparkle = happyBlend
                )
                // Asymmetrical curious brow or caring empathetic brow slant
                val perEyeCuriousLift = if (dir < 0f) -curiousBlend * unit * 0.012f else curiousBlend * unit * 0.003f
                val innerEmpatheticTilt = empatheticBlend * unit * 0.008f
                val browY = eyeY - unit * 0.046f + baseBrowLift + perEyeCuriousLift
                val browPath = Path().apply {
                    moveTo(ex - dir * unit * 0.044f, browY + unit * 0.005f - innerEmpatheticTilt)
                    quadraticTo(
                        ex, browY - unit * 0.014f - curiousBlend * (if (dir < 0f) unit * 0.006f else 0f),
                        ex + dir * unit * 0.044f, browY + unit * 0.007f + innerEmpatheticTilt * 0.5f
                    )
                }
                drawPath(
                    path = browPath,
                    color = hairPrimary.copy(alpha = 0.90f),
                    style = Stroke(width = unit * 0.0125f, cap = StrokeCap.Round)
                )
            }

            // Optional Glasses (for Leo)
            if (avatar.hasGlasses) {
                drawStylizedGlasses(cx = cx, ey = eyeY, eyeSpacing = eyeSpacing, unit = unit)
            }

            // 3D Sculpted Nose
            val noseTipY = headY + unit * 0.048f
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = 0.28f), skinShadow.copy(alpha = 0.35f)),
                    center = Offset(cx - unit * 0.004f, noseTipY - unit * 0.004f),
                    radius = unit * 0.022f
                ),
                topLeft = Offset(cx - unit * 0.017f, noseTipY - unit * 0.011f),
                size = Size(unit * 0.034f, unit * 0.022f)
            )
            val noseArc = Path().apply {
                moveTo(cx - unit * 0.015f, noseTipY + unit * 0.006f)
                quadraticTo(cx, noseTipY + unit * 0.015f, cx + unit * 0.015f, noseTipY + unit * 0.006f)
            }
            drawPath(
                path = noseArc,
                color = skinShadow.copy(alpha = 0.65f),
                style = Stroke(width = unit * 0.006f, cap = StrokeCap.Round)
            )

            // Animated Talking / Emotion-Expressive Smiling Mouth
            drawAnimatedMouth(
                cx = cx,
                mouthY = headY + unit * 0.112f,
                unit = unit,
                lipColor = lipColor,
                mouthOpen = mouthOpen,
                isListening = isListening,
                happyBlend = happyBlend,
                curiousBlend = curiousBlend,
                empatheticBlend = empatheticBlend
            )

            // Front Wavy Hair / Fringe framing face
            drawFrontHair(
                cx = cx,
                headY = headY,
                unit = unit,
                hairPrimary = hairPrimary,
                hairHighlight = hairHighlight,
                longWavy = avatar.hasLongWavyHair,
                sway = sin(breathPhase) * unit * 0.008f
            )
        }
    }
}

private fun DrawScope.drawStudioBokehLights(
    w: Float,
    h: Float,
    unit: Float,
    bokehPhase: Float,
    accent: Color,
    secondary: Color
) {
    val specs = listOf(
        Triple(0.14f, 0.24f, 0.038f),
        Triple(0.84f, 0.20f, 0.046f),
        Triple(0.22f, 0.68f, 0.030f),
        Triple(0.80f, 0.62f, 0.034f),
        Triple(0.10f, 0.45f, 0.022f),
        Triple(0.90f, 0.42f, 0.024f)
    )
    specs.forEachIndexed { index, (fx, fy, fr) ->
        val driftX = sin(bokehPhase + index * 1.1f) * unit * 0.018f
        val driftY = cos(bokehPhase * 0.8f + index * 0.9f) * unit * 0.016f
        val center = Offset(w * fx + driftX, h * fy + driftY)
        val radius = unit * fr
        val orbColor = if (index % 2 == 0) accent else secondary
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    orbColor.copy(alpha = 0.16f),
                    orbColor.copy(alpha = 0.05f),
                    Color.Transparent
                ),
                center = center,
                radius = radius
            ),
            radius = radius,
            center = center
        )
    }
}

private fun DrawScope.drawTorsoAndNeck(
    cx: Float,
    headY: Float,
    unit: Float,
    skinBase: Color,
    skinShadow: Color,
    outfitPrimary: Color,
    outfitAccent: Color,
    hasNecklace: Boolean
) {
    val neckTopY = headY + unit * 0.165f
    val shoulderY = headY + unit * 0.275f
    val neckW = unit * 0.095f

    // Shoulders & blazer/cardigan
    val bodyPath = Path().apply {
        moveTo(cx - unit * 0.34f, headY + unit * 0.54f)
        cubicTo(
            cx - unit * 0.32f, shoulderY + unit * 0.04f,
            cx - unit * 0.18f, shoulderY - unit * 0.01f,
            cx - neckW * 0.55f, shoulderY - unit * 0.02f
        )
        lineTo(cx + neckW * 0.55f, shoulderY - unit * 0.02f)
        cubicTo(
            cx + unit * 0.18f, shoulderY - unit * 0.01f,
            cx + unit * 0.32f, shoulderY + unit * 0.04f,
            cx + unit * 0.34f, headY + unit * 0.54f
        )
        close()
    }
    drawPath(
        path = bodyPath,
        brush = Brush.verticalGradient(
            colors = listOf(outfitPrimary, outfitPrimary.copy(alpha = 0.88f)),
            startY = shoulderY,
            endY = headY + unit * 0.54f
        )
    )
    drawPath(
        path = bodyPath,
        brush = Brush.radialGradient(
            colors = listOf(Color.White.copy(alpha = 0.14f), Color.Transparent),
            center = Offset(cx, shoulderY + unit * 0.04f),
            radius = unit * 0.34f
        )
    )

    // Subtle blazer lapel highlights
    listOf(-1f, 1f).forEach { dir ->
        val lapel = Path().apply {
            moveTo(cx + dir * neckW * 0.62f, shoulderY - unit * 0.015f)
            lineTo(cx + dir * unit * 0.088f, shoulderY + unit * 0.135f)
            lineTo(cx + dir * unit * 0.018f, shoulderY + unit * 0.175f)
        }
        drawPath(
            path = lapel,
            color = Color.White.copy(alpha = 0.14f),
            style = Stroke(width = unit * 0.0055f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }

    // Subtle V-neckline collar skin
    val vNeckPath = Path().apply {
        moveTo(cx - neckW * 0.65f, shoulderY - unit * 0.02f)
        lineTo(cx, shoulderY + unit * 0.12f)
        lineTo(cx + neckW * 0.65f, shoulderY - unit * 0.02f)
        close()
    }
    drawPath(
        path = vNeckPath,
        brush = Brush.verticalGradient(listOf(skinShadow, skinBase))
    )

    // Neck cylinder with chin ambient shadow
    drawRoundRect(
        brush = Brush.verticalGradient(listOf(skinShadow, skinBase)),
        topLeft = Offset(cx - neckW * 0.5f, neckTopY),
        size = Size(neckW, unit * 0.135f),
        cornerRadius = CornerRadius(neckW * 0.35f, neckW * 0.35f)
    )

    // Delicate gold/silver pendant necklace like the BetterSpeak tutor
    if (hasNecklace) {
        val chainPath = Path().apply {
            moveTo(cx - neckW * 0.55f, shoulderY - unit * 0.015f)
            quadraticTo(cx, shoulderY + unit * 0.068f, cx + neckW * 0.55f, shoulderY - unit * 0.015f)
        }
        drawPath(
            path = chainPath,
            color = outfitAccent.copy(alpha = 0.88f),
            style = Stroke(width = unit * 0.0045f, cap = StrokeCap.Round)
        )
        drawCircle(
            color = outfitAccent,
            radius = unit * 0.0105f,
            center = Offset(cx, shoulderY + unit * 0.036f)
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.65f),
            radius = unit * 0.0035f,
            center = Offset(cx - unit * 0.002f, shoulderY + unit * 0.034f)
        )
    }
}

private fun DrawScope.drawBackHair(
    cx: Float,
    headY: Float,
    unit: Float,
    hairPrimary: Color,
    hairHighlight: Color,
    longWavy: Boolean,
    sway: Float
) {
    if (!longWavy) {
        drawOval(
            brush = Brush.verticalGradient(listOf(hairHighlight, hairPrimary)),
            topLeft = Offset(cx - unit * 0.19f, headY - unit * 0.25f),
            size = Size(unit * 0.38f, unit * 0.34f)
        )
        return
    }

    val backHair = Path().apply {
        moveTo(cx, headY - unit * 0.26f)
        cubicTo(
            cx + unit * 0.24f, headY - unit * 0.25f,
            cx + unit * 0.27f + sway, headY + unit * 0.08f,
            cx + unit * 0.23f + sway, headY + unit * 0.38f
        )
        cubicTo(
            cx + unit * 0.15f, headY + unit * 0.44f,
            cx - unit * 0.15f, headY + unit * 0.44f,
            cx - unit * 0.23f + sway, headY + unit * 0.38f
        )
        cubicTo(
            cx - unit * 0.27f + sway, headY + unit * 0.08f,
            cx - unit * 0.24f, headY - unit * 0.25f,
            cx, headY - unit * 0.26f
        )
        close()
    }
    drawPath(
        path = backHair,
        brush = Brush.verticalGradient(
            colors = listOf(hairHighlight, hairPrimary, hairPrimary.copy(alpha = 0.92f))
        )
    )
}

private fun DrawScope.drawFrontHair(
    cx: Float,
    headY: Float,
    unit: Float,
    hairPrimary: Color,
    hairHighlight: Color,
    longWavy: Boolean,
    sway: Float
) {
    val leftBang = Path().apply {
        moveTo(cx + unit * 0.01f, headY - unit * 0.255f)
        cubicTo(
            cx - unit * 0.12f, headY - unit * 0.25f,
            cx - unit * 0.21f, headY - unit * 0.14f,
            cx - unit * 0.19f + sway * 0.5f, headY + (if (longWavy) unit * 0.18f else unit * 0.02f)
        )
        cubicTo(
            cx - unit * 0.15f, headY + (if (longWavy) unit * 0.04f else -unit * 0.04f),
            cx - unit * 0.14f, headY - unit * 0.12f,
            cx - unit * 0.03f, headY - unit * 0.155f
        )
        close()
    }
    val rightBang = Path().apply {
        moveTo(cx - unit * 0.01f, headY - unit * 0.255f)
        cubicTo(
            cx + unit * 0.12f, headY - unit * 0.25f,
            cx + unit * 0.21f, headY - unit * 0.14f,
            cx + unit * 0.19f + sway * 0.5f, headY + (if (longWavy) unit * 0.18f else unit * 0.02f)
        )
        cubicTo(
            cx + unit * 0.15f, headY + (if (longWavy) unit * 0.04f else -unit * 0.04f),
            cx + unit * 0.14f, headY - unit * 0.12f,
            cx + unit * 0.03f, headY - unit * 0.155f
        )
        close()
    }

    drawPath(
        path = leftBang,
        brush = Brush.linearGradient(listOf(hairHighlight, hairPrimary))
    )
    drawPath(
        path = rightBang,
        brush = Brush.linearGradient(listOf(hairHighlight, hairPrimary))
    )

    // Layered specular hair sheen & framing strands
    val sheenPath = Path().apply {
        moveTo(cx - unit * 0.11f, headY - unit * 0.20f)
        quadraticTo(cx, headY - unit * 0.24f, cx + unit * 0.11f, headY - unit * 0.20f)
    }
    drawPath(
        path = sheenPath,
        color = Color.White.copy(alpha = 0.20f),
        style = Stroke(width = unit * 0.010f, cap = StrokeCap.Round)
    )
    listOf(-1f, 1f).forEach { dir ->
        val lockStrand = Path().apply {
            moveTo(cx + dir * unit * 0.14f, headY - unit * 0.16f)
            quadraticTo(
                cx + dir * unit * 0.185f + sway * 0.4f,
                headY - unit * 0.02f,
                cx + dir * unit * 0.17f + sway * 0.6f,
                headY + (if (longWavy) unit * 0.15f else unit * 0.01f)
            )
        }
        drawPath(
            path = lockStrand,
            color = hairHighlight.copy(alpha = 0.42f),
            style = Stroke(width = unit * 0.006f, cap = StrokeCap.Round)
        )
    }
}

private fun DrawScope.drawAnimatedEye(
    ex: Float,
    ey: Float,
    unit: Float,
    irisColor: Color,
    skinBase: Color,
    skinShadow: Color,
    blinkAmount: Float,
    gazeOffsetX: Float,
    happySparkle: Float
) {
    val eyeW = unit * 0.068f
    val openFactor = (1f - blinkAmount).coerceIn(0.06f, 1f)
    val eyeH = unit * 0.042f * openFactor

    // Sclera (soft warm white)
    drawOval(
        color = Color(0xFFFDFBFA),
        topLeft = Offset(ex - eyeW * 0.5f, ey - eyeH * 0.5f),
        size = Size(eyeW, eyeH)
    )

    if (openFactor > 0.25f) {
        val irisR = unit * 0.0195f * openFactor.coerceAtMost(1f)
        val irisCenter = Offset(ex + gazeOffsetX, ey)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(irisColor.copy(alpha = 0.90f), irisColor, Color(0xFF14110F)),
                center = irisCenter,
                radius = irisR
            ),
            radius = irisR,
            center = irisCenter
        )
        // Limbal dark ring
        drawCircle(
            color = Color(0xFF14110F).copy(alpha = 0.45f),
            radius = irisR,
            center = irisCenter,
            style = Stroke(width = unit * 0.0028f)
        )
        // Pupil
        drawCircle(
            color = Color(0xFF11131A),
            radius = irisR * 0.48f,
            center = irisCenter
        )
        // Dual Pixar catchlights + joyful sparkle when HAPPY/PROUD
        drawCircle(
            color = Color.White.copy(alpha = 0.95f),
            radius = irisR * (0.28f + happySparkle * 0.05f),
            center = Offset(irisCenter.x - irisR * 0.30f, irisCenter.y - irisR * 0.32f)
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.74f),
            radius = irisR * 0.14f,
            center = Offset(irisCenter.x + irisR * 0.34f, irisCenter.y + irisR * 0.28f)
        )
        if (happySparkle > 0.25f) {
            drawCircle(
                color = Color(0xFFFEF08A).copy(alpha = happySparkle * 0.75f),
                radius = irisR * 0.11f,
                center = Offset(irisCenter.x + irisR * 0.22f, irisCenter.y - irisR * 0.28f)
            )
        }
    }

    // Upper eyelid & lash curve
    val lashPath = Path().apply {
        moveTo(ex - eyeW * 0.52f, ey)
        quadraticTo(ex, ey - eyeH * 0.78f, ex + eyeW * 0.52f, ey)
    }
    drawPath(
        path = lashPath,
        color = Color(0xFF23181C),
        style = Stroke(width = unit * 0.0085f, cap = StrokeCap.Round)
    )

    if (openFactor > 0.5f) {
        val crease = Path().apply {
            moveTo(ex - eyeW * 0.42f, ey - eyeH * 0.76f)
            quadraticTo(ex, ey - eyeH * 1.15f, ex + eyeW * 0.42f, ey - eyeH * 0.76f)
        }
        drawPath(
            path = crease,
            color = skinShadow.copy(alpha = 0.45f),
            style = Stroke(width = unit * 0.004f, cap = StrokeCap.Round)
        )
    } else {
        drawOval(
            color = skinBase,
            topLeft = Offset(ex - eyeW * 0.5f, ey - unit * 0.012f),
            size = Size(eyeW, unit * 0.022f)
        )
        drawLine(
            color = Color(0xFF23181C),
            start = Offset(ex - eyeW * 0.48f, ey),
            end = Offset(ex + eyeW * 0.48f, ey),
            strokeWidth = unit * 0.007f,
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawStylizedGlasses(
    cx: Float,
    ey: Float,
    eyeSpacing: Float,
    unit: Float
) {
    val frameColor = Color(0xFFDCE3F0).copy(alpha = 0.78f)
    val lensR = unit * 0.052f
    listOf(-1f, 1f).forEach { dir ->
        val lx = cx + dir * eyeSpacing
        drawCircle(
            color = Color.White.copy(alpha = 0.08f),
            radius = lensR,
            center = Offset(lx, ey)
        )
        drawCircle(
            color = frameColor,
            radius = lensR,
            center = Offset(lx, ey),
            style = Stroke(width = unit * 0.007f)
        )
    }
    drawLine(
        color = frameColor,
        start = Offset(cx - eyeSpacing + lensR, ey - unit * 0.004f),
        end = Offset(cx + eyeSpacing - lensR, ey - unit * 0.004f),
        strokeWidth = unit * 0.006f
    )
}

private fun DrawScope.drawAnimatedMouth(
    cx: Float,
    mouthY: Float,
    unit: Float,
    lipColor: Color,
    mouthOpen: Float,
    isListening: Boolean,
    happyBlend: Float,
    curiousBlend: Float,
    empatheticBlend: Float
) {
    val mouthW = unit * (0.092f + happyBlend * 0.010f - curiousBlend * 0.012f - mouthOpen * 0.010f)
    val baseLift = if (isListening) unit * 0.015f else unit * 0.011f
    val smileLift = baseLift + happyBlend * unit * 0.009f - curiousBlend * unit * 0.005f - empatheticBlend * unit * 0.002f

    if (mouthOpen <= 0.06f) {
        val smilePath = Path().apply {
            moveTo(cx - mouthW * 0.5f, mouthY - smileLift * 0.35f)
            quadraticTo(
                cx + curiousBlend * unit * 0.005f,
                mouthY + smileLift,
                cx + mouthW * 0.5f,
                mouthY - smileLift * 0.35f - curiousBlend * unit * 0.003f
            )
        }
        drawPath(
            path = smilePath,
            color = lipColor,
            style = Stroke(width = unit * 0.013f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        // Lower lip fullness + soft gloss highlight
        val lowerLip = Path().apply {
            moveTo(cx - mouthW * 0.28f, mouthY + unit * 0.011f)
            quadraticTo(cx, mouthY + unit * 0.019f, cx + mouthW * 0.28f, mouthY + unit * 0.011f)
        }
        drawPath(
            path = lowerLip,
            color = lipColor.copy(alpha = 0.58f),
            style = Stroke(width = unit * 0.008f, cap = StrokeCap.Round)
        )
        drawLine(
            color = Color.White.copy(alpha = 0.35f),
            start = Offset(cx - mouthW * 0.10f, mouthY + unit * 0.013f),
            end = Offset(cx + mouthW * 0.10f, mouthY + unit * 0.013f),
            strokeWidth = unit * 0.0032f,
            cap = StrokeCap.Round
        )
    } else {
        val openH = unit * (0.016f + mouthOpen * 0.036f)
        val innerMouth = Path().apply {
            moveTo(cx - mouthW * 0.48f, mouthY)
            quadraticTo(cx, mouthY - openH * 0.35f, cx + mouthW * 0.48f, mouthY)
            quadraticTo(cx, mouthY + openH * 1.15f, cx - mouthW * 0.48f, mouthY)
            close()
        }
        drawPath(path = innerMouth, color = Color(0xFF4F1D26))

        drawRoundRect(
            color = Color(0xFFFDFBFA).copy(alpha = 0.92f),
            topLeft = Offset(cx - mouthW * 0.28f, mouthY - openH * 0.14f),
            size = Size(mouthW * 0.56f, (openH * 0.32f).coerceAtMost(unit * 0.012f)),
            cornerRadius = CornerRadius(unit * 0.006f, unit * 0.006f)
        )

        drawPath(
            path = innerMouth,
            color = lipColor,
            style = Stroke(width = unit * 0.011f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}
