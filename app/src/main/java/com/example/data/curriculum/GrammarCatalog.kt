package com.example.data.curriculum

data class GrammarTopic(
    val id: String,
    val title: String,
    val cefrLevel: String,
    val simpleExplanation: String,
    val bengaliExplanation: String,
    val examples: List<String>,
    val practicePrompt: String,
    val expectedHint: String,
    val quiz: List<McqQuestion>
)

object GrammarCatalog {
    val topics: List<GrammarTopic> = listOf(
        GrammarTopic(
            id = "gram_all_tenses",
            title = "All English Tenses Overview",
            cefrLevel = "A2–B2",
            simpleExplanation = "English has 3 main time frames (Present, Past, Future) × 4 aspects (Simple, Continuous, Perfect, Perfect Continuous) = 12 tenses.",
            bengaliExplanation = "ইংরেজিতে ৩টি প্রধান কাল (Present, Past, Future) এবং প্রতিটির ৪টি রূপ (Simple, Continuous, Perfect, Perfect Continuous) মিলে মোট ১২টি Tense রয়েছে।",
            examples = listOf(
                "Present Simple: I speak English daily.",
                "Present Continuous: I am speaking right now.",
                "Present Perfect: I have spoken with my tutor.",
                "Past Simple: I spoke clearly yesterday."
            ),
            practicePrompt = "Rewrite 'She writes a journal' in Present Continuous.",
            expectedHint = "She is writing a journal.",
            quiz = listOf(
                McqQuestion("Which tense expresses an action happening right now?", listOf("Present Continuous", "Present Simple", "Past Perfect", "Future Simple"), 0, "Present Continuous (am/is/are + -ing) describes actions in progress now."),
                McqQuestion("Choose Present Perfect: 'They ___ finished the module.'", listOf("have", "has", "are", "did"), 0, "Plural subject 'They' takes 'have' + past participle.")
            )
        ),
        GrammarTopic(
            id = "gram_present_past_future",
            title = "Present, Past & Future Tenses",
            cefrLevel = "A1–B1",
            simpleExplanation = "Use Present for routines and truths, Past for completed time-bound events, and Future (will / going to) for plans and predictions.",
            bengaliExplanation = "দৈনন্দিন কাজে Present, নির্দিষ্ট অতীতে Past, এবং ভবিষ্যৎ পরিকল্পনায় 'going to' ও তাৎক্ষণিক সিদ্ধান্তে 'will' ব্যবহার করুন।",
            examples = listOf(
                "Present: The library opens at 8 AM.",
                "Past: We attended the seminar last Monday.",
                "Future: I am going to practice speaking tonight."
            ),
            practicePrompt = "Change 'He visits Delhi' to Past Simple.",
            expectedHint = "He visited Delhi.",
            quiz = listOf(
                McqQuestion("Pick the correct Past Simple sentence:", listOf("She bought a dictionary yesterday.", "She buy a dictionary yesterday.", "She has buy yesterday.", "She buying yesterday."), 0, "'Bought' is the irregular past form of 'buy'.")
            )
        ),
        GrammarTopic(
            id = "gram_active_passive",
            title = "Active & Passive Voice",
            cefrLevel = "B1",
            simpleExplanation = "Active voice emphasizes the doer (Subject + Verb + Object). Passive voice emphasizes the receiver or action (Object + be + V3).",
            bengaliExplanation = "Active Voice-এ কর্তা প্রধান, আর Passive Voice-এ কর্ম বা কাজের ফলাফল প্রধান হয় (am/is/are/was/were + V3)।",
            examples = listOf(
                "Active: The mentor praised the student.",
                "Passive: The student was praised by the mentor.",
                "Passive: English is spoken worldwide."
            ),
            practicePrompt = "Convert to Passive: 'Arif wrote this essay.'",
            expectedHint = "This essay was written by Arif.",
            quiz = listOf(
                McqQuestion("Passive of 'They make these shoes in Italy':", listOf("These shoes are made in Italy.", "These shoes were make in Italy.", "Italy made these shoes.", "These shoes making in Italy."), 0, "Present passive uses 'are + past participle (made)'.")
            )
        ),
        GrammarTopic(
            id = "gram_direct_indirect",
            title = "Direct & Indirect Speech",
            cefrLevel = "B1–B2",
            simpleExplanation = "Direct speech quotes exact words inside quotation marks. Indirect (reported) speech shifts pronouns, time words, and moves tense one step back.",
            bengaliExplanation = "অন্যের কথা সরাসরি বললে Direct Speech, আর নিজের ভাষায় বর্ণনা করলে Indirect Speech হয় (যেখানে Tense এক ধাপ Past-এ যায়)।",
            examples = listOf(
                "Direct: Rina said, \"I am ready.\"",
                "Indirect: Rina said that she was ready.",
                "Indirect: He asked if I liked the course."
            ),
            practicePrompt = "Report: Sam said, \"I will call you tomorrow.\"",
            expectedHint = "Sam said that he would call me the next day.",
            quiz = listOf(
                McqQuestion("Reported form of 'She said, \"I love music.\"':", listOf("She said that she loved music.", "She said I love music.", "She told she loving music.", "She says loved music."), 0, "'love' shifts back to 'loved' when reporting in the past.")
            )
        ),
        GrammarTopic(
            id = "gram_articles",
            title = "Articles (A, An, The)",
            cefrLevel = "A1–B1",
            simpleExplanation = "Use 'a' before consonant sounds, 'an' before vowel sounds, and 'the' for specific or unique nouns known to listener and speaker.",
            bengaliExplanation = "অনির্দিষ্ট একবচন শব্দে consonant ধ্বনির আগে 'a', vowel ধ্বনির আগে 'an', এবং নির্দিষ্ট বা একক বস্তুতে 'the' বসে।",
            examples = listOf(
                "An hour, a university, an honest person.",
                "The sun rises in the east.",
                "Please pass me the blue pen on your desk."
            ),
            practicePrompt = "Fill in: 'She works at ___ university in Dhaka.'",
            expectedHint = "a university (starts with /juː/ consonant sound)",
            quiz = listOf(
                McqQuestion("Choose correctly: 'Wait ___ hour before checking.'", listOf("an", "a", "the", "one of"), 0, "'Hour' begins with a silent 'h' and a vowel sound /aʊər/.")
            )
        ),
        GrammarTopic(
            id = "gram_prepositions",
            title = "Prepositions",
            cefrLevel = "A2–B1",
            simpleExplanation = "Prepositions show relationships of time (at 5 PM, on Monday, in May), place (in, on, at, between, among), and direction (to, into, through).",
            bengaliExplanation = "সময়, স্থান ও দিক বোঝাতে Preposition ব্যবহৃত হয়: নির্দিষ্ট সময়ে at, দিনে on, মাস/বছরে in বসে।",
            examples = listOf(
                "Let's meet at noon on Tuesday in the lobby.",
                "She divided the notes between the two teams.",
                "He walked across the bridge."
            ),
            practicePrompt = "Fill in: 'The flight arrives ___ 6:45 AM ___ Sunday.'",
            expectedHint = "at 6:45 AM on Sunday",
            quiz = listOf(
                McqQuestion("Choose: 'She is very good ___ explaining grammar.'", listOf("at", "in", "on", "for"), 0, "The adjective 'good' collocates with 'at' for skills.")
            )
        ),
        GrammarTopic(
            id = "gram_conjunctions",
            title = "Conjunctions",
            cefrLevel = "A2–B1",
            simpleExplanation = "Coordinating (FANBOYS: for, and, nor, but, or, yet, so) join equal clauses; subordinating (although, because, while, unless) link dependent clauses.",
            bengaliExplanation = "দুটি শব্দ বা বাক্যাংশ যুক্ত করতে Conjunction ব্যবহৃত হয়—যেমন: কারণ বোঝাতে because, বিপরীত বোঝাতে although/but।",
            examples = listOf(
                "I studied late, so I slept early the next night.",
                "Although it was raining, we walked to the bookstore.",
                "Neither Maya nor Karim missed the deadline."
            ),
            practicePrompt = "Join using 'although': 'He was tired. He kept practicing.'",
            expectedHint = "Although he was tired, he kept practicing.",
            quiz = listOf(
                McqQuestion("Choose the right pair: 'Neither the teacher ___ the students knew.'", listOf("nor", "or", "and", "but"), 0, "'Neither' always pairs with 'nor'.")
            )
        ),
        GrammarTopic(
            id = "gram_parts_of_speech",
            title = "Parts of Speech",
            cefrLevel = "A1–A2",
            simpleExplanation = "The 8 core parts: Noun, Pronoun, Verb, Adjective, Adverb, Preposition, Conjunction, Interjection. Knowing a word's role stops sentence errors.",
            bengaliExplanation = "বাক্যে শব্দের কাজ অনুযায়ী ৮টি ভাগ রয়েছে: Noun, Pronoun, Verb, Adjective, Adverb, Preposition, Conjunction এবং Interjection।",
            examples = listOf(
                "Noun: clarity | Adjective: clear | Adverb: clearly",
                "Wow! (Interjection) That quick (Adj) runner moved swiftly (Adv)."
            ),
            practicePrompt = "Identify the part of speech of 'fluently' in 'She speaks fluently.'",
            expectedHint = "Adverb (modifies the verb 'speaks')",
            quiz = listOf(
                McqQuestion("Which word is an adjective in 'The warm tea calmed her'?", listOf("warm", "tea", "calmed", "her"), 0, "'Warm' describes the noun 'tea'.")
            )
        ),
        GrammarTopic(
            id = "gram_sva",
            title = "Subject-Verb Agreement",
            cefrLevel = "B1",
            simpleExplanation = "Singular subjects take singular verbs; plural subjects take plural verbs. Words like everyone, each, and news are singular!",
            bengaliExplanation = "Subject একবচন হলে Verb একবচন (is/has/plays) এবং বহুবচন হলে Verb বহুবচন (are/have/play) হয়। Everyone, Each সর্বদা singular।",
            examples = listOf(
                "Everyone in our club speaks two languages.",
                "The quality of these audio lessons is impressive.",
                "Neither the manager nor the engineers were informed."
            ),
            practicePrompt = "Choose: 'The news about the scholarship ___ (is/are) exciting.'",
            expectedHint = "is ('news' is uncountable singular)",
            quiz = listOf(
                McqQuestion("Pick the correct verb: 'Each of the exercises ___ helpful.'", listOf("is", "are", "were", "have"), 0, "'Each' takes a singular verb 'is'.")
            )
        ),
        GrammarTopic(
            id = "gram_clauses",
            title = "Clauses",
            cefrLevel = "B2",
            simpleExplanation = "Independent clauses stand alone as full sentences. Dependent clauses (relative, adverbial, noun clauses) add detail and need a main clause.",
            bengaliExplanation = "Independent Clause নিজেই পূর্ণ অর্থ প্রকাশ করে, আর Dependent Clause অর্থ সম্পূর্ণ করতে মূল Clause-এর ওপর নির্ভর করে।",
            examples = listOf(
                "Relative clause: The tutor who helped me is from Sylhet.",
                "Noun clause: What you practice daily shapes your fluency."
            ),
            practicePrompt = "Combine: 'I met a writer. She won an award.' using 'who'.",
            expectedHint = "I met a writer who won an award.",
            quiz = listOf(
                McqQuestion("Which part is a dependent clause in 'When the bell rang, students stood'?", listOf("When the bell rang", "students stood", "the bell", "stood"), 0, "'When the bell rang' cannot stand alone as a full sentence.")
            )
        ),
        GrammarTopic(
            id = "gram_conditionals",
            title = "Conditionals (0, 1st, 2nd, 3rd)",
            cefrLevel = "B1–C1",
            simpleExplanation = "Zero: facts (If + present, present). 1st: likely future (If + present, will). 2nd: unreal present (If + past, would). 3rd: unreal past (If + had V3, would have V3).",
            bengaliExplanation = "শর্তমূলক বাক্য ৪ ধরনের: সাধারণ সত্যে Zero, সম্ভাব্য ভবিষ্যতে 1st, বর্তমান কল্পনায় 2nd, এবং অতীত আফসোসে 3rd Conditional।",
            examples = listOf(
                "Zero: If you heat ice, it melts.",
                "1st: If you practice daily, you will improve fast.",
                "2nd: If I lived in Tokyo, I would walk everywhere.",
                "3rd: If she had left earlier, she wouldn't have missed the bus."
            ),
            practicePrompt = "Complete 3rd Conditional: 'If they had prepared, they ___ (win).'",
            expectedHint = "would have won",
            quiz = listOf(
                McqQuestion("Choose 2nd Conditional: 'If I ___ a bird, I would fly.'", listOf("were", "am", "will be", "had"), 0, "Formal/standard 2nd Conditional uses 'were' for all subjects.")
            )
        ),
        GrammarTopic(
            id = "gram_modals",
            title = "Modal Verbs",
            cefrLevel = "A2–B2",
            simpleExplanation = "Modals (can, could, may, might, must, should, would) express ability, permission, advice, obligation, or certainty. Never add -s or 'to' after them.",
            bengaliExplanation = "Modal Verb-এর পর সর্বদা Verb-এর base form বসে; কখনোই 'to' বা 's/es' যোগ হয় না।",
            examples = listOf(
                "You must submit the form before Friday.",
                "It might rain later this afternoon.",
                "Could you speak a bit slower, please?"
            ),
            practicePrompt = "Fix the error: 'He can speaks English very well.'",
            expectedHint = "He can speak English very well.",
            quiz = listOf(
                McqQuestion("Which expresses strong obligation?", listOf("must", "might", "could", "would"), 0, "'Must' expresses strong necessity or obligation.")
            )
        ),
        GrammarTopic(
            id = "gram_degrees",
            title = "Degrees of Comparison",
            cefrLevel = "A2–B1",
            simpleExplanation = "Positive (tall / careful), Comparative (taller / more careful + than), Superlative (the tallest / the most careful).",
            bengaliExplanation = "তুলনার ৩টি মাত্রা: Positive (সাধারণ), Comparative (দুইয়ের মধ্যে তুলনা), এবং Superlative (সবার চেয়ে সেরা)।",
            examples = listOf(
                "Positive: Dhaka is as vibrant as Mumbai.",
                "Comparative: This lesson is easier than the previous one.",
                "Superlative: That was the most inspiring talk of the year."
            ),
            practicePrompt = "Make Comparative of 'good' and 'useful'.",
            expectedHint = "better, more useful",
            quiz = listOf(
                McqQuestion("Choose the correct superlative:", listOf("She is the most confident speaker here.", "She is most confident speaker.", "She is the more confident speaker.", "She is confidentest."), 0, "Superlative requires 'the' before 'most + adjective'.")
            )
        ),
        GrammarTopic(
            id = "gram_transformation",
            title = "Sentence Transformation",
            cefrLevel = "B2",
            simpleExplanation = "Transforming affirmative to negative, simple to complex, or exclamatory to assertive without changing the original meaning.",
            bengaliExplanation = "মূল অর্থ ঠিক রেখে বাক্যের গঠন পরিবর্তন করা (যেমন: Affirmative থেকে Negative বা Simple থেকে Complex)।",
            examples = listOf(
                "Affirmative: Everyone likes honesty. -> Negative: Nobody dislikes honesty.",
                "Too...to -> So...that: He is too tired to walk. -> He is so tired that he cannot walk."
            ),
            practicePrompt = "Transform using 'so...that': 'The box is too heavy to lift.'",
            expectedHint = "The box is so heavy that I/one cannot lift it.",
            quiz = listOf(
                McqQuestion("Meaning-preserving negative of 'Only Rashed passed':", listOf("None but Rashed passed.", "Everyone passed.", "Rashed never passed.", "No one likes Rashed."), 0, "'Only' for a person transforms to 'None but'.")
            )
        ),
        GrammarTopic(
            id = "gram_questions",
            title = "Question Formation & Tags",
            cefrLevel = "A2–B1",
            simpleExplanation = "Invert auxiliary + subject for questions. For question tags, positive statements take negative tags and vice versa.",
            bengaliExplanation = "প্রশ্নবোধক বাক্যে সাহায্যকারী ক্রিয়া Subject-এর আগে আসে। Question Tag-এ মূল বাক্য হ্যাঁ-বোধক হলে Tag না-বোধক হয়।",
            examples = listOf(
                "How long have you been learning English?",
                "You live in Chattogram, don't you?",
                "She wasn't late, was she?"
            ),
            practicePrompt = "Add a question tag: 'They finished early, ___?'",
            expectedHint = "didn't they?",
            quiz = listOf(
                McqQuestion("Correct question tag: 'He is your cousin, ___?'", listOf("isn't he", "is he", "doesn't he", "aren't he"), 0, "Positive 'is' takes negative tag 'isn't he'.")
            )
        ),
        GrammarTopic(
            id = "gram_common_mistakes",
            title = "Common Grammar Mistakes",
            cefrLevel = "A2–B2",
            simpleExplanation = "Watch out for common traps: 'I am agree' -> 'I agree'; 'discuss about' -> 'discuss'; 'return back' -> 'return'; 'informations' -> 'information'.",
            bengaliExplanation = "সচরাচর ভুলগুলো এড়িয়ে চলুন: 'I am agree' নয় 'I agree', 'discuss about' নয় শুধু 'discuss', এবং 'informations' নয় 'information'।",
            examples = listOf(
                "Wrong: Let's discuss about the plan. -> Right: Let's discuss the plan.",
                "Wrong: I didn't went there. -> Right: I didn't go there.",
                "Wrong: Please revert back soon. -> Right: Please reply soon."
            ),
            practicePrompt = "Correct: 'He didn't knew the answer.'",
            expectedHint = "He didn't know the answer.",
            quiz = listOf(
                McqQuestion("Which sentence is 100% correct?", listOf("I look forward to meeting you.", "I look forward to meet you.", "I am agree with you.", "She gave me many advices."), 0, "'Look forward to' is followed by a gerund (-ing).")
            )
        )
    )
}
