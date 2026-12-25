package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.auth.GoogleSignInButton
import com.example.core.AppLanguage
import com.example.core.CompactLanguageSwitcherRow
import com.example.core.ReminderScheduler
import com.example.data.curriculum.AssessmentsCatalog
import com.example.ui.theme.ClayButton
import com.example.ui.theme.ClayCard
import com.example.ui.theme.ClayChip
import com.example.ui.theme.ClayIconOrb
import com.example.ui.theme.ClayMintPastel
import com.example.ui.theme.ClayPeachPastel
import com.example.ui.theme.ClayPillBadge
import com.example.ui.theme.ClaySkyPastel
import com.example.ui.theme.Coral400
import com.example.ui.theme.Coral500
import com.example.ui.theme.Emerald500
import com.example.ui.theme.Gold400
import com.example.ui.theme.Gold500
import com.example.ui.theme.Sapphire800
import com.example.ui.theme.Sapphire900
import com.example.ui.theme.Sapphire950
import com.example.ui.theme.Teal400
import com.example.ui.theme.Teal500
import com.example.ui.theme.claySurface
import com.example.voice.StartupSoundPlayer
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun AnimatedSplashScreen(
    soundEnabled: Boolean = true,
    onToggleSound: (Boolean) -> Unit = {},
    onFinished: () -> Unit
) {
    val context = LocalContext.current
    val logoScale = remember { Animatable(0.45f) }
    val logoAlpha = remember { Animatable(0f) }
    val progressAnim = remember { Animatable(0f) }
    var showHeadline by remember { mutableStateOf(false) }
    var showBadge by remember { mutableStateOf(false) }

    val infinite = rememberInfiniteTransition(label = "splashAtmosphere")
    val wavePhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wavePhase"
    )
    val rippleProgress by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rippleProgress"
    )

    DisposableEffect(Unit) {
        onDispose {
            // Keep chime clean if user skips early
        }
    }

    LaunchedEffect(Unit) {
        StartupSoundPlayer.playStartupChime(context, enabled = soundEnabled)
        logoAlpha.animateTo(1f, animationSpec = tween(420))
        logoScale.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessLow
            )
        )
    }

    LaunchedEffect(soundEnabled) {
        if (!soundEnabled) {
            StartupSoundPlayer.stop()
        }
    }

    LaunchedEffect(Unit) {
        delay(180L)
        showHeadline = true
        delay(220L)
        showBadge = true
        progressAnim.animateTo(1f, animationSpec = tween(1650, easing = FastOutSlowInEasing))
        delay(150L)
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Sapphire950, Sapphire900, Color(0xFF082E3D), Color(0xFF06202C))
                )
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                onFinished()
            }
            .safeDrawingPadding()
    ) {
        // Acoustic Rings, Floating Clay Orbs & Soundwave Aura Canvas
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height * 0.43f)
            val baseRadius = size.minDimension * 0.21f

            // Floating Claymorphism pastel ambient orbs
            val orbDrift = sin(wavePhase) * 18f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF818CF8).copy(alpha = 0.22f), Color.Transparent),
                    center = Offset(size.width * 0.16f, size.height * 0.20f + orbDrift),
                    radius = size.minDimension * 0.24f
                ),
                center = Offset(size.width * 0.16f, size.height * 0.20f + orbDrift),
                radius = size.minDimension * 0.24f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Coral400.copy(alpha = 0.18f), Color.Transparent),
                    center = Offset(size.width * 0.85f, size.height * 0.72f - orbDrift),
                    radius = size.minDimension * 0.26f
                ),
                center = Offset(size.width * 0.85f, size.height * 0.72f - orbDrift),
                radius = size.minDimension * 0.26f
            )

            // Ambient radial glow behind emblem
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Teal400.copy(alpha = 0.24f), Color.Transparent),
                    center = center,
                    radius = baseRadius * 2.4f
                ),
                center = center,
                radius = baseRadius * 2.4f
            )

            // 3 expanding acoustic ripple rings
            for (ringIdx in 0..2) {
                val offset = (rippleProgress + ringIdx / 3f) % 1f
                val ringRadius = baseRadius * (1.05f + offset * 1.45f)
                val ringAlpha = (1f - offset) * 0.42f
                drawCircle(
                    color = if (ringIdx % 2 == 0) Teal400.copy(alpha = ringAlpha) else Coral400.copy(alpha = ringAlpha * 0.7f),
                    radius = ringRadius,
                    center = center,
                    style = Stroke(width = 2.5f)
                )
            }

            // 32 radial equalizer bars pulsing around the emblem
            val barCount = 32
            for (i in 0 until barCount) {
                val angle = (2.0 * PI * i / barCount).toFloat()
                val harmonic = (0.45f + 0.55f * sin(wavePhase + i * 0.65f)).coerceIn(0.2f, 1f)
                val innerR = baseRadius * 1.02f
                val outerR = innerR + (14f + 34f * harmonic)
                val start = Offset(
                    center.x + cos(angle) * innerR,
                    center.y + sin(angle) * innerR
                )
                val end = Offset(
                    center.x + cos(angle) * outerR,
                    center.y + sin(angle) * outerR
                )
                drawLine(
                    color = if (i % 4 == 0) Coral400.copy(alpha = 0.75f) else Teal400.copy(alpha = 0.8f),
                    start = start,
                    end = end,
                    strokeWidth = 4.5f,
                    cap = StrokeCap.Round
                )
            }
        }

        // Top-right sound effect control (sculpted clay pill)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.End
        ) {
            Box(
                modifier = Modifier
                    .claySurface(
                        containerColor = Sapphire800,
                        cornerRadius = 50.dp,
                        shadowElevation = 8.dp
                    )
                    .clickable {
                        val next = !soundEnabled
                        onToggleSound(next)
                        if (next) {
                            StartupSoundPlayer.playStartupChime(context, enabled = true)
                        } else {
                            StartupSoundPlayer.stop()
                        }
                    }
                    .padding(horizontal = 14.dp, vertical = 9.dp)
                    .testTag("splash_sound_toggle")
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (soundEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                        contentDescription = if (soundEnabled) "Mute startup sound" else "Enable startup sound",
                        tint = if (soundEnabled) Teal400 else Color.White.copy(alpha = 0.6f),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (soundEnabled) "Sound FX On" else "Muted",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White
                    )
                }
            }
        }

        // Center Brand Emblem (3D Sculpted Clay Squircle Pod) + Staggered Reveal
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(134.dp)
                    .scale(logoScale.value)
                    .alpha(logoAlpha.value)
                    .claySurface(
                        containerColor = Color(0xFF133A5C),
                        cornerRadius = 38.dp,
                        shadowElevation = 16.dp
                    ),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_launcher_art),
                    contentDescription = "SpeakMate AI Emblem",
                    modifier = Modifier
                        .size(106.dp)
                        .clip(RoundedCornerShape(28.dp)),
                    contentScale = ContentScale.Crop
                )
            }

            Spacer(Modifier.height(28.dp))

            AnimatedVisibility(
                visible = showHeadline,
                enter = fadeIn(tween(420)) + slideInVertically(tween(420)) { it / 3 }
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "SpeakMate AI",
                        style = MaterialTheme.typography.displayLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Speak fearlessly. Master English naturally.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = Teal400,
                        textAlign = TextAlign.Center
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            AnimatedVisibility(
                visible = showBadge,
                enter = fadeIn(tween(380)) + slideInVertically(tween(380)) { it / 2 }
            ) {
                Box(
                    modifier = Modifier
                        .claySurface(
                            containerColor = Sapphire800,
                            cornerRadius = 50.dp,
                            shadowElevation = 10.dp
                        )
                        .padding(horizontal = 16.dp, vertical = 9.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = Gold400,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Advanced AI Voice Coach • A1 → C2",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White
                        )
                    }
                }
            }
        }

        // Bottom Animated Launch Bar + Skip Cue
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 36.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            LinearProgressIndicator(
                progress = { progressAnim.value },
                color = Teal400,
                trackColor = Color.White.copy(alpha = 0.14f),
                modifier = Modifier
                    .widthIn(max = 260.dp)
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(CircleShape)
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.splash_tap_continue),
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.65f)
            )
        }
    }
}

