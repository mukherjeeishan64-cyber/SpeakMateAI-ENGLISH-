package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.AI_COACH_STYLES
import com.example.ai.GEMINI_AI_VOICE_PERSONAS
import com.example.data.model.TutorSession
import com.example.ui.theme.ClayCard
import com.example.ui.theme.ClayChip
import com.example.ui.theme.ClayMintPastel
import com.example.ui.theme.ClayPillBadge
import com.example.ui.theme.ClayPeachPastel
import com.example.ui.theme.ClaySkyPastel
import com.example.ui.theme.Coral500
import com.example.ui.theme.Emerald500
import com.example.ui.theme.Sapphire900
import com.example.ui.theme.Sapphire950
import com.example.ui.theme.Teal500
import com.example.ui.theme.claySurface
import com.example.ui.viewmodel.AiTaskState
import com.example.ui.viewmodel.SpeakMateViewModel
import com.example.ui.viewmodel.TutorMessage
import com.example.ui.viewmodel.UiState

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TutorScreen(
    viewModel: SpeakMateViewModel,
    onStartVoiceCall: () -> Unit = {},
    onStartAnimatedTutor: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val messages by viewModel.tutorMessages.collectAsStateWithLifecycle()
    val tutorState by viewModel.tutorState.collectAsStateWithLifecycle()
    val scenario by viewModel.tutorScenario.collectAsStateWithLifecycle()
    val difficulty by viewModel.tutorDifficulty.collectAsStateWithLifecycle()
    val autoSpeak by viewModel.autoSpeakTutor.collectAsStateWithLifecycle()
    val sessionsState by viewModel.tutorSessionsState.collectAsStateWithLifecycle()

    val isListening by viewModel.voiceEngine.isListening.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.voiceEngine.isSpeaking.collectAsStateWithLifecycle()
    val isSynthesizingVoice by viewModel.voiceEngine.isSynthesizingAiVoice.collectAsStateWithLifecycle()
    val activeUtteranceId by viewModel.voiceEngine.activeUtteranceId.collectAsStateWithLifecycle()
    val rmsLevel by viewModel.voiceEngine.rmsLevel.collectAsStateWithLifecycle()
    val partialTranscript by viewModel.voiceEngine.partialTranscript.collectAsStateWithLifecycle()
    val finalTranscript by viewModel.voiceEngine.finalTranscript.collectAsStateWithLifecycle()
    val voiceError by viewModel.voiceEngine.voiceError.collectAsStateWithLifecycle()
    val voices by viewModel.voiceEngine.availableVoices.collectAsStateWithLifecycle()
    val prefs by viewModel.localPrefs.collectAsStateWithLifecycle()

    var inputText by remember { mutableStateOf("") }
    var showVoiceSettings by remember { mutableStateOf(false) }
    var showHistorySheet by remember { mutableStateOf(false) }
    var speedSlider by remember(prefs.speechSpeed) { mutableFloatStateOf(prefs.speechSpeed) }

    val listState = rememberLazyListState()

    val scenarios = listOf(
        "Daily life", "School conversations", "Shopping", "Travelling",
        "Restaurants", "Making friends", "Job interviews", "Public speaking",
        "Business English", "General communication"
    )
    val difficulties = listOf("BEGINNER" to "Beginner", "INTERMEDIATE" to "Intermediate", "ADVANCED" to "Advanced")

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.voiceEngine.startListening(
                continuous = false,
                languageTag = viewModel.effectiveLearningLanguage().speechLocaleTag
            )
        }
    }

    LaunchedEffect(finalTranscript) {
        if (finalTranscript.isNotBlank() && !isListening) {
            inputText = finalTranscript
            viewModel.sendTutorMessage(finalTranscript)
            viewModel.voiceEngine.clearTranscript()
            inputText = ""
        }
    }

    LaunchedEffect(messages.size, tutorState is AiTaskState.Streaming) {
        if (messages.isNotEmpty()) {
            val extra = if (tutorState is AiTaskState.Streaming || tutorState is AiTaskState.Loading) 1 else 0
            listState.animateScrollToItem((messages.lastIndex + extra).coerceAtLeast(0))
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Sculpted 3D Clay Header Bar
        ClayCard(
            containerColor = MaterialTheme.colorScheme.surface,
            cornerRadius = 26.dp,
            shadowElevation = 9.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        val activeLearnLang = com.example.core.LearningLanguage.fromCode(prefs.learningLanguage)
                        Text(
                            when (activeLearnLang) {
                                com.example.core.LearningLanguage.HINDI -> "AI हिन्दी Tutor"
                                com.example.core.LearningLanguage.BENGALI -> "AI বাংলা Tutor"
                                com.example.core.LearningLanguage.ENGLISH -> "AI Speaking Tutor"
                            },
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            "${activeLearnLang.flagEmoji} ${activeLearnLang.nativeLabel} • $scenario • $difficulty",
                            style = MaterialTheme.typography.labelMedium,
                            color = Teal500
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ClayPillBadge(
                            text = "Call",
                            accentColor = Teal500,
                            icon = Icons.Default.Call,
                            containerColor = ClayMintPastel,
                            onClick = onStartVoiceCall,
                            modifier = Modifier
                                .padding(end = 4.dp)
                                .testTag("launch_voice_call_button")
                        )
                        IconButton(onClick = { showHistorySheet = true }) {
                            Icon(Icons.Default.History, contentDescription = "Conversation History")
                        }
                        IconButton(onClick = { showVoiceSettings = true }) {
                            Icon(Icons.Default.Tune, contentDescription = "AI Speed & Voice Settings")
                        }
                    }
                }

                // Quick Learning Mode + Speed + AI Voice Reply Controls
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(com.example.core.LearningLanguage.entries) { learnLang ->
                        ClayChip(
                            label = "Learn ${learnLang.flagEmoji} ${learnLang.nativeLabel}",
                            selected = com.example.core.LearningLanguage.fromCode(prefs.learningLanguage) == learnLang,
                            onClick = { viewModel.setLearningLanguage(learnLang) },
                            modifier = Modifier.testTag("tutor_learn_${learnLang.code}_chip")
                        )
                    }
                    item {
                        ClayChip(
                            label = "3D Tutor",
                            selected = true,
                            onClick = onStartAnimatedTutor,
                            icon = Icons.Default.AutoAwesome,
                            modifier = Modifier.testTag("launch_animated_tutor_chip")
                        )
                    }
                    item {
                        ClayChip(
                            label = if (prefs.fastAiMode) "Ultra-Fast AI" else "Deep AI",
                            selected = prefs.fastAiMode,
                            onClick = { viewModel.setFastAiMode(!prefs.fastAiMode) },
                            icon = if (prefs.fastAiMode) Icons.Default.Bolt else Icons.Default.Psychology,
                            modifier = Modifier.testTag("tutor_fast_mode_chip")
                        )
                    }
                    item {
                        val engineLabel = if (prefs.aiVoiceMode == "GEMINI_AI") prefs.aiVoicePersona else "Fast TTS"
                        ClayChip(
                            label = if (autoSpeak) "AI Voice: $engineLabel" else "AI Voice: Off",
                            selected = autoSpeak,
                            onClick = { viewModel.toggleAutoSpeakTutor(!autoSpeak) },
                            icon = if (autoSpeak) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                            modifier = Modifier.testTag("tutor_ai_voice_chip")
                        )
                    }
                    item {
                        val currentStyleIdx = AI_COACH_STYLES.indexOfFirst { it.first == prefs.aiCoachStyle }.coerceAtLeast(0)
                        val (_, styleLabel) = AI_COACH_STYLES[currentStyleIdx]
                        ClayChip(
                            label = styleLabel,
                            selected = true,
                            onClick = {
                                val next = AI_COACH_STYLES[(currentStyleIdx + 1) % AI_COACH_STYLES.size].first
                                viewModel.setAiCoachStyle(next)
                            },
                            icon = Icons.Default.Psychology,
                            modifier = Modifier.testTag("tutor_coach_style_chip")
                        )
                    }
                    items(scenarios) { sc ->
                        ClayChip(
                            label = sc,
                            selected = scenario == sc,
                            onClick = { viewModel.selectTutorConfig(sc, difficulty) }
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    difficulties.forEach { (code, label) ->
                        ClayChip(
                            label = label,
                            selected = difficulty == code,
                            onClick = { viewModel.selectTutorConfig(scenario, code) }
                        )
                    }
                }
            }
        }

        // Chat Transcript
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(messages, key = { it.id }) { msg ->
                val isPlayingThis = isSpeaking && activeUtteranceId == msg.id
                TutorMessageBubble(
                    message = msg,
                    isPlayingThis = isPlayingThis,
                    onReplayAudio = { text ->
                        if (isPlayingThis) {
                            viewModel.voiceEngine.stopSpeaking()
                        } else {
                            viewModel.speakWithAiVoice(text, msg.id, forceSpeak = true)
                        }
                    },
                    onRepeatSentence = { corrected ->
                        inputText = corrected
                        viewModel.speakWithAiVoice("Repeat after me: $corrected", "rep_${msg.id}", forceSpeak = true)
                    },
                    onSpeakBengali = { bn -> viewModel.speakBengaliText(bn) },
                    onSuggestedReply = { reply -> viewModel.sendTutorMessage(reply) }
                )
            }

            when (val st = tutorState) {
                is AiTaskState.Loading -> {
                    item(key = "tutor_loading") {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(10.dp))
                            Text(
                                if (prefs.fastAiMode) "Ultra-fast AI replying..." else "Deep AI analyzing...",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
                is AiTaskState.Streaming -> {
                    item(key = "tutor_streaming") {
                        ClayCard(
                            containerColor = ClaySkyPastel,
                            cornerRadius = 24.dp,
                            shadowElevation = 9.dp,
                            modifier = Modifier.fillMaxWidth(0.96f)
                        ) {
                            Column(Modifier.padding(14.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Bolt, contentDescription = null, tint = Teal500, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        "Live AI Reply...",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Teal500,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = st.partialText,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = Sapphire950
                                )
                            }
                        }
                    }
                }
                else -> {}
            }

            val err = (tutorState as? AiTaskState.Error)?.message ?: voiceError
            if (err != null) {
                item {
                    ClayCard(
                        containerColor = ClayPeachPastel,
                        cornerRadius = 22.dp,
                        shadowElevation = 7.dp
                    ) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(err, color = Sapphire950, modifier = Modifier.weight(1f))
                            TextButton(onClick = { viewModel.voiceEngine.clearError() }) { Text("Dismiss") }
                        }
                    }
                }
            }
        }

        // Live Voice Listening / AI Voice Reply Banner
        if (isListening || isSpeaking || isSynthesizingVoice) {
            Surface(
                color = if (isListening) Coral500.copy(alpha = 0.12f) else Teal500.copy(alpha = 0.12f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    when {
                        isListening -> {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                VoiceWaveVisualizer(rmsLevel = rmsLevel, color = Coral500)
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    partialTranscript.ifBlank { "Listening... speak naturally in English" },
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 2
                                )
                            }
                            TextButton(onClick = { viewModel.voiceEngine.stopListening() }) {
                                Text("Stop")
                            }
                        }
                        isSynthesizingVoice -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Teal500)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "Generating ${prefs.aiVoicePersona} AI voice...",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Teal500
                                )
                            }
                            TextButton(onClick = { viewModel.voiceEngine.stopSpeaking() }) {
                                Text("Cancel")
                            }
                        }
                        else -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.RecordVoiceOver, contentDescription = null, tint = Teal500)
                                Spacer(Modifier.width(8.dp))
                                Text("AI Voice speaking...", style = MaterialTheme.typography.labelLarge, color = Teal500)
                            }
                            TextButton(onClick = { viewModel.voiceEngine.stopSpeaking() }) {
                                Text("Stop Voice")
                            }
                        }
                    }
                }
            }
        }

        // Sculpted Clay Composer + Native Mic FAB
        ClayCard(
            containerColor = MaterialTheme.colorScheme.surface,
            cornerRadius = 28.dp,
            shadowElevation = 10.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = { Text("Speak or type in English / বাংলা...") },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tutor_text_input"),
                    maxLines = 3,
                    shape = RoundedCornerShape(22.dp)
                )
                Spacer(Modifier.width(8.dp))
                if (inputText.isNotBlank()) {
                    IconButton(
                        onClick = {
                            val toSend = inputText
                            inputText = ""
                            viewModel.sendTutorMessage(toSend)
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Teal500)
                            .testTag("tutor_send_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = Color.White)
                    }
                } else {
                    FloatingActionButton(
                        onClick = {
                            if (isListening) {
                                viewModel.voiceEngine.stopListening()
                            } else {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) {
                                    viewModel.voiceEngine.startListening(
                                        continuous = false,
                                        languageTag = viewModel.effectiveLearningLanguage().speechLocaleTag
                                    )
                                } else {
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            }
                        },
                        containerColor = if (isListening) Coral500 else Teal500,
                        contentColor = Color.White,
                        modifier = Modifier.testTag("tutor_mic_button")
                    ) {
                        Icon(
                            if (isListening) Icons.Default.Stop else Icons.Default.Mic,
                            contentDescription = if (isListening) "Stop recording" else "Start voice input"
                        )
                    }
                }
            }
        }
    }

    if (showVoiceSettings) {
        ModalBottomSheet(onDismissRequest = { showVoiceSettings = false }) {
            Column(
                Modifier
                    .padding(horizontal = 20.dp, vertical = 12.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text("Fast AI & Voice Reply Controls", style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(12.dp))

                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Ultra-Fast AI Replies", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Stream responses instantly with Gemini 3.5 Flash-Lite",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = prefs.fastAiMode,
                        onCheckedChange = { viewModel.setFastAiMode(it) }
                    )
                }

                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Auto AI Voice Reply", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Automatically speak AI responses aloud",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = autoSpeak, onCheckedChange = { viewModel.toggleAutoSpeakTutor(it) })
                }

                Spacer(Modifier.height(14.dp))
                Text("AI Coaching Training Mode", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AI_COACH_STYLES.forEach { (id, label) ->
                        ClayChip(
                            label = label,
                            selected = prefs.aiCoachStyle == id,
                            onClick = { viewModel.setAiCoachStyle(id) }
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Startup & UI Sound Effects", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Play welcome chime on app launch and transitions",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = prefs.startupSoundEnabled,
                        onCheckedChange = { viewModel.setStartupSoundEnabled(it) }
                    )
                }

                Spacer(Modifier.height(14.dp))
                Text("AI Voice Engine", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ClayChip(
                        label = "Natural Gemini AI Voice",
                        selected = prefs.aiVoiceMode == "GEMINI_AI",
                        onClick = { viewModel.setAiVoiceConfig(mode = "GEMINI_AI") },
                        icon = Icons.Default.GraphicEq
                    )
                    ClayChip(
                        label = "Instant Device TTS",
                        selected = prefs.aiVoiceMode == "DEVICE_FAST",
                        onClick = { viewModel.setAiVoiceConfig(mode = "DEVICE_FAST") },
                        icon = Icons.Default.Bolt
                    )
                }

                if (prefs.aiVoiceMode == "GEMINI_AI") {
                    Spacer(Modifier.height(12.dp))
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Gemini AI Voice Persona", style = MaterialTheme.typography.titleMedium)
                        TextButton(onClick = {
                            viewModel.speakWithAiVoice(
                                "Hi! I am ${prefs.aiVoicePersona}, your SpeakMate AI English coach.",
                                "preview_${prefs.aiVoicePersona}",
                                forceSpeak = true
                            )
                        }) {
                            Text("Preview Voice")
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        GEMINI_AI_VOICE_PERSONAS.forEach { (id, label) ->
                            ClayChip(
                                label = label,
                                selected = prefs.aiVoicePersona == id,
                                onClick = { viewModel.setAiVoiceConfig(persona = id) }
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                Text("Speaking Speed: ${String.format("%.2fx", speedSlider)}", style = MaterialTheme.typography.titleMedium)
                Slider(
                    value = speedSlider,
                    onValueChange = { speedSlider = it },
                    onValueChangeFinished = {
                        viewModel.updateVoicePreferences(prefs.preferredVoiceName, speedSlider)
                    },
                    valueRange = 0.6f..1.5f
                )

                Spacer(Modifier.height(10.dp))
                Text("Device Fallback Voices", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                if (voices.isEmpty()) {
                    Text("Using default system English TTS voice.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        voices.take(8).forEach { voice ->
                            ClayChip(
                                label = voice.displayLabel,
                                selected = prefs.preferredVoiceName == voice.name,
                                onClick = { viewModel.updateVoicePreferences(voice.name, speedSlider) }
                            )
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (showHistorySheet) {
        ModalBottomSheet(onDismissRequest = { showHistorySheet = false }) {
            Column(Modifier.padding(20.dp)) {
                Text("Saved Conversation History", style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(12.dp))
                val sessions = (sessionsState as? UiState.Success<List<TutorSession>>)?.data.orEmpty()
                if (sessions.isEmpty()) {
                    Text("Your tutor conversations will appear here automatically.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.height(320.dp)
                    ) {
                        items(sessions) { session ->
                            ClayCard(
                                containerColor = ClayMintPastel,
                                cornerRadius = 20.dp,
                                shadowElevation = 7.dp,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(Modifier.padding(14.dp)) {
                                    Text(session.title, style = MaterialTheme.typography.titleMedium)
                                    Text("${session.messageCount} turns", style = MaterialTheme.typography.labelMedium, color = Teal500)
                                    Spacer(Modifier.height(4.dp))
                                    Text(session.transcriptSummary, style = MaterialTheme.typography.bodyMedium, maxLines = 4)
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TutorMessageBubble(
    message: TutorMessage,
    isPlayingThis: Boolean,
    onReplayAudio: (String) -> Unit,
    onRepeatSentence: (String) -> Unit,
    onSpeakBengali: (String) -> Unit,
    onSuggestedReply: (String) -> Unit
) {
    val align = if (message.fromUser) Alignment.End else Alignment.Start
    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = align) {
        ClayCard(
            containerColor = if (message.fromUser) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
            cornerRadius = 24.dp,
            shadowElevation = 9.dp,
            modifier = Modifier.fillMaxWidth(if (message.fromUser) 0.84f else 0.96f)
        ) {
            Column(Modifier.padding(14.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = message.text,
                        color = if (message.fromUser) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f)
                    )
                    if (!message.fromUser) {
                        IconButton(
                            onClick = { onReplayAudio(message.text) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                if (isPlayingThis) Icons.Default.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = if (isPlayingThis) "Stop AI voice" else "Play AI voice reply",
                                tint = if (isPlayingThis) Coral500 else Teal500
                            )
                        }
                    }
                }

                val details = message.replyDetails
                if (details != null && !message.fromUser) {
                    if (details.hasMistake && details.correctedSentence.isNotBlank()) {
                        Spacer(Modifier.height(10.dp))
                        ClayCard(
                            containerColor = ClayMintPastel,
                            cornerRadius = 18.dp,
                            shadowElevation = 5.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Grammar & Phrasing Coach", style = MaterialTheme.typography.labelLarge, color = Coral500)
                                if (details.intendedSentence.isNotBlank()) {
                                    Text("Intended: ${details.intendedSentence}", style = MaterialTheme.typography.bodyMedium)
                                }
                                if (details.originalSentence.isNotBlank()) {
                                    Text("You said: \"${details.originalSentence}\"", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                                }
                                Text("Corrected: \"${details.correctedSentence}\"", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = Emerald500)
                                if (details.mistakeExplanation.isNotBlank()) {
                                    Text("Why: ${details.mistakeExplanation}", style = MaterialTheme.typography.bodyMedium)
                                }
                                if (details.bengaliExplanation.isNotBlank()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            "বাংলা ব্যাখ্যা: ${details.bengaliExplanation}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(50.dp),
                                            color = MaterialTheme.colorScheme.surface,
                                            border = BorderStroke(1.dp, Teal500.copy(alpha = 0.4f)),
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .clickable { onSpeakBengali(details.bengaliExplanation) }
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                                    contentDescription = "Hear Bengali explanation aloud",
                                                    tint = Teal500,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Text("শুনুন", style = MaterialTheme.typography.labelSmall, color = Teal500)
                                            }
                                        }
                                    }
                                }
                                if (details.naturalAlternative.isNotBlank()) {
                                    Text("Natural Alternative: \"${details.naturalAlternative}\"", style = MaterialTheme.typography.bodyMedium)
                                }
                                OutlinedButton(
                                    onClick = { onRepeatSentence(details.repeatPrompt.ifBlank { details.correctedSentence }) },
                                    modifier = Modifier.padding(top = 6.dp)
                                ) {
                                    Text("Repeat Corrected Sentence")
                                }
                            }
                        }
                    } else if (details.bengaliExplanation.isNotBlank() || details.naturalAlternative.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        if (details.naturalAlternative.isNotBlank()) {
                            Text("Natural phrasing: ${details.naturalAlternative}", style = MaterialTheme.typography.bodyMedium, color = Emerald500)
                        }
                        if (details.bengaliExplanation.isNotBlank()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    "বাংলা সহায়তা: ${details.bengaliExplanation}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.weight(1f)
                                )
                                Surface(
                                    shape = RoundedCornerShape(50.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, Teal500.copy(alpha = 0.4f)),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clickable { onSpeakBengali(details.bengaliExplanation) }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                            contentDescription = "Hear Bengali support aloud",
                                            tint = Teal500,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text("শুনুন", style = MaterialTheme.typography.labelSmall, color = Teal500)
                                    }
                                }
                            }
                        }
                    }

                    if (details.suggestedReplies.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Text("Suggested Replies:", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            details.suggestedReplies.forEach { suggestion ->
                                ClayPillBadge(
                                    text = suggestion,
                                    accentColor = Teal500,
                                    onClick = { onSuggestedReply(suggestion) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun VoiceWaveVisualizer(
    rmsLevel: Float,
    color: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(width = 64.dp, height = 28.dp)) {
        val barCount = 7
        val barWidth = size.width / (barCount * 2f)
        for (i in 0 until barCount) {
            val weight = when (i) {
                3 -> 1.0f
                2, 4 -> 0.8f
                1, 5 -> 0.55f
                else -> 0.35f
            }
            val barH = (size.height * (0.25f + 0.75f * rmsLevel * weight)).coerceIn(4f, size.height)
            val x = i * barWidth * 2f + barWidth * 0.5f
            val y = (size.height - barH) / 2f
            drawRoundRect(
                color = color,
                topLeft = Offset(x, y),
                size = Size(barWidth, barH),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}
