package com.example

import com.example.core.AppLanguage
import com.example.core.LearningLanguage
import com.example.data.curriculum.BengaliLearningCatalog
import com.example.ui.viewmodel.AnimatedTutorLanguageMode
import com.example.voice.SpeechScript
import com.example.voice.containsBengaliScript
import com.example.voice.splitMultilingualSpeechSegments
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BengaliLearningTest {

    @Test
    fun bengaliLearningLanguage_isIndependentFromEnglishAndHindiUiLanguages() {
        val learningLang = LearningLanguage.fromCode("bn")
        assertEquals(LearningLanguage.BENGALI, learningLang)
        assertEquals(LearningLanguage.BENGALI, LearningLanguage.fromCode("Bengali"))
        assertEquals(LearningLanguage.BENGALI, LearningLanguage.fromCode("bangla"))
        assertEquals("Bengali", learningLang.aiLanguageName)
        assertEquals("bn-IN", learningLang.speechLocaleTag)

        // An English or Hindi speaker can learn Bengali in their own explanation language
        assertEquals("English", AppLanguage.ENGLISH.aiLanguageName)
        assertEquals("Hindi", AppLanguage.HINDI.aiLanguageName)
        assertEquals(LearningLanguage.BENGALI, learningLang)
    }

    @Test
    fun bengaliCurriculum_coversA1ToC1WithEnglishHindiAndBengaliExplanations() {
        val levels = BengaliLearningCatalog.lessons.map { it.cefrLevel }.toSet()
        assertTrue(levels.containsAll(setOf("A1", "A2", "B1", "B2", "C1")))
        assertEquals(14, BengaliLearningCatalog.lessons.size)
        assertTrue(BengaliLearningCatalog.grammarTopics.size >= 5)
        assertTrue(BengaliLearningCatalog.vocabulary.size >= 20)
        assertTrue(BengaliLearningCatalog.translationExercises.size >= 4)

        val firstNote = BengaliLearningCatalog.noteForLesson("bn_a1_01")!!
        val enNote = firstNote.explanationFor(AppLanguage.ENGLISH)
        val hiNote = firstNote.explanationFor(AppLanguage.HINDI)
        val bnNote = firstNote.explanationFor(AppLanguage.BENGALI)

        assertTrue(enNote.contains("Bengali", ignoreCase = true))
        assertTrue(hiNote.any { it in '\u0900'..'\u097F' })
        assertTrue(bnNote.any { it in '\u0980'..'\u09FF' })

        // Hindi learner sees Hindi meaning on Bengali vocabulary item
        val firstVocabForHindi = BengaliLearningCatalog.vocabulary.first().toVocabItem(AppLanguage.HINDI)
        assertTrue(firstVocabForHindi.word.contains("নমস্কার"))
        assertTrue(firstVocabForHindi.bengaliMeaning.any { it in '\u0900'..'\u097F' })

        // English learner sees English meaning on Bengali vocabulary item
        val firstVocabForEnglish = BengaliLearningCatalog.vocabulary.first().toVocabItem(AppLanguage.ENGLISH)
        assertTrue(firstVocabForEnglish.bengaliMeaning.contains("Hello", ignoreCase = true))

        // Translation exercise provides localized prompts and explanations
        val ex = BengaliLearningCatalog.translationExercises.first()
        assertTrue(ex.promptFor(AppLanguage.ENGLISH).contains("How are you", ignoreCase = true))
        assertTrue(ex.promptFor(AppLanguage.HINDI).any { it in '\u0900'..'\u097F' })
        assertTrue(ex.promptFor(AppLanguage.BENGALI).any { it in '\u0980'..'\u09FF' })
        assertTrue(ex.explanationFor(AppLanguage.ENGLISH).isNotBlank())
        assertTrue(ex.explanationFor(AppLanguage.HINDI).any { it in '\u0900'..'\u097F' })
        assertTrue(ex.explanationFor(AppLanguage.BENGALI).any { it in '\u0980'..'\u09FF' })
    }

    @Test
    fun voiceAndAnimatedTutor_supportBengaliLearningMode() {
        assertTrue(containsBengaliScript("নমস্কার বন্ধু"))
        assertFalse(containsBengaliScript("Hello friend"))
        assertTrue(AnimatedTutorLanguageMode.entries.contains(AnimatedTutorLanguageMode.LEARN_BENGALI))

        val segments = splitMultilingualSpeechSegments("Welcome নমস্কার नमस्ते")
        assertEquals(3, segments.size)
        assertEquals(SpeechScript.LATIN, segments[0].second)
        assertEquals(SpeechScript.BENGALI, segments[1].second)
        assertEquals(SpeechScript.DEVANAGARI, segments[2].second)
    }
}
