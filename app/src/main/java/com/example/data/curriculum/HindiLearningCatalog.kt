package com.example.data.curriculum

import com.example.core.AppLanguage

data class HindiLessonNote(
    val lessonId: String,
    val englishExplanation: String,
    val bengaliExplanation: String,
    val hindiExplanation: String,
    val pronunciationGuide: String
) {
    fun explanationFor(language: AppLanguage): String = when (language) {
        AppLanguage.BENGALI -> bengaliExplanation
        AppLanguage.HINDI -> hindiExplanation
        AppLanguage.ENGLISH -> englishExplanation
    }
}

data class HindiVocabItem(
    val devanagari: String,
    val roman: String,
    val bengaliMeaning: String,
    val englishMeaning: String,
    val hindiDefinition: String,
    val exampleDevanagari: String,
    val exampleRoman: String,
    val category: String,
    val cefrLevel: String
) {
    fun meaningFor(language: AppLanguage): String = when (language) {
        AppLanguage.BENGALI -> bengaliMeaning
        AppLanguage.HINDI -> hindiDefinition
        AppLanguage.ENGLISH -> englishMeaning
    }

    fun toVocabItem(explanationLanguage: AppLanguage): VocabItem = VocabItem(
        word = "$devanagari ($roman)",
        phonetic = roman,
        bengaliMeaning = bengaliMeaning,
        englishDefinition = if (explanationLanguage == AppLanguage.HINDI) hindiDefinition else englishMeaning,
        exampleSentence = "$exampleDevanagari — $exampleRoman",
        synonyms = emptyList(),
        antonyms = emptyList(),
        category = category,
        cefrLevel = cefrLevel
    )
}

data class HindiGrammarDetail(
    val topicId: String,
    val hindiExplanation: String,
    val englishExplanation: String,
    val bengaliExplanation: String
) {
    fun explanationFor(language: AppLanguage): String = when (language) {
        AppLanguage.BENGALI -> bengaliExplanation
        AppLanguage.HINDI -> hindiExplanation
        AppLanguage.ENGLISH -> englishExplanation
    }
}

data class HindiTranslationExercise(
    val id: String,
    val cefrLevel: String,
    val promptEnglish: String,
    val promptBengali: String,
    val targetDevanagari: String,
    val targetRoman: String,
    val optionsDevanagari: List<String>,
    val correctIndex: Int,
    val explanationEnglish: String,
    val explanationBengali: String,
    val explanationHindi: String
) {
    fun promptFor(language: AppLanguage): String = when (language) {
        AppLanguage.BENGALI -> promptBengali
        AppLanguage.HINDI -> promptEnglish
        AppLanguage.ENGLISH -> promptEnglish
    }

    fun explanationFor(language: AppLanguage): String = when (language) {
        AppLanguage.BENGALI -> explanationBengali
        AppLanguage.HINDI -> explanationHindi
        AppLanguage.ENGLISH -> explanationEnglish
    }
}

/**
 * Complete Beginner (A1) to Advanced (C1) Hindi learning catalog.
 * Keeps target language (Hindi / Devanagari + Roman) strictly independent from the
 * learner's explanation/UI language (Bengali, Hindi, or English).
 */
object HindiLearningCatalog {

    val categories: List<String> = listOf(
        "Beginner Hindi (A1)",
        "Sentence Formation (A2)",
        "Intermediate Hindi (B1)",
        "Conversation Practice (B1)",
        "Advanced Hindi (B2–C1)"
    )

