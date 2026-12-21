package com.example

import com.example.ai.cleanTextForSpeech
import com.example.ai.coachStyleDirective
import com.example.ai.extractPartialJsonStringField
import com.example.ai.parseAnimatedTutorStreamOutput
import com.example.ai.parseVoiceCallStreamOutput
import com.example.ui.viewmodel.ANIMATED_TUTOR_AVATARS
import com.example.ui.viewmodel.AnimatedTutorLanguageMode
import com.example.ui.viewmodel.AnimatedTutorUiState
import com.example.ui.viewmodel.CallVoiceSpeedMode
import com.example.ui.viewmodel.TutorEmotion
import com.example.ui.viewmodel.VOICE_CALL_PERSONAS
import com.example.ui.viewmodel.VoiceCallState
import com.example.ui.viewmodel.formatVoiceCallDuration
import com.example.ui.viewmodel.isTransientVoiceCallRecognitionNotice
import com.example.voice.StartupSoundPlayer
import com.example.voice.containsBengaliScript
import com.example.voice.splitBilingualSpeechSegments
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FastAiAndVoiceTest {

    @Test
    fun extractPartialJsonStringField_handlesIncompleteAndEscapedChunks() {
        assertNull(extractPartialJsonStringField("{\"hasMistake\": false", "conversationalReply"))

        val chunk1 = "{\"conversationalReply\": \"Hello! You said \\\"I am go"
        assertEquals(
            "Hello! You said \"I am go",
            extractPartialJsonStringField(chunk1, "conversationalReply")
        )

        val chunk2 = "{\"conversationalReply\": \"Great job!\\nTry again.\", \"hasMistake\": false}"
        assertEquals(
            "Great job!\nTry again.",
            extractPartialJsonStringField(chunk2, "conversationalReply")
        )

        val unicodeChunk = "{\"conversationalReply\": \"\\u09AC\\u09BE\\u0982\\u09B2\\u09BE test"
        assertEquals(
            "বাংলা test",
            extractPartialJsonStringField(unicodeChunk, "conversationalReply")
        )
    }

    @Test
    fun cleanTextForSpeech_stripsMarkdownAndRespectsSentenceBoundary() {
        val raw = "**Teacher's Tip:**\n- Use *Present Perfect* with `have`.\n# Practice\nSay: I have lived here since 2020."
        val cleaned = cleanTextForSpeech(raw)
        assertEquals(
            "Teacher's Tip: Use Present Perfect with have. Practice Say: I have lived here since 2020.",
            cleaned
        )

        val longText = "First sentence is super helpful for your speaking fluency today and builds confidence. " +
            "Second sentence adds another clear tip for daily English conversation practice with your tutor. " +
            "Third sentence keeps going well past the limit so truncation cleanly stops at a sentence end."
        val truncated = cleanTextForSpeech(longText, maxChars = 190)
        assertEquals(
            "First sentence is super helpful for your speaking fluency today and builds confidence. Second sentence adds another clear tip for daily English conversation practice with your tutor.",
            truncated
        )
    }

    @Test
    fun startupSoundSynthesizer_producesValidNonSilentPcm16Audio() {
        val chimes = listOf(
            StartupSoundPlayer.buildStartupChimePcm(),
            StartupSoundPlayer.buildSlideChimePcm(),
            StartupSoundPlayer.buildSuccessChimePcm(),
            StartupSoundPlayer.buildCallConnectChimePcm(),
            StartupSoundPlayer.buildCallEndTonePcm()
        )
        chimes.forEach { pcm ->
            assertTrue("PCM buffer must not be empty", pcm.isNotEmpty())
            assertEquals("PCM16 buffer must have even byte count", 0, pcm.size % 2)
            var hasNonZeroSample = false
            for (i in pcm.indices step 2) {
                val sample = ((pcm[i + 1].toInt() shl 8) or (pcm[i].toInt() and 0xFF)).toShort()
                if (sample.toInt() != 0) {
                    hasNonZeroSample = true
                    break
                }
            }
            assertTrue("Synthesized chime must contain audible waveform samples", hasNonZeroSample)
        }
    }

    @Test
    fun coachStyleDirective_mapsAdvancedAndSpecializedModes() {
        assertTrue(coachStyleDirective("ADVANCED_COACH").contains("IELTS/C2"))
        assertTrue(coachStyleDirective("INTERVIEW_PRO").contains("Executive"))
        assertTrue(coachStyleDirective("FRIENDLY_MENTOR").contains("Friendly"))
    }

    @Test
    fun voiceCallState_defaultsToSiaInstantAndParsesFastStreamLines() {
        val state = VoiceCallState()
        assertFalse(state.isActive)
        assertEquals("Sia", state.selectedPersona.displayName)
        assertEquals("Kore", state.selectedPersona.voiceName)
        assertEquals(CallVoiceSpeedMode.INSTANT, state.voiceMode)
        assertTrue(VOICE_CALL_PERSONAS.size >= 4)

        assertEquals("0:00", formatVoiceCallDuration(0))
        assertEquals("0:18", formatVoiceCallDuration(18))
        assertEquals("2:05", formatVoiceCallDuration(125))

        assertTrue(isTransientVoiceCallRecognitionNotice("Didn't catch that clearly. Please tap the mic and try again."))
        assertTrue(isTransientVoiceCallRecognitionNotice("No speech detected. Tap the mic when ready."))
        assertTrue(isTransientVoiceCallRecognitionNotice("Speech recognizer stopped."))
        assertFalse(isTransientVoiceCallRecognitionNotice("Microphone permission is required."))
        assertFalse(isTransientVoiceCallRecognitionNotice(null))

        val parsed = parseVoiceCallStreamOutput(
            """
            REPLY: Nice to meet you, Nikhil! What do you enjoy doing in your free time?
            TIP: Better: "Hi, I'm Nikhil."
            BN: সংক্ষেপে "Hi, I'm Nikhil" বললে আরও স্বাভাবিক শোনায়।
            """.trimIndent()
        )
        assertEquals("Nice to meet you, Nikhil! What do you enjoy doing in your free time?", parsed.reply)
        assertEquals("Better: \"Hi, I'm Nikhil.\"", parsed.correctionTip)
        assertTrue(parsed.bengaliHint.contains("Nikhil"))

        val naturalParsed = parseVoiceCallStreamOutput(
            """
            REPLY: That sounds awesome! Tell me more.
            TIP: OK
            BN: -
            """.trimIndent()
        )
        assertEquals("That sounds awesome! Tell me more.", naturalParsed.reply)
        assertEquals("", naturalParsed.correctionTip)
        assertEquals("", naturalParsed.bengaliHint)
    }

    @Test
    fun animatedTutor_parsesSuggestionsAndDefaultsCorrectly() {
        val uiState = AnimatedTutorUiState()
        assertFalse(uiState.isActive)
        assertEquals("Clara", uiState.selectedAvatar.displayName)
        assertEquals(TutorEmotion.WARM, uiState.currentEmotion)
        assertEquals("en-US", uiState.micLanguageTag)
        assertTrue(ANIMATED_TUTOR_AVATARS.size >= 4)
        assertTrue(AnimatedTutorLanguageMode.entries.contains(AnimatedTutorLanguageMode.ENGLISH_ONLY))
        assertTrue(AnimatedTutorLanguageMode.entries.contains(AnimatedTutorLanguageMode.BENGALI_BRIDGE))
        assertTrue(AnimatedTutorLanguageMode.entries.contains(AnimatedTutorLanguageMode.LEARN_BENGALI))

        val parsed = parseAnimatedTutorStreamOutput(
            """
            EMOTION: EMPATHETIC
            REPLY: Awesome choice! What would you like to talk about first?
            TIP: Better: "I would like to practice daily English."
            NATIVE: এটি আরও স্বাভাবিক শোনায়।
            SUGGESTIONS: Talk about my day | Practice job interview | Ask me a question
            """.trimIndent()
        )
        assertEquals("EMPATHETIC", parsed.emotion)
        assertEquals(TutorEmotion.EMPATHETIC, TutorEmotion.fromTag(parsed.emotion))
        assertEquals("Awesome choice! What would you like to talk about first?", parsed.reply)
        assertEquals("Better: \"I would like to practice daily English.\"", parsed.correctionTip)
        assertTrue(parsed.nativeTip.isNotBlank())
        assertEquals(3, parsed.suggestedReplies.size)
        assertEquals("Talk about my day", parsed.suggestedReplies[0])
    }

    @Test
    fun voiceCall_parsesEmotionAndBengalScriptHelpersWork() {
        val callParsed = parseVoiceCallStreamOutput(
            """
            EMOTION: CURIOUS
            REPLY: Oh really? Tell me how your morning started!
            TIP: OK
            BN: আপনার সকাল কেমন শুরু হলো বলুন তো!
            """.trimIndent()
        )
        assertEquals("CURIOUS", callParsed.emotion)
        assertEquals(TutorEmotion.CURIOUS, TutorEmotion.fromTag(callParsed.emotion))
        assertEquals("Oh really? Tell me how your morning started!", callParsed.reply)
        assertTrue(callParsed.bengaliHint.contains("সকাল"))

        assertFalse(containsBengaliScript("Hello, how are you today?"))
        assertTrue(containsBengaliScript("আপনি কেমন আছেন?"))

        val pureEn = splitBilingualSpeechSegments("Good morning friend!")
        assertEquals(1, pureEn.size)
        assertFalse(pureEn[0].second)

        val pureBn = splitBilingualSpeechSegments("আমি ভালো আছি, ধন্যবাদ!")
        assertEquals(1, pureBn.size)
        assertTrue(pureBn[0].second)

        val mixed = splitBilingualSpeechSegments("Try saying: কেমন আছো? That sounds warm!")
        assertTrue("Mixed bilingual speech should split into multiple segments", mixed.size >= 2)
        assertTrue("Mixed segments should contain at least one Bengali segment", mixed.any { it.second })
        assertTrue("Mixed segments should contain at least one English segment", mixed.any { !it.second })
    }
}
