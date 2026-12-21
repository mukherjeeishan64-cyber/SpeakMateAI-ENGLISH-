package com.example.data.curriculum

data class AssessmentSet(
    val id: String,
    val testType: String, // PLACEMENT, GRAMMAR, VOCABULARY, LISTENING, READING, SPEAKING, DAILY_QUIZ, WEEKLY, MONTHLY
    val title: String,
    val subtitle: String,
    val cefrRange: String,
    val questions: List<McqQuestion>,
    val listeningPassage: String? = null
)

object AssessmentsCatalog {
    val placementTest = AssessmentSet(
        id = "placement_cefr",
        testType = "PLACEMENT",
        title = "CEFR English Placement Test",
        subtitle = "10 adaptive diagnostic questions to pinpoint your A1–C2 level and build your path.",
        cefrRange = "A1–C2",
        questions = listOf(
            McqQuestion("1. Hello! ___ is your name?", listOf("What", "Who", "Where", "How"), 0, "'What is your name?' is standard A1 introduction."),
            McqQuestion("2. She ___ to work by train every morning.", listOf("goes", "go", "going", "gone"), 0, "Third-person singular takes -es in Present Simple."),
            McqQuestion("3. Yesterday we ___ a fascinating documentary.", listOf("watched", "watch", "are watching", "have watch"), 0, "Completed past action uses Past Simple."),
            McqQuestion("4. Have you ___ been to Cox's Bazar?", listOf("ever", "never not", "always not", "since"), 0, "'Have you ever...' asks about life experience."),
            McqQuestion("5. Although it was raining, we ___ our morning walk.", listOf("continued", "continue to", "continuing", "were continue"), 0, "Consistent past narrative verb."),
            McqQuestion("6. If I ___ more free time, I would practice public speaking daily.", listOf("had", "have", "will have", "am having"), 0, "2nd Conditional uses Past Simple in the if-clause."),
            McqQuestion("7. The quarterly report ___ by the finance team yesterday.", listOf("was finalized", "finalized", "has finalize", "is finalizing"), 0, "Past Passive voice focuses on the report."),
            McqQuestion("8. I look forward to ___ with your engineering team.", listOf("collaborating", "collaborate", "collaborated", "be collaborate"), 0, "'Look forward to' takes a gerund (-ing)."),
            McqQuestion("9. Seldom ___ such a pragmatic and eloquent presentation.", listOf("have I heard", "I have heard", "did I heard", "was I hear"), 0, "Negative adverb inversion (C1)."),
            McqQuestion("10. The findings ___ suggest that deliberate practice outperforms passive review.", listOf("appear to", "appearing", "must to", "are seem to"), 0, "Academic hedging with 'appear to' (C1–C2).")
        )
    )