    private val lessonNotesMap: Map<String, HindiLessonNote> = mapOf(
        "hi_a1_01" to HindiLessonNote(
            lessonId = "hi_a1_01",
            englishExplanation = "Devanagari has 11 core vowels (स्वर) and 33 consonants (व्यंजन). Every syllable carries a top line (शिरोरेखा) and defaults to the short 'a' sound unless a vowel sign (मात्रा) modifies it.",
            bengaliExplanation = "দেবনাগরী লিপিতে ১১টি স্বরবর্ণ (स्वर) ও ৩৩টি ব্যঞ্জনবর্ণ (व्यंजन) রয়েছে। বাংলার মতোই প্রতিটি বর্ণের ওপর মাত্রা (शिरोरेखा) থাকে। ক=क, খ=ख, গ=ग—বাংলা জানা থাকলে হিন্দি পড়া অনেক সহজ!",
            hindiExplanation = "देवनागरी लिपि में 11 मूल स्वर और 33 व्यंजन होते हैं। मात्राएँ व्यंजन की ध्वनि बदलती हैं, जैसे क + ा = का, क + ि = कि, क + ी = की।",
            pronunciationGuide = "अ (a), आ (aa), इ (i), ई (ee), उ (u), ऊ (oo), ए (e), ऐ (ai), ओ (o), औ (au)"
        ),
        "hi_a1_02" to HindiLessonNote(
            lessonId = "hi_a1_02",
            englishExplanation = "Use 'आप' (aap) for respect with elders, strangers, and colleagues; 'तुम' (tum) for friends and peers; and 'तू' (tu) only for very close friends or younger kids. Pair with 'नमस्ते' (namaste) any time of day.",
            bengaliExplanation = "বড়দের বা অচেনা মানুষের সাথে 'आप' (আপ — বাংলা 'আপনি'), বন্ধুদের সাথে 'तुम' (তুম — বাংলা 'তুমি'), এবং খুব কাছের ছোটদের সাথে 'तू' (তু — বাংলা 'তুই') ব্যবহার করুন।",
            hindiExplanation = "बड़ों और अपरिचितों के लिए 'आप' (आदरसूचक), दोस्तों के लिए 'तुम', और बहुत करीबी या छोटों के लिए 'तू' का प्रयोग होता है।",
            pronunciationGuide = "नमस्ते (na-mas-te) • आप कैसे हैं? (aap kai-se hain?) • धन्यवाद (dhan-ya-vaad)"
        ),
        "hi_a1_03" to HindiLessonNote(
            lessonId = "hi_a1_03",
            englishExplanation = "Key everyday numbers and shopping phrases: एक (1), दो (2), तीन (3), पाँच (5), दस (10), सौ (100). Ask prices with 'यह कितने का है?' (masc.) or 'यह कितने की है?' (fem.).",
            bengaliExplanation = "দোকানে দাম জানতে বলুন: 'यह कितने का है?' (ইয়ে কিতনে কা হ্যায়? — এটার দাম কত?)। সংখ্যা: एक(১), दो(২), तीन(৩), पाँच(৫), दस(১০), सौ(১০০)।",
            hindiExplanation = "बाज़ार में कीमत पूछने के लिए कहें: 'यह कितने का है?' (पुल्लिंग) या 'यह कितने की है?' (स्त्रीलिंग)।",
            pronunciationGuide = "कितने का है? (kit-ne kaa hai?) • थोड़ा कम कीजिए (tho-daa kam kee-ji-ye)"
        ),
        "hi_a1_04" to HindiLessonNote(
            lessonId = "hi_a1_04",
            englishExplanation = "Introduce your family with 'मेरे' (masculine plural/respect), 'मेरा' (masculine singular), and 'मेरी' (feminine). Example: 'मेरा नाम...' (My name is...), 'मेरी माँ...' (My mother...).",
            bengaliExplanation = "পরিবারের পরিচয় দিতে: পুংলিঙ্গে 'मेरा' (মেরা), স্ত্রীলিঙ্গে 'मेरी' (মেরি), আর সম্মান বা বহুবচনে 'मेरे' (মেরে)। যেমন: 'मेरी माँ शिक्षक हैं।'",
            hindiExplanation = "परिवार का परिचय देने के लिए 'मेरा' (पुल्लिंग), 'मेरी' (स्त्रीलिंग) और 'मेरे' (बहुवचन/आदरसूचक) का उपयोग करें।",
            pronunciationGuide = "मेरे पिताजी (me-re pi-taa-jee) • मेरी बहन (me-ree ba-han)"
        ),
        "hi_a2_01" to HindiLessonNote(
            lessonId = "hi_a2_01",
            englishExplanation = "Hindi follows Subject + Object + Verb (SOV) order—just like Bengali! English says 'I drink tea', while Hindi says 'मैं चाय पीता हूँ' (I tea drink am).",
            bengaliExplanation = "হিন্দির বাক্য গঠন একেবারে বাংলার মতো: কর্তা + কর্ম + ক্রিয়া (SOV)! বাংলা: 'আমি চা খাই' → হিন্দি: 'मैं चाय पीता हूँ' (ছেলে) / 'मैं चाय पीती हूँ' (মেয়ে)।",
            hindiExplanation = "हिन्दी का वाक्य क्रम कर्ता + कर्म + क्रिया (SOV) होता है, जैसे: 'मैं किताब पढ़ता हूँ' या 'मैं किताब पढ़ती हूँ'।",
            pronunciationGuide = "मैं (main) + चाय (chaay) + पीता/पीती हूँ (pee-taa/pee-tee hoon)"
        ),
        "hi_a2_02" to HindiLessonNote(
            lessonId = "hi_a2_02",
            englishExplanation = "Common question words start with 'क' (k): क्या (what), कहाँ (where), कब (when), कौन (who), क्यों (why), कैसे (how), कितना (how much).",
            bengaliExplanation = "বাংলায় যেমন 'ক' দিয়ে প্রশ্ন (কী, কোথায়, কবে, কে, কেন), হিন্দিতেও 'क' দিয়ে: क्या (কী), कहाँ (কোথায়), कब (কখন), कौन (কে), क्यों (কেন), कैसे (কেমন)।",
            hindiExplanation = "प्रमुख प्रश्नवाचक शब्द: क्या, कहाँ, कब, कौन, क्यों, कैसे, कितना/कितनी।",
            pronunciationGuide = "आप कहाँ रहते हैं? (aap ka-haan rah-te hain?)"
        ),
        "hi_a2_03" to HindiLessonNote(
            lessonId = "hi_a2_03",
            englishExplanation = "Hindi uses postpositions (after the noun) instead of prepositions: में (in), पर (on), को (to/for), से (from/with), के लिए (for). Nouns before postpositions often shift to the oblique form.",
            bengaliExplanation = "ইংরেজির pre-position-এর বদলে হিন্দিতে বাংলার মতোই শব্দের পরে বিভক্তি বসে: में (এ/তে), पर (ওপরে), को (কে), से (থেকে/দিয়ে), के लिए (জন্য)।",
            hindiExplanation = "हिन्दी में परसर्ग (में, पर, को, से, के लिए) संज्ञा के बाद लगते हैं, जैसे 'मेज़ पर' या 'घर से'।",
            pronunciationGuide = "कमरे में (kam-re mein) • सुबह से (su-bah se)"
        ),
        "hi_a2_04" to HindiLessonNote(
            lessonId = "hi_a2_04",
            englishExplanation = "For daily routines, use Habitual Present: verb root + ता/ती/ते + हूँ/है/हैं. Use 'मैं' with हूँ, 'वह/यह' with है, and 'हम/आप/वे' with हैं.",
            bengaliExplanation = "প্রতিদিনের অভ্যাস বলতে ধাতু + ता (পুং) / ती (স্ত্রী) / ते (বহুবচন) + हूँ/है/हैं। যেমন: 'मैं रोज़ अभ्यास करता हूँ।'",
            hindiExplanation = "दैनिक दिनचर्या के लिए सामान्य वर्तमान काल (ता/ती/ते + हूँ/है/हैं) का प्रयोग करें।",
            pronunciationGuide = "मैं सुबह छह बजे उठता हूँ। (main su-bah chhah ba-je uth-taa hoon)"
        ),
        "hi_b1_01" to HindiLessonNote(
            lessonId = "hi_b1_01",
            englishExplanation = "Every Hindi noun is either masculine (पुल्लिंग) or feminine (स्त्रीलिंग). Adjectives ending in -आ and verbs agree with the noun's gender (बड़ा घर vs बड़ी गाड़ी).",
            bengaliExplanation = "হিন্দিতে প্রতিটি বিশেষ্য পুংলিঙ্গ অথবা স্ত্রীলিঙ্গ। সেই অনুযায়ী বিশেষণ ও ক্রিয়া বদলায়: 'बड़ा घर' (বড় বাড়ি - পুং), 'बड़ी किताब' (বড় বই - স্ত্রী)।",
            hindiExplanation = "हिन्दी में हर संज्ञा पुल्लिंग या स्त्रीलिंग होती है और विशेषण/क्रिया उसी के अनुसार बदलते हैं।",
            pronunciationGuide = "अच्छा दिन (ac-chhaa din) • अच्छी बात (ac-chhee baat)"
        ),
        "hi_b1_02" to HindiLessonNote(
            lessonId = "hi_b1_02",
            englishExplanation = "Past tense of transitive verbs takes 'ने' after the subject, and the verb agrees with the OBJECT's gender/number: 'मैंने किताब पढ़ी' (kitab is fem. -> पढ़ी!).",
            bengaliExplanation = "অতীতকালে সকর্মক ক্রিয়ার সাথে কর্তার পরে 'ने' বসে, আর ক্রিয়াটি কর্ম (object)-এর লিঙ্গ অনুযায়ী হয়! যেমন: 'मैंने चाय पी' (चाय স্ত্রীলিঙ্গ), 'मैंने खाना खाया' (खाना পুংলিঙ্গ)।",
            hindiExplanation = "भूतकाल में सकर्मक क्रिया के साथ कर्ता के बाद 'ने' लगता है और क्रिया कर्म के लिंग-वचन के अनुसार चलती है।",
            pronunciationGuide = "मैंने रोटी खाई। (mai-ne ro-tee khaa-ee)"
        ),
        "hi_b1_03" to HindiLessonNote(
            lessonId = "hi_b1_03",
            englishExplanation = "Future tense adds -ऊँगा/-ऊँगी (I), -ओगे/-ओगी (तुम), -एगा/-एगी (वह), and -एँगे/-एँगी (हम/आप/वे) to the verb root. Example: 'हम कल मिलेंगे।'",
            bengaliExplanation = "ভবিষ্যৎকালে ক্রিয়ার সাথে -ऊँगा/-ऊँगी (আমি), -एगा/-एगी (সে), -एँगे/-एँगी (আমরা/আপনারা) যোগ হয়। যেমন: 'मैं कल दिल्ली जाऊँगा/जाऊँगी।'",
            hindiExplanation = "भविष्यत् काल बनाने के लिए धातु में गा/गी/गे जोड़ा जाता है, जैसे 'हम कल मिलेंगे'।",
            pronunciationGuide = "हम कल मिलेंगे। (ham kal mi-len-ge)"
        ),
        "hi_b1_04" to HindiLessonNote(
            lessonId = "hi_b1_04",
            englishExplanation = "Practical dialogues for travel, shopping, and clinics: 'क्या यह ट्रेन मुंबई जाएगी?', 'मुझे थोड़ा बुख़ार है।', 'कृपया बिल दे दीजिए।'",
            bengaliExplanation = "ভ্রমণ, বাজার ও ডাক্তারের কাছে দরকারি বাক্য: 'मुझे बुख़ार है।' (আমার জ্বর হয়েছে), 'बिल दे दीजिए।' (বিলটা দিন)।",
            hindiExplanation = "यात्रा, खरीदारी और डॉक्टर से बातचीत के लिए विनम्र और स्पष्ट वाक्यों का अभ्यास करें।",
            pronunciationGuide = "कृपया धीरे बोलिए। (kri-pa-yaa dhee-re bo-li-ye)"
        ),
        "hi_b2_01" to HindiLessonNote(
            lessonId = "hi_b2_01",
            englishExplanation = "Workplace & interview Hindi favors crisp Sanskritized/polite verbs: 'प्रस्तुत करना' (present), 'समन्वय करना' (coordinate), 'मेरा अनुभव...' (my experience...).",
            bengaliExplanation = "অফিস ও ইন্টারভিউতে মার্জিত হিন্দি ব্যবহার করুন: 'प्रस्तुत करना' (উপস্থাপন করা), 'सहयोग' (সহযোগিতা), 'मेरा मानना है कि...' (আমার মনে হয় যে...)।",
            hindiExplanation = "कार्यस्थल और साक्षात्कार में स्पष्ट, विनम्र और औपचारिक शब्दावली का प्रयोग प्रभावी होता है।",
            pronunciationGuide = "मेरा मानना है कि... (me-raa maan-naa hai ki...)"
        ),
        "hi_b2_02" to HindiLessonNote(
            lessonId = "hi_b2_02",
            englishExplanation = "Advanced nuance comes from compound verbs (संयुक्त क्रिया): 'कर देना' (do completely), 'आ जाना' (arrive unexpectedly/easily), 'समझ लेना' (understand clearly), and classic idioms (मुहावरे).",
            bengaliExplanation = "অগ্রসর হিন্দি বলার জন্য যৌগিক ক্রিয়া (compound verbs) শিখুন: 'कर लेना' (করে নেওয়া), 'बता देना' (বলে দেওয়া), 'समझ पाना' (বুঝতে পারা)—ঠিক বাংলার মতোই!",
            hindiExplanation = "संयुक्त क्रियाएँ (कर लेना, बता देना, समझ जाना) और मुहावरे भाषा को स्वाभाविक और प्रभावशाली बनाते हैं।",
            pronunciationGuide = "मैं समझ गया हूँ। (main sa-majh ga-yaa hoon)"
        )
    )

