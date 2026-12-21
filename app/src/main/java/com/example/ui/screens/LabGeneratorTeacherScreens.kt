package com.example.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.AI_COACH_STYLES
import com.example.data.curriculum.ReadingLabCatalog
import com.example.data.model.GeneratedLesson
import com.example.ui.theme.ClayButton
import com.example.ui.theme.ClayCard
import com.example.ui.theme.ClayChip
import com.example.ui.theme.ClayDialog
import com.example.ui.theme.ClayIconOrb
import com.example.ui.theme.ClayMintPastel
import com.example.ui.theme.ClayPeachPastel
import com.example.ui.theme.ClayPillBadge
import com.example.ui.theme.ClaySkyPastel
import com.example.ui.theme.Coral500
import com.example.ui.theme.Emerald500
import com.example.ui.theme.Sapphire950
import com.example.ui.theme.Teal500
import com.example.ui.viewmodel.AiTaskState
import com.example.ui.viewmodel.SpeakMateViewModel
import com.example.ui.viewmodel.UiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReadingLabScreen(
    viewModel: SpeakMateViewModel,
    modifier: Modifier = Modifier
) {
    val stories = ReadingLabCatalog.stories
    var selectedIdx by remember { mutableIntStateOf(0) }
    var speed by remember { mutableFloatStateOf(0.95f) }
    var selectedAnswer by remember { mutableIntStateOf(-1) }
    var checkedQuiz by remember { mutableStateOf(false) }

    val isSpeaking by viewModel.voiceEngine.isSpeaking.collectAsStateWithLifecycle()
    val lookupState by viewModel.wordLookupState.collectAsStateWithLifecycle()

    val story = stories[selectedIdx]

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("Reading & Listening Lab", style = MaterialTheme.typography.headlineMedium)
            Text(
                "Listen with adjustable TTS speed and tap any word for an instant English + বাংলা translation.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(stories.size) { idx ->
                    val s = stories[idx]
                    ClayChip(
                        label = "${s.cefrLevel}: ${s.title}",
                        selected = selectedIdx == idx,
                        onClick = {
                            selectedIdx = idx
                            selectedAnswer = -1
                            checkedQuiz = false
                            viewModel.voiceEngine.stopSpeaking()
                        }
                    )
                }
            }
        }

        // Audio Narration Controls
        item {
            ClayCard(
                containerColor = ClayMintPastel,
                cornerRadius = 26.dp,
                shadowElevation = 10.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(story.title, style = MaterialTheme.typography.titleLarge, color = Sapphire950)
                            Text("${story.category} • ${story.cefrLevel} • ${story.estimatedMinutes} min read", style = MaterialTheme.typography.labelMedium, color = Sapphire950)
                        }
                        Button(onClick = {
                            if (isSpeaking) {
                                viewModel.voiceEngine.stopSpeaking()
                            } else {
                                viewModel.voiceEngine.setSpeechRate(speed)
                                viewModel.voiceEngine.speak(story.paragraphs.joinToString(" "), "story_${story.id}")
                            }
                        }) {
                            Icon(if (isSpeaking) Icons.Default.Stop else Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(if (isSpeaking) "Stop" else "Listen")
                        }
                    }
                    Text("Narration Speed: ${String.format("%.2fx", speed)}", style = MaterialTheme.typography.labelMedium, color = Sapphire950)
                    Slider(
                        value = speed,
                        onValueChange = {
                            speed = it
                            viewModel.voiceEngine.setSpeechRate(it)
                        },
                        valueRange = 0.65f..1.4f
                    )
                }
            }
        }

        // Interactive Word-by-Word Tap-to-Translate Story
        items(story.paragraphs.size) { pIdx ->
            val paragraph = story.paragraphs[pIdx]
            ClayCard(Modifier.fillMaxWidth(), cornerRadius = 24.dp, shadowElevation = 9.dp) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(paragraph, style = MaterialTheme.typography.bodyLarge)
                    Text("Tap a word to translate & save:", style = MaterialTheme.typography.labelMedium, color = Teal500)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        paragraph.split(Regex("\\s+")).forEach { rawWord ->
                            val clean = rawWord.trim(',', '.', '!', '?', '"', '\'', ':', ';')
                            if (clean.length >= 3) {
                                val highlightedBn = story.highlightedWords[clean.lowercase()]
                                Surface(
                                    color = if (highlightedBn != null) Coral500.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.clickable {
                                        if (highlightedBn != null) {
                                            viewModel.voiceEngine.speak(clean, "rd_$clean")
                                            viewModel.lookupWordQuick(clean, paragraph)
                                        } else {
                                            viewModel.lookupWordQuick(clean, paragraph)
                                        }
                                    }
                                ) {
                                    Text(
                                        text = rawWord,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (highlightedBn != null) FontWeight.Bold else FontWeight.Normal,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Comprehension Question
        val q = story.questions.firstOrNull()
        if (q != null) {
            item {
                ClayCard(Modifier.fillMaxWidth(), cornerRadius = 24.dp, shadowElevation = 9.dp) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Comprehension Check", style = MaterialTheme.typography.titleMedium)
                        Text(q.question, style = MaterialTheme.typography.bodyLarge)
                        q.options.forEachIndexed { idx, opt ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedAnswer = idx
                                        checkedQuiz = false
                                    }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(selected = selectedAnswer == idx, onClick = {
                                    selectedAnswer = idx
                                    checkedQuiz = false
                                })
                                Text(opt, style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                        Button(
                            onClick = {
                                checkedQuiz = true
                                val score = if (selectedAnswer == q.correctIndex) 1 else 0
                                viewModel.submitAssessmentResult("READING", "Reading Lab: ${story.title}", score, 1, 60)
                            },
                            enabled = selectedAnswer != -1
                        ) {
                            Text("Check & Save Progress")
                        }
                        if (checkedQuiz) {
                            val ok = selectedAnswer == q.correctIndex
                            Text(
                                if (ok) "Correct! ${q.explanation}" else "Review: ${q.explanation}",
                                color = if (ok) Emerald500 else MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    }

    if (lookupState !is AiTaskState.Idle) {
        val wordTitle = (lookupState as? AiTaskState.Success)?.data?.first ?: "Word Lookup"
        ClayDialog(
            onDismissRequest = { viewModel.clearWordLookup() },
            title = wordTitle,
            confirmButton = {
                val successData = (lookupState as? AiTaskState.Success)?.data
                if (successData != null) {
                    ClayButton(
                        text = "Save Word",
                        icon = Icons.Default.BookmarkAdd,
                        height = 44.dp,
                        onClick = {
                            viewModel.saveWordToWordbook(
                                word = successData.first,
                                bengali = story.highlightedWords[successData.first.lowercase()] ?: "সংরক্ষিত শব্দ",
                                englishDef = successData.second,
                                example = story.title,
                                category = story.category,
                                cefr = story.cefrLevel,
                                favorite = true
                            )
                            viewModel.clearWordLookup()
                        }
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.clearWordLookup() }) { Text("Close") }
            }
        ) {
            when (val s = lookupState) {
                is AiTaskState.Loading -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("Translating...")
                }
                is AiTaskState.Success -> {
                    val bnHint = story.highlightedWords[s.data.first.lowercase()]
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (bnHint != null) {
                            Text("বাংলা: $bnHint", style = MaterialTheme.typography.titleMedium, color = Teal500)
                        }
                        Text(s.data.second, style = MaterialTheme.typography.bodyLarge)
                    }
                }
                is AiTaskState.Error -> Text(s.message, color = MaterialTheme.colorScheme.error)
                else -> {}
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiLessonGeneratorScreen(
    viewModel: SpeakMateViewModel,
    modifier: Modifier = Modifier
) {
    val genState by viewModel.lessonGenState.collectAsStateWithLifecycle()
    val savedLessonsState by viewModel.generatedLessonsState.collectAsStateWithLifecycle()
    val savedLessons = (savedLessonsState as? UiState.Success<List<GeneratedLesson>>)?.data.orEmpty()

    var cefrLevel by remember { mutableStateOf("B1") }
    var goal by remember { mutableStateOf("Fluent Speaking") }
    var topic by remember { mutableStateOf("Ordering politely and making small talk at an international cafe") }
    var duration by remember { mutableIntStateOf(15) }

    val levels = listOf("A1", "A2", "B1", "B2", "C1", "C2")
    val durations = listOf(10, 15, 25)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("AI Lesson Generator", style = MaterialTheme.typography.headlineMedium)
            Text(
                "Generate custom English lessons tailored to your CEFR level, learning goal, and topic using Gemini AI.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        item {
            ClayCard(Modifier.fillMaxWidth(), cornerRadius = 24.dp, shadowElevation = 9.dp) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("CEFR Level", style = MaterialTheme.typography.titleMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        levels.forEach { lvl ->
                            ClayChip(
                                label = lvl,
                                selected = cefrLevel == lvl,
                                onClick = { cefrLevel = lvl }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = goal,
                        onValueChange = { goal = it },
                        label = { Text("Learning Goal") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = topic,
                        onValueChange = { topic = it },
                        label = { Text("Lesson Topic") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("lesson_gen_topic_input")
                    )
                    Text("Duration", style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        durations.forEach { d ->
                            ClayChip(
                                label = "$d min",
                                selected = duration == d,
                                onClick = { duration = d }
                            )
                        }
                    }
                    Button(
                        onClick = { viewModel.generatePersonalizedLesson(cefrLevel, goal, topic, duration) },
                        enabled = topic.isNotBlank() && genState !is AiTaskState.Loading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("generate_lesson_button")
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Generate Lesson with Gemini")
                    }
                }
            }
        }

        when (val s = genState) {
            is AiTaskState.Loading -> {
                item {
                    ClayCard(Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(12.dp))
                            Text("Crafting structured lesson with Bengali notes & exercises...")
                        }
                    }
                }
            }
            is AiTaskState.Error -> {
                item {
                    ClayCard(containerColor = ClayPeachPastel) {
                        Text(s.message, color = Sapphire950, modifier = Modifier.padding(16.dp))
                    }
                }
            }
            is AiTaskState.Success -> {
                val payload = s.data
                item {
                    ClayCard(
                        containerColor = ClayMintPastel,
                        cornerRadius = 26.dp,
                        shadowElevation = 10.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(payload.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Text(payload.introduction, style = MaterialTheme.typography.bodyLarge)
                            Text("Grammar Summary", style = MaterialTheme.typography.titleMedium)
                            Text(payload.grammarSummary, style = MaterialTheme.typography.bodyMedium)
                            if (payload.vocabulary.isNotEmpty()) {
                                Text("Vocabulary", style = MaterialTheme.typography.titleMedium)
                                payload.vocabulary.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
                            }
                            if (payload.dialogueLines.isNotEmpty()) {
                                Text("Dialogue", style = MaterialTheme.typography.titleMedium)
                                payload.dialogueLines.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
                            }
                            if (payload.exercises.isNotEmpty()) {
                                Text("Exercises", style = MaterialTheme.typography.titleMedium)
                                payload.exercises.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
                            }
                            Text("Speaking Task: ${payload.speakingTask}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Button(
                                onClick = { viewModel.saveGeneratedLesson(cefrLevel, goal, topic, duration, payload) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Save to My Generated Library")
                            }
                        }
                    }
                }
            }
            else -> {}
        }

        if (savedLessons.isNotEmpty()) {
            item {
                Text("Saved AI Lessons (${savedLessons.size})", style = MaterialTheme.typography.titleMedium)
            }
            items(savedLessons, key = { it.id }) { gl ->
                ClayCard(Modifier.fillMaxWidth(), cornerRadius = 22.dp, shadowElevation = 8.dp) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(gl.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            Text(gl.cefrLevel, color = Teal500, style = MaterialTheme.typography.labelLarge)
                        }
                        Text(gl.introduction, style = MaterialTheme.typography.bodyMedium)
                        Text("Speaking Task: ${gl.speakingTask}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (!gl.completed) {
                            OutlinedButton(onClick = { viewModel.markGeneratedLessonDone(gl.id) }) {
                                Text("Mark Completed (+40 XP)")
                            }
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Emerald500, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Completed", color = Emerald500)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiTeacherScreen(
    viewModel: SpeakMateViewModel,
    modifier: Modifier = Modifier
) {
    val teacherState by viewModel.teacherState.collectAsStateWithLifecycle()
    val prefs by viewModel.localPrefs.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.voiceEngine.isSpeaking.collectAsStateWithLifecycle()
    val isSynthesizingVoice by viewModel.voiceEngine.isSynthesizingAiVoice.collectAsStateWithLifecycle()
    val activeUtteranceId by viewModel.voiceEngine.activeUtteranceId.collectAsStateWithLifecycle()
    var question by remember { mutableStateOf("") }

    val quickPrompts = listOf(
        "Explain Present Perfect vs Past Simple with Bengali examples",
        "Translate 'আমি আগামীকাল অফিসে একটু দেরিতে আসব' to natural English",
        "Give 5 polite ways to disagree in a business meeting",
        "How do I stop saying 'um' and 'uh' when speaking?"
    )

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ClayIconOrb(icon = Icons.Default.Psychology, contentDescription = null, accentColor = Teal500, size = 48.dp)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("AI English Teacher", style = MaterialTheme.typography.headlineMedium)
                    Text("Ask grammar, translation (বাংলা ↔ English), or speaking questions.", style = MaterialTheme.typography.bodyMedium)
                }
            }
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ClayChip(
                    label = if (prefs.fastAiMode) "Ultra-Fast AI" else "Deep AI",
                    selected = prefs.fastAiMode,
                    onClick = { viewModel.setFastAiMode(!prefs.fastAiMode) },
                    icon = if (prefs.fastAiMode) Icons.Default.Bolt else Icons.Default.Psychology
                )
                ClayChip(
                    label = if (prefs.aiVoiceReplyEnabled) "Auto AI Voice: ${prefs.aiVoicePersona}" else "Auto AI Voice: Off",
                    selected = prefs.aiVoiceReplyEnabled,
                    onClick = { viewModel.toggleAutoSpeakTutor(!prefs.aiVoiceReplyEnabled) },
                    icon = if (prefs.aiVoiceReplyEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff
                )
                val currentStyleIdx = AI_COACH_STYLES.indexOfFirst { it.first == prefs.aiCoachStyle }.coerceAtLeast(0)
                val (_, styleLabel) = AI_COACH_STYLES[currentStyleIdx]
                ClayChip(
                    label = styleLabel,
                    selected = true,
                    onClick = {
                        val next = AI_COACH_STYLES[(currentStyleIdx + 1) % AI_COACH_STYLES.size].first
                        viewModel.setAiCoachStyle(next)
                    },
                    icon = Icons.Default.Psychology
                )
            }
        }

        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                quickPrompts.forEach { prompt ->
                    ClayPillBadge(
                        text = prompt.take(42) + if (prompt.length > 42) "..." else "",
                        accentColor = Teal500,
                        onClick = {
                            question = prompt
                            viewModel.askAiTeacher(prompt, isGrammarAssistant = false)
                        }
                    )
                }
            }
        }

        item {
            OutlinedTextField(
                value = question,
                onValueChange = { question = it },
                label = { Text("Ask your English teacher anything...") },
                minLines = 3,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ai_teacher_input")
            )
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = { viewModel.askAiTeacher(question, isGrammarAssistant = false) },
                enabled = question.isNotBlank() && teacherState !is AiTaskState.Loading,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("ai_teacher_ask_button")
            ) {
                Icon(Icons.Default.Bolt, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Ask AI Teacher")
            }
        }

        when (val s = teacherState) {
            is AiTaskState.Loading -> {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(if (prefs.fastAiMode) "Ultra-fast AI replying..." else "Preparing detailed explanation...")
                    }
                }
            }
            is AiTaskState.Streaming -> {
                item {
                    ClayCard(containerColor = ClaySkyPastel, cornerRadius = 24.dp, shadowElevation = 9.dp, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Streaming Live...", style = MaterialTheme.typography.labelMedium, color = Teal500)
                            Text(s.partialText, style = MaterialTheme.typography.bodyLarge, color = Sapphire950)
                        }
                    }
                }
            }
            is AiTaskState.Success -> {
                val isPlayingTeacher = isSpeaking && activeUtteranceId == "teacher_ans"
                item {
                    ClayCard(
                        containerColor = MaterialTheme.colorScheme.surface,
                        cornerRadius = 26.dp,
                        shadowElevation = 10.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Teacher's Answer", style = MaterialTheme.typography.titleMedium, color = Teal500)
                                OutlinedButton(
                                    onClick = {
                                        if (isPlayingTeacher || isSynthesizingVoice) {
                                            viewModel.voiceEngine.stopSpeaking()
                                        } else {
                                            viewModel.speakWithAiVoice(s.data, "teacher_ans", forceSpeak = true)
                                        }
                                    }
                                ) {
                                    when {
                                        isSynthesizingVoice -> {
                                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                            Spacer(Modifier.width(6.dp))
                                            Text("Generating Voice...")
                                        }
                                        isPlayingTeacher -> {
                                            Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp), tint = Coral500)
                                            Spacer(Modifier.width(6.dp))
                                            Text("Stop Voice")
                                        }
                                        else -> {
                                            Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp), tint = Teal500)
                                            Spacer(Modifier.width(6.dp))
                                            Text("AI Voice Reply")
                                        }
                                    }
                                }
                            }
                            Text(s.data, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
            is AiTaskState.Error -> {
                item {
                    ClayCard(containerColor = ClayPeachPastel, cornerRadius = 22.dp, shadowElevation = 8.dp) {
                        Text(s.message, color = Sapphire950, modifier = Modifier.padding(14.dp))
                    }
                }
            }
            else -> {}
        }
    }
}
