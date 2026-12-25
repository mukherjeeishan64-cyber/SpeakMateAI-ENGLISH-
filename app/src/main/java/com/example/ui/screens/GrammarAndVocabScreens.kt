package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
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
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.AppLanguage
import com.example.core.CompactLearningLanguageRow
import com.example.core.LearningLanguage
import com.example.data.curriculum.BengaliLearningCatalog
import com.example.data.curriculum.GrammarCatalog
import com.example.data.curriculum.HindiLearningCatalog
import com.example.data.curriculum.VocabItem
import com.example.data.curriculum.VocabularyCatalog
import com.example.data.model.CustomGrammar
import com.example.data.model.CustomVocabulary
import com.example.data.model.SavedWord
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
import com.example.ui.viewmodel.AiTaskState
import com.example.ui.viewmodel.SpeakMateViewModel
import com.example.ui.viewmodel.UiState

@Composable
fun GrammarMasterScreen(
    viewModel: SpeakMateViewModel,
    modifier: Modifier = Modifier
) {
    val customGrammarState by viewModel.customGrammarState.collectAsStateWithLifecycle()
    val grammarAiState by viewModel.grammarAiState.collectAsStateWithLifecycle()
    val prefs by viewModel.localPrefs.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.voiceEngine.isSpeaking.collectAsStateWithLifecycle()
    val isSynthesizingVoice by viewModel.voiceEngine.isSynthesizingAiVoice.collectAsStateWithLifecycle()
    val activeUtteranceId by viewModel.voiceEngine.activeUtteranceId.collectAsStateWithLifecycle()

    var selectedTopicIndex by remember { mutableIntStateOf(0) }
    var practiceInput by remember { mutableStateOf("") }
    var showHint by remember { mutableStateOf(false) }
    var selectedQuizOpt by remember { mutableIntStateOf(-1) }
    var quizChecked by remember { mutableStateOf(false) }
    var aiQuestion by remember { mutableStateOf("") }

    val learningLanguage = LearningLanguage.fromCode(prefs.learningLanguage)
    val appLanguage = remember(prefs.appLanguage) {
        if (prefs.appLanguage.isNotBlank()) AppLanguage.fromCode(prefs.appLanguage) else viewModel.effectiveAppLanguage()
    }
    val topics = when (learningLanguage) {
        LearningLanguage.HINDI -> HindiLearningCatalog.grammarTopics
        LearningLanguage.BENGALI -> BengaliLearningCatalog.grammarTopics
        LearningLanguage.ENGLISH -> GrammarCatalog.topics
    }
    val safeTopicIdx = selectedTopicIndex.coerceIn(0, topics.lastIndex)
    val activeTopic = topics[safeTopicIdx]
    val activeHindiDetail = HindiLearningCatalog.grammarDetailsMap[activeTopic.id]
    val activeBengaliDetail = BengaliLearningCatalog.grammarDetailsMap[activeTopic.id]
    val customTopics = (customGrammarState as? UiState.Success<List<CustomGrammar>>)?.data.orEmpty()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            CompactLearningLanguageRow(
                selectedLearningLanguage = learningLanguage,
                onSelectLearningLanguage = { lang ->
                    viewModel.setLearningLanguage(lang)
                    selectedTopicIndex = 0
                    practiceInput = ""
                    showHint = false
                    selectedQuizOpt = -1
                    quizChecked = false
                }
            )
            Spacer(Modifier.height(8.dp))
            Text(
                when (learningLanguage) {
                    LearningLanguage.HINDI -> "Hindi Grammar Lab (${topics.size} Core Topics)"
                    LearningLanguage.BENGALI -> "Bengali Grammar Lab (${topics.size} Core Topics)"
                    LearningLanguage.ENGLISH -> "Grammar Master (16 Core Topics)"
                },
                style = MaterialTheme.typography.headlineMedium
            )
            Text(
                when (learningLanguage) {
                    LearningLanguage.HINDI -> "SOV order, gender agreement, postpositions, ने past rule, and tenses with ${appLanguage.nativeLabel} explanations."
                    LearningLanguage.BENGALI -> "SOV order, আপনি/তুমি/তুই honorifics, বিভক্তি, classifiers, and tenses with ${appLanguage.nativeLabel} explanations."
                    LearningLanguage.ENGLISH -> "English + বাংলা explanations, interactive practice checks, MCQ drills, and AI Grammar Assistant."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(topics.size) { idx ->
                    val topic = topics[idx]
                    ClayChip(
                        label = topic.title,
                        selected = selectedTopicIndex == idx,
                        onClick = {
                            selectedTopicIndex = idx
                            practiceInput = ""
                            showHint = false
                            selectedQuizOpt = -1
                            quizChecked = false
                        }
                    )
                }
            }
        }

        item {
            ClayCard(Modifier.fillMaxWidth(), cornerRadius = 26.dp, shadowElevation = 10.dp) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(activeTopic.title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                        ClayPillBadge(text = activeTopic.cefrLevel, accentColor = Teal500)
                    }
                    Text(
                        activeHindiDetail?.explanationFor(appLanguage)
                            ?: activeBengaliDetail?.explanationFor(appLanguage)
                            ?: activeTopic.simpleExplanation,
                        style = MaterialTheme.typography.bodyLarge
                    )
                    ClayCard(
                        containerColor = ClayMintPastel,
                        cornerRadius = 18.dp,
                        shadowElevation = 5.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "বাংলা ব্যাখ্যা: ${activeTopic.bengaliExplanation}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Sapphire950,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                    Text("Examples", style = MaterialTheme.typography.titleMedium)
                    activeTopic.examples.forEachIndexed { idx, ex ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("• $ex", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            IconButton(onClick = { viewModel.voiceEngine.speak(ex, "gr_${activeTopic.id}_$idx") }) {
                                Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Listen example", tint = Teal500)
                            }
                        }
                    }
                }
            }
        }

        // Interactive Exercise
        item {
            ClayCard(Modifier.fillMaxWidth(), cornerRadius = 24.dp, shadowElevation = 9.dp) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Interactive Practice Mode", style = MaterialTheme.typography.titleMedium)
                    Text(activeTopic.practicePrompt, style = MaterialTheme.typography.bodyLarge)
                    OutlinedTextField(
                        value = practiceInput,
                        onValueChange = { practiceInput = it },
                        label = { Text("Type your answer") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("grammar_practice_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = { showHint = true }) {
                            Text("Check Answer")
                        }
                        OutlinedButton(onClick = {
                            viewModel.askAiTeacher(
                                "Check my ${learningLanguage.aiLanguageName} grammar answer for '${activeTopic.practicePrompt}': User wrote '$practiceInput'. Give friendly feedback and ${appLanguage.aiLanguageName} explanation.",
                                isGrammarAssistant = true
                            )
                        }) {
                            Text("Ask AI to Grade")
                        }
                    }
                    if (showHint) {
                        val matches = practiceInput.trim().contains(
                            activeTopic.expectedHint.substringBefore("(").trim(),
                            ignoreCase = true
                        )
                        Text(
                            text = if (matches) "Great match! Model answer: ${activeTopic.expectedHint}"
                            else "Suggested answer: ${activeTopic.expectedHint}",
                            color = if (matches) Emerald500 else Coral500,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        }

        // MCQ Test
        val mcq = activeTopic.quiz.firstOrNull()
        if (mcq != null) {
            item {
                ClayCard(Modifier.fillMaxWidth(), cornerRadius = 24.dp, shadowElevation = 9.dp) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Quick Grammar MCQ", style = MaterialTheme.typography.titleMedium)
                        Text(mcq.question, style = MaterialTheme.typography.bodyLarge)
                        mcq.options.forEachIndexed { idx, opt ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        selectedQuizOpt = idx
                                        quizChecked = false
                                    }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(selected = selectedQuizOpt == idx, onClick = {
                                    selectedQuizOpt = idx
                                    quizChecked = false
                                })
                                Text(opt, style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                        Button(
                            onClick = { quizChecked = true },
                            enabled = selectedQuizOpt != -1
                        ) {
                            Text("Check MCQ")
                        }
                        if (quizChecked) {
                            val ok = selectedQuizOpt == mcq.correctIndex
                            Text(
                                text = if (ok) "Correct! ${mcq.explanation}" else "Try again: ${mcq.explanation}",
                                color = if (ok) Emerald500 else MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }

        // Embedded AI Grammar Assistant
        item {
            ClayCard(
                containerColor = ClayLavenderPastel,
                cornerRadius = 26.dp,
                shadowElevation = 10.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = Teal500)
                            Spacer(Modifier.width(8.dp))
                            Text("AI Grammar Assistant", style = MaterialTheme.typography.titleMedium)
                        }
                        ClayChip(
                            label = if (prefs.aiVoiceReplyEnabled) "Voice On" else "Voice Off",
                            selected = prefs.aiVoiceReplyEnabled,
                            onClick = { viewModel.toggleAutoSpeakTutor(!prefs.aiVoiceReplyEnabled) },
                            icon = if (prefs.aiVoiceReplyEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff
                        )
                    }
                    OutlinedTextField(
                        value = aiQuestion,
                        onValueChange = { aiQuestion = it },
                        label = { Text("Ask any grammar doubt (English or বাংলা)") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("grammar_ai_input")
                    )
                    Button(
                        onClick = { viewModel.askAiTeacher(aiQuestion, isGrammarAssistant = true) },
                        enabled = aiQuestion.isNotBlank() && grammarAiState !is AiTaskState.Loading,
                        modifier = Modifier.testTag("grammar_ai_submit")
                    ) {
                        Text("Explain Grammar Rule")
                    }
                    when (val state = grammarAiState) {
                        is AiTaskState.Loading -> CircularProgressIndicator(modifier = Modifier.size(22.dp))
                        is AiTaskState.Streaming -> Text(state.partialText, style = MaterialTheme.typography.bodyMedium)
                        is AiTaskState.Success -> {
                            val isPlayingGrammar = isSpeaking && activeUtteranceId == "grammar_ans"
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(state.data, style = MaterialTheme.typography.bodyMedium)
                                OutlinedButton(
                                    onClick = {
                                        if (isPlayingGrammar || isSynthesizingVoice) {
                                            viewModel.voiceEngine.stopSpeaking()
                                        } else {
                                            viewModel.speakWithAiVoice(state.data, "grammar_ans", forceSpeak = true)
                                        }
                                    }
                                ) {
                                    when {
                                        isSynthesizingVoice -> {
                                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                            Spacer(Modifier.width(6.dp))
                                            Text("Generating Voice...")
                                        }
                                        isPlayingGrammar -> {
                                            Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp), tint = Coral500)
                                            Spacer(Modifier.width(6.dp))
                                            Text("Stop Voice")
                                        }
                                        else -> {
                                            Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp), tint = Teal500)
                                            Spacer(Modifier.width(6.dp))
                                            Text("Play AI Voice")
                                        }
                                    }
                                }
                            }
                        }
                        is AiTaskState.Error -> Text(state.message, color = MaterialTheme.colorScheme.error)
                        else -> {}
                    }
                }
            }
        }

        if (customTopics.isNotEmpty()) {
            item {
                Text("Added by Instructor", style = MaterialTheme.typography.titleMedium)
            }
            items(customTopics) { cg ->
                ClayCard(Modifier.fillMaxWidth(), cornerRadius = 22.dp, shadowElevation = 8.dp) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(cg.title, style = MaterialTheme.typography.titleMedium)
                        Text(cg.explanation, style = MaterialTheme.typography.bodyMedium)
                        if (cg.bengaliExplanation.isNotBlank()) {
                            Text("বাংলা: ${cg.bengaliExplanation}", style = MaterialTheme.typography.bodyMedium, color = Teal500)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VocabularyBuilderScreen(
    viewModel: SpeakMateViewModel,
    modifier: Modifier = Modifier
) {
    val savedWordsState by viewModel.savedWordsState.collectAsStateWithLifecycle()
    val customVocabState by viewModel.customVocabState.collectAsStateWithLifecycle()

    val prefs by viewModel.localPrefs.collectAsStateWithLifecycle()
    val learningLanguage = LearningLanguage.fromCode(prefs.learningLanguage)
    val appLanguage = remember(prefs.appLanguage) {
        if (prefs.appLanguage.isNotBlank()) AppLanguage.fromCode(prefs.appLanguage) else viewModel.effectiveAppLanguage()
    }
    val savedWords = (savedWordsState as? UiState.Success<List<SavedWord>>)?.data.orEmpty()
    val customVocab = (customVocabState as? UiState.Success<List<CustomVocabulary>>)?.data.orEmpty()
    val savedSet = savedWords.map { it.word.lowercase() }.toSet()

    val allCatalogWords = remember(customVocab, learningLanguage, appLanguage) {
        val base = when (learningLanguage) {
            LearningLanguage.HINDI -> HindiLearningCatalog.vocabulary.map { it.toVocabItem(appLanguage) }
            LearningLanguage.BENGALI -> BengaliLearningCatalog.vocabulary.map { it.toVocabItem(appLanguage) }
            LearningLanguage.ENGLISH -> VocabularyCatalog.items
        }
        base + customVocab.map { cv ->
            VocabItem(
                word = cv.word,
                phonetic = "",
                bengaliMeaning = cv.bengaliMeaning,
                englishDefinition = cv.englishDefinition,
                exampleSentence = cv.exampleSentence,
                synonyms = emptyList(),
                antonyms = emptyList(),
                category = cv.category,
                cefrLevel = cv.cefrLevel
            )
        }
    }

    var tabIndex by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var flashcardIdx by remember { mutableIntStateOf(0) }
    var flashcardFlipped by remember { mutableStateOf(false) }

    val todayEpochDay = remember { System.currentTimeMillis() / 86_400_000L }
    val dueSrsWords = remember(savedWords) {
        savedWords.filter { it.nextReviewEpochDay <= todayEpochDay }
    }

    Column(modifier = modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = tabIndex) {
            Tab(selected = tabIndex == 0, onClick = { tabIndex = 0 }, text = { Text("Library") })
            Tab(selected = tabIndex == 1, onClick = { tabIndex = 1 }, text = { Text("Flashcards") })
            Tab(selected = tabIndex == 2, onClick = { tabIndex = 2 }, text = { Text("Review (${dueSrsWords.size})") })
            Tab(selected = tabIndex == 3, onClick = { tabIndex = 3 }, text = { Text("Quiz") })
        }

        when (tabIndex) {
            0 -> {
                val filtered = allCatalogWords.filter {
                    searchQuery.isBlank() ||
                        it.word.contains(searchQuery, ignoreCase = true) ||
                        it.bengaliMeaning.contains(searchQuery, ignoreCase = true) ||
                        it.category.contains(searchQuery, ignoreCase = true)
                }
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        CompactLearningLanguageRow(
                            selectedLearningLanguage = learningLanguage,
                            onSelectLearningLanguage = { lang ->
                                viewModel.setLearningLanguage(lang)
                                flashcardIdx = 0
                                flashcardFlipped = false
                            }
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            label = {
                                Text(
                                    when (learningLanguage) {
                                        LearningLanguage.HINDI -> "Search Hindi, Roman, বাংলা or category..."
                                        LearningLanguage.BENGALI -> "Search বাংলা, Roman, English, हिन्दी or category..."
                                        LearningLanguage.ENGLISH -> "Search English, বাংলা or category..."
                                    }
                                )
                            },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("vocab_search_input")
                        )
                    }
                    items(filtered, key = { it.word }) { item ->
                        val isSaved = item.word.lowercase() in savedSet
                        ClayCard(Modifier.fillMaxWidth(), cornerRadius = 24.dp, shadowElevation = 9.dp) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text("${item.word} ${item.phonetic}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                        Text("${item.category} • ${item.cefrLevel}", style = MaterialTheme.typography.labelMedium, color = Teal500)
                                    }
                                    Row {
                                        IconButton(onClick = { viewModel.voiceEngine.speak(item.word, "vb_${item.word}") }) {
                                            Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Pronounce ${item.word}", tint = Teal500)
                                        }
                                        IconButton(onClick = {
                                            viewModel.saveWordToWordbook(
                                                word = item.word,
                                                bengali = item.bengaliMeaning,
                                                englishDef = item.englishDefinition,
                                                example = item.exampleSentence,
                                                category = item.category,
                                                cefr = item.cefrLevel,
                                                favorite = !isSaved
                                            )
                                        }) {
                                            Icon(
                                                if (isSaved) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                                contentDescription = "Save to wordbook",
                                                tint = Coral500
                                            )
                                        }
                                    }
                                }
                                Text("বাংলা অর্থ: ${item.bengaliMeaning}", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
                                Text(item.englishDefinition, style = MaterialTheme.typography.bodyMedium)
                                Text("\"${item.exampleSentence}\"", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (item.synonyms.isNotEmpty() || item.antonyms.isNotEmpty()) {
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        item.synonyms.forEach { s -> ClayPillBadge(text = "Syn: $s", accentColor = Teal500) }
                                        item.antonyms.forEach { a -> ClayPillBadge(text = "Ant: $a", accentColor = Coral500) }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            1 -> {
                val cardWord = allCatalogWords[flashcardIdx % allCatalogWords.size]
                Column(
                    Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("Card ${(flashcardIdx % allCatalogWords.size) + 1} of ${allCatalogWords.size}", style = MaterialTheme.typography.labelLarge, color = Teal500)
                    Spacer(Modifier.height(14.dp))
                    ClayCard(
                        containerColor = ClayMintPastel,
                        cornerRadius = 30.dp,
                        shadowElevation = 12.dp,
                        onClick = { flashcardFlipped = !flashcardFlipped },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(260.dp)
                            .testTag("vocab_flashcard")
                    ) {
                        AnimatedContent(targetState = flashcardFlipped, label = "cardFlip") { flipped ->
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                if (!flipped) {
                                    Text(cardWord.word, style = MaterialTheme.typography.displayLarge, textAlign = TextAlign.Center)
                                    if (cardWord.phonetic.isNotBlank()) {
                                        Text(cardWord.phonetic, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Spacer(Modifier.height(14.dp))
                                    Text("Tap card to reveal Bengali & English meaning", style = MaterialTheme.typography.labelMedium)
                                } else {
                                    Text(cardWord.bengaliMeaning, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center, color = Teal500)
                                    Spacer(Modifier.height(8.dp))
                                    Text(cardWord.englishDefinition, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
                                    Spacer(Modifier.height(10.dp))
                                    Text("\"${cardWord.exampleSentence}\"", style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedButton(onClick = { viewModel.voiceEngine.speak(cardWord.word, "fc_${cardWord.word}") }) {
                            Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Listen")
                        }
                        OutlinedButton(onClick = { flashcardFlipped = !flashcardFlipped }) {
                            Icon(Icons.Default.Flip, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Flip")
                        }
                        Button(onClick = {
                            flashcardIdx = (flashcardIdx + 1) % allCatalogWords.size
                            flashcardFlipped = false
                        }) {
                            Text("Next")
                        }
                    }
                }
            }

            2 -> {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Text("Spaced Repetition & Personal Wordbook", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "Rate how well you remember each saved word to schedule its next optimal review.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (savedWords.isEmpty()) {
                        item {
                            ClayCard(Modifier.fillMaxWidth()) {
                                Text(
                                    "Your Wordbook is empty! Tap the bookmark icon on any word in Library or Reading Lab to build your personal spaced repetition deck.",
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                    } else {
                        val listToShow = if (dueSrsWords.isNotEmpty()) dueSrsWords else savedWords
                        items(listToShow, key = { it.id.ifBlank { it.word } }) { word ->
                            ClayCard(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(word.word, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                        Text("Mastery ${word.masteryLevel}/10", style = MaterialTheme.typography.labelMedium, color = Teal500)
                                    }
                                    Text("বাংলা: ${word.bengaliMeaning}", style = MaterialTheme.typography.bodyMedium)
                                    Text(word.englishDefinition, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        OutlinedButton(onClick = { viewModel.reviewSpacedWord(word, rememberedWell = false) }) {
                                            Text("Review Again Today")
                                        }
                                        Button(onClick = { viewModel.reviewSpacedWord(word, rememberedWell = true) }) {
                                            Text("Got It (+10 XP)")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            else -> {
                when (learningLanguage) {
                    LearningLanguage.HINDI -> {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            item {
                                Text("Hindi Translation & Vocabulary Practice", style = MaterialTheme.typography.titleLarge)
                                Text(
                                    "Translate everyday phrases into natural Hindi with explanations in ${appLanguage.nativeLabel}.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            items(HindiLearningCatalog.translationExercises, key = { it.id }) { ex ->
                                var chosenIdx by remember(ex.id) { mutableIntStateOf(-1) }
                                var checked by remember(ex.id) { mutableStateOf(false) }
                                ClayCard(Modifier.fillMaxWidth(), cornerRadius = 22.dp, shadowElevation = 8.dp) {
                                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        ClayPillBadge(text = ex.cefrLevel, accentColor = Teal500)
                                        Text(ex.promptFor(appLanguage), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                        ex.optionsDevanagari.forEachIndexed { oIdx, opt ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .clickable {
                                                        chosenIdx = oIdx
                                                        checked = false
                                                    }
                                                    .padding(vertical = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                RadioButton(selected = chosenIdx == oIdx, onClick = {
                                                    chosenIdx = oIdx
                                                    checked = false
                                                })
                                                Text(opt, style = MaterialTheme.typography.bodyLarge)
                                            }
                                        }
                                        Button(onClick = { checked = true }, enabled = chosenIdx != -1) {
                                            Text("Check Translation")
                                        }
                                        if (checked) {
                                            val ok = chosenIdx == ex.correctIndex
                                            Text(
                                                text = (if (ok) "Correct! " else "Correct answer: ${ex.targetDevanagari} (${ex.targetRoman}). ") + ex.explanationFor(appLanguage),
                                                color = if (ok) Emerald500 else Coral500,
                                                style = MaterialTheme.typography.bodyMedium
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    LearningLanguage.BENGALI -> {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            item {
                                Text("Bengali Translation & Vocabulary Practice", style = MaterialTheme.typography.titleLarge)
                                Text(
                                    "Translate everyday phrases into natural Bengali (বাংলা) with explanations in ${appLanguage.nativeLabel}.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            items(BengaliLearningCatalog.translationExercises, key = { it.id }) { ex ->
                                var chosenIdx by remember(ex.id) { mutableIntStateOf(-1) }
                                var checked by remember(ex.id) { mutableStateOf(false) }
                                ClayCard(Modifier.fillMaxWidth(), cornerRadius = 22.dp, shadowElevation = 8.dp) {
                                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        ClayPillBadge(text = ex.cefrLevel, accentColor = Teal500)
                                        Text(ex.promptFor(appLanguage), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                        ex.optionsBengali.forEachIndexed { oIdx, opt ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .clickable {
                                                        chosenIdx = oIdx
                                                        checked = false
                                                    }
                                                    .padding(vertical = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                RadioButton(selected = chosenIdx == oIdx, onClick = {
                                                    chosenIdx = oIdx
                                                    checked = false
                                                })
                                                Text(opt, style = MaterialTheme.typography.bodyLarge)
                                            }
                                        }
                                        Button(onClick = { checked = true }, enabled = chosenIdx != -1) {
                                            Text("Check Translation")
                                        }
                                        if (checked) {
                                            val ok = chosenIdx == ex.correctIndex
                                            Text(
                                                text = (if (ok) "Correct! " else "Correct answer: ${ex.targetBengali} (${ex.targetRoman}). ") + ex.explanationFor(appLanguage),
                                                color = if (ok) Emerald500 else Coral500,
                                                style = MaterialTheme.typography.bodyMedium
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    LearningLanguage.ENGLISH -> {
                        VocabQuickQuiz(allCatalogWords, onScoreSaved = { correct, total ->
                            viewModel.submitAssessmentResult("VOCABULARY", "Vocabulary Builder Quick Quiz", correct, total, 45)
                        })
                    }
                }
            }
        }
    }
}

@Composable
private fun VocabQuickQuiz(
    words: List<VocabItem>,
    onScoreSaved: (Int, Int) -> Unit
) {
    val quizWords = remember(words) { words.take(5) }
    var idx by remember { mutableIntStateOf(0) }
    var score by remember { mutableIntStateOf(0) }
    var selectedOpt by remember { mutableIntStateOf(-1) }
    var finished by remember { mutableStateOf(false) }

    val current = quizWords[idx]
    val options = remember(idx, words) {
        val distractors = words.filter { it.word != current.word }.take(3).map { it.bengaliMeaning }
        (listOf(current.bengaliMeaning) + distractors).sorted()
    }

    Column(
        Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Quiz, contentDescription = null, tint = Teal500)
            Spacer(Modifier.width(8.dp))
            Text("Vocabulary Recall Quiz", style = MaterialTheme.typography.titleLarge)
        }

        if (!finished) {
            Text("Question ${idx + 1}/${quizWords.size}", style = MaterialTheme.typography.labelLarge, color = Teal500)
            ClayCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("What is the Bengali meaning of '${current.word}'?", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(10.dp))
                    options.forEachIndexed { optIdx, opt ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { selectedOpt = optIdx }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = selectedOpt == optIdx, onClick = { selectedOpt = optIdx })
                            Text(opt, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
            Button(
                onClick = {
                    val isRight = options.getOrNull(selectedOpt) == current.bengaliMeaning
                    val nextScore = if (isRight) score + 1 else score
                    score = nextScore
                    selectedOpt = -1
                    if (idx + 1 < quizWords.size) {
                        idx++
                    } else {
                        finished = true
                        onScoreSaved(nextScore, quizWords.size)
                    }
                },
                enabled = selectedOpt != -1,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (idx + 1 < quizWords.size) "Next Word" else "Finish Quiz")
            }
        } else {
            ClayCard(
                containerColor = ClayMintPastel,
                cornerRadius = 26.dp,
                shadowElevation = 10.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Quiz Complete!", style = MaterialTheme.typography.headlineMedium)
                    Spacer(Modifier.height(6.dp))
                    Text("You scored $score / ${quizWords.size}", style = MaterialTheme.typography.titleLarge, color = Emerald500)
                    Spacer(Modifier.height(14.dp))
                    Button(onClick = {
                        idx = 0
                        score = 0
                        selectedOpt = -1
                        finished = false
                    }) {
                        Text("Play Again")
                    }
                }
            }
        }
    }
}