    fun noteForLesson(lessonId: String): HindiLessonNote? = lessonNotesMap[lessonId]

    val lessons: List<CurriculumLesson> = listOf(
        CurriculumLesson(
            id = "hi_a1_01",
            indexInCategory = 1,
            category = "Beginner Hindi (A1)",
            cefrLevel = "A1",
            title = "Devanagari Vowels & Sounds (स्वर)",
            introduction = "Master the core Devanagari vowels and vowel signs (मात्रा) to read and pronounce Hindi confidently.",
            objectives = listOf(
                "Recognize 10 core Hindi vowels and matras",
                "Compare Hindi sounds with Bengali / English",
                "Pronounce basic two-syllable words clearly"
            ),
            explanation = lessonNotesMap.getValue("hi_a1_01").englishExplanation,
            bengaliNote = lessonNotesMap.getValue("hi_a1_01").bengaliExplanation,
            examples = listOf(
                "अ - अब (ab — now / এখন)",
                "आ - आम (aam — mango / আম)",
                "क + ा = का — काम (kaam — work / কাজ)",
                "क + ि = कि — किताब (kitaab — book / বই)"
            ),
            vocabulary = listOf(
                LessonVocab("आम (aam)", "আম / mango", "यह आम बहुत मीठा है।"),
                LessonVocab("किताब (kitaab)", "বই / book", "मेरी किताब मेज़ पर है।")
            ),
            questions = listOf(
                McqQuestion(
                    question = "Which vowel sign turns क (ka) into की (kee)?",
                    options = listOf("ी (बड़ी ई की मात्रा)", "ा (आ की मात्रा)", "ु (छोटा उ)", "े (ए)"),
                    correctIndex = 0,
                    explanation = "The long vowel sign ी (badi ee) turns क into की (kee)."
                )
            ),
            speakingPrompt = "Read aloud slowly: अ, आ, इ, ई, उ, ऊ, नमस्ते, किताब, आम।",
            durationMinutes = 6
        ),
        CurriculumLesson(
            id = "hi_a1_02",
            indexInCategory = 2,
            category = "Beginner Hindi (A1)",
            cefrLevel = "A1",
            title = "Greetings & Politeness (आप / तुम)",
            introduction = "Learn respectful greetings, introductions, and when to use आप vs तुम.",
            objectives = listOf(
                "Greet people naturally with नमस्ते and शुभ प्रभात",
                "Choose आप vs तुम accurately",
                "Introduce your name and ask how someone is"
            ),
            explanation = lessonNotesMap.getValue("hi_a1_02").englishExplanation,
            bengaliNote = lessonNotesMap.getValue("hi_a1_02").bengaliExplanation,
            examples = listOf(
                "नमस्ते! आप कैसे हैं? (Namaste! Aap kaise hain?)",
                "मेरा नाम रिया है। (Mera naam Riya hai.)",
                "आपसे मिलकर बहुत खुशी हुई। (Aapse milkar bahut khushi hui.)"
            ),
            vocabulary = listOf(
                LessonVocab("नमस्ते (namaste)", "নমস্কার / Hello", "नमस्ते जी, अंदर आइए।"),
                LessonVocab("धन्यवाद (dhanyavaad)", "ধন্যবাদ / Thank you", "आपकी मदद के लिए धन्यवाद।")
            ),
            questions = listOf(
                McqQuestion(
                    question = "Which pronoun should you use when speaking politely to a stranger or elder?",
                    options = listOf("आप (aap)", "तू (tu)", "वो (vo)", "मैं (main)"),
                    correctIndex = 0,
                    explanation = "आप (aap) is the respectful pronoun equivalent to Bengali 'আপনি'."
                )
            ),
            speakingPrompt = "Greet someone politely, say your name, and ask how they are doing in Hindi.",
            durationMinutes = 5
        ),
        CurriculumLesson(
            id = "hi_a1_03",
            indexInCategory = 3,
            category = "Beginner Hindi (A1)",
            cefrLevel = "A1",
            title = "Numbers, Time & Shopping",
            introduction = "Count in Hindi, tell time, and ask prices comfortably at markets and shops.",
            objectives = listOf(
                "Use numbers 1–10 and 100",
                "Ask prices politely with कितने का है",
                "Tell time using बजे (baje)"
            ),
            explanation = lessonNotesMap.getValue("hi_a1_03").englishExplanation,
            bengaliNote = lessonNotesMap.getValue("hi_a1_03").bengaliExplanation,
            examples = listOf(
                "अभी आठ बजे हैं। (Abhi aath baje hain — It is 8 o'clock.)",
                "इस शर्ट की कीमत कितनी है? (Is shirt ki keemat kitni hai?)",
                "कृपया थोड़ा कम कीजिए। (Kripya thoda kam kijiye.)"
            ),
            vocabulary = listOf(
                LessonVocab("कीमत (keemat)", "দাম / price", "इसकी कीमत दो सौ रुपये है।"),
                LessonVocab("बजे (baje)", "টা বাজে / o'clock", "मैं नौ बजे आऊँगा।")
            ),
            questions = listOf(
                McqQuestion(
                    question = "How do you politely ask 'How much is this?' in Hindi?",
                    options = listOf("यह कितने का है?", "यह कहाँ है?", "आप कौन हैं?", "अभी कितने बजे हैं?"),
                    correctIndex = 0,
                    explanation = "'यह कितने का है?' means 'How much does this cost?'"
                )
            ),
            speakingPrompt = "Ask a shopkeeper the price of two items and politely ask for a small discount.",
            durationMinutes = 6
        ),
        CurriculumLesson(
            id = "hi_a1_04",
            indexInCategory = 4,
            category = "Beginner Hindi (A1)",
            cefrLevel = "A1",
            title = "Family & Relationships (मेरा / मेरी / मेरे)",
            introduction = "Introduce your parents, siblings, and friends with correct possessive agreement.",
            objectives = listOf(
                "Use मेरा, मेरी, and मेरे properly",
                "Name common family relationships in Hindi"
            ),
            explanation = lessonNotesMap.getValue("hi_a1_04").englishExplanation,
            bengaliNote = lessonNotesMap.getValue("hi_a1_04").bengaliExplanation,
            examples = listOf(
                "मेरे परिवार में चार लोग हैं। (Mere parivaar mein chaar log hain.)",
                "मेरी बड़ी बहन कोलकाता में रहती है। (Meri badi behan Kolkata mein rehti hai.)"
            ),
            vocabulary = listOf(
                LessonVocab("परिवार (parivaar)", "পরিবার / family", "मेरा परिवार बहुत सहयोगी है।"),
                LessonVocab("बहन (behan)", "বোন / sister", "मेरी छोटी बहन पढ़ाई कर रही है।")
            ),
            questions = listOf(
                McqQuestion(
                    question = "Choose the correct possessive before माँ (mother, feminine):",
                    options = listOf("मेरी माँ", "मेरा माँ", "मेरे माँ", "हमारा माँ"),
                    correctIndex = 0,
                    explanation = "Feminine singular nouns take मेरी (meri)."
                )
            ),
            speakingPrompt = "Introduce two family members in Hindi using मेरा, मेरी, or मेरे.",
            durationMinutes = 5
        ),
        CurriculumLesson(
            id = "hi_a2_01",
            indexInCategory = 1,
            category = "Sentence Formation (A2)",
            cefrLevel = "A2",
            title = "Hindi SOV Word Order (कर्ता-कर्म-क्रिया)",
            introduction = "Build natural Hindi sentences by placing the verb at the end—just like Bengali.",
            objectives = listOf(
                "Arrange Subject + Object + Verb sentences",
                "Form simple positive and negative sentences with नहीं"
            ),
            explanation = lessonNotesMap.getValue("hi_a2_01").englishExplanation,
            bengaliNote = lessonNotesMap.getValue("hi_a2_01").bengaliExplanation,
            examples = listOf(
                "मैं हिन्दी सीख रहा हूँ। (Main Hindi seekh raha hoon.)",
                "वह रोज़ चाय नहीं पीती। (Vah roz chaay nahin peeti.)",
                "हम शाम को पार्क जाते हैं। (Ham shaam ko park jaate hain.)"
            ),
            vocabulary = listOf(
                LessonVocab("सीखना (seekhna)", "শেখা / to learn", "मुझे नई भाषाएँ सीखना पसंद है।"),
                LessonVocab("नहीं (nahin)", "না / not", "आज मुझे समय नहीं है।")
            ),
            questions = listOf(
                McqQuestion(
                    question = "Where does the main verb go in a standard Hindi statement?",
                    options = listOf("At the end of the sentence", "Before the subject", "Always first", "Only before the object"),
                    correctIndex = 0,
                    explanation = "Hindi uses Subject-Object-Verb (SOV) order, placing the verb at the end."
                )
            ),
            speakingPrompt = "Form 3 SOV Hindi sentences about what you eat, read, and watch.",
            durationMinutes = 7
        ),
        CurriculumLesson(
            id = "hi_a2_02",
            indexInCategory = 2,
            category = "Sentence Formation (A2)",
            cefrLevel = "A2",
            title = "Asking Questions (क्या / कहाँ / कब / कैसे)",
            introduction = "Ask natural follow-up questions using Hindi's 'क' question words.",
            objectives = listOf(
                "Master क्या, कहाँ, कब, कौन, क्यों, कैसे",
                "Form yes/no questions starting with क्या"
            ),
            explanation = lessonNotesMap.getValue("hi_a2_02").englishExplanation,
            bengaliNote = lessonNotesMap.getValue("hi_a2_02").bengaliExplanation,
            examples = listOf(
                "क्या आप हिन्दी बोलते हैं? (Kya aap Hindi bolte hain?)",
                "आपका घर कहाँ है? (Aapka ghar kahaan hai?)",
                "ट्रेन कब आएगी? (Train kab aaegi?)"
            ),
            vocabulary = listOf(
                LessonVocab("कहाँ (kahaan)", "কোথায় / where", "आप अभी कहाँ जा रहे हैं?"),
                LessonVocab("क्यों (kyon)", "কেন / why", "आप देर से क्यों आए?")
            ),
            questions = listOf(
                McqQuestion(
                    question = "Which word asks 'Where' in Hindi?",
                    options = listOf("कहाँ (kahaan)", "कब (kab)", "कौन (kaun)", "क्यों (kyon)"),
                    correctIndex = 0,
                    explanation = "कहाँ means 'where'; कब means 'when', कौन means 'who', and क्यों means 'why'."
                )
            ),
            speakingPrompt = "Ask 3 friendly questions to a new classmate using कहाँ, कब, and कैसे.",
            durationMinutes = 6
        ),
        CurriculumLesson(
            id = "hi_a2_03",
            indexInCategory = 3,
            category = "Sentence Formation (A2)",
            cefrLevel = "A2",
            title = "Postpositions (में / पर / को / से / के लिए)",
            introduction = "Connect nouns smoothly using postpositions placed right after the noun.",
            objectives = listOf(
                "Distinguish में (in), पर (on), को (to), and से (from/with)",
                "Use के लिए (for) in everyday phrases"
            ),
            explanation = lessonNotesMap.getValue("hi_a2_03").englishExplanation,
            bengaliNote = lessonNotesMap.getValue("hi_a2_03").bengaliExplanation,
            examples = listOf(
                "किताब मेज़ पर है। (Kitaab mez par hai.)",
                "मैं कोलकाता से हूँ। (Main Kolkata se hoon.)",
                "यह उपहार आपके लिए है। (Yah uphaar aapke liye hai.)"
            ),
            vocabulary = listOf(
                LessonVocab("मेज़ (mez)", "টেবিল / table", "चाय का कप मेज़ पर रखा है।"),
                LessonVocab("उपहार (uphaar)", "উপহার / gift", "मैंने दोस्त के लिए उपहार लिया।")
            ),
            questions = listOf(
                McqQuestion(
                    question = "Choose the right postposition: 'I am in the office' → मैं दफ़्तर ___ हूँ।",
                    options = listOf("में", "पर", "से", "को"),
                    correctIndex = 0,
                    explanation = "में means 'in / inside'."
                )
            ),
            speakingPrompt = "Describe where 3 objects in your room are using में and पर.",
            durationMinutes = 7
        ),
        CurriculumLesson(
            id = "hi_a2_04",
            indexInCategory = 4,
            category = "Sentence Formation (A2)",
            cefrLevel = "A2",
            title = "Daily Routines & Habitual Present",
            introduction = "Describe your morning-to-night routine naturally with ता/ती/ते + हूँ/है/हैं.",
            objectives = listOf(
                "Conjugate present habitual verbs by gender and number",
                "Chain daily actions with फिर (then) and बाद में (later)"
            ),
            explanation = lessonNotesMap.getValue("hi_a2_04").englishExplanation,
            bengaliNote = lessonNotesMap.getValue("hi_a2_04").bengaliExplanation,
            examples = listOf(
                "मैं सुबह सात बजे उठता/उठती हूँ।",
                "फिर मैं नाश्ता करता/करती हूँ और अभ्यास करता/करती हूँ।"
            ),
            vocabulary = listOf(
                LessonVocab("नाश्ता (naashta)", "জলখাবার / breakfast", "मैं आठ बजे नाश्ता करता हूँ।"),
                LessonVocab("अभ्यास (abhyaas)", "অনুশীলন / practice", "रोज़ दस मिनट अभ्यास कीजिए।")
            ),
            questions = listOf(
                McqQuestion(
                    question = "Complete: 'हम रोज़ हिन्दी ___ हैं।'",
                    options = listOf("बोलते", "बोलता", "बोली", "बोलूँगा"),
                    correctIndex = 0,
                    explanation = "Plural 'हम' takes the -ते ending (बोलते हैं)."
                )
            ),
            speakingPrompt = "Speak 4 sentences describing your typical morning routine in Hindi.",
            durationMinutes = 6
        ),
        CurriculumLesson(
            id = "hi_b1_01",
            indexInCategory = 1,
            category = "Intermediate Hindi (B1)",
            cefrLevel = "B1",
            title = "Gender & Adjective Agreement (पुल्लिंग / स्त्रीलिंग)",
            introduction = "Sound natural by matching adjectives and verbs with masculine and feminine Hindi nouns.",
            objectives = listOf(
                "Recognize common -आ (masc.) vs -ई (fem.) patterns",
                "Avoid common gender mismatches in spoken Hindi"
            ),
            explanation = lessonNotesMap.getValue("hi_b1_01").englishExplanation,
            bengaliNote = lessonNotesMap.getValue("hi_b1_01").bengaliExplanation,
            examples = listOf(
                "यह कमरा साफ़ और बड़ा है। (कमरा = masc.)",
                "यह किताब बहुत अच्छी है। (किताब = fem.)"
            ),
            vocabulary = listOf(
                LessonVocab("अच्छा / अच्छी (accha/acchi)", "ভালো / good", "आज मौसम बहुत अच्छा है।"),
                LessonVocab("कमरा (kamra)", "ঘর / room", "मेरा कमरा हवादार है।")
            ),
            questions = listOf(
                McqQuestion(
                    question = "Choose the correct phrase with किताब (feminine):",
                    options = listOf("नई किताब", "नया किताब", "नये किताब", "नए किताब"),
                    correctIndex = 0,
                    explanation = "किताब is feminine, so the adjective changes to नई (nayee)."
                )
            ),
            speakingPrompt = "Describe 2 masculine and 2 feminine objects around you with अच्छा/अच्छी or बड़ा/बड़ी.",
            durationMinutes = 8
        ),
        CurriculumLesson(
            id = "hi_b1_02",
            indexInCategory = 2,
            category = "Intermediate Hindi (B1)",
            cefrLevel = "B1",
            title = "Past Tense & the ने (Ergative) Rule",
            introduction = "Master one of Hindi's signature grammar features: using ने accurately in the past tense.",
            objectives = listOf(
                "Know when to attach ने to the subject",
                "Match the past verb to the object's gender/number"
            ),
            explanation = lessonNotesMap.getValue("hi_b1_02").englishExplanation,
            bengaliNote = lessonNotesMap.getValue("hi_b1_02").bengaliExplanation,
            examples = listOf(
                "मैंने एक फ़िल्म देखी। (फ़िल्म = fem. → देखी)",
                "हमने खाना खाया। (खाना = masc. → खाया)"
            ),
            vocabulary = listOf(
                LessonVocab("फ़िल्म (film)", "সিনেমা / movie", "कल हमने अच्छी फ़िल्म देखी।"),
                LessonVocab("खाना (khaana)", "খাবার / food", "मैंने घर का खाना खाया।")
            ),
            questions = listOf(
                McqQuestion(
                    question = "Complete: 'मैंने चाय ___।' (चाय is feminine)",
                    options = listOf("पी", "पिया", "पीते", "पियूँगा"),
                    correctIndex = 0,
                    explanation = "With ने, the verb agrees with the feminine object चाय → पी।"
                )
            ),
            speakingPrompt = "Share 3 things you ate, watched, or read yesterday using मैंने.",
            durationMinutes = 9
        ),
        CurriculumLesson(
            id = "hi_b1_03",
            indexInCategory = 3,
            category = "Intermediate Hindi (B1)",
            cefrLevel = "B1",
            title = "Future Tense & Making Plans",
            introduction = "Talk about tomorrow, next week, and personal goals using गा / गी / गे.",
            objectives = listOf(
                "Conjugate future tense for मैं, तुम, वह, हम, आप",
                "Make polite invitations with चलेंगे / मिलेंगे"
            ),
            explanation = lessonNotesMap.getValue("hi_b1_03").englishExplanation,
            bengaliNote = lessonNotesMap.getValue("hi_b1_03").bengaliExplanation,
            examples = listOf(
                "मैं कल सुबह जल्दी उठूँगा/उठूँगी।",
                "क्या आप हमारे साथ चलेंगे? (Kya aap hamaare saath chalenge?)"
            ),
            vocabulary = listOf(
                LessonVocab("कल (kal)", "আগামীকাল/গতকাল / tomorrow/yesterday", "हम कल फिर मिलेंगे।"),
                LessonVocab("योजना (yojana)", "পরিকল্পনা / plan", "इस सप्ताहांत की क्या योजना है?")
            ),
            questions = listOf(
                McqQuestion(
                    question = "Choose the future sentence for 'We will meet tomorrow':",
                    options = listOf("हम कल मिलेंगे।", "हम कल मिले।", "हम कल मिलते हैं।", "हम कल मिल रहे हैं।"),
                    correctIndex = 0,
                    explanation = "'मिलेंगे' is the future plural form of मिलना (to meet)."
                )
            ),
            speakingPrompt = "Tell your tutor 3 plans for this weekend in Hindi.",
            durationMinutes = 7
        ),
        CurriculumLesson(
            id = "hi_b1_04",
            indexInCategory = 4,
            category = "Conversation Practice (B1)",
            cefrLevel = "B1",
            title = "Market, Travel & Clinic Dialogues",
            introduction = "Handle everyday real-life conversations smoothly across India with polite Hindi.",
            objectives = listOf(
                "Ask for directions and ticket details",
                "Explain simple health symptoms politely",
                "Order food and ask for the bill"
            ),
            explanation = lessonNotesMap.getValue("hi_b1_04").englishExplanation,
            bengaliNote = lessonNotesMap.getValue("hi_b1_04").bengaliExplanation,
            examples = listOf(
                "मेट्रो स्टेशन यहाँ से कितनी दूर है?",
                "मुझे कल से हल्का बुख़ार और खांसी है।",
                "कृपया कम तीखा बनाइएगा।"
            ),
            vocabulary = listOf(
                LessonVocab("दूर (door)", "দূরে / far", "स्टेशन ज़्यादा दूर नहीं है।"),
                LessonVocab("बुख़ार (bukhaar)", "জ্বর / fever", "उन्हें कल से बुख़ार है।")
            ),
            questions = listOf(
                McqQuestion(
                    question = "How do you ask someone to speak a little more slowly?",
                    options = listOf("कृपया थोड़ा धीरे बोलिए।", "बहुत अच्छा है।", "यह कितने का है?", "मैं ठीक हूँ।"),
                    correctIndex = 0,
                    explanation = "धीरे (dheere) means 'slowly'; बोलिए is the polite imperative."
                )
            ),
            speakingPrompt = "Role-play asking for directions to the nearest railway station in Hindi.",
            durationMinutes = 8
        ),
        CurriculumLesson(
            id = "hi_b2_01",
            indexInCategory = 1,
            category = "Advanced Hindi (B2–C1)",
            cefrLevel = "B2",
            title = "Workplace, Office & Interview Hindi",
            introduction = "Communicate professionally in team meetings, client calls, and formal interviews.",
            objectives = listOf(
                "Use polite, formal Hindi expressions",
                "State opinions diplomatically with मेरा मानना है कि"
            ),
            explanation = lessonNotesMap.getValue("hi_b2_01").englishExplanation,
            bengaliNote = lessonNotesMap.getValue("hi_b2_01").bengaliExplanation,
            examples = listOf(
                "मेरे पिछले अनुभव से मैंने समय प्रबंधन सीखा है।",
                "मेरा मानना है कि हमें पहले ग्राहक की ज़रूरत समझनी चाहिए।"
            ),
            vocabulary = listOf(
                LessonVocab("अनुभव (anubhav)", "অভিজ্ঞতা / experience", "मुझे इस क्षेत्र में तीन वर्ष का अनुभव है।"),
                LessonVocab("समन्वय (samanvay)", "সমন্বয় / coordination", "टीम के बीच अच्छा समन्वय आवश्यक है।")
            ),
            questions = listOf(
                McqQuestion(
                    question = "Which phrase politely introduces your opinion in a meeting?",
                    options = listOf("मेरा मानना है कि…", "सुनो तुम…", "ऐसा ही होगा।", "गलत है।"),
                    correctIndex = 0,
                    explanation = "'मेरा मानना है कि…' means 'I believe that…' and sounds diplomatic."
                )
            ),
            speakingPrompt = "Answer 'अपने बारे में कुछ बताइए' (Tell me about yourself) in 4 polished Hindi sentences.",
            durationMinutes = 10
        ),
        CurriculumLesson(
            id = "hi_b2_02",
            indexInCategory = 2,
            category = "Advanced Hindi (B2–C1)",
            cefrLevel = "C1",
            title = "Compound Verbs & Natural Idioms (मुहावरे)",
            introduction = "Elevate your Hindi from textbook-correct to effortless, expressive, and fluent.",
            objectives = listOf(
                "Use compound verbs like कर लेना, बता देना, समझ जाना",
                "Apply everyday idioms naturally in conversation"
            ),
            explanation = lessonNotesMap.getValue("hi_b2_02").englishExplanation,
            bengaliNote = lessonNotesMap.getValue("hi_b2_02").bengaliExplanation,
            examples = listOf(
                "चिंता मत कीजिए, मैं यह काम समय पर कर दूँगा।",
                "ईमानदारी की बात कहूँ तो यह विचार शानदार है।"
            ),
            vocabulary = listOf(
                LessonVocab("शानदार (shaandaar)", "অসাধারণ / wonderful", "आपका प्रस्तुतीकरण शानदार था।"),
                LessonVocab("ईमानदारी (eemaandaari)", "সততা / honesty", "ईमानदारी सबसे अच्छा गुण है।")
            ),
            questions = listOf(
                McqQuestion(
                    question = "What nuance does देना add in 'मैंने उन्हें बता दिया'?",
                    options = listOf("Completed action done for someone else", "Future wish", "Question form", "Negation"),
                    correctIndex = 0,
                    explanation = "Compound verb + देना conveys completion directed outward toward someone."
                )
            ),
            speakingPrompt = "Use दो संयुक्त क्रियाएँ (e.g., कर लेना, बता देना) in a short story about solving a problem.",
            durationMinutes = 10
        )
    )

