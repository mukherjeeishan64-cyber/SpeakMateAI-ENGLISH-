package com.example.ui.screens

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Spellcheck
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.CompactLearningLanguageRow
import com.example.core.LearningLanguage
import com.example.data.curriculum.CourseCatalog
import com.example.data.model.Announcement
import com.example.data.model.AppConfig
import com.example.data.model.LessonProgress
import com.example.data.model.UserProfile
import com.example.monetization.AdMobBanner
import com.example.ui.navigation.Route
import com.example.ui.theme.ClayButton
import com.example.ui.theme.ClayButterPastel
import com.example.ui.theme.ClayCard
import com.example.ui.theme.ClayIconOrb
import com.example.ui.theme.ClayLavenderPastel
import com.example.ui.theme.ClayMintPastel
import com.example.ui.theme.ClayPeachPastel
import com.example.ui.theme.ClayPillBadge
import com.example.ui.theme.ClaySkyPastel
import com.example.ui.theme.Coral500
import com.example.ui.theme.Gold500
import com.example.ui.theme.Sapphire800
import com.example.ui.theme.Sapphire900
import com.example.ui.theme.Sapphire950
import com.example.ui.theme.Teal400
import com.example.ui.theme.Teal500
import com.example.ui.theme.claySurface

private data class QuickModuleItem(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val accent: Color,
    val route: Route,
    val testTag: String
)