    val allAssessments: List<AssessmentSet> = listOf(
        placementTest,
        AssessmentSet(
            id = "daily_quiz",
            testType = "DAILY_QUIZ",
            title = "Daily 5-Minute Challenge",
            subtitle = "Quick mixed grammar, spoken phrasing, and vocabulary drill.",
            cefrRange = "A2–B2",
            questions = listOf(
                McqQuestion("Which response sounds most natural when asked 'How have you been?'", listOf("Pretty good, thanks! Keeping busy.", "I am fine thank you and you?", "Good morning.", "Yes I have."), 0, "Natural conversational English uses relaxed phrasing."),
                McqQuestion("Choose the correct preposition: 'I'm interested ___ AI engineering.'", listOf("in", "on", "at", "with"), 0, "'Interested' always pairs with 'in'."),
                McqQuestion("Meaning of 'Concise':", listOf("Clear and brief", "Very noisy", "Extremely long", "Confusing"), 0, "Concise means expressing much in few clear words."),
                McqQuestion("Fix: 'Let's discuss about the project.'", listOf("Let's discuss the project.", "Let's discussing about.", "Let's discuss on it.", "Let's to discuss."), 0, "'Discuss' does not take 'about'.")
            )
        ),
        AssessmentSet(
            id = "grammar_master_test",
            testType = "GRAMMAR",
            title = "Grammar Master Proficiency Test",
            subtitle = "Tenses, conditionals, passive voice, and sentence accuracy.",
            cefrRange = "A2–C1",
            questions = listOf(
                McqQuestion("Neither the teacher nor the students ___ present.", listOf("were", "was", "is", "has been"), 0, "With neither/nor, verb agrees with the closer subject ('students')."),
                McqQuestion("She asked me where ___.", listOf("I lived", "did I live", "do I live", "live I"), 0, "Embedded indirect questions use statement word order."),
                McqQuestion("If they had left on time, they ___ missed the train.", listOf("wouldn't have", "won't have", "didn't", "wouldn't"), 0, "3rd Conditional uses 'would(n't) have + V3'."),
                McqQuestion("He is ___ honest colleague.", listOf("an", "a", "the", "few"), 0, "Silent 'h' in 'honest' starts with a vowel sound.")
            )
        ),
        AssessmentSet(
            id = "vocab_power_test",
            testType = "VOCABULARY",
            title = "Vocabulary Power Assessment",
            subtitle = "Synonyms, antonyms, and Bengali meaning recall.",
            cefrRange = "B1–C1",
            questions = listOf(
                McqQuestion("Bengali meaning of 'Resilient':", listOf("দৃঢ়চেতা / সহনশীল", "ভীতু", "অলস", "বিরক্তিকর"), 0, "Resilient means able to bounce back strongly."),
                McqQuestion("Synonym of 'Pragmatic':", listOf("Practical", "Fictional", "Careless", "Fragile"), 0, "Pragmatic means realistic and practical."),
                McqQuestion("Antonym of 'Scarce':", listOf("Ubiquitous", "Rare", "Tiny", "Empty"), 0, "Ubiquitous means found everywhere."),
                McqQuestion("Which word means 'make less severe'?", listOf("Mitigate", "Aggravate", "Exaggerate", "Provoke"), 0, "Mitigate means to lessen severity or risk.")
            )
        ),
        AssessmentSet(
            id = "listening_lab_test",
            testType = "LISTENING",
            title = "Listening Comprehension Test",
            subtitle = "Listen to the spoken audio passage via TTS, then answer.",
            cefrRange = "B1",
            listeningPassage = "Good morning everyone! Today's community workshop will begin at ten fifteen in Room B instead of the main hall, because technicians are upgrading the projector. Please bring your workbook, and remember that lunch will be served at twelve thirty near the courtyard garden.",
            questions = listOf(
                McqQuestion("Where will today's workshop take place?", listOf("Room B", "Main hall", "Courtyard garden", "Online"), 0, "It moved to Room B while the projector is upgraded."),
                McqQuestion("What time does the workshop start?", listOf("10:15", "12:30", "9:00", "2:00"), 0, "It begins at ten fifteen (10:15)."),
                McqQuestion("Where is lunch served?", listOf("Near the courtyard garden", "In Room B", "At the station", "In the main hall"), 0, "Lunch is served at 12:30 near the courtyard garden.")
            )
        ),
        AssessmentSet(
            id = "reading_comprehension_test",
            testType = "READING",
            title = "Reading Comprehension Test",
            subtitle = "Analyze passage details, tone, and main arguments.",
            cefrRange = "B2",
            listeningPassage = "Passage: Deliberate speaking practice differs sharply from passive listening. While watching English films trains your ear to recognize rhythm and idioms, only active output forces your brain to retrieve vocabulary under real-time pressure. Even five minutes of summarizing a story aloud rewires recall pathways.",
            questions = listOf(
                McqQuestion("According to the passage, what does active speaking force your brain to do?", listOf("Retrieve vocabulary under real-time pressure", "Skip listening altogether", "Memorize grammar tables silently", "Speak without rhythm"), 0, "Active output exercises real-time retrieval."),
                McqQuestion("What benefit does passive listening still provide?", listOf("Training your ear to rhythm and idioms", "Replacing speaking practice completely", "Instant public speaking mastery", "Writing essays"), 0, "Films train your ear for rhythm and idioms.")
            )
        ),
        AssessmentSet(
            id = "weekly_monthly_progress",
            testType = "WEEKLY",
            title = "Weekly & Monthly Milestone Check",
            subtitle = "Comprehensive check across grammar, workplace tone, and fluency.",
            cefrRange = "A2–C1",
            questions = listOf(
                McqQuestion("Best opener for an executive status update:", listOf("Our core milestone is on track; here are two metrics.", "Let me start with everything from 2019...", "Sorry I'm unprepared.", "Maybe it works."), 0, "Lead with the headline and concrete metrics."),
                McqQuestion("In STAR interviews, what should get the most detail?", listOf("Your Action and measurable Result", "The company history", "Other teams' mistakes", "Your hobbies"), 0, "Interviewers evaluate what YOU did and the result."),
                McqQuestion("Choose correct phrasing:", listOf("Despite the delay, we delivered high quality.", "Although the delay, we delivered.", "Despite of the delay, we delivered.", "Because delay, delivered."), 0, "'Despite' is followed directly by a noun phrase.")
            )
        )
    )

    fun recommendLevelFromPlacement(correct: Int, total: Int): String {
        val ratio = if (total == 0) 0f else correct.toFloat() / total
        return when {
            ratio >= 0.9f -> "C2"
            ratio >= 0.8f -> "C1"
            ratio >= 0.65f -> "B2"
            ratio >= 0.5f -> "B1"
            ratio >= 0.3f -> "A2"
            else -> "A1"
        }
    }
}