    val grammarDetailsMap: Map<String, HindiGrammarDetail> = mapOf(
        "hi_gram_sov" to HindiGrammarDetail(
            topicId = "hi_gram_sov",
            englishExplanation = "Hindi sentences normally follow Subject + Object + Verb (SOV) order. Negative नहीं comes right before the main verb.",
            bengaliExplanation = "হিন্দির বাক্য গঠন বাংলার মতোই: কর্তা + কর্ম + ক্রিয়া (SOV)। নেতিবাচক 'नहीं' সাধারণত মূল ক্রিয়ার ঠিক আগে বসে।",
            hindiExplanation = "हिन्दी में वाक्य क्रम कर्ता + कर्म + क्रिया (SOV) होता है और 'नहीं' प्रायः मुख्य क्रिया से पहले आता है।"
        ),
        "hi_gram_gender" to HindiGrammarDetail(
            topicId = "hi_gram_gender",
            englishExplanation = "All Hindi nouns have masculine or feminine gender. Adjectives ending in -आ and verbs must agree with the noun's gender and number.",
            bengaliExplanation = "হিন্দিতে সব বিশেষ্যই পুংলিঙ্গ বা স্ত্রীলিঙ্গ। সেই অনুযায়ী বিশেষণ (अच्छा/अच्छी) ও ক্রিয়া (जाता/जाती) বদলায়।",
            hindiExplanation = "हिन्दी की प्रत्येक संज्ञा पुल्लिंग या स्त्रीलिंग होती है; विशेषण और क्रिया उसी के अनुसार बदलते हैं।"
        ),
        "hi_gram_postpos" to HindiGrammarDetail(
            topicId = "hi_gram_postpos",
            englishExplanation = "Postpositions (में, पर, को, से, का/की/के) follow the noun rather than preceding it. Masc. singular nouns ending in -आ change to -ए before a postposition (कमरा → कमरे में).",
            bengaliExplanation = "ইংরেজির মতো আগে নয়, হিন্দিতে বিভক্তি শব্দের পরে বসে (में, पर, को, से)। -आ দিয়ে শেষ পুংলিঙ্গ শব্দ বিভক্তির আগে -ए হয় (कमरा → कमरे में)।",
            hindiExplanation = "परसर्ग (में, पर, को, से, का/की/के) संज्ञा के बाद आते हैं और कई बार संज्ञा का तिर्यक रूप (कमरा → कमरे में) बनता है।"
        ),
        "hi_gram_ne" to HindiGrammarDetail(
            topicId = "hi_gram_ne",
            englishExplanation = "In the simple/perfect past, transitive verbs require ने after the subject. The verb then agrees with the OBJECT (unless the object takes को).",
            bengaliExplanation = "অতীতকালে সকর্মক ক্রিয়ার কর্তার পর 'ने' বসে এবং ক্রিয়াটি কর্মের (object) লিঙ্গ ও বচন অনুসরণ করে: 'मैंने रोटी खाई' / 'मैंने फल खाया'।",
            hindiExplanation = "सकर्मक क्रिया के भूतकाल में कर्ता के साथ 'ने' लगता है और क्रिया कर्म के लिंग-वचन के अनुसार चलती है।"
        ),
        "hi_gram_tenses" to HindiGrammarDetail(
            topicId = "hi_gram_tenses",
            englishExplanation = "Core spoken tenses: Habitual (ता/ती/ते + हूँ/है/हैं), Continuous (रहा/रही/रहे + हूँ/है/हैं), Past (-आ/-ई/-ए), and Future (-ऊँगा/-एगा/-एँगे).",
            bengaliExplanation = "কথ্য হিন্দির মূল কাল: অভ্যাসগত বর্তমান (ता/ती + हूँ), চলমান (रहा/रही + हूँ), অতীত (-आ/-ई/-ए) এবং ভবিষ্যৎ (-ऊँगा/-एगा/-एँगे)।",
            hindiExplanation = "मुख्य काल: सामान्य वर्तमान (ता/ती/ते + हूँ), अपूर्ण वर्तमान (रहा/रही/रहे + हूँ), भूतकाल (आ/ई/ए) और भविष्यत् काल (गा/गी/गे)।"
        )
    )