@Composable
fun AuthWelcomeScreen(
    soundEnabled: Boolean = true,
    selectedLanguage: AppLanguage = AppLanguage.ENGLISH,
    onSelectLanguage: (AppLanguage) -> Unit = {},
    onToggleSound: (Boolean) -> Unit = {},
    onAuthSuccess: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var slideIndex by remember { mutableIntStateOf(0) }
    var authError by remember { mutableStateOf<String?>(null) }

    val infinite = rememberInfiniteTransition(label = "welcomeAmbient")
    val glowPulse by infinite.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glowPulse"
    )

    val slides = listOf(
        Triple(
            stringResource(R.string.welcome_slide_1_title),
            stringResource(R.string.welcome_slide_1_desc),
            Icons.Default.Psychology
        ),
        Triple(
            stringResource(R.string.welcome_slide_2_title),
            stringResource(R.string.welcome_slide_2_desc),
            Icons.Default.RecordVoiceOver
        ),
        Triple(
            stringResource(R.string.welcome_slide_3_title),
            stringResource(R.string.welcome_slide_3_desc),
            Icons.Default.GraphicEq
        ),
        Triple(
            stringResource(R.string.welcome_slide_4_title),
            stringResource(R.string.welcome_slide_4_desc),
            Icons.AutoMirrored.Filled.MenuBook
        )
    )

    // Gently cycle slides while idle without interrupting manual browsing
    LaunchedEffect(slideIndex) {
        delay(5500L)
        slideIndex = (slideIndex + 1) % slides.size
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f),
                        MaterialTheme.colorScheme.background
                    )
                )
            )
            .safeDrawingPadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ClayPillBadge(
                        text = stringResource(R.string.welcome_badge),
                        accentColor = Teal500,
                        icon = Icons.Default.Bolt,
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .claySurface(
                                containerColor = MaterialTheme.colorScheme.surface,
                                cornerRadius = 24.dp,
                                shadowElevation = 6.dp
                            )
                            .clickable {
                                val next = !soundEnabled
                                onToggleSound(next)
                                if (next) {
                                    StartupSoundPlayer.playStartupChime(context, enabled = true)
                                } else {
                                    StartupSoundPlayer.stop()
                                }
                            }
                            .testTag("welcome_sound_toggle"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (soundEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                            contentDescription = if (soundEnabled) stringResource(R.string.welcome_sound_mute_desc) else stringResource(R.string.welcome_sound_unmute_desc),
                            tint = if (soundEnabled) Teal500 else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                CompactLanguageSwitcherRow(
                    selectedLanguage = selectedLanguage,
                    onSelectLanguage = onSelectLanguage
                )

                Spacer(Modifier.height(12.dp))

                ClayCard(
                    cornerRadius = 30.dp,
                    shadowElevation = 12.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box {
                        Image(
                            painter = painterResource(id = R.drawable.img_onboarding_welcome),
                            contentDescription = stringResource(R.string.app_name),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp),
                            contentScale = ContentScale.Crop
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.Transparent, Sapphire950.copy(alpha = 0.85f))
                                    )
                                )
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.welcome_banner_caption),
                                style = MaterialTheme.typography.labelLarge,
                                color = Teal400
                            )
                        }
                    }
                }

                Spacer(Modifier.height(20.dp))

                AnimatedContent(
                    targetState = slideIndex,
                    transitionSpec = {
                        (fadeIn(tween(260)) + slideInVertically(tween(260)) { it / 4 }) togetherWith fadeOut(tween(180))
                    },
                    label = "onboardingSlide"
                ) { idx ->
                    val (title, desc, icon) = slides[idx]
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        ClayIconOrb(
                            icon = icon,
                            contentDescription = null,
                            accentColor = Teal500,
                            size = 62.dp,
                            modifier = Modifier.scale(glowPulse)
                        )
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = title,
                            style = MaterialTheme.typography.headlineMedium,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = desc,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    slides.indices.forEach { idx ->
                        val active = idx == slideIndex
                        Box(
                            modifier = Modifier
                                .height(10.dp)
                                .width(if (active) 32.dp else 10.dp)
                                .clip(CircleShape)
                                .background(
                                    if (active) Teal500 else MaterialTheme.colorScheme.outline
                                )
                                .clickable {
                                    slideIndex = idx
                                    StartupSoundPlayer.playSlideChime(context, enabled = soundEnabled)
                                }
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    TextButton(
                        onClick = {
                            slideIndex = (slideIndex + 1) % slides.size
                            StartupSoundPlayer.playSlideChime(context, enabled = soundEnabled)
                        },
                        modifier = Modifier.testTag("onboarding_next_slide_button")
                    ) {
                        Text(stringResource(R.string.welcome_next_feature, slideIndex + 1, slides.size))
                    }
                }
            }

            ClayCard(
                cornerRadius = 28.dp,
                shadowElevation = 10.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (authError != null) {
                        ClayCard(
                            containerColor = ClayPeachPastel,
                            cornerRadius = 18.dp,
                            shadowElevation = 4.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp)
                        ) {
                            Text(
                                text = authError.orEmpty(),
                                color = Coral500,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    GoogleSignInButton(
                        onAuthSuccess = {
                            authError = null
                            StartupSoundPlayer.playSuccessChime(context, enabled = soundEnabled)
                            onAuthSuccess()
                        },
                        onAuthError = { msg -> authError = msg }
                    )

                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.welcome_firebase_sync),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NotificationPermissionGateScreen(
    soundEnabled: Boolean = true,
    initialHour: Int = 20,
    initialMinute: Int = 0,
    selectedLanguage: AppLanguage = AppLanguage.ENGLISH,
    onSelectLanguage: (AppLanguage) -> Unit = {},
    onPermissionGranted: (hour: Int, minute: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var selectedHour by remember { mutableIntStateOf(initialHour.coerceIn(0, 23)) }
    var selectedMinute by remember { mutableIntStateOf(initialMinute.coerceIn(0, 59)) }
    var deniedFeedback by remember { mutableStateOf(false) }

    val timeSlots = listOf(
        Triple(8, 0, stringResource(R.string.time_slot_8am)),
        Triple(13, 0, stringResource(R.string.time_slot_1pm)),
        Triple(19, 0, stringResource(R.string.time_slot_7pm)),
        Triple(20, 0, stringResource(R.string.time_slot_8pm)),
        Triple(21, 30, stringResource(R.string.time_slot_930pm))
    )

    fun isGrantedNow(): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
    }

    fun finalizeAllowed() {
        ReminderScheduler.scheduleDailyReminder(context, selectedHour, selectedMinute)
        StartupSoundPlayer.playSuccessChime(context, enabled = soundEnabled)
        onPermissionGranted(selectedHour, selectedMinute)
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted || isGrantedNow()) {
            deniedFeedback = false
            finalizeAllowed()
        } else {
            deniedFeedback = true
        }
    }

    // Auto-advance immediately if the user enables notifications in Android App Settings and returns
    DisposableEffect(lifecycleOwner, selectedHour, selectedMinute) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && isGrantedNow() && deniedFeedback) {
                deniedFeedback = false
                finalizeAllowed()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val infinite = rememberInfiniteTransition(label = "bellPulse")
    val bellScale by infinite.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bellScale"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        MaterialTheme.colorScheme.background,
                        ClaySkyPastel.copy(alpha = 0.5f),
                        MaterialTheme.colorScheme.background
                    )
                )
            )
            .safeDrawingPadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(10.dp))
                CompactLanguageSwitcherRow(
                    selectedLanguage = selectedLanguage,
                    onSelectLanguage = onSelectLanguage
                )
                Spacer(Modifier.height(12.dp))
                ClayPillBadge(
                    text = stringResource(R.string.notif_gate_step),
                    accentColor = Teal500,
                    icon = Icons.Default.NotificationsActive
                )

                Spacer(Modifier.height(22.dp))

                ClayIconOrb(
                    icon = Icons.Default.NotificationsActive,
                    contentDescription = stringResource(R.string.notif_gate_title),
                    accentColor = Teal500,
                    size = 104.dp,
                    modifier = Modifier.scale(bellScale)
                )

                Spacer(Modifier.height(22.dp))
                Text(
                    text = stringResource(R.string.notif_gate_title),
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.notif_gate_desc),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(22.dp))

                ClayCard(
                    cornerRadius = 28.dp,
                    shadowElevation = 11.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ClayIconOrb(
                                icon = Icons.Default.Schedule,
                                contentDescription = null,
                                accentColor = Gold500,
                                size = 36.dp
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = stringResource(R.string.notif_gate_choose_time),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            timeSlots.forEach { (hr, min, label) ->
                                val selected = selectedHour == hr && selectedMinute == min
                                ClayChip(
                                    label = label,
                                    selected = selected,
                                    onClick = {
                                        selectedHour = hr
                                        selectedMinute = min
                                        StartupSoundPlayer.playSlideChime(context, enabled = soundEnabled)
                                    }
                                )
                            }
                        }
                        Text(
                            text = stringResource(R.string.notif_gate_nudge_note),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (deniedFeedback) {
                    Spacer(Modifier.height(16.dp))
                    ClayCard(
                        containerColor = ClayPeachPastel,
                        cornerRadius = 22.dp,
                        shadowElevation = 8.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.notif_gate_denied_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = Coral500,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = stringResource(R.string.notif_gate_denied_desc),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            OutlinedButton(
                                onClick = {
                                    val settingsIntent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                    runCatching { context.startActivity(settingsIntent) }
                                },
                                shape = RoundedCornerShape(50),
                                modifier = Modifier.testTag("open_notification_settings_button")
                            ) {
                                Icon(Icons.Default.Settings, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.notif_gate_open_settings))
                            }
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .claySurface(
                            containerColor = Teal500,
                            cornerRadius = 50.dp,
                            shadowElevation = 12.dp
                        )
                        .clickable {
                            if (isGrantedNow()) {
                                finalizeAllowed()
                            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                finalizeAllowed()
                            }
                        }
                        .testTag("allow_daily_reminder_notifications_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = Color.White)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.notif_gate_allow_btn),
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Emerald500, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.notif_gate_required_note),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileSetupAndPlacementScreen(
    initialUsername: String,
    initialPhotoUri: String,
    onCompleteSetup: (
        username: String,
        nativeLanguage: String,
        goals: List<String>,
        dailyMinutes: Int,
        cefrLevel: String,
        photoUri: String,
        placementCompleted: Boolean
    ) -> Unit
) {
    var step by remember { mutableIntStateOf(0) } // 0 = Profile & Goals, 1 = Placement Choice/Test, 2 = Recommendation
    var username by remember { mutableStateOf(initialUsername.ifBlank { "SpeakMate Learner" }) }
    var photoUri by remember { mutableStateOf(initialPhotoUri) }
    var nativeLanguage by remember { mutableStateOf("Bengali") }
    val selectedGoals = remember { mutableStateListOf("Fluent Speaking", "Daily Conversation") }
    var dailyMinutes by remember { mutableIntStateOf(15) }
    var selectedLevel by remember { mutableStateOf("A2") }
    var placementDone by remember { mutableStateOf(false) }

    // Placement quiz state
    var quizIndex by remember { mutableIntStateOf(0) }
    var correctCount by remember { mutableIntStateOf(0) }
    var selectedAnswer by remember { mutableIntStateOf(-1) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri: Uri? -> if (uri != null) photoUri = uri.toString() }
    )

    val languages = listOf("Bengali", "Hindi", "Urdu", "Spanish", "Arabic", "Indonesian", "Other")
    val goalOptions = listOf(
        "Fluent Speaking", "Job Interviews", "Business English",
        "Travel & Culture", "Daily Conversation", "Grammar Mastery", "Public Speaking"
    )
    val dailyTimes = listOf(5, 10, 15, 30, 45)
    val cefrLevels = listOf(
        "A1" to "Beginner",
        "A2" to "Elementary",
        "B1" to "Intermediate",
        "B2" to "Upper Intermediate",
        "C1" to "Advanced",
        "C2" to "Proficient"
    )

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp)
        ) {
            LinearProgressIndicator(
                progress = { (step + 1) / 3f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape)
            )
            Spacer(Modifier.height(16.dp))

            when (step) {
                0 -> {
                    Text(stringResource(R.string.onboarding_title), style = MaterialTheme.typography.headlineMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        stringResource(R.string.onboarding_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(18.dp))

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(76.dp)
                                .claySurface(
                                    containerColor = ClayMintPastel,
                                    cornerRadius = 38.dp,
                                    shadowElevation = 8.dp
                                )
                                .clickable {
                                    photoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (photoUri.isNotBlank()) {
                                AsyncImage(
                                    model = photoUri,
                                    contentDescription = stringResource(R.string.onboarding_photo_cd),
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Icon(
                                    Icons.Default.AddAPhoto,
                                    contentDescription = stringResource(R.string.onboarding_select_photo_cd),
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                        Spacer(Modifier.width(16.dp))
                        OutlinedTextField(
                            value = username,
                            onValueChange = { username = it },
                            label = { Text(stringResource(R.string.onboarding_username_label)) },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("onboarding_username_input")
                        )
                    }

                    Spacer(Modifier.height(18.dp))
                    Text(stringResource(R.string.onboarding_native_lang), style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        languages.forEach { lang ->
                            ClayChip(
                                label = lang,
                                selected = nativeLanguage == lang,
                                onClick = { nativeLanguage = lang }
                            )
                        }
                    }

                    Spacer(Modifier.height(16.dp))
                    Text(stringResource(R.string.onboarding_learning_goals), style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        goalOptions.forEach { goal ->
                            val selected = goal in selectedGoals
                            ClayChip(
                                label = goal,
                                selected = selected,
                                onClick = {
                                    if (selected && selectedGoals.size > 1) selectedGoals.remove(goal)
                                    else if (!selected) selectedGoals.add(goal)
                                }
                            )
                        }
                    }

                    Spacer(Modifier.height(16.dp))
                    Text(stringResource(R.string.onboarding_daily_goal), style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        dailyTimes.forEach { mins ->
                            ClayChip(
                                label = stringResource(R.string.onboarding_minutes_short, mins),
                                selected = dailyMinutes == mins,
                                onClick = { dailyMinutes = mins }
                            )
                        }
                    }

                    Spacer(Modifier.height(16.dp))
                    Text(stringResource(R.string.onboarding_self_level), style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        cefrLevels.forEach { (code, label) ->
                            ClayChip(
                                label = "$code • $label",
                                selected = selectedLevel == code,
                                onClick = { selectedLevel = code }
                            )
                        }
                    }

                    Spacer(Modifier.height(24.dp))
                    ClayButton(
                        text = stringResource(R.string.onboarding_continue_placement),
                        onClick = { step = 1 },
                        height = 54.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("onboarding_continue_to_placement")
                    )
                }

                1 -> {
                    val questions = AssessmentsCatalog.placementTest.questions
                    val q = questions[quizIndex]
                    Text(
                        stringResource(R.string.onboarding_placement_title, quizIndex + 1, questions.size),
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        stringResource(R.string.onboarding_placement_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(16.dp))
                    ClayCard(
                        containerColor = MaterialTheme.colorScheme.surface,
                        cornerRadius = 24.dp,
                        shadowElevation = 10.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(18.dp)) {
                            Text(q.question, style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(12.dp))
                            q.options.forEachIndexed { idx, opt ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { selectedAnswer = idx }
                                        .padding(vertical = 8.dp, horizontal = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(
                                        selected = selectedAnswer == idx,
                                        onClick = { selectedAnswer = idx }
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(opt, style = MaterialTheme.typography.bodyLarge)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        ClayButton(
                            text = stringResource(R.string.onboarding_use_level, selectedLevel),
                            containerColor = Sapphire800,
                            onClick = {
                                placementDone = false
                                step = 2
                            },
                            modifier = Modifier.weight(1f)
                        )
                        ClayButton(
                            text = if (quizIndex + 1 < questions.size) {
                                stringResource(R.string.onboarding_next)
                            } else {
                                stringResource(R.string.onboarding_finish_test)
                            },
                            enabled = selectedAnswer != -1,
                            onClick = {
                                val nextCorrect = if (selectedAnswer == q.correctIndex) correctCount + 1 else correctCount
                                correctCount = nextCorrect
                                selectedAnswer = -1
                                if (quizIndex + 1 < questions.size) {
                                    quizIndex++
                                } else {
                                    selectedLevel = AssessmentsCatalog.recommendLevelFromPlacement(
                                        nextCorrect,
                                        questions.size
                                    )
                                    placementDone = true
                                    step = 2
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("placement_next_button")
                        )
                    }
                }

                else -> {
                    val pathNote = when (selectedLevel) {
                        "A1", "A2" -> stringResource(R.string.onboarding_path_a)
                        "B1", "B2" -> stringResource(R.string.onboarding_path_b)
                        else -> stringResource(R.string.onboarding_path_c)
                    }
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Spacer(Modifier.height(16.dp))
                        ClayIconOrb(
                            icon = Icons.Default.School,
                            contentDescription = null,
                            accentColor = Teal500,
                            size = 76.dp
                        )
                        Spacer(Modifier.height(14.dp))
                        Text(
                            stringResource(R.string.onboarding_recommended_level, selectedLevel),
                            style = MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Spacer(Modifier.height(10.dp))
                        ClayCard(
                            containerColor = ClayMintPastel,
                            cornerRadius = 26.dp,
                            shadowElevation = 10.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(18.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    ClayIconOrb(
                                        icon = Icons.Default.AutoAwesome,
                                        contentDescription = null,
                                        accentColor = Coral500,
                                        size = 38.dp
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text(stringResource(R.string.onboarding_path_title), style = MaterialTheme.typography.titleMedium, color = Sapphire950)
                                }
                                Spacer(Modifier.height(10.dp))
                                Text(pathNote, style = MaterialTheme.typography.bodyMedium, color = Sapphire900)
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    stringResource(R.string.onboarding_target_summary, dailyMinutes, nativeLanguage),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Sapphire950
                                )
                            }
                        }
                        Spacer(Modifier.height(24.dp))
                        ClayButton(
                            text = stringResource(R.string.onboarding_launch_btn),
                            icon = Icons.Default.CheckCircle,
                            height = 54.dp,
                            onClick = {
                                onCompleteSetup(
                                    username,
                                    nativeLanguage,
                                    selectedGoals.toList(),
                                    dailyMinutes,
                                    selectedLevel,
                                    photoUri,
                                    placementDone
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("start_learning_button")
                        )
                    }
                }
            }
        }
    }
}
