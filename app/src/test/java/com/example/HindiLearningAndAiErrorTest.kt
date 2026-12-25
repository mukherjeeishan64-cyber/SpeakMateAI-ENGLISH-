package com.example

import com.example.core.AppLanguage
import com.example.core.LearningLanguage
import com.example.core.sanitizeTechnicalErrorText
import com.example.data.curriculum.HindiLearningCatalog
import com.example.data.remote.FamGatewayApiClient
import com.example.ui.viewmodel.AnimatedTutorLanguageMode
import com.example.voice.SpeechScript
import com.example.voice.containsDevanagariScript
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
class HindiLearningAndAiErrorTest {

    @Test
    fun learningLanguage_isIndependentFromAppExplanationLanguage() {
        val uiLanguage = AppLanguage.BENGALI
        val learningLanguage = LearningLanguage.fromCode("hi")

        assertEquals(AppLanguage.BENGALI, uiLanguage)
        assertEquals(LearningLanguage.HINDI, learningLanguage)
        assertEquals("Bengali", uiLanguage.aiLanguageName)
        assertEquals("Hindi", learningLanguage.aiLanguageName)
        assertEquals("hi-IN", learningLanguage.speechLocaleTag)
        assertEquals(LearningLanguage.ENGLISH, LearningLanguage.fromCode("unknown"))
        assertEquals(LearningLanguage.HINDI, LearningLanguage.fromCode("Hindi"))
    }

    @Test
    fun hindiCurriculum_coversA1ToC1WithBengaliHindiAndEnglishExplanations() {
        val levels = HindiLearningCatalog.lessons.map { it.cefrLevel }.toSet()
        assertTrue(levels.containsAll(setOf("A1", "A2", "B1", "B2", "C1")))
        assertTrue(HindiLearningCatalog.grammarTopics.size >= 5)
        assertTrue(HindiLearningCatalog.vocabulary.size >= 15)
        assertTrue(HindiLearningCatalog.translationExercises.size >= 4)

        val firstNote = HindiLearningCatalog.noteForLesson("hi_a1_01")!!
        val bnNote = firstNote.explanationFor(AppLanguage.BENGALI)
        val hiNote = firstNote.explanationFor(AppLanguage.HINDI)
        val enNote = firstNote.explanationFor(AppLanguage.ENGLISH)

        assertTrue(bnNote.any { it in '\u0980'..'\u09FF' })
        assertTrue(hiNote.any { it in '\u0900'..'\u097F' })
        assertTrue(enNote.contains("Devanagari", ignoreCase = true))

        // Bengali learner sees Bengali meaning on Hindi vocabulary item
        val firstVocab = HindiLearningCatalog.vocabulary.first().toVocabItem(AppLanguage.BENGALI)
        assertTrue(firstVocab.word.contains("नमस्ते"))
        assertTrue(firstVocab.bengaliMeaning.any { it in '\u0980'..'\u09FF' })

        // Translation exercise provides localized prompt and explanation
        val ex = HindiLearningCatalog.translationExercises.first()
        assertTrue(ex.promptFor(AppLanguage.BENGALI).any { it in '\u0980'..'\u09FF' })
        assertTrue(ex.explanationFor(AppLanguage.BENGALI).any { it in '\u0980'..'\u09FF' })
        assertTrue(ex.explanationFor(AppLanguage.HINDI).any { it in '\u0900'..'\u097F' })
        assertTrue(ex.explanationFor(AppLanguage.ENGLISH).isNotBlank())
    }

    @Test
    fun voiceEngine_segmentsLatinBengaliAndDevanagariScripts() {
        assertTrue(containsDevanagariScript("नमस्ते दोस्त"))
        assertFalse(containsDevanagariScript("Hello বন্ধু"))

        val segments = splitMultilingualSpeechSegments("Hello नमस्ते বন্ধু")
        assertEquals(3, segments.size)
        assertEquals(SpeechScript.LATIN, segments[0].second)
        assertEquals(SpeechScript.DEVANAGARI, segments[1].second)
        assertEquals(SpeechScript.BENGALI, segments[2].second)
    }

    @Test
    fun animatedTutorModes_includeLearnHindiAlongsideExistingModes() {
        val modes = AnimatedTutorLanguageMode.entries
        assertTrue(modes.contains(AnimatedTutorLanguageMode.ENGLISH_ONLY))
        assertTrue(modes.contains(AnimatedTutorLanguageMode.BENGALI_BRIDGE))
        assertTrue(modes.contains(AnimatedTutorLanguageMode.LEARN_BENGALI))
        assertTrue(modes.contains(AnimatedTutorLanguageMode.LEARN_HINDI))
    }

    @Test
    fun aiErrorParsingAndSanitization_surfaceSafeDiagnosticsWithoutLeakingSecrets() {
        val err404 = runCatching {
            FamGatewayApiClient.parseAiProxyResponse(404, false, """{"ok":false,"error":"Not found"}""")
        }.exceptionOrNull()
        assertEquals("The requested AI feature is not available right now. Please try again later.", err404?.message)

        val err422 = runCatching {
            FamGatewayApiClient.parseAiProxyResponse(
                422,
                false,
                """{"ok":false,"error":"I couldn't respond to that message. Please rephrase and try again.","errorCode":"UPSTREAM_SAFETY_BLOCK"}"""
            )
        }.exceptionOrNull()
        assertEquals("I couldn't respond to that message. Please rephrase and try again.", err422?.message)

        val busyMsg = "AI service is currently busy due to high demand. Please wait a moment and try again."
        assertEquals(busyMsg, sanitizeTechnicalErrorText(busyMsg, "Fallback"))

        val modelMsg = "The configured AI model is temporarily unavailable. Please try again shortly."
        assertEquals(modelMsg, sanitizeTechnicalErrorText(modelMsg, "Fallback"))

        val secretLeak = "AI provider authentication failed Bearer secret123456"
        assertEquals("Fallback", sanitizeTechnicalErrorText(secretLeak, "Fallback"))

        val uuidLeak = "AI service is currently busy 550e8400-e29b-41d4-a716-446655440000"
        assertEquals("Fallback", sanitizeTechnicalErrorText(uuidLeak, "Fallback"))
    }
}