    val grammarTopics: List<GrammarTopic> = listOf(
        GrammarTopic(
            id = "hi_gram_sov",
            title = "Sentence Order (SOV: कर्ता-कर्म-क्रिया)",
            cefrLevel = "A1–A2",
            simpleExplanation = grammarDetailsMap.getValue("hi_gram_sov").englishExplanation,
            bengaliExplanation = grammarDetailsMap.getValue("hi_gram_sov").bengaliExplanation,
            examples = listOf(
                "मैं पानी पीता हूँ। (I drink water.)",
                "वह गाना नहीं गाती। (She does not sing.)"
            ),
            practicePrompt = "Translate into Hindi SOV order: 'I read a book.'",
            expectedHint = "मैं किताब पढ़ता/पढ़ती हूँ।",
            quiz = listOf(
                McqQuestion("Pick the natural Hindi SOV sentence:", listOf("मैं चाय पीता हूँ।", "मैं पीता हूँ चाय।", "पीता मैं चाय हूँ।", "चाय हूँ पीता मैं।"), 0, "Subject (मैं) + Object (चाय) + Verb (पीता हूँ) is standard Hindi order.")
            )
        ),
        GrammarTopic(
            id = "hi_gram_gender",
            title = "Gender Agreement (पुल्लिंग और स्त्रीलिंग)",
            cefrLevel = "A2–B1",
            simpleExplanation = grammarDetailsMap.getValue("hi_gram_gender").englishExplanation,
            bengaliExplanation = grammarDetailsMap.getValue("hi_gram_gender").bengaliExplanation,
            examples = listOf(
                "बड़ा घर (big house, masc.)",
                "बड़ी गाड़ी (big car, fem.)"
            ),
            practicePrompt = "Fill in with अच्छा or अच्छी: 'यह चाय बहुत ___ है।'",
            expectedHint = "अच्छी (चाय is feminine)",
            quiz = listOf(
                McqQuestion("Complete: 'यह ___ किताब है।' (किताब = fem.)", listOf("अच्छी", "अच्छा", "अच्छे", "अच्छो"), 0, "Feminine singular किताब takes अच्छी.")
            )
        ),
        GrammarTopic(
            id = "hi_gram_postpos",
            title = "Postpositions (में, पर, को, से, का/की/के)",
            cefrLevel = "A2",
            simpleExplanation = grammarDetailsMap.getValue("hi_gram_postpos").englishExplanation,
            bengaliExplanation = grammarDetailsMap.getValue("hi_gram_postpos").bengaliExplanation,
            examples = listOf(
                "कमरे में (in the room)",
                "मेरे दोस्त का घर (my friend's house)"
            ),
            practicePrompt = "Change 'कमरा' when followed by 'में'.",
            expectedHint = "कमरे में (oblique form)",
            quiz = listOf(
                McqQuestion("Which form is correct before 'में'?", listOf("कमरे में", "कमरा में", "कमरों को", "कमरा पर"), 0, "कमरा shifts to the oblique form कमरे before postposition में.")
            )
        ),
        GrammarTopic(
            id = "hi_gram_ne",
            title = "The ने (Ergative) Past Construction",
            cefrLevel = "B1",
            simpleExplanation = grammarDetailsMap.getValue("hi_gram_ne").englishExplanation,
            bengaliExplanation = grammarDetailsMap.getValue("hi_gram_ne").bengaliExplanation,
            examples = listOf(
                "मैंने सेब खाया। (सेब = masc.)",
                "उसने कहानी लिखी। (कहानी = fem.)"
            ),
            practicePrompt = "Translate: 'She drank water.' (पानी = masc.)",
            expectedHint = "उसने पानी पिया।",
            quiz = listOf(
                McqQuestion("Complete: 'उसने एक पत्र ___।' (पत्र = masc.)", listOf("लिखा", "लिखी", "लिखे", "लिखती"), 0, "With ने, the verb matches masculine singular पत्र → लिखा.")
            )
        ),
        GrammarTopic(
            id = "hi_gram_tenses",
            title = "Present, Past & Future Tenses (काल)",
            cefrLevel = "A2–B2",
            simpleExplanation = grammarDetailsMap.getValue("hi_gram_tenses").englishExplanation,
            bengaliExplanation = grammarDetailsMap.getValue("hi_gram_tenses").bengaliExplanation,
            examples = listOf(
                "मैं लिख रहा हूँ। (I am writing.)",
                "मैं कल लिखूँगा/लिखूँगी। (I will write tomorrow.)"
            ),
            practicePrompt = "Change 'मैं पढ़ता हूँ' into future tense.",
            expectedHint = "मैं पढूँगा / मैं पढूँगी।",
            quiz = listOf(
                McqQuestion("Which marks an ongoing action right now?", listOf("रहा/रही/रहे + हूँ/है/हैं", "ता/ती/ते + हूँ", "गा/गी/गे", "था/थी/थे"), 0, "रहा/रही/रहे expresses continuous action.")
            )
        )
    )

