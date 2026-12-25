package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.theme.ClayChip
import com.example.ui.theme.Coral500
import com.example.ui.theme.Emerald500
import com.example.ui.theme.Gold400
import com.example.ui.theme.Rose500
import com.example.ui.theme.Sapphire800
import com.example.ui.theme.Sapphire900
import com.example.ui.theme.Sapphire950
import com.example.ui.theme.Teal400
import com.example.ui.theme.Teal500
import com.example.ui.viewmodel.CallConnectionPhase
import com.example.ui.viewmodel.CallVoiceSpeedMode
import com.example.ui.viewmodel.SpeakMateViewModel
import com.example.ui.viewmodel.VOICE_CALL_PERSONAS
import com.example.ui.viewmodel.VoiceCallPersona
import com.example.ui.viewmodel.VoiceCallSummary
import com.example.ui.viewmodel.formatVoiceCallDuration
import com.example.ui.viewmodel.isTransientVoiceCallRecognitionNotice
import com.example.voice.StartupSoundPlayer
import kotlinx.coroutines.delay
import kotlin.math.sin

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AiVoiceCallScreen(
    viewModel: SpeakMateViewModel,
    onEndCall: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val callState by viewModel.voiceCallState.collectAsStateWithLifecycle()
    val localPrefs by viewModel.localPrefs.collectAsStateWithLifecycle()
    val isListening by viewModel.voiceEngine.isListening.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.voiceEngine.isSpeaking.collectAsStateWithLifecycle()
    val isSynthesizingVoice by viewModel.voiceEngine.isSynthesizingAiVoice.collectAsStateWithLifecycle()
    val rmsLevel by viewModel.voiceEngine.rmsLevel.collectAsStateWithLifecycle()
    val partialTranscript by viewModel.voiceEngine.partialTranscript.collectAsStateWithLifecycle()
    val finalTranscript by viewModel.voiceEngine.finalTranscript.collectAsStateWithLifecycle()
    val voiceError by viewModel.voiceEngine.voiceError.collectAsStateWithLifecycle()

    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        )
    }
    var showPersonaSheet by remember { mutableStateOf(false) }
    var showCoachTips by remember { mutableStateOf(true) }
    var showQuickTypeBox by remember { mutableStateOf(false) }
    var quickTypeText by remember { mutableStateOf("") }
    var lastAutoListenMs by remember { mutableLongStateOf(0L) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission = granted
    }

    val exitImmediately = remember(viewModel, onEndCall) {
        {
            viewModel.endVoiceCall(showSummaryIfTurns = false)
            viewModel.dismissVoiceCallSummary()
            onEndCall()
        }
    }

    val handleHangUp = remember(viewModel, onEndCall, context, localPrefs.startupSoundEnabled, callState.turnCount) {
        {
            StartupSoundPlayer.playCallEndTone(context, enabled = localPrefs.startupSoundEnabled)
            if (callState.turnCount > 0) {
                viewModel.endVoiceCall(showSummaryIfTurns = true)
            } else {
                viewModel.endVoiceCall(showSummaryIfTurns = false)
                onEndCall()
            }
        }
    }

    BackHandler {
        exitImmediately()
    }

    LaunchedEffect(Unit) {
        if (!hasMicPermission) {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
        StartupSoundPlayer.playCallDialTone(context, enabled = localPrefs.startupSoundEnabled)
        viewModel.startVoiceCall()
    }

    DisposableEffect(Unit) {
        onDispose {
            viewModel.endVoiceCall(showSummaryIfTurns = false)
        }
    }

    // Deliver completed speech utterance immediately to Gemini
    LaunchedEffect(finalTranscript, isListening, callState.isActive) {
        if (callState.isActive && finalTranscript.isNotBlank() && !isListening) {
            val spoken = finalTranscript
            viewModel.voiceEngine.clearTranscript()
            viewModel.sendVoiceCallUtterance(spoken)
        }
    }

    // Auto-clear benign speech timeout/stop errors so hands-free conversation continues smoothly
    LaunchedEffect(voiceError, callState.isActive, callState.isMuted) {
        if (callState.isActive && !callState.isMuted && isTransientVoiceCallRecognitionNotice(voiceError)) {
            delay(220L)
            viewModel.voiceEngine.clearError()
        }
    }

    // Ultra-fast hands-free turn handoff (starts listening ~110ms after AI finishes speaking)
    LaunchedEffect(
        callState.isActive,
        callState.phase,
        callState.isMuted,
        callState.isProcessingTurn,
        isListening,
        isSpeaking,
        isSynthesizingVoice,
        hasMicPermission,
        voiceError
    ) {
        if (callState.isActive &&
            callState.phase == CallConnectionPhase.CONNECTED &&
            !callState.isMuted &&
            !callState.isProcessingTurn &&
            !isListening &&
            !isSpeaking &&
            !isSynthesizingVoice &&
            hasMicPermission &&
            voiceError == null &&
            viewModel.voiceEngine.isSpeechRecognitionAvailable
        ) {
            delay(110L)
            val now = System.currentTimeMillis()
            if (callState.isActive &&
                callState.phase == CallConnectionPhase.CONNECTED &&
                !callState.isMuted &&
                !callState.isProcessingTurn &&
                !isListening &&
                !isSpeaking &&
                !isSynthesizingVoice &&
                now - lastAutoListenMs >= 480L
            ) {
                lastAutoListenMs = now
                viewModel.voiceEngine.startListening(
                    continuous = false,
                    fastEndpoint = true,
                    languageTag = viewModel.effectiveLearningLanguage().speechLocaleTag
                )
            }
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "callAmbient")
    val ambientWave by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 6.283f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wavePhase"
    )
    val connectPulse by infiniteTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.09f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "connectPulse"
    )
    val animatedHaloScale by animateFloatAsState(
        targetValue = when {
            callState.phase == CallConnectionPhase.CONNECTING -> connectPulse
            isListening -> 1.02f + (rmsLevel * 0.24f)
            isSpeaking -> 1.03f + (kotlin.math.abs(sin(ambientWave)) * 0.09f)
            else -> 1f
        },
        animationSpec = tween(110),
        label = "haloScale"
    )

    val persona = callState.selectedPersona
    val dynamicStatus = when {
        callState.phase == CallConnectionPhase.CONNECTING -> "Connecting HD Audio..."
        !hasMicPermission -> "Allow Mic to talk with ${persona.displayName}"
        callState.isMuted -> "Mic muted"
        callState.isProcessingTurn -> "${persona.displayName} is answering..."
        isSynthesizingVoice || isSpeaking -> "${persona.displayName} is speaking • Tap avatar to interrupt"
        isListening -> "Listening to you..."
        else -> callState.statusLabel
    }

    val displayedUserCaption = when {
        isListening && partialTranscript.isNotBlank() -> partialTranscript
        callState.liveUserCaption.isNotBlank() -> callState.liveUserCaption
        !hasMicPermission -> "Tap Mic below to talk to ${persona.displayName}"
        callState.isMuted -> "Microphone muted — tap Mic to unmute"
        else -> "Speak naturally..."
    }

    val callBackground = Brush.verticalGradient(
        colors = listOf(
            Color(0xFF0A2472),
            Color(0xFF121024),
            Color(0xFF1B101D),
            Color(0xFF3E1028),
            Color(0xFF0E1B4D)
        )
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(callBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Ambient real-call edge luminescence matching SpeakX visual glow
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF2563EB).copy(alpha = 0.38f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.16f, size.height * 0.10f),
                    radius = size.width * 0.72f
                ),
                radius = size.width * 0.72f,
                center = Offset(size.width * 0.16f, size.height * 0.10f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFE11D48).copy(alpha = 0.25f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.88f, size.height * 0.76f),
                    radius = size.width * 0.65f
                ),
                radius = size.width * 0.65f,
                center = Offset(size.width * 0.88f, size.height * 0.76f)
            )
        }

        if (callState.phase == CallConnectionPhase.ENDED && callState.summary != null) {
            CallEndedSummaryView(
                summary = callState.summary!!,
                persona = persona,
                onCallAgain = {
                    StartupSoundPlayer.playCallDialTone(context, enabled = localPrefs.startupSoundEnabled)
                    viewModel.dismissVoiceCallSummary()
                    viewModel.startVoiceCall()
                },
                onDone = exitImmediately
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Top Call HUD Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("voice_call_back_button")
                    ) {
                        IconButton(onClick = exitImmediately) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Leave voice call",
                                tint = Color.White
                            )
                        }
                    }

                    // Caller & Live HD Badge Pill
                    Surface(
                        shape = RoundedCornerShape(50.dp),
                        color = Color.White.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .padding(horizontal = 8.dp)
                            .clickable { showPersonaSheet = true }
                            .testTag("voice_call_persona_chip")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (callState.phase == CallConnectionPhase.CONNECTED) Emerald500 else Gold400
                                    )
                            )
                            Text(
                                text = "${persona.displayName} • ${callState.scenario}",
                                color = Color.White,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Speed Mode Pill + Coach Tips + Keyboard
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        val isInstant = callState.voiceMode == CallVoiceSpeedMode.INSTANT
                        Surface(
                            shape = RoundedCornerShape(50.dp),
                            color = if (isInstant) Emerald500.copy(alpha = 0.24f) else Color(0xFF8B5CF6).copy(alpha = 0.28f),
                            border = BorderStroke(
                                1.dp,
                                if (isInstant) Emerald500.copy(alpha = 0.5f) else Color(0xFFA78BFA).copy(alpha = 0.5f)
                            ),
                            modifier = Modifier
                                .clickable { viewModel.toggleVoiceCallSpeedMode() }
                                .testTag("voice_call_speed_chip")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = if (isInstant) Icons.Default.Bolt else Icons.Default.RecordVoiceOver,
                                    contentDescription = "Toggle AI voice speed",
                                    tint = if (isInstant) Emerald500 else Color(0xFFC4B5FD),
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = if (isInstant) "Fast" else "Studio",
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Surface(
                            shape = CircleShape,
                            color = if (showCoachTips) Teal400.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.10f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                            modifier = Modifier
                                .size(40.dp)
                                .testTag("voice_call_tips_toggle")
                        ) {
                            IconButton(onClick = { showCoachTips = !showCoachTips }) {
                                Icon(
                                    imageVector = Icons.Default.Psychology,
                                    contentDescription = "Toggle coaching hints",
                                    tint = if (showCoachTips) Teal400 else Color.White.copy(alpha = 0.72f),
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                        Surface(
                            shape = CircleShape,
                            color = if (showQuickTypeBox) Color(0xFF60A5FA).copy(alpha = 0.28f) else Color.White.copy(alpha = 0.10f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                            modifier = Modifier
                                .size(40.dp)
                                .testTag("voice_call_keyboard_toggle")
                        ) {
                            IconButton(onClick = { showQuickTypeBox = !showQuickTypeBox }) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = "Toggle text reply fallback",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // Centerpiece Photorealistic Caller Avatar + Name + Timer + Live Audio Equalizer
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(top = 6.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(186.dp)
                            .clickable(
                                enabled = callState.phase == CallConnectionPhase.CONNECTED
                            ) {
                                if (isSpeaking || isSynthesizingVoice) {
                                    viewModel.interruptAiAndListen()
                                } else {
                                    showPersonaSheet = true
                                }
                            }
                    ) {
                        // Outer soft voice pulse ring
                        Box(
                            modifier = Modifier
                                .size(168.dp)
                                .scale(animatedHaloScale)
                                .clip(CircleShape)
                                .background(
                                    Brush.radialGradient(
                                        listOf(
                                            Color(persona.accentHex).copy(
                                                alpha = if (isSpeaking || isListening) 0.45f else 0.18f
                                            ),
                                            Color.Transparent
                                        )
                                    )
                                )
                        )
                        // Subtle inner specular calling ring
                        Box(
                            modifier = Modifier
                                .size(148.dp)
                                .clip(CircleShape)
                                .border(
                                    width = 1.dp,
                                    color = if (isListening) Emerald500.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.18f),
                                    shape = CircleShape
                                )
                        )
                        // Photorealistic studio circular caller portrait
                        RealisticCallerAvatar(
                            persona = persona,
                            modifier = Modifier
                                .size(138.dp)
                                .clip(CircleShape)
                                .border(
                                    width = 2.5.dp,
                                    color = when {
                                        isSpeaking -> Teal400.copy(alpha = 0.90f)
                                        isListening -> Emerald500.copy(alpha = 0.85f)
                                        else -> Color.White.copy(alpha = 0.36f)
                                    },
                                    shape = CircleShape
                                )
                                .testTag("voice_call_avatar")
                        )
                    }

                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = persona.displayName,
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.testTag("voice_call_partner_name")
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = if (callState.phase == CallConnectionPhase.CONNECTING) {
                            "Connecting..."
                        } else {
                            formatVoiceCallDuration(callState.elapsedSeconds)
                        },
                        style = TextStyle(
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = Color(0xFF7FA6FF),
                        modifier = Modifier.testTag("voice_call_timer")
                    )
                    Spacer(Modifier.height(8.dp))

                    // Live Voice Equalizer + Status label
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LiveAudioWaveBars(
                            isListening = isListening,
                            isSpeaking = isSpeaking || callState.isProcessingTurn,
                            rmsLevel = rmsLevel,
                            wavePhase = ambientWave,
                            accentColor = if (isListening) Emerald500 else Teal400
                        )
                        Text(
                            text = "${callState.currentEmotion.emoji} $dynamicStatus",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.84f)
                        )
                    }
                }

                // Floating Speech Transcripts + Quick Prompts + Coach Feedback
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 520.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // User Live Transcript Pill (matches SpeakX dark translucent caption pill)
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = Color(0x663B232B),
                        border = BorderStroke(
                            1.dp,
                            if (isListening && partialTranscript.isNotBlank()) {
                                Emerald500.copy(alpha = 0.45f)
                            } else {
                                Color.White.copy(alpha = 0.14f)
                            }
                        ),
                        modifier = Modifier.testTag("voice_call_user_caption")
                    ) {
                        Text(
                            text = displayedUserCaption,
                            color = Color.White.copy(
                                alpha = if (callState.liveUserCaption.isBlank() && partialTranscript.isBlank()) 0.76f else 0.98f
                            ),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 11.dp)
                        )
                    }

                    // AI Live Spoken Caption Card (crisp contrast white pill; tap to hear slowly at 0.78x)
                    AnimatedVisibility(visible = callState.liveAiCaption.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFFF3F4F8),
                            shadowElevation = 10.dp,
                            modifier = Modifier
                                .clickable { viewModel.replayLastAiSlowly() }
                                .testTag("voice_call_ai_caption")
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 11.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = callState.liveAiCaption,
                                    color = Color(0xFF111827),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                    maxLines = 4,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (callState.phase == CallConnectionPhase.CONNECTED) {
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        text = "Tap to hear slowly (0.8x)",
                                        color = Color(0xFF4B5563),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                        }
                    }

                    // Instant starter chips before the learner speaks their first line
                    AnimatedVisibility(
                        visible = callState.phase == CallConnectionPhase.CONNECTED &&
                            callState.turnCount == 0 &&
                            callState.liveUserCaption.isBlank() &&
                            !callState.isProcessingTurn
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("I'm doing great today!", "Ask me a daily question", "Help me speak more fluently").forEach { starter ->
                                Surface(
                                    shape = RoundedCornerShape(50.dp),
                                    color = Color.White.copy(alpha = 0.11f),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                                    modifier = Modifier.clickable {
                                        viewModel.voiceEngine.stopListening()
                                        viewModel.voiceEngine.clearTranscript()
                                        viewModel.sendVoiceCallUtterance(starter)
                                    }
                                ) {
                                    Text(
                                        text = starter,
                                        color = Color.White.copy(alpha = 0.90f),
                                        style = MaterialTheme.typography.labelMedium,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Optional Grammar / Natural Phrasing Micro-Coach Tip
                    AnimatedVisibility(visible = showCoachTips && callState.correctionTip.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Sapphire900.copy(alpha = 0.82f),
                            border = BorderStroke(1.dp, Teal400.copy(alpha = 0.35f)),
                            modifier = Modifier.testTag("voice_call_coach_tip")
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = callState.correctionTip,
                                    color = Teal400,
                                    style = MaterialTheme.typography.labelLarge,
                                    textAlign = TextAlign.Center
                                )
                                if (callState.bengaliHint.isNotBlank()) {
                                    Spacer(Modifier.height(4.dp))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clickable { viewModel.speakBengaliText(callState.bengaliHint) }
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                            contentDescription = "Hear Bengali hint aloud",
                                            tint = Teal400,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = callState.bengaliHint,
                                            color = Color.White.copy(alpha = 0.88f),
                                            style = MaterialTheme.typography.labelSmall,
                                            textAlign = TextAlign.Center,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Non-intrusive notice if speech/quota warning appears
                    val activeNotice = callState.errorMessage ?: voiceError?.takeIf { !isTransientVoiceCallRecognitionNotice(it) }
                    if (!activeNotice.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Coral500.copy(alpha = 0.22f),
                            border = BorderStroke(1.dp, Coral500.copy(alpha = 0.45f)),
                            modifier = Modifier.clickable {
                                viewModel.clearVoiceCallError()
                                viewModel.voiceEngine.clearError()
                            }
                        ) {
                            Text(
                                text = activeNotice,
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }
                    }

                    // Optional keyboard reply bar
                    AnimatedVisibility(visible = showQuickTypeBox) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = quickTypeText,
                                onValueChange = { quickTypeText = it },
                                placeholder = { Text("Type a spoken reply...", color = Color.White.copy(alpha = 0.6f)) },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    focusedBorderColor = Teal400,
                                    unfocusedBorderColor = Color.White.copy(alpha = 0.35f),
                                    focusedContainerColor = Color.Black.copy(alpha = 0.3f),
                                    unfocusedContainerColor = Color.Black.copy(alpha = 0.22f)
                                ),
                                shape = RoundedCornerShape(24.dp),
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                shape = CircleShape,
                                color = Emerald500,
                                modifier = Modifier.size(48.dp)
                            ) {
                                IconButton(
                                    onClick = {
                                        val msg = quickTypeText.trim()
                                        if (msg.isNotEmpty()) {
                                            quickTypeText = ""
                                            viewModel.voiceEngine.stopListening()
                                            viewModel.voiceEngine.clearTranscript()
                                            viewModel.sendVoiceCallUtterance(msg)
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Send,
                                        contentDescription = "Send voice call reply",
                                        tint = Color.White
                                    )
                                }
                            }
                        }
                    }
                }

                // Bottom Realistic Call Control Bar (Mute • Red End Call • Speaker)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp, top = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Mute / Unmute / Interrupt AI button
                    Surface(
                        shape = CircleShape,
                        color = if (callState.isMuted || !hasMicPermission) {
                            Color.White.copy(alpha = 0.90f)
                        } else {
                            Color.White.copy(alpha = 0.14f)
                        },
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.20f)),
                        modifier = Modifier
                            .size(56.dp)
                            .testTag("voice_call_mute_button")
                    ) {
                        IconButton(
                            onClick = {
                                viewModel.voiceEngine.clearError()
                                viewModel.clearVoiceCallError()
                                if (!hasMicPermission) {
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                } else if (isSpeaking || isSynthesizingVoice) {
                                    viewModel.interruptAiAndListen()
                                } else {
                                    viewModel.toggleVoiceCallMute()
                                }
                            }
                        ) {
                            val micOff = callState.isMuted || !hasMicPermission
                            val tintColor = if (micOff) Sapphire950 else Color.White
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(26.dp)) {
                                Icon(
                                    imageVector = Icons.Default.Mic,
                                    contentDescription = if (callState.isMuted) "Unmute microphone" else "Mute microphone",
                                    tint = tintColor
                                )
                                if (micOff) {
                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                        drawLine(
                                            color = tintColor,
                                            start = Offset(size.width * 0.16f, size.height * 0.16f),
                                            end = Offset(size.width * 0.84f, size.height * 0.84f),
                                            strokeWidth = 2.4.dp.toPx(),
                                            cap = StrokeCap.Round
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Prominent Red End Call Button
                    Surface(
                        shape = CircleShape,
                        color = Rose500,
                        shadowElevation = 14.dp,
                        modifier = Modifier
                            .size(72.dp)
                            .testTag("voice_call_end_button")
                    ) {
                        IconButton(
                            onClick = handleHangUp,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Icon(
                                imageVector = Icons.Default.Call,
                                contentDescription = "End voice call",
                                tint = Color.White,
                                modifier = Modifier
                                    .size(30.dp)
                                    .rotate(135f)
                            )
                        }
                    }

                    // Speaker / AI Voice toggle
                    Surface(
                        shape = CircleShape,
                        color = if (!callState.speakerEnabled) {
                            Color.White.copy(alpha = 0.90f)
                        } else {
                            Color.White.copy(alpha = 0.14f)
                        },
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.20f)),
                        modifier = Modifier
                            .size(56.dp)
                            .testTag("voice_call_speaker_button")
                    ) {
                        IconButton(onClick = { viewModel.toggleVoiceCallSpeaker() }) {
                            Icon(
                                imageVector = if (callState.speakerEnabled) {
                                    Icons.AutoMirrored.Filled.VolumeUp
                                } else {
                                    Icons.AutoMirrored.Filled.VolumeOff
                                },
                                contentDescription = if (callState.speakerEnabled) "Mute AI voice" else "Enable AI voice",
                                tint = if (!callState.speakerEnabled) Sapphire950 else Color.White
                            )
                        }
                    }
                }
            }
        }
    }

    if (showPersonaSheet) {
        val scenarios = listOf(
            "Daily life", "Making friends", "Job interviews",
            "Travelling", "Restaurants", "Business English"
        )
        ModalBottomSheet(
            onDismissRequest = { showPersonaSheet = false },
            containerColor = Sapphire900,
            contentColor = Color.White
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Choose AI Calling Partner",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    VOICE_CALL_PERSONAS.forEach { p ->
                        val selected = p.id == callState.selectedPersona.id
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = if (selected) Teal400.copy(alpha = 0.22f) else Sapphire800,
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) Teal400 else Color.White.copy(alpha = 0.14f)
                            ),
                            modifier = Modifier.clickable {
                                viewModel.selectVoiceCallPersona(p)
                                showPersonaSheet = false
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                RealisticCallerAvatar(
                                    persona = p,
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                )
                                Column {
                                    Text(
                                        text = p.displayName,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = p.subtitle,
                                        color = Color.White.copy(alpha = 0.72f),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Call Topic",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    scenarios.forEach { sc ->
                        ClayChip(
                            label = sc,
                            selected = callState.scenario == sc,
                            onClick = {
                                viewModel.selectVoiceCallScenario(sc)
                                showPersonaSheet = false
                            }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = { showPersonaSheet = false }) {
                        Text("Done", color = Teal400)
                    }
                }
            }
        }
    }
}

