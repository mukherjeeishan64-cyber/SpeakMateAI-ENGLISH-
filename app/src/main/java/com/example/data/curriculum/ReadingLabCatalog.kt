package com.example.data.curriculum

data class ReadingStory(
    val id: String,
    val title: String,
    val cefrLevel: String,
    val category: String,
    val estimatedMinutes: Int,
    val paragraphs: List<String>,
    val highlightedWords: Map<String, String>, // word -> Bengali meaning
    val questions: List<McqQuestion>
)

object ReadingLabCatalog {
    val stories: List<ReadingStory> = listOf(
        ReadingStory(
            id = "story_a1_morning_tea",
            title = "The Morning Tea Stall",
            cefrLevel = "A1",
            category = "Daily Life",
            estimatedMinutes = 3,
            paragraphs = listOf(
                "Every morning at seven o'clock, Rahim walks to the small tea stall near the station. The air is cool, and birds sing on the mango tree.",
                "Uncle Karim smiles and pours hot ginger tea into a clay cup. Rahim always says, 'Good morning, Uncle! How is business today?'",
                "Today a traveler asks for directions to the museum. Rahim takes a breath and answers clearly in English. The traveler smiles and says thank you!"
            ),
            highlightedWords = mapOf(
                "ginger" to "আদা",
                "clay" to "মাটির",
                "traveler" to "ভ্রমণকারী",
                "directions" to "পথের নির্দেশনা",
                "clearly" to "স্পষ্টভাবে"
            ),
            questions = listOf(
                McqQuestion("What time does Rahim visit the tea stall?", listOf("7:00 AM", "9:00 AM", "6:00 PM", "Noon"), 0, "The story says 'Every morning at seven o'clock'."),
                McqQuestion("How does Rahim help the traveler?", listOf("He gives directions to the museum in English.", "He sells him tea.", "He drives a bus.", "He buys a ticket."), 0, "Rahim answers the traveler's question in clear English.")
            )
        ),
        ReadingStory(
            id = "story_a2_library_rain",
            title = "Rainy Afternoon at the Library",
            cefrLevel = "A2",
            category = "Study & Habits",
            estimatedMinutes = 4,
            paragraphs = listOf(
                "Sudden monsoon rain tapped loudly against the tall windows of the public library. Maya opened her notebook and reviewed five new vocabulary words.",
                "At the next table, an elderly retired teacher noticed Maya practicing quietly. He shared a helpful tip: 'Read one paragraph aloud every evening, even for five minutes.'",
                "When the rain stopped, Maya walked home feeling grateful. Consistent small steps made English feel much less intimidating."
            ),
            highlightedWords = mapOf(
                "monsoon" to "বর্ষাকালীন",
                "vocabulary" to "শব্দভান্ডার",
                "retired" to "অবসরপ্রাপ্ত",
                "grateful" to "কৃতজ্ঞ",
                "consistent" to "ধারাবাহিক",
                "intimidating" to "ভীতিকর"
            ),
            questions = listOf(
                McqQuestion("What tip did the retired teacher give Maya?", listOf("Read one paragraph aloud every evening.", "Memorize 200 words a night.", "Never speak aloud.", "Only watch movies."), 0, "He advised reading one paragraph aloud every evening."),
                McqQuestion("How did Maya feel walking home?", listOf("Grateful", "Angry", "Bored", "Confused"), 0, "She felt grateful and encouraged.")
            )
        ),
        ReadingStory(
            id = "story_b1_first_presentation",
            title = "Three Minutes on Stage",
            cefrLevel = "B1",
            category = "Public Speaking",
            estimatedMinutes = 5,
            paragraphs = listOf(
                "Tariq's palms felt cold as he stepped up to present his neighborhood solar project. His first instinct was to rush through his notes as fast as possible.",
                "Instead, he remembered his mentor's advice: take a calm pause, make eye contact, and speak in clear thought chunks. After his opening question, two audience members nodded warmly.",
                "By the final slide, Tariq wasn't just reciting memorized lines—he was having a genuine conversation with the room."
            ),
            highlightedWords = mapOf(
                "instinct" to "সহজাত প্রবৃত্তি",
                "mentor" to "পরামর্শদাতা",
                "audience" to "শ্রোতা",
                "reciting" to "মুখস্থ আওড়ানো",
                "genuine" to "আসল / আন্তরিক"
            ),
            questions = listOf(
                McqQuestion("What helped Tariq slow down on stage?", listOf("Taking a calm pause and speaking in thought chunks", "Reading faster", "Looking at his shoes", "Skipping his slides"), 0, "He paused calmly and spoke in clear thought chunks.")
            )
        ),
        ReadingStory(
            id = "story_b2_harbor_lantern",
            title = "The Harbor Lantern",
            cefrLevel = "B2",
            category = "Workplace & Leadership",
            estimatedMinutes = 6,
            paragraphs = listOf(
                "When Nadia joined a cross-border logistics team, she initially hesitated to speak during fast-paced video calls. Every colleague seemed eloquent and spontaneous.",
                "Instead of staying silent, she began preparing one concise observation before each call. Within a month, teammates actively sought her pragmatic perspective.",
                "She realized that eloquence isn't about using rare words—it's about clarity, empathy, and the courage to contribute when it matters."
            ),
            highlightedWords = mapOf(
                "cross-border" to "আন্তর্জাতিক / সীমান্ত-অতিক্রমী",
                "eloquent" to "বাগ্মী / সাবলীল",
                "spontaneous" to "স্বতঃস্ফূর্ত",
                "concise" to "সংক্ষিপ্ত ও স্পষ্ট",
                "pragmatic" to "বাস্তববাদী",
                "empathy" to "সহমর্মিতা"
            ),
            questions = listOf(
                McqQuestion("What strategy helped Nadia gain confidence in calls?", listOf("Preparing one concise observation beforehand", "Interrupting teammates", "Memorizing a dictionary", "Turning off her mic"), 0, "Preparing one concise observation helped her contribute steadily.")
            )
        ),
        ReadingStory(
            id = "story_c1_art_of_nuance",
            title = "The Quiet Power of Nuance",
            cefrLevel = "C1",
            category = "Communication Mastery",
            estimatedMinutes = 6,
            paragraphs = listOf(
                "True mastery of any language reveals itself not in ornate vocabulary, but in the subtle calibration of tone. Knowing when to soften a critique with hedging—or when to deliver a decisive verdict—distinguishes diplomatic leaders.",
                "During international negotiations, misunderstanding rarely stems from grammar; rather, it arises when cultural nuance is overlooked. A simple shift from 'You must revise this' to 'Could we explore an alternative?' preserves rapport while advancing the agenda."
            ),
            highlightedWords = mapOf(
                "ornate" to "অত্যধিক অলংকৃত",
                "calibration" to "সূক্ষ্ম সমন্বয়",
                "diplomatic" to "কূটনৈতিক ও মার্জিত",
                "nuance" to "সূক্ষ্ম পার্থক্য",
                "rapport" to "সৌহার্দ্যপূর্ণ সম্পর্ক"
            ),
            questions = listOf(
                McqQuestion("According to the passage, what distinguishes diplomatic leaders?", listOf("Calibrating tone and preserving rapport", "Using the rarest words possible", "Never giving feedback", "Speaking rapidly"), 0, "Subtle calibration of tone and cultural nuance preserve rapport.")
            )
        )
    )
}
