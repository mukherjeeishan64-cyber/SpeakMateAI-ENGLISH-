package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.theme.Coral500
import com.example.ui.theme.Emerald500
import com.example.ui.theme.Sapphire900
import com.example.ui.theme.Teal400
import com.example.ui.theme.Teal500
import com.example.ui.viewmodel.ANIMATED_TUTOR_AVATARS
import com.example.ui.viewmodel.AnimatedTutorLanguageMode
import com.example.ui.viewmodel.AnimatedTutorMessage
import com.example.ui.viewmodel.SpeakMateViewModel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AnimatedAiTutorScreen(
    viewModel: SpeakMateViewModel,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val tutorState by viewModel.animatedTutorState.collectAsStateWithLifecycle()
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
    var showKeyboardBar by remember { mutableStateOf(false) }
    var inputText by remember { mutableStateOf("") }
    var showLanguageModal by remember { mutableStateOf(false) }
    var showAvatarTopicSheet by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission = granted
        if (granted) {
            viewModel.interruptAnimatedTutorAndListen()
        }
    }

    val closeScreen = remember(viewModel, onClose) {
        {
            viewModel.endAnimatedTutorSession()
            onClose()
        }
    }

    BackHandler {
        closeScreen()
    }

    LaunchedEffect(Unit) {
        viewModel.startAnimatedTutorSession()
    }

    DisposableEffect(Unit) {
        onDispose {
            viewModel.endAnimatedTutorSession()
        }
    }

    // Send recognized speech immediately to Gemini
    LaunchedEffect(finalTranscript, isListening, tutorState.isActive) {
        if (tutorState.isActive && finalTranscript.isNotBlank() && !isListening) {
            val spoken = finalTranscript
            viewModel.voiceEngine.clearTranscript()
            viewModel.sendAnimatedTutorMessage(spoken)
        }
    }

    // Auto-scroll chat feed cleanly as messages stream
    LaunchedEffect(tutorState.messages.size, tutorState.streamingReply, tutorState.isProcessing) {
        val total = tutorState.messages.size +
            (if (tutorState.streamingReply.isNotBlank() || tutorState.isProcessing) 1 else 0)
        if (total > 0) {
            listState.animateScrollToItem((total - 1).coerceAtLeast(0))
        }
    }

    val avatar = tutorState.selectedAvatar
    val micPulseTransition = rememberInfiniteTransition(label = "animatedTutorMic")
    val micPulseScale by micPulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 700, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "micPulse"
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color(avatar.backdropTopHex))
    ) {
        val stageHeight = (maxHeight * 0.40f).coerceIn(220.dp, 340.dp)

        Column(modifier = Modifier.fillMaxSize()) {
            // Top Dark Studio 3D Animated Avatar Stage
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(stageHeight)
                    .clickable(enabled = isSpeaking || isSynthesizingVoice) {
                        viewModel.interruptAnimatedTutorAndListen()
                    }
            ) {
                AnimatedTutorAvatarCanvas(
                    avatar = avatar,
                    isSpeaking = isSpeaking || isSynthesizingVoice,
                    isListening = isListening,
                    isThinking = tutorState.isProcessing,
                    rmsLevel = rmsLevel,
                    emotion = tutorState.currentEmotion,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("animated_tutor_avatar_canvas")
                )

                // Top Overlay HUD (X close on left, speaker & fast toggle on right)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.90f),
                        shadowElevation = 6.dp,
                        modifier = Modifier.testTag("animated_tutor_close_button")
                    ) {
                        IconButton(onClick = closeScreen) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close Animated AI Tutor",
                                tint = Color(0xFF1F2937),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(50.dp),
                            color = Color.Black.copy(alpha = 0.42f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable { viewModel.toggleAnimatedTutorSpeedMode() }
                                .testTag("animated_tutor_speed_pill")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = if (tutorState.fastMode) Icons.Default.Bolt else Icons.Default.GraphicEq,
                                    contentDescription = "Toggle AI voice mode",
                                    tint = if (tutorState.fastMode) Emerald500 else Color(0xFFC4B5FD),
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = if (tutorState.fastMode) "Instant" else "Studio",
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.42f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                            modifier = Modifier.testTag("animated_tutor_speaker_button")
                        ) {
                            IconButton(onClick = { viewModel.toggleAnimatedTutorSpeaking() }) {
                                Icon(
                                    imageVector = if (tutorState.isSpeakingEnabled) {
                                        Icons.AutoMirrored.Filled.VolumeUp
                                    } else {
                                        Icons.AutoMirrored.Filled.VolumeOff
                                    },
                                    contentDescription = if (tutorState.isSpeakingEnabled) "Mute tutor voice" else "Enable tutor voice",
                                    tint = if (tutorState.isSpeakingEnabled) Color.White else Color.White.copy(alpha = 0.55f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                // Subtle tutor name / live state pill bottom-left + Switch Avatar button bottom-right
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 32.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f, fill = false)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(50.dp),
                            color = Color.Black.copy(alpha = 0.46f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(
                                            when {
                                                isListening -> Emerald500
                                                isSpeaking || isSynthesizingVoice -> Teal400
                                                tutorState.isProcessing -> Color(0xFF818CF8)
                                                else -> Color(0xFF9CA3AF)
                                            }
                                        )
                                )
                                Text(
                                    text = when {
                                        isListening -> "${avatar.displayName} • Listening..."
                                        isSpeaking || isSynthesizingVoice -> "${avatar.displayName} • Speaking"
                                        tutorState.isProcessing -> "${avatar.displayName} • Thinking..."
                                        else -> "${avatar.displayName} • ${tutorState.topic}"
                                    },
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(50.dp),
                            color = Color.Black.copy(alpha = 0.42f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                            modifier = Modifier.testTag("animated_tutor_emotion_pill")
                        ) {
                            Text(
                                text = "${tutorState.currentEmotion.emoji} ${tutorState.currentEmotion.badgeLabel}",
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                            )
                        }
                    }

                    // Bottom-right circular Switch Tutor / Topic button (matching screenshot)
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.90f),
                        shadowElevation = 6.dp,
                        modifier = Modifier.testTag("animated_tutor_switch_button")
                    ) {
                        IconButton(onClick = { showAvatarTopicSheet = true }) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Switch animated tutor or topic",
                                tint = Color(0xFF1F2937),
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                }
            }

            // Bottom Elevated Clean White Sheet overlapping the dark stage
            Surface(
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                color = Color(0xFFF8F9FC),
                shadowElevation = 14.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .offset(y = (-20).dp)
            ) {
                // Compensate negative offset cleanly inside container
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 8.dp)
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(tutorState.messages, key = { it.id }) { msg ->
                            AnimatedTutorBubble(
                                message = msg,
                                selectedLanguage = tutorState.languageMode,
                                onReplay = { viewModel.replayAnimatedTutorText(msg.text) },
                                onSpeakBengali = { bnText -> viewModel.speakBengaliText(bnText) },
                                onSelectLanguage = { mode -> viewModel.selectAnimatedTutorLanguage(mode) },
                                onOpenMoreLanguages = { showLanguageModal = true },
                                onTapSuggestion = { suggestion -> viewModel.sendAnimatedTutorMessage(suggestion) }
                            )
                        }

                        if (tutorState.streamingReply.isNotBlank()) {
                            item(key = "anim_streaming") {
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = Color(0xFFEBEFF7),
                                    modifier = Modifier.fillMaxWidth(0.86f)
                                ) {
                                    Text(
                                        text = tutorState.streamingReply,
                                        color = Color(0xFF1F2937),
                                        style = MaterialTheme.typography.bodyLarge,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp)
                                    )
                                }
                            }
                        } else if (tutorState.isProcessing) {
                            item(key = "anim_thinking") {
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = Color(0xFFEBEFF7)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                            color = Color(0xFF4F46E5)
                                        )
                                        Text(
                                            text = "${avatar.displayName} is replying...",
                                            color = Color(0xFF4B5563),
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Live Listening / Error / Sparkle Hint Banner
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AnimatedVisibility(visible = isListening) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = Color(0xFFECFDF5),
                                border = BorderStroke(1.dp, Emerald500.copy(alpha = 0.4f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    VoiceWaveVisualizer(rmsLevel = rmsLevel, color = Emerald500)
                                    val isBnMic = tutorState.micLanguageTag.startsWith("bn", ignoreCase = true)
                                    Text(
                                        text = partialTranscript.ifBlank {
                                            if (isBnMic) "Listening (বাংলা)... বলুন" else "Listening... speak naturally"
                                        },
                                        color = Color(0xFF065F46),
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(onClick = { viewModel.voiceEngine.stopListening() }) {
                                        Text("Stop", color = Coral500)
                                    }
                                }
                            }
                        }

                        AnimatedVisibility(visible = tutorState.activeHint.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = Color(0xFFEEF2FF),
                                border = BorderStroke(1.dp, Color(0xFF6366F1).copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = tutorState.activeHint,
                                            color = Color(0xFF312E81),
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Medium,
                                            modifier = Modifier.weight(1f)
                                        )
                                        TextButton(onClick = { viewModel.dismissAnimatedTutorHint() }) {
                                            Text("Hide", fontSize = 12.sp)
                                        }
                                    }
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        tutorState.quickSuggestions.forEach { idea ->
                                            Surface(
                                                shape = RoundedCornerShape(50.dp),
                                                color = Color.White,
                                                border = BorderStroke(1.dp, Color(0xFFC7D2FE)),
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .clickable {
                                                        viewModel.sendAnimatedTutorMessage(idea)
                                                    }
                                            ) {
                                                Text(
                                                    text = idea,
                                                    color = Color(0xFF4338CA),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        val bannerError = tutorState.errorMessage ?: voiceError
                        if (!bannerError.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFFFEF2F2),
                                border = BorderStroke(1.dp, Coral500.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewModel.clearAnimatedTutorError()
                                        viewModel.voiceEngine.clearError()
                                    }
                            ) {
                                Text(
                                    text = bannerError,
                                    color = Color(0xFF991B1B),
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }

                        AnimatedVisibility(visible = showKeyboardBar) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = inputText,
                                    onValueChange = { inputText = it },
                                    placeholder = { Text("Type in English or বাংলা...") },
                                    singleLine = true,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = Color(0xFF111827),
                                        unfocusedTextColor = Color(0xFF111827),
                                        focusedBorderColor = Color(0xFF4F46E5),
                                        unfocusedBorderColor = Color(0xFFD1D5DB),
                                        focusedContainerColor = Color.White,
                                        unfocusedContainerColor = Color.White
                                    ),
                                    shape = RoundedCornerShape(24.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("animated_tutor_text_input")
                                )
                                Surface(
                                    shape = CircleShape,
                                    color = Color(0xFF4F46E5),
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("animated_tutor_send_button")
                                ) {
                                    IconButton(
                                        onClick = {
                                            val toSend = inputText.trim()
                                            if (toSend.isNotEmpty()) {
                                                inputText = ""
                                                viewModel.sendAnimatedTutorMessage(toSend)
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.Send,
                                            contentDescription = "Send reply",
                                            tint = Color.White
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Compact Mic Language Toggle (EN <-> বাংলা) right above action dock
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        val isBnMic = tutorState.micLanguageTag.startsWith("bn", ignoreCase = true)
                        Surface(
                            shape = RoundedCornerShape(50.dp),
                            color = if (isBnMic) Color(0xFFECFDF5) else Color(0xFFEAEDF3),
                            border = BorderStroke(
                                1.dp,
                                if (isBnMic) Emerald500.copy(alpha = 0.55f) else Color(0xFFD1D5DB)
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable { viewModel.toggleAnimatedTutorMicLanguage() }
                                .testTag("animated_tutor_mic_lang_pill")
                        ) {
                            Text(
                                text = if (isBnMic) "🎙️ Mic: বাংলা (Tap for EN)" else "🎙️ Mic: English (Tap for বাংলা)",
                                color = if (isBnMic) Color(0xFF065F46) else Color(0xFF374151),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            )
                        }
                    }

                    // Bottom BetterSpeak 3-Button Action Dock (Keyboard • Large Mic • Sparkle Hint)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 28.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Left: Keyboard toggle button
                        Surface(
                            shape = CircleShape,
                            color = if (showKeyboardBar) Color(0xFFE0E7FF) else Color(0xFFEAEDF3),
                            modifier = Modifier
                                .size(54.dp)
                                .testTag("animated_tutor_keyboard_button")
                        ) {
                            IconButton(onClick = { showKeyboardBar = !showKeyboardBar }) {
                                KeyboardGlyphIcon(
                                    tint = if (showKeyboardBar) Color(0xFF4338CA) else Color(0xFF6B7280)
                                )
                            }
                        }

                        // Center: Large Mic Button with live pulsing halo
                        Box(contentAlignment = Alignment.Center) {
                            if (isListening) {
                                Box(
                                    modifier = Modifier
                                        .size(76.dp)
                                        .scale(micPulseScale)
                                        .clip(CircleShape)
                                        .background(Emerald500.copy(alpha = 0.24f))
                                )
                            }
                            Surface(
                                shape = CircleShape,
                                color = when {
                                    isListening -> Emerald500
                                    isSpeaking || isSynthesizingVoice -> Color(0xFFE0E7FF)
                                    else -> Color(0xFFE5E7EB)
                                },
                                shadowElevation = if (isListening) 10.dp else 4.dp,
                                modifier = Modifier
                                    .size(70.dp)
                                    .testTag("animated_tutor_mic_button")
                            ) {
                                IconButton(
                                    onClick = {
                                        viewModel.clearAnimatedTutorError()
                                        viewModel.voiceEngine.clearError()
                                        if (isListening) {
                                            viewModel.voiceEngine.stopListening()
                                        } else if (!hasMicPermission) {
                                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        } else {
                                            viewModel.interruptAnimatedTutorAndListen()
                                        }
                                    },
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    Icon(
                                        imageVector = if (isListening) Icons.Default.Stop else Icons.Default.Mic,
                                        contentDescription = if (isListening) "Stop listening" else "Tap to speak",
                                        tint = when {
                                            isListening -> Color.White
                                            isSpeaking || isSynthesizingVoice -> Color(0xFF4338CA)
                                            else -> Color(0xFF4B5563)
                                        },
                                        modifier = Modifier.size(30.dp)
                                    )
                                }
                            }
                        }

                        // Right: Sparkle / Hint Button
                        Surface(
                            shape = CircleShape,
                            color = if (tutorState.activeHint.isNotBlank()) Color(0xFFE0E7FF) else Color(0xFFEAEDF3),
                            modifier = Modifier
                                .size(54.dp)
                                .testTag("animated_tutor_hint_button")
                        ) {
                            IconButton(
                                onClick = {
                                    if (tutorState.activeHint.isNotBlank()) {
                                        viewModel.dismissAnimatedTutorHint()
                                    } else {
                                        viewModel.requestAnimatedTutorHint()
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = "Get speaking hint",
                                    tint = if (tutorState.activeHint.isNotBlank()) Color(0xFF4338CA) else Color(0xFF6B7280),
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showLanguageModal) {
        ModalBottomSheet(onDismissRequest = { showLanguageModal = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Choose Support Language",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Learn English-to-English or with quick explanations in your native language.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                AnimatedTutorLanguageMode.entries.forEach { mode ->
                    val selected = tutorState.languageMode == mode
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = if (selected) Color(0xFFEEF2FF) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        border = BorderStroke(
                            1.dp,
                            if (selected) Color(0xFF4F46E5) else Color.Transparent
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                showLanguageModal = false
                                viewModel.selectAnimatedTutorLanguage(mode)
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(mode.flagEmoji, fontSize = 20.sp)
                                Column {
                                    Text(mode.chipLabel, fontWeight = FontWeight.Bold)
                                    Text(
                                        mode.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = "Selected",
                                    tint = Color(0xFF4F46E5)
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
            }
        }
    }

    if (showAvatarTopicSheet) {
        val topics = listOf(
            "Daily conversation",
            "Job interviews",
            "Travel & airports",
            "Making friends",
            "Business English",
            "Restaurant & cafe"
        )
        ModalBottomSheet(onDismissRequest = { showAvatarTopicSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Switch Animated AI Tutor",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ANIMATED_TUTOR_AVATARS.forEach { candidate ->
                        val selected = candidate.id == avatar.id
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = if (selected) Color(0xFFEEF2FF) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            border = BorderStroke(1.dp, if (selected) Color(0xFF4F46E5) else Color.Transparent),
                            modifier = Modifier
                                .widthIn(min = 148.dp)
                                .clickable {
                                    viewModel.selectAnimatedTutorAvatar(candidate)
                                    showAvatarTopicSheet = false
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(Color(candidate.hairPrimaryHex))
                                        .border(2.dp, Color(candidate.outfitAccentHex), CircleShape)
                                )
                                Column {
                                    Text(candidate.displayName, fontWeight = FontWeight.Bold)
                                    Text(
                                        candidate.roleTitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                Text(
                    text = "Practice Topic",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    topics.forEach { t ->
                        val selected = t == tutorState.topic
                        Surface(
                            shape = RoundedCornerShape(50.dp),
                            color = if (selected) Sapphire900 else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable {
                                    viewModel.selectAnimatedTutorTopic(t)
                                    showAvatarTopicSheet = false
                                }
                        ) {
                            Text(
                                text = t,
                                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AnimatedTutorBubble(
    message: AnimatedTutorMessage,
    selectedLanguage: AnimatedTutorLanguageMode?,
    onReplay: () -> Unit,
    onSpeakBengali: (String) -> Unit,
    onSelectLanguage: (AnimatedTutorLanguageMode) -> Unit,
    onOpenMoreLanguages: () -> Unit,
    onTapSuggestion: (String) -> Unit
) {
    val isUser = message.fromUser
    val userBubbleGradient = remember {
        Brush.linearGradient(
            colors = listOf(Color(0xFF4F46E5), Color(0xFF0D9488))
        )
    }
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = if (isUser) Color.Transparent else Color(0xFFEBEFF7),
            modifier = Modifier
                .widthIn(max = 310.dp)
                .then(
                    if (isUser) {
                        Modifier
                            .clip(RoundedCornerShape(18.dp))
                            .background(userBubbleGradient)
                    } else {
                        Modifier
                    }
                )
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = if (!isUser && !message.showLanguageChoices && message.id != "anim_welcome_1") {
                            "${message.emotion.emoji} ${message.text}"
                        } else {
                            message.text
                        },
                        color = if (isUser) Color.White else Color(0xFF1F2937),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (!isUser && message.text.length > 10) {
                        IconButton(
                            onClick = onReplay,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = "Replay message aloud",
                                tint = Teal500,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                // Inline BetterSpeak-style language picker chips on the welcome prompt
                if (message.showLanguageChoices) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            AnimatedTutorLanguageMode.ENGLISH_ONLY,
                            AnimatedTutorLanguageMode.BENGALI_BRIDGE,
                            AnimatedTutorLanguageMode.LEARN_BENGALI,
                            AnimatedTutorLanguageMode.LEARN_HINDI
                        ).forEach { mode ->
                            val picked = selectedLanguage == mode
                            Surface(
                                shape = RoundedCornerShape(50.dp),
                                color = if (picked) Color(0xFFE0E7FF) else Color.White,
                                border = BorderStroke(
                                    1.dp,
                                    if (picked) Color(0xFF4F46E5) else Color(0xFFDDE2EC)
                                ),
                                shadowElevation = 1.dp,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clickable { onSelectLanguage(mode) }
                                    .testTag("animated_tutor_lang_${mode.name.lowercase()}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Text(mode.flagEmoji, fontSize = 14.sp)
                                    Text(
                                        text = mode.chipLabel,
                                        color = Color(0xFF1F2937),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(50.dp),
                            color = Color.Transparent,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable(onClick = onOpenMoreLanguages)
                                .testTag("animated_tutor_lang_more")
                        ) {
                            Text(
                                text = "More ⌄",
                                color = Color(0xFF374151),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }
        }

        if (!isUser && (message.correctionTip.isNotBlank() || message.nativeTip.isNotBlank())) {
            Spacer(Modifier.height(4.dp))
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFFECFDF5),
                border = BorderStroke(1.dp, Emerald500.copy(alpha = 0.25f)),
                modifier = Modifier.widthIn(max = 304.dp)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (message.correctionTip.isNotBlank()) {
                        Text(
                            text = message.correctionTip,
                            color = Color(0xFF065F46),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    if (message.nativeTip.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = message.nativeTip,
                                color = Color(0xFF374151),
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                shape = RoundedCornerShape(50.dp),
                                color = Color.White,
                                border = BorderStroke(1.dp, Teal500.copy(alpha = 0.35f)),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clickable { onSpeakBengali(message.nativeTip) }
                                    .testTag("animated_tutor_hear_bengali_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                        contentDescription = "Hear Bengali reply aloud",
                                        tint = Teal500,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "শুনুন",
                                        color = Teal500,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (!isUser && message.suggestedReplies.isNotEmpty() && !message.showLanguageChoices) {
            Spacer(Modifier.height(4.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.widthIn(max = 310.dp)
            ) {
                message.suggestedReplies.forEach { reply ->
                    Surface(
                        shape = RoundedCornerShape(50.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, Color(0xFFE5E7EB)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable { onTapSuggestion(reply) }
                    ) {
                        Text(
                            text = reply,
                            color = Color(0xFF4338CA),
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun KeyboardGlyphIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(22.dp)) {
        val w = size.width
        val h = size.height
        val stroke = 1.8.dp.toPx()
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.08f, h * 0.22f),
            size = Size(w * 0.84f, h * 0.56f),
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
            style = Stroke(width = stroke)
        )
        // Top key row
        for (i in 0..3) {
            drawRect(
                color = tint,
                topLeft = Offset(w * (0.20f + i * 0.17f), h * 0.36f),
                size = Size(w * 0.09f, h * 0.09f)
            )
        }
        // Spacebar row
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.28f, h * 0.56f),
            size = Size(w * 0.44f, h * 0.09f),
            cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx())
        )
    }
}
