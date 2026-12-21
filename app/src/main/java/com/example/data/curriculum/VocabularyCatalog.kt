package com.example.data.curriculum

data class VocabItem(
    val word: String,
    val phonetic: String,
    val bengaliMeaning: String,
    val englishDefinition: String,
    val exampleSentence: String,
    val synonyms: List<String>,
    val antonyms: List<String>,
    val category: String,
    val cefrLevel: String
)

object VocabularyCatalog {
    val items: List<VocabItem> = listOf(
        VocabItem("Eloquent", "/ˈel.ə.kwənt/", "বাগ্মী / সাবলীল", "Fluent or persuasive in speaking or writing.", "She delivered an eloquent speech at the graduation ceremony.", listOf("Articulate", "Expressive"), listOf("Inarticulate", "Hesitant"), "Public Speaking", "B2"),
        VocabItem("Resilient", "/rɪˈzɪl.i.ənt/", "দৃঢ়চেতা / সহনশীল", "Able to recover quickly from difficult conditions.", "Resilient learners treat mistakes as stepping stones.", listOf("Adaptable", "Tough"), listOf("Fragile", "Brittle"), "Mindset", "B2"),
        VocabItem("Clarify", "/ˈklær.ɪ.faɪ/", "স্পষ্ট করা", "Make a statement or situation less confused and more understandable.", "Could you clarify what time the workshop begins?", listOf("Explain", "Illuminate"), listOf("Confuse", "Obscure"), "Daily Life", "B1"),
        VocabItem("Collaborate", "/kəˈlæb.ə.reɪt/", "সহযোগিতা করা / একসাথে কাজ করা", "Work jointly on an activity or project.", "Engineers and designers collaborate daily to ship features.", listOf("Cooperate", "Partner"), listOf("Compete", "Isolate"), "Business", "B1"),
        VocabItem("Concise", "/kənˈsaɪs/", "সংক্ষিপ্ত ও স্পষ্ট", "Giving a lot of information clearly and in a few words.", "Keep your status update concise and actionable.", listOf("Brief", "Succinct"), listOf("Wordy", "Rambling"), "Business", "B2"),
        VocabItem("Itinerary", "/aɪˈtɪn.ə.rer.i/", "ভ্রমণসূচি", "A planned route or journey.", "Our itinerary includes a boat tour on Friday morning.", listOf("Schedule", "Route"), listOf("Improvisation", "Detour"), "Travel", "B2"),
        VocabItem("Hospitable", "/hɒˈspɪt.ə.bəl/", "অতিথিপরায়ণ", "Friendly and welcoming to strangers or guests.", "The villagers were remarkably hospitable toward travelers.", listOf("Welcoming", "Cordial"), listOf("Hostile", "Unfriendly"), "Travel", "B2"),
        VocabItem("Pragmatic", "/præɡˈmæt.ɪk/", "বাস্তববাদী / ব্যবহারিক", "Dealing with things sensibly and realistically.", "She took a pragmatic approach to budgeting the event.", listOf("Practical", "Realistic"), listOf("Idealistic", "Impractical"), "Academic", "C1"),
        VocabItem("Persuasive", "/pəˈsweɪ.sɪv/", "প্রভাবশালী / প্রত্যয়জনক", "Good at persuading someone to do or believe something.", "Her persuasive argument won over the entire panel.", listOf("Convincing", "Compelling"), listOf("Unconvincing", "Weak"), "Public Speaking", "B2"),
        VocabItem("Empathy", "/ˈem.pə.θi/", "সহমর্মিতা", "The ability to understand and share the feelings of another.", "Good customer support begins with genuine empathy.", listOf("Compassion", "Understanding"), listOf("Apathy", "Indifference"), "Communication", "B1"),
        VocabItem("Consistent", "/kənˈsɪs.tənt/", "ধারাবাহিক", "Acting or done in the same way over time.", "Consistent 10-minute practice outperforms rare marathons.", listOf("Steady", "Regular"), listOf("Erratic", "Inconsistent"), "Mindset", "B1"),
        VocabItem("Refresh", "/rɪˈfreʃ/", "সতেজ করা / ঝালিয়ে নেওয়া", "Give new strength or energy to; review quickly.", "Let's refresh yesterday's vocabulary before starting.", listOf("Revive", "Review"), listOf("Exhaust", "Forget"), "Daily Life", "A2"),
        VocabItem("Appointment", "/əˈpɔɪnt.mənt/", "নির্ধারিত সাক্ষাৎ", "An arrangement to meet someone at a particular time.", "I booked a dental appointment for Thursday afternoon.", listOf("Meeting", "Booking"), listOf("Cancellation", "Delay"), "Daily Life", "A2"),
        VocabItem("Negotiate", "/nɪˈɡəʊ.ʃi.eɪt/", "আলোচনা বা সমঝোতা করা", "Try to reach an agreement by formal discussion.", "He learned how to negotiate project deadlines calmly.", listOf("Bargain", "Mediate"), listOf("Dictate", "Refuse"), "Business", "B2"),
        VocabItem("Ubiquitous", "/juːˈbɪk.wɪ.təs/", "সর্বব্যাপী / সর্বত্র বিদ্যমান", "Present, appearing, or found everywhere.", "Smartphones have become ubiquitous in modern classrooms.", listOf("Omnipresent", "Pervasive"), listOf("Rare", "Scarce"), "Technology", "C1"),
        VocabItem("Alleviate", "/əˈliː.vi.eɪt/", "উপশম বা হালকা করা", "Make suffering, deficiency, or a problem less severe.", "Clear documentation helps alleviate onboarding confusion.", listOf("Ease", "Relieve"), listOf("Aggravate", "Worsen"), "Academic", "C1"),
        VocabItem("Spontaneous", "/spɒnˈteɪ.ni.əs/", "স্বতঃস্ফূর্ত", "Performed or occurring as a result of a sudden inner impulse.", "Daily speaking drills build spontaneous fluency.", listOf("Impromptu", "Natural"), listOf("Rehearsed", "Forced"), "Communication", "B2"),
        VocabItem("Grateful", "/ˈɡreɪt.fəl/", "কৃতজ্ঞ", "Feeling or showing an appreciation of kindness.", "I am truly grateful for your patient guidance.", listOf("Thankful", "Appreciative"), listOf("Ungrateful", "Resentful"), "Daily Life", "A2"),
        VocabItem("Milestone", "/ˈmaɪl.stəʊn/", "গুরুত্বপূর্ণ ধাপ বা মাইলফলক", "An action or event marking a significant stage of development.", "Completing thirty consecutive days is a proud milestone.", listOf("Landmark", "Breakthrough"), listOf("Setback", "Stagnation"), "Business", "B2"),
        VocabItem("Nuance", "/ˈnjuː.ɑːns/", "সূক্ষ্ম পার্থক্য", "A subtle difference in meaning, expression, or sound.", "Reading short stories helps you notice emotional nuance.", listOf("Subtlety", "Shade"), listOf("Bluntness", "Obviousness"), "Academic", "C2"),
        VocabItem("Versatile", "/ˈvɜː.sə.taɪl/", "বহুমুখী দক্ষতাসম্পন্ন", "Able to adapt or be adapted to many different functions.", "English is a versatile tool for travel, study, and careers.", listOf("Adaptable", "Flexible"), listOf("Rigid", "Limited"), "Communication", "B2"),
        VocabItem("Confidence", "/ˈkɒn.fɪ.dəns/", "আত্মবিশ্বাস", "The feeling or belief that one can have faith in oneself.", "Preparation is the quiet engine behind speaking confidence.", listOf("Assurance", "Poise"), listOf("Self-doubt", "Timidity"), "Mindset", "A2"),
        VocabItem("Departure", "/dɪˈpɑː.tʃər/", "প্রস্থান / যাত্রা শুরু", "The action of leaving, especially to start a journey.", "Please arrive two hours prior to your international departure.", listOf("Exit", "Takeoff"), listOf("Arrival", "Return"), "Travel", "A2"),
        VocabItem("Mitigate", "/ˈmɪt.ɪ.ɡeɪt/", "প্রশমিত করা / ক্ষতি কমানো", "Make something less severe, harmful, or painful.", "Early testing helped mitigate launch risks.", listOf("Lessen", "Reduce"), listOf("Intensify", "Amplify"), "Business", "C1")
    )

    val quickLookupDictionary: Map<String, Pair<String, String>> by lazy {
        val map = mutableMapOf<String, Pair<String, String>>()
        items.forEach {
            map[it.word.lowercase()] = it.englishDefinition to it.bengaliMeaning
        }
        map["morning"] = "The early part of the day before noon." to "সকাল"
        map["lantern"] = "A portable lamp with a protective glass case." to "লণ্ঠন / আলো"
        map["harbor"] = "A sheltered port where ships dock." to "বন্দর"
        map["courage"] = "The ability to face fear or difficulty bravely." to "সাহস"
        map["whisper"] = "Speak very softly using breath without vocal cords." to "ফিসফিস করে বলা"
        map["journey"] = "An act of traveling from one place to another." to "ভ্রমণ / যাত্রা"
        map["curious"] = "Eager to know or learn something new." to "কৌতূহলী"
        map["patience"] = "The capacity to accept delay or difficulty calmly." to "ধৈর্য"
        map["bridge"] = "A structure carrying a road or path across water or gap." to "সেতু"
        map["meadow"] = "A piece of grassland, especially one used for hay." to "তৃণভূমি"
        map
    }
}
