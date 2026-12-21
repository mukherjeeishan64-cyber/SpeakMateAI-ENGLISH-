package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Leaderboard
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.curriculum.AssessmentSet
import com.example.data.curriculum.AssessmentsCatalog
import com.example.data.model.AppConfig
import com.example.data.model.FluencyReport
import com.example.data.model.LeaderboardEntry
import com.example.data.model.LessonProgress
import com.example.data.model.TestResult
import com.example.data.model.UserProfile
import com.example.ui.theme.ClayCard
import com.example.ui.theme.ClayIconOrb
import com.example.ui.theme.ClayMintPastel
import com.example.ui.theme.ClayPeachPastel
import com.example.ui.theme.ClayPillBadge
import com.example.ui.theme.Coral500
import com.example.ui.theme.Emerald500
import com.example.ui.theme.Gold500
import com.example.ui.theme.Sapphire950
import com.example.ui.theme.Teal500
import com.example.ui.viewmodel.SpeakMateViewModel
import com.example.ui.viewmodel.UiState
import kotlinx.coroutines.delay

@Composable
fun AssessmentsScreen(
    viewModel: SpeakMateViewModel,
    onLaunchFluencyXRay: () -> Unit,
    modifier: Modifier = Modifier
) {
    val resultsState by viewModel.testResultsState.collectAsStateWithLifecycle()
    val pastResults = (resultsState as? UiState.Success<List<TestResult>>)?.data.orEmpty()

    var activeTest by remember { mutableStateOf<AssessmentSet?>(null) }
    var qIndex by remember { mutableIntStateOf(0) }
    var selectedOpt by remember { mutableIntStateOf(-1) }
    var correctCount by remember { mutableIntStateOf(0) }
    var elapsedSeconds by remember { mutableIntStateOf(0) }
    var finishedSummary by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(activeTest, finishedSummary) {
        if (activeTest != null && finishedSummary == null) {
            while (true) {
                delay(1000L)
                elapsedSeconds++
            }
        }
    }

    val currentTest = activeTest
    if (currentTest == null) {
        LazyColumn(
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text("Tests & Assessments", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "Diagnose your CEFR level, practice listening & reading, and track weekly progress.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            item {
                ClayCard(
                    containerColor = ClayMintPastel,
                    cornerRadius = 26.dp,
                    shadowElevation = 11.dp,
                    onClick = onLaunchFluencyXRay,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("SPEAKING ASSESSMENT", style = MaterialTheme.typography.labelMedium, color = Coral500)
                            Text("60-Second Fluency X-Ray", style = MaterialTheme.typography.titleLarge, color = Sapphire950)
                            Text("Real-time speech capture & structured fluency scorecard.", style = MaterialTheme.typography.bodyMedium, color = Sapphire950)
                        }
                        ClayIconOrb(icon = Icons.Default.PlayArrow, contentDescription = "Open Fluency X-Ray", accentColor = Teal500, size = 44.dp)
                    }
                }
            }

            items(AssessmentsCatalog.allAssessments, key = { it.id }) { test ->
                ClayCard(
                    cornerRadius = 24.dp,
                    shadowElevation = 9.dp,
                    onClick = {
                        activeTest = test
                        qIndex = 0
                        selectedOpt = -1
                        correctCount = 0
                        elapsedSeconds = 0
                        finishedSummary = null
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("assessment_card_${test.id}")
                ) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ClayIconOrb(icon = Icons.Default.Quiz, contentDescription = null, accentColor = Teal500, size = 42.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(test.title, style = MaterialTheme.typography.titleMedium)
                            Text(test.subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("${test.cefrRange} • ${test.questions.size} questions", style = MaterialTheme.typography.labelMedium, color = Teal500)
                        }
                        Icon(Icons.Default.PlayArrow, contentDescription = "Start Test")
                    }
                }
            }

            if (pastResults.isNotEmpty()) {
                item {
                    Text("Assessment History", style = MaterialTheme.typography.titleMedium)
                }
                items(pastResults, key = { it.id }) { res ->
                    ClayCard(
                        containerColor = MaterialTheme.colorScheme.surface,
                        cornerRadius = 22.dp,
                        shadowElevation = 7.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(res.title, style = MaterialTheme.typography.titleMedium)
                                Text(res.summary, style = MaterialTheme.typography.bodyMedium)
                            }
                            ClayPillBadge(text = "${res.score}%", accentColor = Teal500)
                        }
                    }
                }
            }
        }
    } else {
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(currentTest.title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Timer, contentDescription = null, tint = Coral500, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("${elapsedSeconds}s", style = MaterialTheme.typography.labelLarge)
                }
            }

            val summary = finishedSummary
            if (summary == null) {
                if (!currentTest.listeningPassage.isNullOrBlank()) {
                    ClayCard(
                        containerColor = ClayMintPastel,
                        cornerRadius = 22.dp,
                        shadowElevation = 8.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (currentTest.testType == "LISTENING") {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("Audio Passage", style = MaterialTheme.typography.titleMedium, color = Sapphire950, modifier = Modifier.weight(1f))
                                    Button(onClick = { viewModel.voiceEngine.speak(currentTest.listeningPassage, currentTest.id) }) {
                                        Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null)
                                        Spacer(Modifier.width(6.dp))
                                        Text("Play Audio")
                                    }
                                }
                            } else {
                                Text(currentTest.listeningPassage, style = MaterialTheme.typography.bodyMedium, color = Sapphire950)
                            }
                        }
                    }
                }

                val q = currentTest.questions[qIndex]
                Text("Question ${qIndex + 1} of ${currentTest.questions.size}", style = MaterialTheme.typography.labelLarge, color = Teal500)
                ClayCard(Modifier.fillMaxWidth(), cornerRadius = 24.dp, shadowElevation = 9.dp) {
                    Column(Modifier.padding(16.dp)) {
                        Text(q.question, style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(10.dp))
                        q.options.forEachIndexed { idx, opt ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedOpt = idx }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(selected = selectedOpt == idx, onClick = { selectedOpt = idx })
                                Text(opt, style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(
                        onClick = {
                            viewModel.voiceEngine.stopSpeaking()
                            activeTest = null
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Exit Test")
                    }
                    Button(
                        onClick = {
                            val nextCorrect = if (selectedOpt == q.correctIndex) correctCount + 1 else correctCount
                            correctCount = nextCorrect
                            selectedOpt = -1
                            if (qIndex + 1 < currentTest.questions.size) {
                                qIndex++
                            } else {
                                viewModel.voiceEngine.stopSpeaking()
                                val total = currentTest.questions.size
                                val pct = ((nextCorrect * 100f) / total).toInt()
                                viewModel.submitAssessmentResult(
                                    testType = currentTest.testType,
                                    title = currentTest.title,
                                    correct = nextCorrect,
                                    total = total,
                                    timeTakenSeconds = elapsedSeconds
                                )
                                finishedSummary = "Completed ${currentTest.title}: $nextCorrect/$total ($pct%) in ${elapsedSeconds}s."
                            }
                        },
                        enabled = selectedOpt != -1,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (qIndex + 1 < currentTest.questions.size) "Next" else "Submit")
                    }
                }
            } else {
                ClayCard(
                    containerColor = ClayMintPastel,
                    cornerRadius = 26.dp,
                    shadowElevation = 10.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Assessment Saved!", style = MaterialTheme.typography.headlineMedium, color = Emerald500)
                        Text(summary, style = MaterialTheme.typography.bodyLarge)
                        Button(onClick = { activeTest = null }, modifier = Modifier.fillMaxWidth()) {
                            Text("Back to Assessments")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ProgressGamificationScreen(
    viewModel: SpeakMateViewModel,
    modifier: Modifier = Modifier
) {
    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val lessonProgressState by viewModel.lessonProgressState.collectAsStateWithLifecycle()
    val reportsState by viewModel.fluencyReportsState.collectAsStateWithLifecycle()
    val leaderboardState by viewModel.leaderboardState.collectAsStateWithLifecycle()
    val appConfigState by viewModel.appConfigState.collectAsStateWithLifecycle()

    val profile = (profileState as? UiState.Success<UserProfile?>)?.data ?: UserProfile()
    val completedLessons = (lessonProgressState as? UiState.Success<List<LessonProgress>>)?.data.orEmpty().count { it.completed }
    val reports = (reportsState as? UiState.Success<List<FluencyReport>>)?.data.orEmpty()
    val leaders = (leaderboardState as? UiState.Success<List<LeaderboardEntry>>)?.data.orEmpty()
    val leaderboardEnabled = (appConfigState as? UiState.Success<AppConfig?>)?.data?.leaderboardEnabled ?: true

    val levelNumber = (profile.xp / 250L) + 1L
    val levelProgress = (profile.xp % 250L) / 250f

    val badges = listOf(
        Triple("First Voice", "Complete an AI speaking turn", profile.xp >= 15L),
        Triple("Streak Keeper", "Maintain a 3+ day streak", profile.streakDays >= 3L),
        Triple("Course Explorer", "Finish 5+ lessons", completedLessons >= 5),
        Triple("X-Ray Analyst", "Complete a 60s Fluency X-Ray", reports.isNotEmpty()),
        Triple("Scholar 500", "Earn 500+ XP", profile.xp >= 500L)
    )

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text("Progress & Achievements", style = MaterialTheme.typography.headlineMedium)
        }

        // Level & XP Summary
        item {
            ClayCard(
                containerColor = ClayMintPastel,
                cornerRadius = 28.dp,
                shadowElevation = 11.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text("Level $levelNumber • CEFR ${profile.cefrLevel}", style = MaterialTheme.typography.titleLarge, color = Sapphire950)
                            Text("${profile.xp} Total XP", style = MaterialTheme.typography.bodyLarge, color = Teal500)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.LocalFireDepartment, contentDescription = null, tint = Coral500)
                                Text("${profile.streakDays}d", fontWeight = FontWeight.Bold, color = Sapphire950)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Bolt, contentDescription = null, tint = Gold500)
                                Text("${profile.speakingMinutes}m", fontWeight = FontWeight.Bold, color = Sapphire950)
                            }
                        }
                    }
                    LinearProgressIndicator(
                        progress = { levelProgress.coerceIn(0.05f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(CircleShape)
                    )
                    Text("${250L - (profile.xp % 250L)} XP until Level ${levelNumber + 1}", style = MaterialTheme.typography.labelMedium, color = Sapphire950)
                }
            }
        }

        // Weekly Activity Compose Canvas Chart
        item {
            ClayCard(Modifier.fillMaxWidth(), cornerRadius = 24.dp, shadowElevation = 9.dp) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Learning Activity Snapshot", style = MaterialTheme.typography.titleMedium)
                    val values = listOf(
                        (profile.lessonsCompletedCount.toFloat() * 15f).coerceIn(12f, 100f),
                        (profile.speakingMinutes.toFloat() * 8f).coerceIn(10f, 100f),
                        (reports.size.toFloat() * 25f).coerceIn(10f, 100f),
                        (profile.streakDays.toFloat() * 18f).coerceIn(15f, 100f),
                        ((profile.xp % 300L).toFloat() / 3f).coerceIn(18f, 100f)
                    )
                    val labels = listOf("Lessons", "Speak", "X-Ray", "Streak", "XP Pace")
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                    ) {
                        val barSlot = size.width / values.size
                        val barW = barSlot * 0.48f
                        values.forEachIndexed { idx, pct ->
                            val barH = (pct / 100f) * (size.height - 16f)
                            val x = idx * barSlot + (barSlot - barW) / 2f
                            val y = size.height - barH
                            drawRoundRect(
                                color = if (idx % 2 == 0) Teal500 else Coral500,
                                topLeft = Offset(x, y),
                                size = Size(barW, barH),
                                cornerRadius = CornerRadius(12f, 12f)
                            )
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                        labels.forEach { Text(it, style = MaterialTheme.typography.labelMedium) }
                    }
                }
            }
        }

        // Badges
        item {
            Text("Badges & Milestones", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                badges.forEach { (title, desc, unlocked) ->
                    ClayCard(
                        containerColor = if (unlocked) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        cornerRadius = 22.dp,
                        shadowElevation = if (unlocked) 8.dp else 4.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ClayIconOrb(
                                icon = Icons.Default.EmojiEvents,
                                contentDescription = null,
                                accentColor = if (unlocked) Gold500 else Color(0xFF94A3B8),
                                size = 42.dp
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(title, style = MaterialTheme.typography.titleMedium)
                                Text(desc, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(
                                if (unlocked) "Unlocked" else "Locked",
                                color = if (unlocked) Emerald500 else MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }
        }

        // Opt-In Leaderboard
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Leaderboard, contentDescription = null, tint = Teal500)
                Spacer(Modifier.width(8.dp))
                Text("Community Leaderboard (Opt-In)", style = MaterialTheme.typography.titleMedium)
            }
            if (!leaderboardEnabled) {
                Spacer(Modifier.height(8.dp))
                ClayCard(
                    containerColor = ClayPeachPastel,
                    cornerRadius = 22.dp,
                    shadowElevation = 7.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Public leaderboard is currently paused by the administrator.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Sapphire950,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            } else if (!profile.leaderboardOptIn) {
                Spacer(Modifier.height(6.dp))
                OutlinedButton(onClick = { viewModel.updateSettingsProfile(leaderboardOptIn = true) }) {
                    Text("Join Public Leaderboard")
                }
            }
        }

        if (leaderboardEnabled) {
            items(leaders.take(15), key = { it.id.ifBlank { it.userId } }) { entry ->
                ClayCard(Modifier.fillMaxWidth(), cornerRadius = 22.dp, shadowElevation = 7.dp) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(entry.username, style = MaterialTheme.typography.titleMedium)
                            Text("CEFR ${entry.cefrLevel} • ${entry.streakDays}d streak", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        ClayPillBadge(text = "${entry.xp} XP", accentColor = Teal500)
                    }
                }
            }
        }
    }
}