@Composable
private fun RealisticCallerAvatar(
    persona: VoiceCallPersona,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.background(Color(0xFF1E293B)),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = persona.avatarResId),
            contentDescription = "${persona.displayName} call portrait",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .scale(persona.cropZoom)
        )
    }
}

@Composable
private fun LiveAudioWaveBars(
    isListening: Boolean,
    isSpeaking: Boolean,
    rmsLevel: Float,
    wavePhase: Float,
    accentColor: Color
) {
    val active = isListening || isSpeaking
    val multipliers = listOf(0.55f, 0.92f, 1.0f, 0.85f, 0.60f)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        modifier = Modifier.height(18.dp)
    ) {
        multipliers.forEachIndexed { idx, weight ->
            val dynamicFraction = when {
                isListening -> (0.28f + rmsLevel * 0.72f * weight).coerceIn(0.22f, 1f)
                isSpeaking -> (0.35f + 0.60f * kotlin.math.abs(sin(wavePhase + idx * 0.9f)) * weight).coerceIn(0.25f, 1f)
                else -> 0.24f
            }
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height((16.dp * dynamicFraction).coerceAtLeast(4.dp))
                    .clip(RoundedCornerShape(50.dp))
                    .background(if (active) accentColor else Color.White.copy(alpha = 0.42f))
            )
        }
    }
}

