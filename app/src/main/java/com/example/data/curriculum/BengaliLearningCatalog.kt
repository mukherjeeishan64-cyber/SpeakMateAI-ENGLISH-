package com.example.data.curriculum

import com.example.core.AppLanguage

data class BengaliLessonNote(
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

data class BengaliVocabItem(
    val bengali: String,
    val roman: String,
    val englishMeaning: String,
    val hindiMeaning: String,
    val bengaliDefinition: String,
    val exampleBengali: String,
    val exampleRoman: String,
    val category: String,
    val cefrLevel: String
) {
    fun meaningFor(language: AppLanguage): String = when (language) {
        AppLanguage.BENGALI -> bengaliDefinition
        AppLanguage.HINDI -> hindiMeaning
        AppLanguage.ENGLISH -> englishMeaning
    }

    fun toVocabItem(explanationLanguage: AppLanguage): VocabItem = VocabItem(
        word = "$bengali ($roman)",
        phonetic = roman,
        bengaliMeaning = when (explanationLanguage) {
            AppLanguage.HINDI -> hindiMeaning
            AppLanguage.ENGLISH -> englishMeaning
            AppLanguage.BENGALI -> bengaliDefinition
        },
        englishDefinition = if (explanationLanguage == AppLanguage.HINDI) hindiMeaning else englishMeaning,
        exampleSentence = "$exampleBengali — $exampleRoman",
        synonyms = emptyList(),
        antonyms = emptyList(),
        category = category,
        cefrLevel = cefrLevel
    )
}

data class BengaliGrammarDetail(
    val topicId: String,
    val bengaliExplanation: String,
    val englishExplanation: String,
    val hindiExplanation: String
) {
    fun explanationFor(language: AppLanguage): String = when (language) {
        AppLanguage.BENGALI -> bengaliExplanation
        AppLanguage.HINDI -> hindiExplanation
        AppLanguage.ENGLISH -> englishExplanation
    }
}

data class BengaliTranslationExercise(
    val id: String,
    val cefrLevel: String,
    val promptEnglish: String,
    val promptHindi: String,
    val promptBengali: String,
    val targetBengali: String,
    val targetRoman: String,
    val optionsBengali: List<String>,
    val correctIndex: Int,
    val explanationEnglish: String,
    val explanationHindi: String,
    val explanationBengali: String
) {
    fun promptFor(language: AppLanguage): String = when (language) {
        AppLanguage.BENGALI -> promptBengali
        AppLanguage.HINDI -> promptHindi
        AppLanguage.ENGLISH -> promptEnglish
    }

    fun explanationFor(language: AppLanguage): String = when (language) {
        AppLanguage.BENGALI -> explanationBengali
        AppLanguage.HINDI -> explanationHindi
        AppLanguage.ENGLISH -> explanationEnglish
    }
}

/**
 * Complete Beginner (A1) to Advanced (C1) Bengali (বাংলা) learning catalog.
 * Keeps target language (Bengali / বাংলা script + Roman pronunciation) strictly independent
 * from the learner's explanation/UI language (English, Hindi, or Bengali).
 */
object BengaliLearningCatalog {

    val categories: List<String> = listOf(
        "Beginner Bengali (A1)",
        "Sentence Formation (A2)",
        "Intermediate Bengali (B1)",
        "Conversation Practice (B1)",
        "Advanced Bengali (B2–C1)"
    )

    private val lessonNotesMap: Map<String, BengaliLessonNote> = mapOf(
        "bn_a1_01" to BengaliLessonNote(
            lessonId = "bn_a1_01",
            englishExplanation = "Bengali script (বাংলা লিপি) has 11 vowels (স্বরবর্ণ) and 39 consonants (ব্যঞ্জনবর্ণ). Letters hang from a top bar called মাত্রা (maatra), and inherent 'o/a' vowels are shaped by vowel signs (কার).",
            hindiExplanation = "बांग्ला लिपि में 11 स्वर (স্বরবর্ণ) और 39 व्यंजन (ব্যঞ্জনবর্ণ) होते हैं। देवनागरी की तरह इसके ऊपर भी रेखा (মাত্রা) होती है। क=ক, ख=খ, ग=গ — हिन्दी आने पर बांग्ला पढ़ना बहुत आसान है!",
            bengaliExplanation = "বাংলা বর্ণমালায় ১১টি স্বরবর্ণ ও ৩৯টি ব্যঞ্জনবর্ণ আছে। স্বরচিহ্ন (া, ি, ী, ু, ূ, ে, ো) ব্যঞ্জনবর্ণের উচ্চারণ বদলে দেয়। যেমন: ক + া = কা, ক + ি = কি, ক + ো = কো।",
            pronunciationGuide = "অ (ô/o), আ (aa), ই (i), ঈ (ee), উ (u), ঊ (oo), এ (e), ঐ (oi), ও (o), ঔ (ou)"
        ),
        "bn_a1_02" to BengaliLessonNote(
            lessonId = "bn_a1_02",
            englishExplanation = "Use 'আপনি' (aapni) with elders, strangers, and in formal places; 'তুমি' (tumi) with friends, peers, and family; and 'তুই' (tui) only with very close friends or younger kids. Greet with 'নমস্কার' (nomoshkar) or 'আসসালামু আলাইকুম' (assalamu alaikum).",
            hindiExplanation = "बड़ों और अपरिचितों के लिए 'আপনি' (आप), दोस्तों के लिए 'তুমি' (तुम), और बहुत करीबी या छोटों के लिए 'তুই' (तू) का प्रयोग करें। अभिवादन के लिए 'নমস্কার' या 'আসসালামু আলাইকুম' कहें।",
            bengaliExplanation = "সম্মানসূচক সম্বোধনে 'আপনি', বন্ধু বা সমবয়সীদের জন্য 'তুমি', আর খুব কাছের ছোটদের সাথে 'তুই' ব্যবহার করা হয়। সৌজন্যের জন্য 'ধন্যবাদ' ও 'দয়া করে' শিখুন।",
            pronunciationGuide = "নমস্কার (no-mosh-kaar) • আপনি কেমন আছেন? (aap-ni ke-mon aa-chhen?) • ধন্যবাদ (dhon-no-baad)"
        ),
        "bn_a1_03" to BengaliLessonNote(
            lessonId = "bn_a1_03",
            englishExplanation = "Everyday Bengali numbers: এক (1), দুই (2), তিন (3), পাঁচ (5), দশ (10), একশো (100). Ask prices politely with 'এটার দাম কত?' (etaar daam kôto?). Tell time using 'টা বাজে' (ta baaje).",
            hindiExplanation = "रोज़मर्रा की गिनती: এক (1), দুই (2), তিন (3), পাঁচ (5), দশ (10), একশো (100)। कीमत पूछने के लिए कहें: 'এটার দাম কত?' (इसकी कीमत कितनी है?)।",
            bengaliExplanation = "বাজারে দাম জিজ্ঞেস করতে বলুন: 'এটার দাম কত?' এবং সময় বলতে 'টা বাজে' ব্যবহার করুন। সংখ্যা: এক (১), দুই (২), তিন (৩), পাঁচ (৫), দশ (১০), একশো (১০০)।",
            pronunciationGuide = "এটার দাম কত? (e-taar daam kô-to?) • একটু কম করুন (ek-tu kom ko-run)"
        ),
        "bn_a1_04" to BengaliLessonNote(
            lessonId = "bn_a1_04",
            englishExplanation = "Bengali possessives do NOT change for gender! Use 'আমার' (aamaar — my) for everyone: 'আমার মা' (my mother), 'আমার বাবা' (my father), 'আমার বন্ধু' (my friend).",
            hindiExplanation = "हिन्दी के विपरीत बांग्ला में 'मेरा/मेरी' का फ़र्क नहीं होता! पुल्लिंग और स्त्रीलिंग दोनों के लिए 'আমার' (आमार) ही लगता है: 'আমার মা' (मेरी माँ), 'আমার বাবা' (मेरे पिताजी)।",
            bengaliExplanation = "বাংলায় পুংলিঙ্গ ও স্ত্রীলিঙ্গ ভেদে সর্বনাম বদলায় না—সব ক্ষেত্রেই 'আমার' বসে। যেমন: 'আমার মা', 'আমার বাবা', 'আমার বোন', 'আমার ভাই'।",
            pronunciationGuide = "আমার পরিবার (aa-maar po-ri-baar) • আমার মা (aa-maar maa) • আমার বোন (aa-maar bon)"
        ),
        "bn_a2_01" to BengaliLessonNote(
            lessonId = "bn_a2_01",
            englishExplanation = "Bengali follows Subject + Object + Verb (SOV) order, placing the verb at the end. Example: 'আমি চা খাই' (I tea drink). To negate, place 'না' (na) right AFTER the verb: 'আমি চা খাই না' (I do not drink tea).",
            hindiExplanation = "बांग्ला का वाक्य क्रम बिल्कुल हिन्दी जैसा कर्ता + कर्म + क्रिया (SOV) होता है! फ़र्क सिर्फ़ इतना है कि नकारात्मक 'না' क्रिया के बाद आता है: 'আমি চা খাই না' (मैं चाय नहीं पीता)।",
            bengaliExplanation = "বাংলা বাক্য গঠন: কর্তা + কর্ম + ক্রিয়া (SOV)। নেতিবাচক বাক্যে 'না' সাধারণত ক্রিয়ার পরে বসে: 'আমি ভাত খাই না'।",
            pronunciationGuide = "আমি (aa-mi) + চা (chaa) + খাই না (khaai naa)"
        ),
        "bn_a2_02" to BengaliLessonNote(
            lessonId = "bn_a2_02",
            englishExplanation = "Most Bengali question words start with 'ক' (k): কী (what), কোথায় (where), কখন/কবে (when), কে (who), কেন (why), কেমন (how), কত (how much/many).",
            hindiExplanation = "हिन्दी की तरह ही बांग्ला के प्रश्नवाचक शब्द 'ক' (क) से शुरू होते हैं: কী (क्या), কোথায় (कहाँ), কখন (कब), কে (कौन), কেন (क्यों), কেমন (कैसा), কত (कितना)।",
            bengaliExplanation = "মূল প্রশ্নবোধক শব্দগুলো: কী (বস্তু বা বিষয়), কোথায় (স্থান), কখন/কবে (সময়), কে (ব্যক্তি), কেন (কারণ), কেমন (অবস্থা), কত (পরিমাণ বা দাম)।",
            pronunciationGuide = "আপনি কোথায় থাকেন? (aap-ni ko-thaay thaa-ken?) • কেন? (ke-no?)"
        ),
        "bn_a2_03" to BengaliLessonNote(
            lessonId = "bn_a2_03",
            englishExplanation = "Bengali uses case suffixes (বিভক্তি) and postpositions after the noun: -এ/-তে (in/at/on), -কে (to/for a person), থেকে (from), দিয়ে (with/by), জন্য (for). Example: 'টেবিলে' (on the table), 'ঘরের ভিতরে' (inside the room).",
            hindiExplanation = "बांग्ला में परसर्ग (বিভক্তি) संज्ञा के बाद जुड़ते हैं: -এ/-তে (में/पर), -কে (को), থেকে (से), জন্য (के लिए), দিয়ে (द्वारा/से)। जैसे: 'ঘরে' (कमरे में), 'আপনার জন্য' (आपके लिए)।",
            bengaliExplanation = "শব্দের পরে বিভক্তি ও অনুসর্গ বসে স্থান, কাল ও সম্পর্ক বোঝায়: -এ/-তে (ঘরে, বাড়িতে), -কে (বন্ধুকে), থেকে (কলকাতা থেকে), জন্য (আপনার জন্য)।",
            pronunciationGuide = "ঘরে (gho-re) • কলকাতা থেকে (kol-kaa-taa the-ke) • আপনার জন্য (aap-naar jon-no)"
        ),
        "bn_a2_04" to BengaliLessonNote(
            lessonId = "bn_a2_04",
            englishExplanation = "Simple present verbs match the pronoun level—NOT gender! 'আমি করি' (I do), 'তুমি করো' (you do, informal), 'আপনি করেন' (you do, formal), 'সে করে' (he/she does).",
            hindiExplanation = "बांग्ला में क्रिया लिंग (पुल्लिंग/स्त्रीलिंग) से नहीं, बल्कि सर्वनाम/सम्मान से बदलती है! যেমন: 'আমি করি' (मैं करता/करती हूँ), 'তুমি করো' (तुम करते हो), 'আপনি করেন' (आप करते हैं)।",
            bengaliExplanation = "বাংলায় বর্তমান কালের ক্রিয়া পুরুষ ও সম্মান অনুযায়ী বদলায় (লিঙ্গ অনুযায়ী নয়): আমি করি, তুমি করো, আপনি করেন, সে করে।",
            pronunciationGuide = "আমি সকালে উঠি (aa-mi sho-kaa-le u-thi) • আপনি কী করেন? (aap-ni ki ko-ren?)"
        ),
        "bn_b1_01" to BengaliLessonNote(
            lessonId = "bn_b1_01",
            englishExplanation = "Bengali has NO grammatical gender on nouns, adjectives, or verbs! A huge advantage for learners—just attach classifiers like -টা/-টি (the/a specific one) or -জন (for people): 'একটি বই' (a book), 'দুজন বন্ধু' (two friends).",
            hindiExplanation = "अच्छी खबर! बांग्ला में संज्ञा, विशेषण या क्रिया पर कोई पुल्लिंग/स्त्रीलिंग नहीं होता। सिर्फ़ गिनती के लिए -টা/-টি (वस्तु) और -জন (लोग) लगता है: 'একটা বই', 'দুজন বন্ধু'।",
            bengaliExplanation = "বাংলা ভাষায় ব্যাকরণগত লিঙ্গভেদ না থাকায় বিশেষণ ও ক্রিয়া একই থাকে। নির্দিষ্টতা বোঝাতে -টা/-টি (বইটা, কলমটি) ও ব্যক্তির ক্ষেত্রে -জন (দুজন) ব্যবহৃত হয়।",
            pronunciationGuide = "বইটা ভালো (boi-taa bhaa-lo) • দুজন বন্ধু (du-jon bon-dhu)"
        ),
        "bn_b1_02" to BengaliLessonNote(
            lessonId = "bn_b1_02",
            englishExplanation = "Simple past in Bengali adds -লাম (I), -লে (তুমি), -লেন (আপনি), -ল (সে) to the verb stem: 'আমি গেলাম' (I went), 'আমি খেলাম' (I ate), 'আপনি বললেন' (you said, polite). There is no 'নে' ergative rule!",
            hindiExplanation = "बांग्ला में भूतकाल बहुत आसान है — इसमें हिन्दी जैसा 'ने' नियम नहीं होता! धातु में -লাম (मैं), -লে (तुम), -লেন (आप), -ল (वह) जोड़ें: 'আমি খেলাম' (मैंने खाया), 'আমি পড়লাম' (मैंने पढ़ा)।",
            bengaliExplanation = "সাধারণ অতীতকালে ক্রিয়ার শেষে -লাম (আমি), -লে (তুমি), -লেন (আপনি), -ল (সে) বসে। যেমন: 'আমি কাল একটা বই পড়লাম।'",
            pronunciationGuide = "আমি খেলাম (aa-mi khe-laam) • সে এল (she e-lo) • আপনি দেখলেন (aap-ni dekh-len)"
        ),
        "bn_b1_03" to BengaliLessonNote(
            lessonId = "bn_b1_03",
            englishExplanation = "Future tense adds -ব (-bo) for I, -বে (-be) for তুমি/সে, and -বেন (-ben) for আপনি: 'আমি কাল আসব' (I will come tomorrow), 'আমরা আবার দেখা করব' (We will meet again).",
            hindiExplanation = "भविष्यत् काल बनाने के लिए -ব (मैं/हम), -বে (तुम/वह), और -বেন (आप) लगाएँ: 'আমি কাল আসব' (मैं कल आऊँगा/आऊँगी), 'আমরা আবার দেখা করব' (हम फिर मिलेंगे)।",
            bengaliExplanation = "ভবিষ্যৎকালে ক্রিয়ার শেষে -ব (আমি/আমরা), -বে (তুমি/সে), -বেন (আপনি/তারা) যোগ হয়। যেমন: 'আমরা কাল দেখা করব।'",
            pronunciationGuide = "আমি যাব (aa-mi jaa-bo) • আপনি আসবেন (aap-ni aash-ben)"
        ),
        "bn_b1_04" to BengaliLessonNote(
            lessonId = "bn_b1_04",
            englishExplanation = "Real-life polite phrases for travel, markets, and clinics: 'স্টেশনটা এখান থেকে কত দূর?' (How far is the station?), 'আমার একটু জ্বর হয়েছে।' (I have a slight fever.), 'বিলটা দিন, দয়া করে।' (Please bring the bill.).",
            hindiExplanation = "यात्रा, बाज़ार और डॉक्टर से बातचीत के लिए ज़रूरी वाक्य: 'স্টেশনটা কত দূর?' (स्टेशन कितनी दूर है?), 'আমার জ্বর হয়েছে।' (मुझे बुख़ार है।), 'দয়া করে একটু আস্তে বলুন।' (कृपया थोड़ा धीरे बोलिए।)।",
            bengaliExplanation = "ভ্রমণ, বাজার ও ডাক্তারের কাছে ভদ্রভাবে কথা বলার দরকারি বাক্য: 'দয়া করে একটু আস্তে বলুন', 'আমার জ্বর হয়েছে', 'বিলটা দেবেন?'।",
            pronunciationGuide = "দয়া করে একটু আস্তে বলুন (do-yaa ko-re ek-tu aas-te bo-lun)"
        ),
        "bn_b2_01" to BengaliLessonNote(
            lessonId = "bn_b2_01",
            englishExplanation = "For office calls and interviews, pair respectful 'আপনি' with polished phrases: 'আমার মনে হয়…' (I believe…), 'ধন্যবাদ আপনার সময়ের জন্য' (Thank you for your time), 'অভিজ্ঞতা' (experience), 'সহযোগিতা' (cooperation).",
            hindiExplanation = "ऑफ़िस और इंटरव्यू के लिए शालीन बांग्ला (আপনি) का प्रयोग करें: 'আমার মনে হয় যে…' (मेरा मानना है कि…), 'অভিজ্ঞতা' (अनुभव), 'সমন্বয়' (समन्वय)।",
            bengaliExplanation = "অফিস ও ইন্টারভিউতে মার্জিত চলিত বাংলা ও 'আপনি' ব্যবহার করুন: 'আমার অভিজ্ঞতা থেকে…', 'আমি মনে করি…', 'সহযোগিতার জন্য ধন্যবাদ'।",
            pronunciationGuide = "আমার মনে হয় যে… (aa-maar mo-ne hoy je…)"
        ),
        "bn_b2_02" to BengaliLessonNote(
            lessonId = "bn_b2_02",
            englishExplanation = "Fluent Bengali shines with compound verbs (যৌগিক ক্রিয়া) and idioms (বাগধারা): 'করে ফেলা' (finish doing), 'বলে দেওয়া' (tell clearly), 'বুঝে নেওয়া' (understand fully), and 'এক ঢিলে দুই পাখি' (kill two birds with one stone).",
            hindiExplanation = "प्रभावशाली बांग्ला के लिए संयुक्त क्रियाएँ (যৌগিক ক্রিয়া) और मुहावरे (বাগধারা) सीखें: 'করে ফেলা' (कर देना), 'বলে দেওয়া' (बता देना), 'বুঝতে পারা' (समझ पाना) — ठीक हिन्दी की तरह!",
            bengaliExplanation = "সাবলীল বাংলায় যৌগিক ক্রিয়া (করে ফেলা, বলে দেওয়া, বুঝে নেওয়া) ও বাগধারা কথার সৌন্দর্য ও স্বাভাবিকতা বাড়ায়।",
            pronunciationGuide = "আমি কাজটা করে ফেলেছি (aa-mi kaaj-taa ko-re fe-le-chhi)"
        )
    )

    fun noteForLesson(lessonId: String): BengaliLessonNote? = lessonNotesMap[lessonId]

    val lessons: List<CurriculumLesson> = listOf(
        CurriculumLesson(
            id = "bn_a1_01",
            indexInCategory = 1,
            category = "Beginner Bengali (A1)",
            cefrLevel = "A1",
            title = "Bengali Vowels & Script (স্বরবর্ণ)",
            introduction = "Master the core Bengali vowels and vowel signs (কার) to read and pronounce বাংলা confidently.",
            objectives = listOf(
                "Recognize core Bengali vowels and vowel signs",
                "Compare Bengali sounds with English and Hindi",
                "Read simple everyday two-syllable words"
            ),
            explanation = lessonNotesMap.getValue("bn_a1_01").englishExplanation,
            bengaliNote = lessonNotesMap.getValue("bn_a1_01").bengaliExplanation,
            examples = listOf(
                "অ - অনেক (ônek — many / बहुत)",
                "আ - আম (aam — mango / आम)",
                "ক + া = কা — কাজ (kaaj — work / काम)",
                "ব + ই = বই (boi — book / किताब)"
            ),
            vocabulary = listOf(
                LessonVocab("আম (aam)", "mango / आम", "এই আমটা খুব মিষ্টি।"),
                LessonVocab("বই (boi)", "book / किताब", "আমার বই টেবিলে আছে।")
            ),
            questions = listOf(
                McqQuestion(
                    question = "Which vowel sign turns ক (kô) into কা (kaa)?",
                    options = listOf("া (আ-কার)", "ি (ই-কার)", "ু (উ-কার)", "ে (এ-কার)"),
                    correctIndex = 0,
                    explanation = "The vowel sign া (aa-kaar) adds the 'aa' sound, turning ক into কা (kaa)."
                )
            ),
            speakingPrompt = "Read aloud slowly: অ, আ, ই, ঈ, উ, ঊ, নমস্কার, বই, আম।",
            durationMinutes = 6
        ),
        CurriculumLesson(
            id = "bn_a1_02",
            indexInCategory = 2,
            category = "Beginner Bengali (A1)",
            cefrLevel = "A1",
            title = "Greetings & Politeness (আপনি / তুমি)",
            introduction = "Greet people warmly and choose আপনি, তুমি, or তুই naturally in everyday Bengali.",
            objectives = listOf(
                "Greet respectfully with নমস্কার and আসসালামু আলাইকুম",
                "Distinguish আপনি (formal) vs তুমি (friendly)",
                "Introduce yourself and say thank you politely"
            ),
            explanation = lessonNotesMap.getValue("bn_a1_02").englishExplanation,
            bengaliNote = lessonNotesMap.getValue("bn_a1_02").bengaliExplanation,
            examples = listOf(
                "নমস্কার! আপনি কেমন আছেন? (Nomoshkar! Aapni kemon aachhen?)",
                "আমার নাম আরিয়ান। (Aamaar naam Ariyan.)",
                "আপনার সাথে দেখা করে ভালো লাগল। (Aapnaar saathe dekhaa kore bhaalo laaglo.)"
            ),
            vocabulary = listOf(
                LessonVocab("নমস্কার (nomoshkar)", "Hello / नमस्ते", "নমস্কার, ভেতরে আসুন।"),
                LessonVocab("ধন্যবাদ (dhonnobaad)", "Thank you / धन्यवाद", "আপনার সাহায্যের জন্য ধন্যবাদ।")
            ),
            questions = listOf(
                McqQuestion(
                    question = "Which pronoun should you use with an elder or stranger in Bengali?",
                    options = listOf("আপনি (aapni)", "তুই (tui)", "ও (o)", "আমি (aami)"),
                    correctIndex = 0,
                    explanation = "আপনি (aapni) is the respectful pronoun equivalent to Hindi 'आप'."
                )
            ),
            speakingPrompt = "Greet someone politely in Bengali, share your name, and ask how they are.",
            durationMinutes = 5
        ),
        CurriculumLesson(
            id = "bn_a1_03",
            indexInCategory = 3,
            category = "Beginner Bengali (A1)",
            cefrLevel = "A1",
            title = "Numbers, Time & Shopping",
            introduction = "Count in Bengali, tell the time, and ask prices confidently at local shops.",
            objectives = listOf(
                "Use numbers 1–10 and 100",
                "Ask prices with এটার দাম কত?",
                "Tell time using টা বাজে"
            ),
            explanation = lessonNotesMap.getValue("bn_a1_03").englishExplanation,
            bengaliNote = lessonNotesMap.getValue("bn_a1_03").bengaliExplanation,
            examples = listOf(
                "এখন আটটা বাজে। (Ekhon aat-taa baaje — It is 8 o'clock.)",
                "এই শার্টটার দাম কত? (Ei shirt-taar daam kôto?)",
                "দয়া করে একটু কম করুন। (Doyaa kore ek-tu kom korun.)"
            ),
            vocabulary = listOf(
                LessonVocab("দাম (daam)", "price / कीमत", "এটার দাম দুইশো টাকা।"),
                LessonVocab("বাজে (baaje)", "o'clock / बजे", "আমি নয়টায় আসব।")
            ),
            questions = listOf(
                McqQuestion(
                    question = "How do you ask 'How much is this?' in Bengali?",
                    options = listOf("এটার দাম কত?", "এটা কোথায়?", "আপনি কে?", "কয়টা বাজে?"),
                    correctIndex = 0,
                    explanation = "'এটার দাম কত?' literally means 'What is the price of this?'"
                )
            ),
            speakingPrompt = "Ask a shopkeeper the price of two items and politely ask for a small discount.",
            durationMinutes = 6
        ),
        CurriculumLesson(
            id = "bn_a1_04",
            indexInCategory = 4,
            category = "Beginner Bengali (A1)",
            cefrLevel = "A1",
            title = "Family & Relationships (আমার)",
            introduction = "Talk about your parents, siblings, and friends—with zero gender changes on 'my'!",
            objectives = listOf(
                "Use আমার for all family members",
                "Learn core Bengali family vocabulary"
            ),
            explanation = lessonNotesMap.getValue("bn_a1_04").englishExplanation,
            bengaliNote = lessonNotesMap.getValue("bn_a1_04").bengaliExplanation,
            examples = listOf(
                "আমার পরিবারে চারজন মানুষ আছেন। (Aamaar poribaare chaar-jon maanush aachhen.)",
                "আমার বড় দিদি ঢাকায় থাকেন। (Aamaar bôro didi Dhaka-y thaaken.)"
            ),
            vocabulary = listOf(
                LessonVocab("পরিবার (poribaar)", "family / परिवार", "আমার পরিবার খুব সাহায্যকারী।"),
                LessonVocab("বোন (bon)", "sister / बहन", "আমার ছোট বোন পড়াশোনা করছে।")
            ),
            questions = listOf(
                McqQuestion(
                    question = "How do you say 'My mother' in Bengali?",
                    options = listOf("আমার মা", "আমারো মা", "আমাদের মা", "তোমার মা"),
                    correctIndex = 0,
                    explanation = "আমার (aamaar) means 'my' for both masculine and feminine nouns."
                )
            ),
            speakingPrompt = "Introduce two family members in Bengali using আমার.",
            durationMinutes = 5
        ),
        CurriculumLesson(
            id = "bn_a2_01",
            indexInCategory = 1,
            category = "Sentence Formation (A2)",
            cefrLevel = "A2",
            title = "Bengali SOV Word Order (কর্তা-কর্ম-ক্রিয়া)",
            introduction = "Build natural Bengali sentences with the verb at the end and negation right after it.",
            objectives = listOf(
                "Form Subject + Object + Verb sentences",
                "Negate statements correctly with না after the verb"
            ),
            explanation = lessonNotesMap.getValue("bn_a2_01").englishExplanation,
            bengaliNote = lessonNotesMap.getValue("bn_a2_01").bengaliExplanation,
            examples = listOf(
                "আমি বাংলা শিখছি। (Aami Bangla shikh-chhi.)",
                "সে রোজ চা খায় না। (She roj chaa khaay naa.)",
                "আমরা বিকেলে পার্কে যাই। (Aamraa bikele park-e jaai.)"
            ),
            vocabulary = listOf(
                LessonVocab("শেখা (shekhaa)", "to learn / सीखना", "আমার নতুন ভাষা শিখতে ভালো লাগে।"),
                LessonVocab("না (naa)", "not / नहीं", "আজ আমার সময় নেই।")
            ),
            questions = listOf(
                McqQuestion(
                    question = "Where does the negative word 'না' usually go in a Bengali sentence?",
                    options = listOf("Right after the verb", "At the very start", "Before the subject", "Between adjectives"),
                    correctIndex = 0,
                    explanation = "In standard Bengali statements, না follows the verb: 'আমি খাই না' (I don't eat)."
                )
            ),
            speakingPrompt = "Say 3 SOV Bengali sentences about what you eat, read, and enjoy.",
            durationMinutes = 7
        ),
        CurriculumLesson(
            id = "bn_a2_02",
            indexInCategory = 2,
            category = "Sentence Formation (A2)",
            cefrLevel = "A2",
            title = "Asking Questions (কী / কোথায় / কখন / কেমন)",
            introduction = "Keep conversations flowing with Bengali's 'ক' question words.",
            objectives = listOf(
                "Use কী, কোথায়, কখন, কে, কেন, কেমন, কত",
                "Ask natural follow-up questions politely"
            ),
            explanation = lessonNotesMap.getValue("bn_a2_02").englishExplanation,
            bengaliNote = lessonNotesMap.getValue("bn_a2_02").bengaliExplanation,
            examples = listOf(
                "আপনি কি বাংলা বলেন? (Aapni ki Bangla bolen?)",
                "আপনার বাড়ি কোথায়? (Aapnaar baari kothaay?)",
                "ট্রেনটা কখন আসবে? (Train-taa kokhon aashbe?)"
            ),
            vocabulary = listOf(
                LessonVocab("কোথায় (kothaay)", "where / कहाँ", "আপনি এখন কোথায় যাচ্ছেন?"),
                LessonVocab("কেন (keno)", "why / क्यों", "আপনি দেরি করে এলেন কেন?")
            ),
            questions = listOf(
                McqQuestion(
                    question = "Which Bengali word asks 'Where'?",
                    options = listOf("কোথায় (kothaay)", "কখন (kokhon)", "কে (ke)", "কেন (keno)"),
                    correctIndex = 0,
                    explanation = "কোথায় means 'where'; কখন = when, কে = who, কেন = why."
                )
            ),
            speakingPrompt = "Ask 3 friendly questions to a new friend using কোথায়, কখন, and কেমন.",
            durationMinutes = 6
        ),
        CurriculumLesson(
            id = "bn_a2_03",
            indexInCategory = 3,
            category = "Sentence Formation (A2)",
            cefrLevel = "A2",
            title = "Postpositions & বিভক্তি (-এ / -তে / থেকে / জন্য)",
            introduction = "Connect locations, directions, and reasons smoothly using Bengali suffixes and postpositions.",
            objectives = listOf(
                "Apply -এ/-তে for 'in/at/on'",
                "Use থেকে (from), দিয়ে (with), and জন্য (for)"
            ),
            explanation = lessonNotesMap.getValue("bn_a2_03").englishExplanation,
            bengaliNote = lessonNotesMap.getValue("bn_a2_03").bengaliExplanation,
            examples = listOf(
                "বইটা টেবিলে আছে। (Boi-taa table-e aachhe.)",
                "আমি কলকাতা থেকে এসেছি। (Aami Kolkataa theke eshechhi.)",
                "এই উপহারটা আপনার জন্য। (Ei upohaar-taa aapnaar jonno.)"
            ),
            vocabulary = listOf(
                LessonVocab("থেকে (theke)", "from / से", "আমি সকাল থেকে কাজ করছি।"),
                LessonVocab("জন্য (jonno)", "for / के लिए", "আমি বন্ধুর জন্য চা বানাচ্ছি।")
            ),
            questions = listOf(
                McqQuestion(
                    question = "How do you say 'for you' politely in Bengali?",
                    options = listOf("আপনার জন্য", "আপনি থেকে", "আপনার দিয়ে", "আপনারও"),
                    correctIndex = 0,
                    explanation = "জন্য (jonno) means 'for' and pairs with possessive আপনার."
                )
            ),
            speakingPrompt = "Describe where 3 objects in your room are using -এ/-তে and থেকে.",
            durationMinutes = 7
        ),
        CurriculumLesson(
            id = "bn_a2_04",
            indexInCategory = 4,
            category = "Sentence Formation (A2)",
            cefrLevel = "A2",
            title = "Daily Routines & Present Verbs",
            introduction = "Describe your daily life using natural pronoun-matched verb endings.",
            objectives = listOf(
                "Match verbs to আমি, তুমি, আপনি, and সে",
                "Connect actions with তারপর (then) and পরে (later)"
            ),
            explanation = lessonNotesMap.getValue("bn_a2_04").englishExplanation,
            bengaliNote = lessonNotesMap.getValue("bn_a2_04").bengaliExplanation,
            examples = listOf(
                "আমি সকাল সাতটায় ঘুম থেকে উঠি।",
                "তারপর আমি নাস্তা করি আর অনুশীলন করি।"
            ),
            vocabulary = listOf(
                LessonVocab("নাস্তা / জলখাবার", "breakfast / नाश्ता", "আমি আটটায় নাস্তা করি।"),
                LessonVocab("অনুশীলন (onushilon)", "practice / अभ्यास", "রোজ দশ মিনিট অনুশীলন করুন।")
            ),
            questions = listOf(
                McqQuestion(
                    question = "Complete politely: 'আপনি রোজ বাংলা ___।'",
                    options = listOf("বলেন", "বলি", "বলো", "বলব"),
                    correctIndex = 0,
                    explanation = "The formal pronoun আপনি takes the -এন ending (বলেন)."
                )
            ),
            speakingPrompt = "Speak 4 sentences describing your morning routine in Bengali.",
            durationMinutes = 6
        ),
        CurriculumLesson(
            id = "bn_b1_01",
            indexInCategory = 1,
            category = "Intermediate Bengali (B1)",
            cefrLevel = "B1",
            title = "No Gender & Classifiers (-টা / -টি / -জন)",
            introduction = "Use Bengali's simple classifier system cleanly for objects and people.",
            objectives = listOf(
                "Attach -টা/-টি to count or specify things",
                "Use -জন for counting people politely"
            ),
            explanation = lessonNotesMap.getValue("bn_b1_01").englishExplanation,
            bengaliNote = lessonNotesMap.getValue("bn_b1_01").bengaliExplanation,
            examples = listOf(
                "এই ঘরটা পরিষ্কার এবং বড়। (Ei ghor-taa porishkaar ebong bôro.)",
                "আমাদের দলে পাঁচজন আছেন। (Aamaader dole paanch-jon aachhen.)"
            ),
            vocabulary = listOf(
                LessonVocab("পরিষ্কার (porishkaar)", "clean / साफ़", "ঘরটা খুব পরিষ্কার।"),
                LessonVocab("মানুষ (maanush)", "person / इंसान", "উনি খুব ভালো মানুষ।")
            ),
            questions = listOf(
                McqQuestion(
                    question = "Which classifier is used when counting people in Bengali?",
                    options = listOf("-জন (jon)", "-টা (taa)", "-খানা (khaanaa)", "-টি (ti)"),
                    correctIndex = 0,
                    explanation = "-জন is used for people, such as একজন বন্ধু (one friend) or দুজন অতিথি (two guests)."
                )
            ),
            speakingPrompt = "Count 3 objects using -টা/-টি and 2 people using -জন.",
            durationMinutes = 7
        ),
        CurriculumLesson(
            id = "bn_b1_02",
            indexInCategory = 2,
            category = "Intermediate Bengali (B1)",
            cefrLevel = "B1",
            title = "Simple Past Tense (-লাম / -লে / -লেন / -ল)",
            introduction = "Share yesterday's stories effortlessly with clean Bengali past tense endings.",
            objectives = listOf(
                "Form past verbs with -লাম, -লে, -লেন, -ল",
                "Tell short stories about what you ate, saw, and did"
            ),
            explanation = lessonNotesMap.getValue("bn_b1_02").englishExplanation,
            bengaliNote = lessonNotesMap.getValue("bn_b1_02").bengaliExplanation,
            examples = listOf(
                "আমি গতকাল একটা সিনেমা দেখলাম। (Aami gotokaal ek-taa cinema dekhlaam.)",
                "আমরা বাড়ির খাবার খেলাম। (Aamraa baarir khaabaar khelaam.)"
            ),
            vocabulary = listOf(
                LessonVocab("গতকাল (gotokaal)", "yesterday / कल", "গতকাল বৃষ্টি হয়েছিল।"),
                LessonVocab("খাবার (khaabaar)", "food / खाना", "খাবারটা খুব সুস্বাদু ছিল।")
            ),
            questions = listOf(
                McqQuestion(
                    question = "Complete: 'আমি কাল একটা বই ___।'",
                    options = listOf("পড়লাম", "পড়ি", "পড়ব", "পড়েন"),
                    correctIndex = 0,
                    explanation = "For 'আমি' in simple past, add -লাম: পড়লাম (I read)."
                )
            ),
            speakingPrompt = "Share 3 things you ate, watched, or read yesterday in Bengali.",
            durationMinutes = 8
        ),
        CurriculumLesson(
            id = "bn_b1_03",
            indexInCategory = 3,
            category = "Intermediate Bengali (B1)",
            cefrLevel = "B1",
            title = "Future Tense & Making Plans (-ব / -বে / -বেন)",
            introduction = "Talk about tomorrow, travel plans, and goals smoothly in Bengali.",
            objectives = listOf(
                "Use -ব, -বে, and -বেন correctly",
                "Make polite invitations with যাবেন / আসবেন"
            ),
            explanation = lessonNotesMap.getValue("bn_b1_03").englishExplanation,
            bengaliNote = lessonNotesMap.getValue("bn_b1_03").bengaliExplanation,
            examples = listOf(
                "আমি কাল সকালে তাড়াতাড়ি উঠব।",
                "আপনি কি আমাদের সাথে যাবেন? (Aapni ki aamaader saathe jaaben?)"
            ),
            vocabulary = listOf(
                LessonVocab("আগামীকাল (aagaamikaal)", "tomorrow / कल", "আমরা আগামীকাল দেখা করব।"),
                LessonVocab("পরিকল্পনা (porikolponaa)", "plan / योजना", "আপনার সপ্তাহান্তের পরিকল্পনা কী?")
            ),
            questions = listOf(
                McqQuestion(
                    question = "How do you say 'We will meet tomorrow' in Bengali?",
                    options = listOf("আমরা কাল দেখা করব।", "আমরা কাল দেখা করলাম।", "আমরা কাল দেখা করি।", "আমি কাল আসি।"),
                    correctIndex = 0,
                    explanation = "করব (korbo) is the future form for আমি/আমরা."
                )
            ),
            speakingPrompt = "Tell your tutor 3 plans for this weekend in Bengali.",
            durationMinutes = 7
        ),
        CurriculumLesson(
            id = "bn_b1_04",
            indexInCategory = 4,
            category = "Conversation Practice (B1)",
            cefrLevel = "B1",
            title = "Market, Travel & Clinic Dialogues",
            introduction = "Handle real-life conversations smoothly in Kolkata, Dhaka, and beyond.",
            objectives = listOf(
                "Ask for directions and ticket information",
                "Describe simple health symptoms politely",
                "Order food and ask for the bill"
            ),
            explanation = lessonNotesMap.getValue("bn_b1_04").englishExplanation,
            bengaliNote = lessonNotesMap.getValue("bn_b1_04").bengaliExplanation,
            examples = listOf(
                "মেট্রো স্টেশনটা এখান থেকে কত দূর?",
                "কাল থেকে আমার হালকা জ্বর আর কাশি হয়েছে।",
                "দয়া করে একটু কম ঝাল দেবেন।"
            ),
            vocabulary = listOf(
                LessonVocab("দূর (door)", "far / दूर", "স্টেশনটা খুব দূর নয়।"),
                LessonVocab("জ্বর (jôr)", "fever / बुख़ार", "আমার একটু জ্বর হয়েছে।")
            ),
            questions = listOf(
                McqQuestion(
                    question = "How do you politely ask someone to speak more slowly in Bengali?",
                    options = listOf("দয়া করে একটু আস্তে বলুন।", "খুব ভালো হয়েছে।", "এটার দাম কত?", "আমি ভালো আছি।"),
                    correctIndex = 0,
                    explanation = "আস্তে (aaste) means 'slowly'; বলুন is the polite request form."
                )
            ),
            speakingPrompt = "Role-play asking for directions to the nearest station in Bengali.",
            durationMinutes = 8
        ),
        CurriculumLesson(
            id = "bn_b2_01",
            indexInCategory = 1,
            category = "Advanced Bengali (B2–C1)",
            cefrLevel = "B2",
            title = "Workplace, Office & Interview Bengali",
            introduction = "Speak professionally and warmly in team meetings, client calls, and formal interviews.",
            objectives = listOf(
                "Use respectful formal Bengali (আপনি)",
                "State opinions diplomatically with আমার মনে হয় যে"
            ),
            explanation = lessonNotesMap.getValue("bn_b2_01").englishExplanation,
            bengaliNote = lessonNotesMap.getValue("bn_b2_01").bengaliExplanation,
            examples = listOf(
                "আমার আগের অভিজ্ঞতা থেকে আমি সময় ব্যবস্থাপনা শিখেছি।",
                "আমার মনে হয় প্রথমে আমাদের গ্রাহকের প্রয়োজন বোঝা উচিত।"
            ),
            vocabulary = listOf(
                LessonVocab("অভিজ্ঞতা (obhiggotaa)", "experience / अनुभव", "আমার তিন বছরের অভিজ্ঞতা আছে।"),
                LessonVocab("সমন্বয় (shomonnoy)", "coordination / समन्वय", "দলের মধ্যে ভালো সমন্বয় জরুরি।")
            ),
            questions = listOf(
                McqQuestion(
                    question = "Which phrase politely introduces your opinion in a meeting?",
                    options = listOf("আমার মনে হয় যে…", "তুই চুপ কর…", "এমনই হবে।", "ভুল বলছ।"),
                    correctIndex = 0,
                    explanation = "'আমার মনে হয় যে…' means 'I believe that…' and sounds diplomatic."
                )
            ),
            speakingPrompt = "Answer 'আপনার নিজের সম্পর্কে কিছু বলুন' in 4 polished Bengali sentences.",
            durationMinutes = 10
        ),
        CurriculumLesson(
            id = "bn_b2_02",
            indexInCategory = 2,
            category = "Advanced Bengali (B2–C1)",
            cefrLevel = "C1",
            title = "Compound Verbs & Idioms (যৌগিক ক্রিয়া ও বাগধারা)",
            introduction = "Sound effortlessly fluent with natural Bengali compound verbs and idiomatic phrases.",
            objectives = listOf(
                "Use compound verbs like করে ফেলা, বলে দেওয়া, বুঝে নেওয়া",
                "Apply everyday idioms naturally"
            ),
            explanation = lessonNotesMap.getValue("bn_b2_02").englishExplanation,
            bengaliNote = lessonNotesMap.getValue("bn_b2_02").bengaliExplanation,
            examples = listOf(
                "চিন্তা করবেন না, আমি কাজটা সময়মতো করে ফেলব।",
                "সত্যি কথা বলতে কী, এই ধারণাটা দারুণ!"
            ),
            vocabulary = listOf(
                LessonVocab("দারুণ (daarun)", "wonderful / शानदार", "আপনার উপস্থাপনাটা দারুণ ছিল।"),
                LessonVocab("সততা (shototaa)", "honesty / ईमानदारी", "সততাই সবচেয়ে বড় গুণ।")
            ),
            questions = listOf(
                McqQuestion(
                    question = "What nuance does ফেলা add in 'আমি কাজটা করে ফেললাম'?",
                    options = listOf("Completed action finished decisively", "Future wish", "Question", "Negation"),
                    correctIndex = 0,
                    explanation = "Compound verb + ফেলা expresses full, decisive completion."
                )
            ),
            speakingPrompt = "Use two compound verbs (e.g., করে ফেলা, বলে দেওয়া) in a short Bengali story.",
            durationMinutes = 10
        )
    )

    val grammarDetailsMap: Map<String, BengaliGrammarDetail> = mapOf(
        "bn_gram_sov" to BengaliGrammarDetail(
            topicId = "bn_gram_sov",
            englishExplanation = "Bengali sentences follow Subject + Object + Verb (SOV) order. The negative word না usually comes right after the verb.",
            hindiExplanation = "बांग्ला वाक्य क्रम कर्ता + कर्म + क्रिया (SOV) है। नकारात्मक 'না' सामान्यतः क्रिया के तुरंत बाद आता है।",
            bengaliExplanation = "বাংলা বাক্য গঠনের স্বাভাবিক ক্রম হলো কর্তা + কর্ম + ক্রিয়া (SOV)। নেতিবাচক 'না' সাধারণত মূল ক্রিয়ার পরে বসে।"
        ),
        "bn_gram_honorifics" to BengaliGrammarDetail(
            topicId = "bn_gram_honorifics",
            englishExplanation = "Bengali verbs match the listener's respect level (আপনি / তুমি / তুই) instead of gender: আপনি করেন, তুমি করো, তুই করিস।",
            hindiExplanation = "बांग्ला क्रिया लिंग से नहीं, बल्कि सम्मान स्तर से बदलती है: আপনি করেন (आप), তুমি করো (तुम), তুই করিস (तू)।",
            bengaliExplanation = "বাংলায় ক্রিয়াপদের রূপ লিঙ্গ অনুযায়ী নয়, বরং সম্বোধনের সম্মান স্তর (আপনি/তুমি/তুই) অনুযায়ী বদলায়।"
        ),
        "bn_gram_postpos" to BengaliGrammarDetail(
            topicId = "bn_gram_postpos",
            englishExplanation = "Case suffixes (-এ/-তে, -কে) and postpositions (থেকে, দিয়ে, জন্য) attach after the noun: ঘরে (in the room), কলকাতা থেকে (from Kolkata).",
            hindiExplanation = "विभक्ति (-এ/-তে, -কে) और परसर्ग (থেকে, দিয়ে, জন্য) संज्ञा के बाद आते हैं: ঘরে (कमरे में), কলকাতা থেকে (कोलकाता से)।",
            bengaliExplanation = "বিভক্তি (-এ/-তে, -কে) ও অনুসর্গ (থেকে, দিয়ে, জন্য) শব্দের পরে যুক্ত হয়ে স্থান, সময় বা উদ্দেশ্য বোঝায়।"
        ),
        "bn_gram_classifiers" to BengaliGrammarDetail(
            topicId = "bn_gram_classifiers",
            englishExplanation = "With no grammatical gender, Bengali uses classifiers like -টা/-টি (things) and -জন (people) for specificity: বইটা (the book), দুজন বন্ধু (two friends).",
            hindiExplanation = "बांग्ला में लिंगभेद नहीं है; इसके बदले -টা/-টি (वस्तुएँ) और -জন (लोग) जैसे निर्धारक लगते हैं: বইটা, দুজন বন্ধু।",
            bengaliExplanation = "নির্দিষ্টতা বোঝাতে বস্তুর সাথে -টা/-টি (বইটা, কলমটি) এবং মানুষের সাথে -জন (একজন, দুজন) ব্যবহৃত হয়।"
        ),
        "bn_gram_tenses" to BengaliGrammarDetail(
            topicId = "bn_gram_tenses",
            englishExplanation = "Core spoken tenses (with আমি): Simple Present (করি), Present Continuous (করছি), Simple Past (করলাম), and Future (করব).",
            hindiExplanation = "'আমি' के साथ मुख्य काल: सामान्य वर्तमान (করি), अपूर्ण वर्तमान (করছি), भूतकाल (করলাম), और भविष्यत् (করব)।",
            bengaliExplanation = "'আমি' কর্তার মূল কালসমূহ: সাধারণ বর্তমান (করি), ঘটমান বর্তমান (করছি), সাধারণ অতীত (করলাম) ও ভবিষ্যৎ (করব)।"
        )
    )

    val grammarTopics: List<GrammarTopic> = listOf(
        GrammarTopic(
            id = "bn_gram_sov",
            title = "Sentence Order (SOV ও না)",
            cefrLevel = "A1–A2",
            simpleExplanation = grammarDetailsMap.getValue("bn_gram_sov").englishExplanation,
            bengaliExplanation = grammarDetailsMap.getValue("bn_gram_sov").bengaliExplanation,
            examples = listOf(
                "আমি জল খাই। (I drink water.)",
                "সে গান গায় না। (She does not sing.)"
            ),
            practicePrompt = "Translate into Bengali SOV order: 'I read a book.'",
            expectedHint = "আমি একটি বই পড়ি।",
            quiz = listOf(
                McqQuestion("Pick the natural Bengali SOV sentence:", listOf("আমি চা খাই।", "আমি খাই চা।", "খাই আমি চা।", "চা খাই আমি।"), 0, "Subject (আমি) + Object (চা) + Verb (খাই) is standard Bengali order.")
            )
        ),
        GrammarTopic(
            id = "bn_gram_honorifics",
            title = "Honorifics (আপনি / তুমি / তুই)",
            cefrLevel = "A1–B1",
            simpleExplanation = grammarDetailsMap.getValue("bn_gram_honorifics").englishExplanation,
            bengaliExplanation = grammarDetailsMap.getValue("bn_gram_honorifics").bengaliExplanation,
            examples = listOf(
                "আপনি কি যাবেন? (Will you go? - formal)",
                "তুমি কি যাবে? (Will you go? - friendly)"
            ),
            practicePrompt = "Change 'তুমি করো' into the formal 'আপনি' form.",
            expectedHint = "আপনি করেন",
            quiz = listOf(
                McqQuestion("Choose the polite form with আপনি:", listOf("আপনি আসুন", "তুমি এসো", "তুই আয়", "সে আসে"), 0, "আপনি takes the polite imperative আসুন.")
            )
        ),
        GrammarTopic(
            id = "bn_gram_postpos",
            title = "Postpositions & বিভক্তি (-এ, -তে, থেকে, জন্য)",
            cefrLevel = "A2",
            simpleExplanation = grammarDetailsMap.getValue("bn_gram_postpos").englishExplanation,
            bengaliExplanation = grammarDetailsMap.getValue("bn_gram_postpos").bengaliExplanation,
            examples = listOf(
                "ঘরে (in the room)",
                "বন্ধুর জন্য (for a friend)"
            ),
            practicePrompt = "Say 'from Delhi' in Bengali.",
            expectedHint = "দিল্লি থেকে",
            quiz = listOf(
                McqQuestion("Complete: 'আমি কলকাতা ___ এসেছি।'", listOf("থেকে", "জন্য", "দিয়ে", "কে"), 0, "থেকে means 'from'.")
            )
        ),
        GrammarTopic(
            id = "bn_gram_classifiers",
            title = "Classifiers (-টা / -টি / -জন)",
            cefrLevel = "A2–B1",
            simpleExplanation = grammarDetailsMap.getValue("bn_gram_classifiers").englishExplanation,
            bengaliExplanation = grammarDetailsMap.getValue("bn_gram_classifiers").bengaliExplanation,
            examples = listOf(
                "কলমটি সুন্দর। (The pen is nice.)",
                "তিনজন ছাত্র (three students)"
            ),
            practicePrompt = "Add the right classifier for 'two teachers' in Bengali.",
            expectedHint = "দুজন শিক্ষক",
            quiz = listOf(
                McqQuestion("Which classifier fits people?", listOf("জন", "টা", "টি", "খানা"), 0, "-জন is used for counting people.")
            )
        ),
        GrammarTopic(
            id = "bn_gram_tenses",
            title = "Present, Past & Future Tenses (কাল)",
            cefrLevel = "A2–B2",
            simpleExplanation = grammarDetailsMap.getValue("bn_gram_tenses").englishExplanation,
            bengaliExplanation = grammarDetailsMap.getValue("bn_gram_tenses").bengaliExplanation,
            examples = listOf(
                "আমি লিখছি। (I am writing.)",
                "আমি কাল লিখব। (I will write tomorrow.)"
            ),
            practicePrompt = "Change 'আমি পড়ি' into future tense.",
            expectedHint = "আমি পড়ব।",
            quiz = listOf(
                McqQuestion("Which marks an action happening right now for আমি?", listOf("করছি", "করি", "করলাম", "করব"), 0, "-ছি marks ongoing continuous action (I am doing).")
            )
        )
    )

    val vocabulary: List<BengaliVocabItem> = listOf(
        BengaliVocabItem("নমস্কার", "nomoshkar", "Hello / Greetings", "नमस्ते / अभिवादन", "সম্ভাষণ বা অভিবাদনের ভদ্র শব্দ", "নমস্কার! আপনি কেমন আছেন?", "Nomoshkar! Aapni kemon aachhen?", "Greetings", "A1"),
        BengaliVocabItem("ধন্যবাদ", "dhonnobaad", "Thank you", "धन्यवाद", "কৃতজ্ঞতা প্রকাশের শব্দ", "আপনার সাহায্যের জন্য ধন্যবাদ।", "Aapnaar saahaajjer jonno dhonnobaad.", "Greetings", "A1"),
        BengaliVocabItem("দয়া করে", "doyaa kore", "Please", "कृपया", "ভদ্রভাবে অনুরোধ করতে ব্যবহৃত", "দয়া করে একটু আস্তে বলুন।", "Doyaa kore ek-tu aaste bolun.", "Politeness", "A1"),
        BengaliVocabItem("জল / পানি", "jol / paani", "Water", "पानी", "পান করার পরিষ্কার জল", "আমি কি এক গ্লাস জল পাব?", "Aami ki ek glass jol paabo?", "Daily Life", "A1"),
        BengaliVocabItem("সময়", "shomoy", "Time", "समय", "মুহূর্ত বা কালপরিধি", "এখন আমার হাতে সময় আছে।", "Ekhon aamaar haate shomoy aachhe.", "Daily Life", "A1"),
        BengaliVocabItem("বই", "boi", "Book", "किताब", "পড়ার পুস্তক", "এই বইটা খুব মজার।", "Ei boi-taa khub mojaar.", "Study", "A1"),
        BengaliVocabItem("বন্ধু", "bondhu", "Friend", "दोस्त", "মিত্র বা কাছের সঙ্গী", "ও আমার সবচেয়ে ভালো বন্ধু।", "O aamaar shobcheye bhaalo bondhu.", "Daily Life", "A1"),
        BengaliVocabItem("ভ্রমণ", "bhromon", "Journey / Travel", "सफ़र / यात्रा", "এক জায়গা থেকে অন্য জায়গায় যাওয়া", "আপনার ভ্রমণ শুভ হোক!", "Aapnaar bhromon shubho hok!", "Travel", "A2"),
        BengaliVocabItem("বাজার", "baajaar", "Market", "बाज़ार", "জিনিসপত্র কেনাবেচার জায়গা", "আমরা বিকেলে বাজারে যাব।", "Aamraa bikele baajaare jaabo.", "Shopping", "A2"),
        BengaliVocabItem("আবহাওয়া", "aabohaaoyaa", "Weather", "मौसम", "পরিবেশ বা ঋতুর অবস্থা", "আজকের আবহাওয়া খুব সুন্দর।", "Aajker aabohaaoyaa khub shundor.", "Daily Life", "A2"),
        BengaliVocabItem("সাহায্য", "saahaajjo", "Help", "मदद", "সহায়তা করা", "আমি কি আপনাকে সাহায্য করতে পারি?", "Aami ki aapnaake saahaajjo korte paari?", "Politeness", "A2"),
        BengaliVocabItem("বোঝা", "bojhaa", "To understand", "समझना", "কোনো কথার অর্থ জানা", "আমি আপনার কথা বুঝতে পেরেছি।", "Aami aapnaar kothaa bujhte perechhi.", "Study", "A2"),
        BengaliVocabItem("অনুশীলন", "onushilon", "Practice", "अभ्यास", "নিয়মিত চর্চা বা প্রচেষ্টা", "নিয়মিত অনুশীলনে উন্নতি হয়।", "Niyomito onushilone unnoti hoy.", "Study", "B1"),
        BengaliVocabItem("আত্মবিশ্বাস", "aattobishshaash", "Self-confidence", "आत्मविश्वास", "নিজের ওপর বিশ্বাস", "আত্মবিশ্বাসের সাথে কথা বলুন।", "Aattobishshaasher saathe kothaa bolun.", "Speaking", "B1"),
        BengaliVocabItem("অভিজ্ঞতা", "obhiggotaa", "Experience", "अनुभव", "কাজ বা জীবন থেকে শেখা জ্ঞান", "এই কাজে আমার অভিজ্ঞতা আছে।", "Ei kaaje aamaar obhiggotaa aachhe.", "Work", "B2"),
        BengaliVocabItem("সাফল্য", "shaafollo", "Success", "सफलता", "লক্ষ্যে পৌঁছানো", "পরিশ্রমেই সাফল্য আসে।", "Porishromei shaafollo aashe.", "Mindset", "B1"),
        BengaliVocabItem("দারুণ", "daarun", "Wonderful / Impressive", "शानदार / प्रभावशाली", "খুব সুন্দর বা অসাধারণ", "আপনার উত্তরটা দারুণ ছিল।", "Aapnaar uttor-taa daarun chhilo.", "Work", "B2"),
        BengaliVocabItem("স্পষ্ট", "shposhto", "Clear", "स्पष्ट", "পরিষ্কার ও সহজে বোধগম্য", "দয়া করে স্পষ্টভাবে বলুন।", "Doyaa kore shposhtobhaabe bolun.", "Speaking", "B2"),
        BengaliVocabItem("উন্নতি", "unnoti", "Improvement", "सुधार", "আগের চেয়ে ভালো অবস্থা", "আপনার বাংলায় অনেক উন্নতি হয়েছে।", "Aapnaar Banglaay onek unnoti hoyechhe.", "Speaking", "B1"),
        BengaliVocabItem("ভারসাম্য", "bhaarshaammo", "Balance", "संतुलन", "কাজ ও বিশ্রামের সঠিক সামঞ্জস্য", "কাজ ও বিশ্রামের মধ্যে ভারসাম্য দরকার।", "Kaaj o bishraamer moddhe bhaarshaammo dorkaar.", "Mindset", "C1")
    )

    val translationExercises: List<BengaliTranslationExercise> = listOf(
        BengaliTranslationExercise(
            id = "bn_tr_1",
            cefrLevel = "A1",
            promptEnglish = "How are you? (polite)",
            promptHindi = "आप कैसे हैं? (विनम्र)",
            promptBengali = "সম্মানসূচক শুভেচ্ছা: How are you?",
            targetBengali = "আপনি কেমন আছেন?",
            targetRoman = "Aapni kemon aachhen?",
            optionsBengali = listOf("আপনি কেমন আছেন?", "আমি ভালো আছি।", "আপনার নাম কী?", "শুভ রাত্রি।"),
            correctIndex = 0,
            explanationEnglish = "Use 'আপনি কেমন আছেন?' for a respectful greeting (equiv. to Hindi 'आप कैसे हैं?').",
            explanationHindi = "विनम्र अभिवादन के लिए 'আপনি কেমন আছেন?' कहें।",
            explanationBengali = "সম্মানসূচকভাবে কুশল জানতে 'আপনি কেমন আছেন?' বলা হয়।"
        ),
        BengaliTranslationExercise(
            id = "bn_tr_2",
            cefrLevel = "A2",
            promptEnglish = "I am learning Bengali.",
            promptHindi = "मैं बांग्ला सीख रहा/रही हूँ।",
            promptBengali = "অনুবাদ করুন: I am learning Bengali.",
            targetBengali = "আমি বাংলা শিখছি।",
            targetRoman = "Aami Bangla shikh-chhi.",
            optionsBengali = listOf("আমি বাংলা শিখছি।", "আমি চা খাচ্ছি।", "আপনি বাংলা বলেন।", "সে বাড়ি যাচ্ছে।"),
            correctIndex = 0,
            explanationEnglish = "Present continuous adds -ছি for আমি: আমি + বাংলা + শিখছি।",
            explanationHindi = "निरंतर वर्तमान काल में 'আমি' के साथ -ছি लगता है: শিখছি (सीख रहा/रही हूँ)।",
            explanationBengali = "চলমান বর্তমানকালে 'আমি' কর্তার সাথে ক্রিয়ার শেষে -ছি বসে।"
        ),
        BengaliTranslationExercise(
            id = "bn_tr_3",
            cefrLevel = "B1",
            promptEnglish = "I read a book yesterday.",
            promptHindi = "मैंने कल एक किताब पढ़ी।",
            promptBengali = "অতীতকাল: I read a book yesterday.",
            targetBengali = "আমি গতকাল একটা বই পড়লাম।",
            targetRoman = "Aami gotokaal ek-taa boi porlaam.",
            optionsBengali = listOf("আমি গতকাল একটা বই পড়লাম।", "আমি কাল বই পড়ি।", "আমি কাল বই পড়ব।", "আপনি বই পড়লেন।"),
            correctIndex = 0,
            explanationEnglish = "Simple past for আমি takes -লাম (পড়লাম) with no gender change or ergative marker.",
            explanationHindi = "भूतकाल में 'আমি' के साथ -লাম (পড়লাম) लगता है, 'ने' नियम नहीं होता।",
            explanationBengali = "সাধারণ অতীতকালে 'আমি' কর্তায় -লাম বিভক্তি যুক্ত হয়ে 'পড়লাম' হয়।"
        ),
        BengaliTranslationExercise(
            id = "bn_tr_4",
            cefrLevel = "B1",
            promptEnglish = "Please speak a little more slowly.",
            promptHindi = "कृपया थोड़ा धीरे बोलिए।",
            promptBengali = "ভদ্র অনুরোধ: Please speak a little more slowly.",
            targetBengali = "দয়া করে একটু আস্তে বলুন।",
            targetRoman = "Doyaa kore ek-tu aaste bolun.",
            optionsBengali = listOf("দয়া করে একটু আস্তে বলুন।", "দয়া করে ভেতরে আসুন।", "এটার দাম কত?", "আমাকে যেতে হবে।"),
            correctIndex = 0,
            explanationEnglish = "দয়া করে (please) + একটু আস্তে (a little slowly) + বলুন (speak politely).",
            explanationHindi = "দয়া করে (कृपया) + একটু আস্তে (थोड़ा धीरे) + বলুন (बोलिए)।",
            explanationBengali = "বিনয়ের সাথে ধীরে বলতে অনুরোধ করতে 'দয়া করে একটু আস্তে বলুন' বলুন।"
        )
    )

    val speakingPracticePrompts: List<String> = listOf(
        "Introduce yourself in 3 polite Bengali sentences (নাম, শহর, আর পছন্দ)।",
        "Order tea and snacks at a café using দয়া করে and ধন্যবাদ।",
        "Describe your morning routine in Bengali using SOV word order.",
        "Share 2 things you did yesterday using -লাম past tense."
    )
}
