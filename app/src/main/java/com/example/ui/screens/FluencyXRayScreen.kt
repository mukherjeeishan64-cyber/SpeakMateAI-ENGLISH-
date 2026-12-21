package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.FluencyReport
import com.example.ui.theme.ClayCard
import com.example.ui.theme.ClayChip
import com.example.ui.theme.ClayMintPastel
import com.example.ui.theme.ClayPeachPastel
import com.example.ui.theme.ClayPillBadge
import com.example.ui.theme.Coral500
import com.example.ui.theme.Emerald500
import com.example.ui.theme.Gold500
import com.example.ui.theme.Sapphire950
import com.example.ui.theme.Teal500
import com.example.ui.viewmodel.AiTaskState
import com.example.ui.viewmodel.SpeakMateViewModel
import com.example.ui.viewmodel.UiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FluencyXRayScreen(
    viewModel: SpeakMateViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val xRay by viewModel.xRayState.collectAsStateWithLifecycle()
    val reportsState by viewModel.fluencyReportsState.collectAsStateWithLifecycle()
    val rmsLevel by viewModel.voiceEngine.rmsLevel.collectAsStateWithLifecycle()

    val topics = listOf(
        "Describe a memorable journey or achievement and why it mattered to you.",
        "Explain your career goals for the next 3 years.",
        "Talk about how technology is changing education in your city.",
        "Describe your favorite book or movie and what you learned from it."
    )

    val micLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) viewModel.startFluencyXRay()
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text("60-Second Fluency X-Ray", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(4.dp))
            Text(
                "Speak continuously for up to 60 seconds. SpeakMate measures real speaking pace (WPM), filler words, grammar, vocabulary, and confidence.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        item {
            Text("Select Speaking Topic", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                topics.forEachIndexed { idx, t ->
                    ClayChip(
                        label = "Topic ${idx + 1}",
                        selected = xRay.topic == t,
                        onClick = { if (!xRay.isRunning) viewModel.setXRayTopic(t) }
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            ClayCard(
                containerColor = ClayMintPastel,
                cornerRadius = 22.dp,
                shadowElevation = 9.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = xRay.topic,
                    style = MaterialTheme.typography.titleMedium,
                    color = Sapphire950,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }

        // Timer Ring & Live Telemetry
        item {
            ClayCard(
                cornerRadius = 30.dp,
                shadowElevation = 12.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(152.dp)) {
                        val progress = xRay.remainingSeconds / 60f
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawArc(
                                color = Color.Gray.copy(alpha = 0.2f),
                                startAngle = -90f,
                                sweepAngle = 360f,
                                useCenter = false,
                                style = Stroke(width = 14.dp.toPx(), cap = StrokeCap.Round)
                            )
                            drawArc(
                                color = if (xRay.isRunning) Coral500 else Teal500,
                                startAngle = -90f,
                                sweepAngle = 360f * progress,
                                useCenter = false,
                                style = Stroke(width = 14.dp.toPx(), cap = StrokeCap.Round)
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                "${xRay.remainingSeconds}s",
                                style = MaterialTheme.typography.displayLarge,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                if (xRay.isRunning) "Recording" else "Ready",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    if (xRay.isRunning) {
                        VoiceWaveVisualizer(rmsLevel = rmsLevel, color = Coral500)
                        Spacer(Modifier.height(10.dp))
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        TelemetryStat("Words", "${xRay.wordCount}")
                        TelemetryStat("Pace", "${xRay.estimatedWpm} WPM")
                        TelemetryStat("Fillers", "${xRay.fillerCount}")
                    }

                    if (xRay.liveTranscript.isNotBlank()) {
                        Spacer(Modifier.height(12.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = xRay.liveTranscript,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    Spacer(Modifier.height(16.dp))
                    if (!xRay.isRunning) {
                        Button(
                            onClick = {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) viewModel.startFluencyXRay()
                                else micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("start_xray_button")
                        ) {
                            Icon(Icons.Default.Mic, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Start 60-Second X-Ray")
                        }
                    } else {
                        Button(
                            onClick = { viewModel.stopFluencyXRayEarly() },
                            colors = ButtonDefaults.buttonColors(containerColor = Coral500),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("stop_xray_button")
                        ) {
                            Icon(Icons.Default.Stop, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Finish & Analyze Now")
                        }
                    }
                }
            }
        }

        when (val eval = xRay.evaluationState) {
            is AiTaskState.Loading -> {
                item {
                    ClayCard(Modifier.fillMaxWidth()) {
                        Row(
                            Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp))
                            Spacer(Modifier.width(12.dp))
                            Text("Generating your Gemini Fluency X-Ray report...")
                        }
                    }
                }
            }
            is AiTaskState.Error -> {
                item {
                    ClayCard(containerColor = ClayPeachPastel) {
                        Column(Modifier.padding(16.dp)) {
                            Text(eval.message, color = Sapphire950)
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(onClick = { viewModel.analyzeManualOrCapturedXRay() }) {
                                Text("Retry Analysis")
                            }
                        }
                    }
                }
            }
            is AiTaskState.Success -> {
                item {
                    FluencyReportCard(report = eval.data, isLatest = true)
                }
            }
            else -> {}
        }

        val pastReports = (reportsState as? UiState.Success<List<FluencyReport>>)?.data.orEmpty()
        if (pastReports.isNotEmpty()) {
            item {
                Text("Past Fluency X-Ray Reports", style = MaterialTheme.typography.titleMedium)
            }
            items(pastReports) { report ->
                FluencyReportCard(report = report, isLatest = false)
            }
        }
    }
}

@Composable
private fun TelemetryStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun FluencyReportCard(report: FluencyReport, isLatest: Boolean) {
    ClayCard(
        cornerRadius = 26.dp,
        shadowElevation = if (isLatest) 11.dp else 7.dp,
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.GraphicEq, contentDescription = null, tint = Teal500)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (isLatest) "Latest X-Ray Report" else report.topic.take(32),
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                ClayPillBadge(
                    text = "${report.overallScore}/100",
                    accentColor = Teal500
                )
            }

            Text(
                "Pace: ${report.wordsPerMinute} WPM • Fillers: ${report.fillerWordCount} • Captured: ${report.durationSeconds}s",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            ScoreBar("Fluency & Flow", report.fluencyScore.toInt(), Teal500)
            ScoreBar("Grammar Accuracy", report.grammarScore.toInt(), Color(0xFF6366F1))
            ScoreBar("Vocabulary Range", report.vocabularyScore.toInt(), Gold500)
            ScoreBar("Speaking Confidence", report.confidenceScore.toInt(), Emerald500)

            Text(
                "Note: Acoustic phoneme-level scoring is omitted unless hardware audio phoneme analysis is enabled; scores reflect real transcript, pace, and filler telemetry.",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (report.strengths.isNotEmpty()) {
                Text("Strengths", style = MaterialTheme.typography.titleMedium, color = Emerald500)
                report.strengths.forEach { s ->
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Emerald500, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(s, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            if (report.weaknesses.isNotEmpty()) {
                Text("Areas to Improve", style = MaterialTheme.typography.titleMedium, color = Coral500)
                report.weaknesses.forEach { w -> Text("• $w", style = MaterialTheme.typography.bodyMedium) }
            }
            if (report.correctedSentences.isNotEmpty()) {
                Text("Sentence Upgrades", style = MaterialTheme.typography.titleMedium)
                report.correctedSentences.forEach { c -> Text("→ $c", style = MaterialTheme.typography.bodyMedium) }
            }
            if (report.recommendations.isNotEmpty()) {
                Text("Recommended Exercises", style = MaterialTheme.typography.titleMedium, color = Teal500)
                report.recommendations.forEach { r -> Text("• $r", style = MaterialTheme.typography.bodyMedium) }
            }
        }
    }
}

@Composable
private fun ScoreBar(label: String, score: Int, color: Color) {
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text("$score%", style = MaterialTheme.typography.labelLarge)
        }
        Spacer(Modifier.height(4.dp))
        LinearProgressIndicator(
            progress = { (score / 100f).coerceIn(0f, 1f) },
            color = color,
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
        )
    }
}
