package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.DownloadForOffline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.AppLanguage
import com.example.core.CompactLearningLanguageRow
import com.example.core.LearningLanguage
import com.example.data.curriculum.BengaliLearningCatalog
import com.example.data.curriculum.CourseCatalog
import com.example.data.curriculum.CurriculumLesson
import com.example.data.curriculum.HindiLearningCatalog
import com.example.data.model.CustomLesson
import com.example.data.model.LessonProgress
import com.example.data.model.UserProfile
import com.example.ui.theme.ClayCard
import com.example.ui.theme.ClayChip
import com.example.ui.theme.ClayLavenderPastel
import com.example.ui.theme.ClayMintPastel
import com.example.ui.theme.ClayPillBadge
import com.example.ui.theme.ClaySkyPastel
import com.example.ui.theme.Coral500
import com.example.ui.theme.Emerald500
import com.example.ui.theme.Sapphire950
import com.example.ui.theme.Teal500
import com.example.ui.viewmodel.SpeakMateViewModel
import com.example.ui.viewmodel.UiState

@Composable
fun CourseScreen(
    viewModel: SpeakMateViewModel,
    onOpenLesson: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val progressState by viewModel.lessonProgressState.collectAsStateWithLifecycle()
    val offlineIds by viewModel.offlineLessonIds.collectAsStateWithLifecycle()
    val customLessonsState by viewModel.customLessonsState.collectAsStateWithLifecycle()
    val profileState by viewModel.profileState.collectAsStateWithLifecycle()

    val profile = (profileState as? UiState.Success<UserProfile?>)?.data
    val isPremium = profile?.premiumActive == true
    val progressList = (progressState as? UiState.Success<List<LessonProgress>>)?.data.orEmpty()
    val completedIds = progressList.filter { it.completed }.map { it.lessonId }.toSet()
    val scoreMap = progressList.associate { it.lessonId to it.score }

    var selectedCategory by remember { mutableStateOf("All") }
    var showOfflineOnly by remember { mutableStateOf(false) }

    val prefs by viewModel.localPrefs.collectAsStateWithLifecycle()
    val learningLanguage = LearningLanguage.fromCode(prefs.learningLanguage)
    val sourceLessons = when (learningLanguage) {
        LearningLanguage.HINDI -> HindiLearningCatalog.lessons
        LearningLanguage.BENGALI -> BengaliLearningCatalog.lessons
        LearningLanguage.ENGLISH -> CourseCatalog.allLessons
    }
    val sourceCategories = when (learningLanguage) {
        LearningLanguage.HINDI -> HindiLearningCatalog.categories
        LearningLanguage.BENGALI -> BengaliLearningCatalog.categories
        LearningLanguage.ENGLISH -> CourseCatalog.categories
    }
    val totalCoreLessons = sourceLessons.size
    val completedCoreCount = sourceLessons.count { it.id in completedIds }

    val customPublished = (customLessonsState as? UiState.Success<List<CustomLesson>>)?.data
        .orEmpty()
        .filter { it.published }

    val filteredLessons = remember(selectedCategory, showOfflineOnly, offlineIds, learningLanguage) {
        sourceLessons.filter { lesson ->
            val catMatch = selectedCategory == "All" || lesson.category == selectedCategory
            val offlineMatch = !showOfflineOnly || lesson.id in offlineIds
            catMatch && offlineMatch
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            CompactLearningLanguageRow(
                selectedLearningLanguage = learningLanguage,
                onSelectLearningLanguage = { lang ->
                    viewModel.setLearningLanguage(lang)
                    selectedCategory = "All"
                }
            )
            Spacer(Modifier.height(8.dp))
            Text(
                when (learningLanguage) {
                    LearningLanguage.HINDI -> "Complete Hindi Course ($totalCoreLessons Lessons)"
                    LearningLanguage.BENGALI -> "Complete Bengali Course ($totalCoreLessons Lessons)"
                    LearningLanguage.ENGLISH -> "Complete English Course (120 Lessons)"
                },
                style = MaterialTheme.typography.headlineMedium
            )
            Spacer(Modifier.height(4.dp))
            Text(
                when (learningLanguage) {
                    LearningLanguage.HINDI -> "A1 to C1 Hindi curriculum (Devanagari + Roman) with explanations in your chosen app language."
                    LearningLanguage.BENGALI -> "A1 to C1 Bengali curriculum (বাংলা + Roman) with explanations in your chosen app language."
                    LearningLanguage.ENGLISH -> "A1 to C2 structured curriculum with progressive unlocking and offline study downloads."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { (completedCoreCount.toFloat() / totalCoreLessons.coerceAtLeast(1)).coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "$completedCoreCount of $totalCoreLessons core lessons completed • ${offlineIds.size} saved offline",
                style = MaterialTheme.typography.labelMedium,
                color = Teal500
            )
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    ClayChip(
                        label = "Offline (${offlineIds.size})",
                        selected = showOfflineOnly,
                        onClick = { showOfflineOnly = !showOfflineOnly }
                    )
                }
                item {
                    ClayChip(
                        label = "All ($totalCoreLessons)",
                        selected = selectedCategory == "All",
                        onClick = { selectedCategory = "All" }
                    )
                }
                items(sourceCategories) { cat ->
                    ClayChip(
                        label = cat,
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat }
                    )
                }
            }
        }

        if (customPublished.isNotEmpty() && !showOfflineOnly && selectedCategory == "All") {
            item {
                Text("Instructor Picks & New Lessons", style = MaterialTheme.typography.titleMedium)
            }
            items(customPublished, key = { "custom_${it.id}" }) { custom ->
                ClayCard(
                    containerColor = ClayLavenderPastel,
                    cornerRadius = 24.dp,
                    shadowElevation = 9.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("${custom.category} • ${custom.cefrLevel}", style = MaterialTheme.typography.labelMedium, color = Teal500)
                        Text(custom.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Sapphire950)
                        Text(custom.introduction, style = MaterialTheme.typography.bodyMedium, color = Sapphire950)
                        Text(custom.explanation, style = MaterialTheme.typography.bodyMedium, color = Sapphire950)
                        custom.examples.forEach { ex ->
                            Text("• $ex", style = MaterialTheme.typography.bodyMedium, color = Sapphire950)
                        }
                    }
                }
            }
        }

        if (filteredLessons.isEmpty()) {
            item {
                ClayCard(Modifier.fillMaxWidth()) {
                    Text(
                        "No lessons match this filter yet. Download lessons to access them offline.",
                        modifier = Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        } else {
            items(filteredLessons, key = { it.id }) { lesson ->
                val isCompleted = lesson.id in completedIds
                val unlocked = if (learningLanguage != LearningLanguage.ENGLISH) true else CourseCatalog.isLessonUnlocked(lesson, completedIds, isPremium)
                val isDownloaded = lesson.id in offlineIds
                val bestScore = scoreMap[lesson.id]

                LessonListCard(
                    lesson = lesson,
                    unlocked = unlocked,
                    completed = isCompleted,
                    downloaded = isDownloaded,
                    score = bestScore,
                    onOpen = { if (unlocked) onOpenLesson(lesson.id) },
                    onToggleDownload = { viewModel.toggleOfflineDownload(lesson, isDownloaded) }
                )
            }
        }
    }
}

@Composable
private fun LessonListCard(
    lesson: CurriculumLesson,
    unlocked: Boolean,
    completed: Boolean,
    downloaded: Boolean,
    score: Long?,
    onOpen: () -> Unit,
    onToggleDownload: () -> Unit
) {
    ClayCard(
        cornerRadius = 24.dp,
        shadowElevation = if (unlocked) 9.dp else 4.dp,
        containerColor = if (unlocked) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f),
        onClick = if (unlocked) onOpen else null,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("lesson_card_${lesson.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ClayPillBadge(
                        text = lesson.cefrLevel,
                        accentColor = Teal500
                    )
                    Text(
                        "${lesson.category} • #${lesson.indexInCategory}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(lesson.title, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(2.dp))
                Text(
                    if (unlocked) {
                        if (completed && score != null) "Completed • Best score: $score%"
                        else "${lesson.durationMinutes} min • Tap to study"
                    } else {
                        "Complete Lesson #${lesson.indexInCategory - 1} in ${lesson.category} to unlock"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (completed) Emerald500 else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            IconButton(
                onClick = onToggleDownload,
                modifier = Modifier.testTag("download_lesson_${lesson.id}")
            ) {
                Icon(
                    imageVector = if (downloaded) Icons.Default.DownloadDone else Icons.Default.DownloadForOffline,
                    contentDescription = if (downloaded) "Remove offline download" else "Download for offline",
                    tint = if (downloaded) Teal500 else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (completed) {
                Icon(Icons.Default.CheckCircle, contentDescription = "Completed", tint = Emerald500)
            } else if (!unlocked) {
                Icon(Icons.Default.Lock, contentDescription = "Locked", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Icon(Icons.Default.PlayArrow, contentDescription = "Start Lesson", tint = Teal500)
            }
        }
    }
}

@Composable
fun LessonDetailScreen(
    lessonId: String,
    viewModel: SpeakMateViewModel,
    onCompletedBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val prefs by viewModel.localPrefs.collectAsStateWithLifecycle()
    val appLanguage = remember(prefs.appLanguage) {
        if (prefs.appLanguage.isNotBlank()) AppLanguage.fromCode(prefs.appLanguage) else viewModel.effectiveAppLanguage()
    }
    val lesson = remember(lessonId) {
        HindiLearningCatalog.lessons.firstOrNull { it.id == lessonId }
            ?: BengaliLearningCatalog.lessons.firstOrNull { it.id == lessonId }
            ?: CourseCatalog.allLessons.firstOrNull { it.id == lessonId }
            ?: CourseCatalog.allLessons.first()
    }
    val hindiNote = remember(lessonId) { HindiLearningCatalog.noteForLesson(lessonId) }
    val bengaliNote = remember(lessonId) { BengaliLearningCatalog.noteForLesson(lessonId) }
    val speechLocaleTag = when {
        hindiNote != null -> LearningLanguage.HINDI.speechLocaleTag
        bengaliNote != null -> LearningLanguage.BENGALI.speechLocaleTag
        else -> LearningLanguage.ENGLISH.speechLocaleTag
    }
    val offlineIds by viewModel.offlineLessonIds.collectAsStateWithLifecycle()
    val isDownloaded = lesson.id in offlineIds

    val isListening by viewModel.voiceEngine.isListening.collectAsStateWithLifecycle()
    val partialTranscript by viewModel.voiceEngine.partialTranscript.collectAsStateWithLifecycle()
    val finalTranscript by viewModel.voiceEngine.finalTranscript.collectAsStateWithLifecycle()

    var selectedOption by remember { mutableIntStateOf(-1) }
    var quizChecked by remember { mutableStateOf(false) }
    var speakingDone by remember { mutableStateOf(false) }

    val micLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            speakingDone = true
            viewModel.voiceEngine.startListening(continuous = false, languageTag = speechLocaleTag)
        }
    }

    val activeSpoken = finalTranscript.ifBlank { partialTranscript }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("${lesson.category} • ${lesson.cefrLevel}", style = MaterialTheme.typography.labelLarge, color = Teal500)
                    Text(lesson.title, style = MaterialTheme.typography.headlineMedium)
                }
                IconButton(onClick = { viewModel.toggleOfflineDownload(lesson, isDownloaded) }) {
                    Icon(
                        if (isDownloaded) Icons.Default.DownloadDone else Icons.Default.DownloadForOffline,
                        contentDescription = "Offline download toggle",
                        tint = Teal500
                    )
                }
            }
        }

        item {
            ClayCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Introduction & Objectives", style = MaterialTheme.typography.titleMedium)
                    Text(lesson.introduction, style = MaterialTheme.typography.bodyLarge)
                    lesson.objectives.forEach { obj ->
                        Text("✓ $obj", style = MaterialTheme.typography.bodyMedium, color = Emerald500)
                    }
                }
            }
        }

        item {
            ClayCard(
                containerColor = ClaySkyPastel,
                cornerRadius = 24.dp,
                shadowElevation = 9.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Lesson Explanation", style = MaterialTheme.typography.titleMedium, color = Sapphire950)
                    Text(
                        hindiNote?.explanationFor(appLanguage)
                            ?: bengaliNote?.explanationFor(appLanguage)
                            ?: lesson.explanation,
                        style = MaterialTheme.typography.bodyLarge,
                        color = Sapphire950
                    )
                    val pronGuide = hindiNote?.pronunciationGuide ?: bengaliNote?.pronunciationGuide
                    if (pronGuide != null) {
                        Text(
                            "Pronunciation: $pronGuide",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Teal500
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text("বাংলা নোট: ${lesson.bengaliNote}", style = MaterialTheme.typography.bodyMedium, color = Teal500)
                }
            }
        }

        item {
            ClayCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Spoken Examples (Tap to Listen)", style = MaterialTheme.typography.titleMedium)
                    lesson.examples.forEachIndexed { idx, ex ->
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(ex, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            IconButton(onClick = { viewModel.voiceEngine.speak(ex, "ex_${lesson.id}_$idx") }) {
                                Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Listen example", tint = Teal500)
                            }
                        }
                    }
                }
            }
        }

        item {
            ClayCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Key Vocabulary", style = MaterialTheme.typography.titleMedium)
                    lesson.vocabulary.forEach { v ->
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("${v.word} — ${v.bengaliMeaning}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(v.example, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Row {
                                IconButton(onClick = { viewModel.voiceEngine.speak(v.word, "v_${v.word}") }) {
                                    Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Pronounce word", tint = Teal500)
                                }
                                IconButton(
                                    onClick = {
                                        viewModel.saveWordToWordbook(
                                            word = v.word,
                                            bengali = v.bengaliMeaning,
                                            englishDef = v.example,
                                            example = v.example,
                                            category = lesson.category,
                                            cefr = lesson.cefrLevel,
                                            favorite = true
                                        )
                                    }
                                ) {
                                    Icon(Icons.Default.BookmarkAdd, contentDescription = "Save to wordbook", tint = Coral500)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Interactive Question
        val q = lesson.questions.firstOrNull()
        if (q != null) {
            item {
                ClayCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Interactive Knowledge Check", style = MaterialTheme.typography.titleMedium)
                        Text(q.question, style = MaterialTheme.typography.bodyLarge)
                        q.options.forEachIndexed { idx, opt ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        selectedOption = idx
                                        quizChecked = false
                                    }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(selected = selectedOption == idx, onClick = {
                                    selectedOption = idx
                                    quizChecked = false
                                })
                                Text(opt, style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                        OutlinedButton(
                            onClick = { quizChecked = true },
                            enabled = selectedOption != -1
                        ) {
                            Text("Check Answer")
                        }
                        if (quizChecked) {
                            val correct = selectedOption == q.correctIndex
                            Text(
                                text = if (correct) "Correct! ${q.explanation}" else "Not quite. ${q.explanation}",
                                color = if (correct) Emerald500 else MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            }
        }

        // Speaking Activity
        item {
            ClayCard(
                containerColor = ClayMintPastel,
                cornerRadius = 24.dp,
                shadowElevation = 9.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Speaking Activity", style = MaterialTheme.typography.titleMedium)
                    Text(lesson.speakingPrompt, style = MaterialTheme.typography.bodyLarge)
                    Button(
                        onClick = {
                            if (isListening) {
                                viewModel.voiceEngine.stopListening()
                            } else {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) {
                                    speakingDone = true
                                    viewModel.voiceEngine.startListening(continuous = false, languageTag = speechLocaleTag)
                                } else {
                                    micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            }
                        },
                        modifier = Modifier.testTag("lesson_speak_button")
                    ) {
                        Icon(if (isListening) Icons.Default.Stop else Icons.Default.Mic, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(if (isListening) "Stop Listening" else "Practice Speaking Aloud")
                    }
                    if (activeSpoken.isNotBlank()) {
                        Text("You said: \"$activeSpoken\"", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }

        item {
            val score = when {
                q == null -> 100
                selectedOption == q.correctIndex && speakingDone -> 100
                selectedOption == q.correctIndex -> 90
                speakingDone -> 80
                else -> 70
            }
            Button(
                onClick = {
                    viewModel.completeLesson(
                        lesson = lesson,
                        score = score,
                        feedback = if (speakingDone) "Completed quiz & speaking drill." else "Completed lesson study."
                    )
                    onCompletedBack()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("complete_lesson_button")
            ) {
                Icon(Icons.Default.CheckCircle, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Complete Lesson (+35 XP)")
            }
        }
    }
}