    val vocabulary: List<HindiVocabItem> = listOf(
        HindiVocabItem("नमस्ते", "namaste", "নমস্কার / হ্যালো", "Hello / Greetings", "अभिवादन का विनम्र शब्द", "नमस्ते! आप कैसे हैं?", "Namaste! Aap kaise hain?", "Greetings", "A1"),
        HindiVocabItem("धन्यवाद", "dhanyavaad", "ধন্যবাদ", "Thank you", "आभार व्यक्त करने का शब्द", "आपकी मदद के लिए धन्यवाद।", "Aapki madad ke liye dhanyavaad.", "Greetings", "A1"),
        HindiVocabItem("कृपया", "kripya", "দয়া করে", "Please", "विनम्र निवेदन के लिए", "कृपया धीरे बोलिए।", "Kripya dheere boliye.", "Politeness", "A1"),
        HindiVocabItem("पानी", "paani", "জল / পানি", "Water", "पीने का साफ़ जल", "क्या मुझे एक गिलास पानी मिलेगा?", "Kya mujhe ek gilaas paani milega?", "Daily Life", "A1"),
        HindiVocabItem("समय", "samay", "সময়", "Time", "वक़्त या अवधि", "अभी मेरे पास समय है।", "Abhi mere paas samay hai.", "Daily Life", "A1"),
        HindiVocabItem("किताब", "kitaab", "বই", "Book", "पढ़ने की पुस्तक (स्त्रीलिंग)", "यह किताब बहुत रोचक है।", "Yah kitaab bahut rochak hai.", "Study", "A1"),
        HindiVocabItem("दोस्त", "dost", "বন্ধু", "Friend", "मित्र या साथी", "वह मेरा सबसे अच्छा दोस्त है।", "Vah mera sabse accha dost hai.", "Daily Life", "A1"),
        HindiVocabItem("सफ़र", "safar", "ভ্রমণ / যাত্রা", "Journey / Travel", "एक स्थान से दूसरे स्थान की यात्रा", "आपका सफ़र शुभ हो!", "Aapka safar shubh ho!", "Travel", "A2"),
        HindiVocabItem("बाज़ार", "baazaar", "বাজার", "Market", "सामान खरीदने की जगह", "हम शाम को बाज़ार जाएँगे।", "Ham shaam ko baazaar jaaenge.", "Shopping", "A2"),
        HindiVocabItem("मौसम", "mausam", "আবহাওয়া", "Weather", "वातावरण की स्थिति", "आज मौसम बहुत सुहावना है।", "Aaj mausam bahut suhaavana hai.", "Daily Life", "A2"),
        HindiVocabItem("मदद", "madad", "সাহায্য", "Help", "सहायता (स्त्रीलिंग)", "क्या मैं आपकी मदद कर सकता हूँ?", "Kya main aapki madad kar sakta hoon?", "Politeness", "A2"),
        HindiVocabItem("समझना", "samajhna", "বোঝা", "To understand", "किसी बात का अर्थ जानना", "मैं आपकी बात समझ गया।", "Main aapki baat samajh gaya.", "Study", "A2"),
        HindiVocabItem("अभ्यास", "abhyaas", "অনুশীলন", "Practice", "बार-बार किया गया प्रयास", "नियमित अभ्यास से सुधार होता है।", "Niyamit abhyaas se sudhaar hota hai.", "Study", "B1"),
        HindiVocabItem("आत्मविश्वास", "aatmavishvaas", "আত্মবিশ্বাস", "Self-confidence", "खुद पर भरोसा", "आत्मविश्वास के साथ बोलिए।", "Aatmavishvaas ke saath boliye.", "Speaking", "B1"),
        HindiVocabItem("अनुभव", "anubhav", "অভিজ্ঞতা", "Experience", "काम या जीवन से प्राप्त ज्ञान", "मुझे इस काम का अनुभव है।", "Mujhe is kaam ka anubhav hai.", "Work", "B2"),
        HindiVocabItem("सफलता", "safalta", "সাফল্য", "Success", "लक्ष्य प्राप्त करना", "मेहनत से सफलता मिलती है।", "Mehnat se safalta milti hai.", "Mindset", "B1"),
        HindiVocabItem("प्रभावशाली", "prabhaavshaali", "প্রভাবশালী / চমৎকার", "Impressive / Effective", "गहरा असर डालने वाला", "आपका उत्तर बहुत प्रभावशाली था।", "Aapka uttar bahut prabhaavshaali tha.", "Work", "B2"),
        HindiVocabItem("स्पष्ट", "spasht", "স্পষ্ট", "Clear", "साफ़ और समझने में आसान", "कृपया अपना विचार स्पष्ट रूप से कहें।", "Kripya apna vichaar spasht roop se kahen.", "Speaking", "B2"),
        HindiVocabItem("सुधार", "sudhaar", "উন্নতি / সংশোধন", "Improvement", "पहले से बेहतर स्थिति", "आपकी हिन्दी में काफ़ी सुधार है।", "Aapki Hindi mein kaafi sudhaar hai.", "Speaking", "B1"),
        HindiVocabItem("संतुलन", "santulan", "ভারসাম্য", "Balance", "उचित तालमेल", "काम और आराम में संतुलन ज़रूरी है।", "Kaam aur aaraam mein santulan zaroori hai.", "Mindset", "C1")
    )