@Composable
private fun CallEndedSummaryView(
    summary: VoiceCallSummary,
    persona: VoiceCallPersona,
    onCallAgain: () -> Unit,
    onDone: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(30.dp),
            color = Sapphire900.copy(alpha = 0.92f),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
            shadowElevation = 18.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 440.dp)
                .testTag("voice_call_summary_card")
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                RealisticCallerAvatar(
                    persona = persona,
                    modifier = Modifier
                        .size(84.dp)
                        .clip(CircleShape)
                        .border(2.dp, Emerald500.copy(alpha = 0.8f), CircleShape)
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = Emerald500,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Call Completed",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    )
                }
                Text(
                    text = "${summary.personaName} • ${summary.scenario}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.78f)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    SummaryStatPill("Duration", formatVoiceCallDuration(summary.durationSeconds))
                    SummaryStatPill("Turns", "${summary.turnCount}")
                    SummaryStatPill("Earned", "+${summary.xpEarned} XP")
                }
                if (summary.lastCorrectionTip.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Sapphire800,
                        border = BorderStroke(1.dp, Teal400.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Takeaway: ${summary.lastCorrectionTip}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Teal400,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onCallAgain,
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Call Again")
                    }
                    Button(
                        onClick = onDone,
                        colors = ButtonDefaults.buttonColors(containerColor = Teal500, contentColor = Color.White),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("voice_call_summary_done_button")
                    ) {
                        Text("Done")
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryStatPill(label: String, value: String) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Sapphire800.copy(alpha = 0.85f)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = Teal400
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.72f)
            )
        }
    }
}