@Composable
fun DashboardScreen(
    profile: UserProfile?,
    lessonProgress: List<LessonProgress>,
    announcements: List<Announcement>,
    appConfig: AppConfig?,
    isOnline: Boolean,
    isAdmin: Boolean = false,
    isPrimaryAdmin: Boolean = false,
    learningLanguage: LearningLanguage = LearningLanguage.ENGLISH,
    onSelectLearningLanguage: (LearningLanguage) -> Unit = {},
    onNavigate: (Route) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeProfile = profile ?: UserProfile()
    val completedIds = lessonProgress.filter { it.completed }.map { it.lessonId }.toSet()
    val nextLesson = CourseCatalog.allLessons.firstOrNull { it.id !in completedIds }
        ?: CourseCatalog.allLessons.first()

    val tutorOpen = appConfig?.tutorEnabled ?: true
    val xrayOpen = appConfig?.fluencyXRayEnabled ?: true
    val courseOpen = appConfig?.courseEnabled ?: true
    val grammarOpen = appConfig?.grammarEnabled ?: true
    val vocabOpen = appConfig?.vocabularyEnabled ?: true
    val readingOpen = appConfig?.readingLabEnabled ?: true
    val lessonGenOpen = appConfig?.lessonGeneratorEnabled ?: true
    val teacherOpen = appConfig?.aiTeacherEnabled ?: true
    val assessmentsOpen = appConfig?.assessmentsEnabled ?: true
    val leaderboardOpen = appConfig?.leaderboardEnabled ?: true
    val subscriptionsOpen = appConfig?.subscriptionsEnabled ?: true

    val pausedAdminLabel = stringResource(R.string.dashboard_paused_admin)
    val quickModules = listOf(
        QuickModuleItem(stringResource(R.string.module_course_title), if (courseOpen) stringResource(R.string.module_course_done, completedIds.size) else pausedAdminLabel, Icons.AutoMirrored.Filled.MenuBook, if (courseOpen) Teal500 else Coral500, Route.Course, "card_course"),
        QuickModuleItem(stringResource(R.string.module_grammar_title), if (grammarOpen) stringResource(R.string.module_grammar_sub) else pausedAdminLabel, Icons.Default.Spellcheck, if (grammarOpen) Color(0xFF6366F1) else Coral500, Route.GrammarMaster, "card_grammar"),
        QuickModuleItem(stringResource(R.string.module_vocab_title), if (vocabOpen) stringResource(R.string.module_vocab_sub) else pausedAdminLabel, Icons.Default.Translate, Coral500, Route.VocabularyBuilder, "card_vocabulary"),
        QuickModuleItem(stringResource(R.string.module_reading_title), if (readingOpen) stringResource(R.string.module_reading_sub) else pausedAdminLabel, Icons.Default.Headphones, if (readingOpen) Color(0xFF0EA5E9) else Coral500, Route.ReadingLab, "card_reading"),
        QuickModuleItem(stringResource(R.string.module_lesson_gen_title), if (lessonGenOpen) stringResource(R.string.module_lesson_gen_sub) else pausedAdminLabel, Icons.Default.AutoAwesome, if (lessonGenOpen) Color(0xFFEC4899) else Coral500, Route.AiLessonGenerator, "card_lesson_gen"),
        QuickModuleItem(stringResource(R.string.module_ai_teacher_title), if (teacherOpen) stringResource(R.string.module_ai_teacher_sub) else pausedAdminLabel, Icons.Default.Psychology, if (teacherOpen) Color(0xFF8B5CF6) else Coral500, Route.AiTeacher, "card_ai_teacher"),
        QuickModuleItem(stringResource(R.string.module_tests_title), if (assessmentsOpen) stringResource(R.string.module_tests_sub) else pausedAdminLabel, Icons.Default.Quiz, if (assessmentsOpen) Color(0xFF10B981) else Coral500, Route.Assessments, "card_assessments"),
        QuickModuleItem(stringResource(R.string.module_progress_title), if (leaderboardOpen) stringResource(R.string.module_progress_sub_lb) else stringResource(R.string.module_progress_sub_personal), Icons.Default.EmojiEvents, Gold500, Route.ProgressGamification, "card_progress")
    )

    Column(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            if (!isOnline) {
                item {
                    ClayCard(
                        containerColor = ClayButterPastel,
                        cornerRadius = 22.dp,
                        shadowElevation = 7.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ClayIconOrb(
                                icon = Icons.Default.CloudOff,
                                contentDescription = null,
                                accentColor = Gold500,
                                size = 38.dp
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                stringResource(R.string.dashboard_offline_banner),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            }

            // Header greeting + sculpted clay avatar + clay pill badges
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onNavigate(Route.ProfileSettings) }
                    ) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .claySurface(
                                    containerColor = ClayMintPastel,
                                    cornerRadius = 27.dp,
                                    shadowElevation = 7.dp
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (activeProfile.photoUri.isNotBlank()) {
                                AsyncImage(
                                    model = activeProfile.photoUri,
                                    contentDescription = "Profile photo",
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(CircleShape),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Text(
                                    text = activeProfile.username.take(1).uppercase(),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Teal500
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.dashboard_welcome_back, activeProfile.username),
                                style = MaterialTheme.typography.titleLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stringResource(R.string.dashboard_level_goal, activeProfile.cefrLevel, activeProfile.dailyGoalMinutes.toInt()),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (isAdmin) {
                            ClayPillBadge(
                                text = if (isPrimaryAdmin) stringResource(R.string.badge_admin) else stringResource(R.string.badge_staff),
                                accentColor = Teal400,
                                icon = Icons.Default.AdminPanelSettings,
                                containerColor = Sapphire900,
                                onClick = { onNavigate(Route.AdminDashboard) },
                                modifier = Modifier.testTag("dashboard_admin_pill")
                            )
                        }
                        ClayPillBadge(
                            text = "${activeProfile.streakDays}d",
                            accentColor = Coral500,
                            icon = Icons.Default.LocalFireDepartment
                        )
                        ClayPillBadge(
                            text = "${activeProfile.xp} XP",
                            accentColor = Teal500,
                            icon = Icons.Default.Bolt
                        )
                    }
                }
            }

            item {
                ClayCard(
                    cornerRadius = 22.dp,
                    shadowElevation = 6.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.learning_language_section_title),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = when (learningLanguage) {
                                    LearningLanguage.HINDI -> stringResource(R.string.learning_mode_hindi_badge)
                                    LearningLanguage.BENGALI -> stringResource(R.string.learning_mode_bengali_badge)
                                    LearningLanguage.ENGLISH -> stringResource(R.string.learning_mode_english_badge)
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = Teal500
                            )
                        }
                        CompactLearningLanguageRow(
                            selectedLearningLanguage = learningLanguage,
                            onSelectLearningLanguage = onSelectLearningLanguage
                        )
                    }
                }
            }

            if (isAdmin) {
                item {
                    ClayCard(
                        containerColor = Sapphire900,
                        cornerRadius = 24.dp,
                        shadowElevation = 10.dp,
                        onClick = { onNavigate(Route.AdminDashboard) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dashboard_admin_command_card")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                ClayIconOrb(
                                    icon = Icons.Default.AdminPanelSettings,
                                    contentDescription = null,
                                    accentColor = Teal500,
                                    size = 42.dp
                                )
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    Text(
                                        if (isPrimaryAdmin) "Admin Control Center" else "Staff Moderation Center",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White
                                    )
                                    Text(
                                        if (isPrimaryAdmin) {
                                            "Manage whole app modules, learners, AI rules & reports"
                                        } else {
                                            "Moderate learners, custom content & support tickets"
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = Color.White.copy(alpha = 0.78f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            ClayPillBadge(
                                text = "Open →",
                                accentColor = Teal400,
                                containerColor = Sapphire800
                            )
                        }
                    }
                }
            }

            val globalBanner = appConfig?.globalBannerText?.trim().orEmpty()
            if (globalBanner.isNotEmpty()) {
                item {
                    ClayCard(
                        containerColor = ClaySkyPastel,
                        cornerRadius = 22.dp,
                        shadowElevation = 7.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ClayIconOrb(
                                icon = Icons.Default.Info,
                                contentDescription = null,
                                accentColor = Color(0xFF3B82F6),
                                size = 34.dp
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = globalBanner,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = Sapphire950
                            )
                        }
                    }
                }
            }

            // Active announcement if any
            val topAnnouncement = announcements.firstOrNull { it.active }
            if (topAnnouncement != null) {
                item {
                    val containerColor = when (topAnnouncement.priority.uppercase()) {
                        "IMPORTANT" -> ClayPeachPastel
                        "CHALLENGE" -> ClayButterPastel
                        else -> ClayLavenderPastel
                    }
                    val iconAccent = when (topAnnouncement.priority.uppercase()) {
                        "IMPORTANT" -> Coral500
                        "CHALLENGE" -> Gold500
                        else -> Color(0xFF8B5CF6)
                    }
                    ClayCard(
                        containerColor = containerColor,
                        cornerRadius = 24.dp,
                        shadowElevation = 8.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ClayIconOrb(
                                icon = Icons.Default.Campaign,
                                contentDescription = null,
                                accentColor = iconAccent,
                                size = 40.dp
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(topAnnouncement.title, style = MaterialTheme.typography.titleMedium, color = Sapphire950)
                                Text(topAnnouncement.message, style = MaterialTheme.typography.bodyMedium, color = Sapphire900)
                            }
                        }
                    }
                }
            }

            // Hero Card: AI English Speaking Tutor (Sculpted 3D Clay Frame)
            item {
                ClayCard(
                    cornerRadius = 30.dp,
                    shadowElevation = 13.dp,
                    onClick = { onNavigate(Route.Tutor) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("hero_ai_tutor_card")
                ) {
                    Box(modifier = Modifier.height(190.dp)) {
                        Image(
                            painter = painterResource(id = R.drawable.img_hero_tutor),
                            contentDescription = "AI Speaking Tutor",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(Sapphire950.copy(alpha = 0.92f), Sapphire900.copy(alpha = 0.54f))
                                    )
                                )
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(20.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Box(
                                modifier = Modifier
                                    .claySurface(
                                        containerColor = Sapphire800,
                                        cornerRadius = 50.dp,
                                        shadowElevation = 5.dp
                                    )
                                    .padding(horizontal = 12.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    if (tutorOpen) "LIVE VOICE + BENGALI SUPPORT" else "PAUSED BY ADMIN",
                                    color = if (tutorOpen) Teal400 else Gold500,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                            Column {
                                Text(
                                    "AI English Speaking Tutor",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = Color.White
                                )
                                Text(
                                    if (tutorOpen) "Real-time voice dialogue, instant grammar coaching & natural alternatives."
                                    else "Temporarily paused by the administrator.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White.copy(alpha = 0.85f)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ClayIconOrb(
                                    icon = Icons.Default.RecordVoiceOver,
                                    contentDescription = null,
                                    accentColor = Teal500,
                                    size = 34.dp
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    if (tutorOpen) "Start Speaking Now →" else "Check Status →",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Teal400
                                )
                                Spacer(Modifier.weight(1f))
                                if (tutorOpen) {
                                    ClayPillBadge(
                                        text = "Voice Call",
                                        accentColor = Teal400,
                                        icon = Icons.Default.Call,
                                        containerColor = Sapphire800,
                                        onClick = { onNavigate(Route.AiVoiceCall) },
                                        modifier = Modifier.testTag("dashboard_voice_call_pill")
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Launch Card: BetterSpeak-style 3D Animated AI Tutor
            item {
                ClayCard(
                    containerColor = Sapphire900,
                    cornerRadius = 24.dp,
                    shadowElevation = 10.dp,
                    onClick = { onNavigate(Route.AnimatedTutor) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("hero_animated_tutor_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            ClayIconOrb(
                                icon = Icons.Default.AutoAwesome,
                                contentDescription = "3D Animated AI Tutor",
                                accentColor = Color(0xFF818CF8),
                                size = 44.dp
                            )
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "3D Animated AI Tutor",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White
                                )
                                Text(
                                    text = if (tutorOpen) {
                                        "Face-to-face talking avatar • English & native bridge"
                                    } else {
                                        "Temporarily paused by the administrator."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White.copy(alpha = 0.80f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        ClayPillBadge(
                            text = if (tutorOpen) "Start →" else "Paused",
                            accentColor = Teal400,
                            containerColor = Sapphire800
                        )
                    }
                }
            }

            // 60-Second Fluency X-Ray Banner
            item {
                ClayCard(
                    cornerRadius = 28.dp,
                    shadowElevation = 11.dp,
                    onClick = { onNavigate(Route.FluencyXRay) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("hero_fluency_xray_card")
                ) {
                    Box(modifier = Modifier.height(148.dp)) {
                        Image(
                            painter = painterResource(id = R.drawable.img_fluency_xray),
                            contentDescription = "60-Second Fluency X-Ray",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Sapphire950.copy(alpha = 0.78f))
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    if (xrayOpen) "60-SECOND FLUENCY X-RAY" else "60-SECOND FLUENCY X-RAY • PAUSED",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Gold500
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    if (xrayOpen) "Speak for 60s & diagnose pace, fillers, grammar & clarity"
                                    else "Temporarily paused by the administrator",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            ClayIconOrb(
                                icon = Icons.Default.GraphicEq,
                                contentDescription = "Launch X-Ray",
                                accentColor = Coral500,
                                size = 54.dp
                            )
                        }
                    }
                }
            }

            // Continue Learning & Daily Micro Lesson
            item {
                ClayCard(
                    cornerRadius = 26.dp,
                    shadowElevation = 10.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(18.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Continue Learning", style = MaterialTheme.typography.titleMedium)
                            ClayPillBadge(
                                text = "${completedIds.size}/120 lessons",
                                accentColor = Teal500,
                                containerColor = ClayMintPastel
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { (completedIds.size / 120f).coerceIn(0.02f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(9.dp)
                                .clip(CircleShape)
                        )
                        Spacer(Modifier.height(14.dp))
                        Text(
                            "${nextLesson.category} • ${nextLesson.cefrLevel}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(nextLesson.title, style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            ClayButton(
                                text = "Resume (${nextLesson.durationMinutes}m)",
                                icon = Icons.Default.School,
                                height = 48.dp,
                                onClick = { onNavigate(Route.LessonDetail(nextLesson.id)) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("continue_lesson_button")
                            )
                            ClayPillBadge(
                                text = "Daily Quiz",
                                accentColor = Teal500,
                                icon = Icons.Default.Quiz,
                                onClick = { onNavigate(Route.Assessments) }
                            )
                        }
                    }
                }
            }

            // Daily Practice & Micro Lessons Row
            item {
                Text("Daily Practice & Micro Tasks", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(
                        listOf(
                            Triple("3D Animated Tutor", "Live talking avatar coach", Route.AnimatedTutor),
                            Triple("5-Min Micro Lesson", "Quick grammar + vocab", Route.Course),
                            Triple("10-Min Speaking", "Daily life role-play", Route.Tutor),
                            Triple("Daily Challenge", "4-question mixed quiz", Route.Assessments),
                            Triple("Wordbook Review", "Spaced repetition cards", Route.VocabularyBuilder)
                        )
                    ) { (title, sub, route) ->
                        ClayCard(
                            cornerRadius = 22.dp,
                            shadowElevation = 8.dp,
                            onClick = { onNavigate(route) },
                            modifier = Modifier.width(184.dp)
                        ) {
                            Column(Modifier.padding(16.dp)) {
                                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(4.dp))
                                Text(sub, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            // Learning Modules Grid
            item {
                Text("All Learning Modules", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    quickModules.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            pair.forEach { item ->
                                ClayCard(
                                    cornerRadius = 24.dp,
                                    shadowElevation = 9.dp,
                                    onClick = { onNavigate(item.route) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag(item.testTag)
                                ) {
                                    Column(Modifier.padding(16.dp)) {
                                        ClayIconOrb(
                                            icon = item.icon,
                                            contentDescription = null,
                                            accentColor = item.accent,
                                            size = 46.dp
                                        )
                                        Spacer(Modifier.height(12.dp))
                                        Text(item.title, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            item.subtitle,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Premium Plan Promo if Free & Subscriptions Enabled
            if (!activeProfile.premiumActive && subscriptionsOpen) {
                item {
                    ClayCard(
                        containerColor = Sapphire900,
                        cornerRadius = 26.dp,
                        shadowElevation = 11.dp,
                        onClick = { onNavigate(Route.SubscriptionPlans) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("upgrade_premium_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ClayIconOrb(
                                icon = Icons.Default.WorkspacePremium,
                                contentDescription = null,
                                accentColor = Gold500,
                                size = 48.dp
                            )
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text("SpeakMate AI Premium", style = MaterialTheme.typography.titleMedium, color = Color.White)
                                Text(
                                    "Unlock all 120 lessons, unlimited AI coaching & ad-free learning.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White.copy(alpha = 0.85f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