    val translationExercises: List<HindiTranslationExercise> = listOf(
        HindiTranslationExercise(
            id = "hi_tr_1",
            cefrLevel = "A1",
            promptEnglish = "How are you? (polite)",
            promptBengali = "আপনি কেমন আছেন?",
            targetDevanagari = "आप कैसे हैं?",
            targetRoman = "Aap kaise hain?",
            optionsDevanagari = listOf("आप कैसे हैं?", "मैं ठीक हूँ।", "आपका नाम क्या है?", "शुभ रात्रि।"),
            correctIndex = 0,
            explanationEnglish = "Use 'आप कैसे हैं?' for a polite greeting (equiv. to 'আপনি কেমন আছেন?').",
            explanationBengali = "সম্মানসূচক 'আপনি কেমন আছেন?'-এর হিন্দি রূপ হলো 'आप कैसे हैं?'।",
            explanationHindi = "विनम्र अभिवादन के लिए 'आप कैसे हैं?' कहा जाता है।"
        ),
        HindiTranslationExercise(
            id = "hi_tr_2",
            cefrLevel = "A2",
            promptEnglish = "I am learning Hindi.",
            promptBengali = "আমি হিন্দি শিখছি।",
            targetDevanagari = "मैं हिन्दी सीख रहा हूँ।",
            targetRoman = "Main Hindi seekh raha hoon.",
            optionsDevanagari = listOf("मैं हिन्दी सीख रहा हूँ।", "मैं चाय पी रहा हूँ।", "आप हिन्दी बोलते हैं।", "वह घर जा रहा है।"),
            correctIndex = 0,
            explanationEnglish = "Continuous tense uses रहा/रही हूँ: मैं + हिन्दी + सीख रहा हूँ।",
            explanationBengali = "চলমান কাল বোঝাতে 'रहा हूँ' (ছেলে) / 'रही हूँ' (মেয়ে) ব্যবহার করুন।",
            explanationHindi = "निरंतर वर्तमान काल में 'रहा/रही हूँ' का प्रयोग होता है।"
        ),
        HindiTranslationExercise(
            id = "hi_tr_3",
            cefrLevel = "B1",
            promptEnglish = "I read a book yesterday.",
            promptBengali = "আমি গতকাল একটি বই পড়েছিলাম।",
            targetDevanagari = "मैंने कल एक किताब पढ़ी।",
            targetRoman = "Maine kal ek kitaab padhi.",
            optionsDevanagari = listOf("मैंने कल एक किताब पढ़ी।", "मैं कल एक किताब पढ़ता हूँ।", "मैं कल किताब पढूँगा।", "मैंने कल किताब देखा।"),
            correctIndex = 0,
            explanationEnglish = "Past transitive verbs add ने to the subject, and किताब (fem.) requires पढ़ी.",
            explanationBengali = "অতীত সকর্মক ক্রিয়ায় 'मैंने' বসে এবং 'किताब' স্ত্রীলিঙ্গ বলে ক্রিয়াটি 'पढ़ी' হয়।",
            explanationHindi = "भूतकाल में सकर्मक क्रिया के साथ 'ने' और स्त्रीलिंग कर्म 'किताब' के अनुसार 'पढ़ी' लगता है।"
        ),
        HindiTranslationExercise(
            id = "hi_tr_4",
            cefrLevel = "B1",
            promptEnglish = "Please speak a little more slowly.",
            promptBengali = "দয়া করে একটু আস্তে বলুন।",
            targetDevanagari = "कृपया थोड़ा धीरे बोलिए।",
            targetRoman = "Kripya thoda dheere boliye.",
            optionsDevanagari = listOf("कृपया थोड़ा धीरे बोलिए।", "कृपया अंदर आइए।", "यह कितने का है?", "मुझे जाना है।"),
            correctIndex = 0,
            explanationEnglish = "कृपया (please) + थोड़ा धीरे (a little slowly) + बोलिए (please speak).",
            explanationBengali = "कृपया (দয়া করে) + थोड़ा धीरे (একটু ধীরে) + बोलिए (বলুন)।",
            explanationHindi = "किसी से धीमी गति में बोलने का अनुरोध करने के लिए कहें: 'कृपया थोड़ा धीरे बोलिए।'"
        )
    )

    val speakingPracticePrompts: List<String> = listOf(
        "Introduce yourself in 3 polite Hindi sentences (नाम, शहर, और पसंद)।",
        "Order tea and snacks at a café using कृपया और धन्यवाद।",
        "Describe your morning routine in Hindi using SOV word order.",
        "Share 2 things you did yesterday using मैंने."
    )
}
