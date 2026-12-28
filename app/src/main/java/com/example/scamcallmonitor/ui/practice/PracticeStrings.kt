package com.example.scamcallmonitor.ui.practice

import com.example.scamcallmonitor.ui.AppStrings

internal class PracticeStrings(private val s: AppStrings) {
    private fun local(en: String, hi: String, mr: String, hinglish: String) = when (s) {
        AppStrings.HI -> hi
        AppStrings.MR -> mr
        AppStrings.HINGLISH -> hinglish
        else -> en
    }

    val title = local("Practice", "अभ्यास", "सराव", "Practice")
    val intro = local("Spot the difference in two messages.", "दो मैसेज पढ़ें और फ़र्क़ पहचानें।",
        "दोन संदेश वाचा आणि फरक ओळखा.", "Do messages padhein aur farq pehchaanein.")
    val privacy = local("Made-up examples. Nothing is sent or saved.",
        "ये काल्पनिक उदाहरण हैं। कुछ भी भेजा या सहेजा नहीं जाता।",
        "ही काल्पनिक उदाहरणे आहेत. काहीही पाठवले किंवा जतन केले जात नाही.",
        "Ye banaaye hue examples hain. Kuch bhi send ya save nahi hota.")
    val suggested = local("Try a new pair on a request you missed", "छूटी हुई माँग पर दो नए उदाहरण देखें",
        "न ओळखलेल्या मागणीची दोन नवीन उदाहरणे पाहा", "Jo demand chhoot gayi uske do naye examples dekhein")
    val reset = local("Reset practice", "अभ्यास फिर शुरू करें", "सराव पुन्हा सुरू करा", "Practice reset karein")
    val topics = local("Choose a topic", "विषय चुनें", "विषय निवडा", "Topic chunein")
    val done = local("Pair complete", "दोनों पूरे हुए", "जोडी पूर्ण झाली", "Dono poore hue")
    fun progress(count: Int, total: Int) = local("$count of $total pairs complete",
        "$total में से $count जोड़ियाँ पूरी हुईं", "$total पैकी $count जोड्या पूर्ण", "$total mein se $count pair poore hue")
    val compare = local("Review the first message", "पहला मैसेज फिर देखें", "पहिला संदेश पुन्हा पाहा", "Pehla message phir dekhein")
    val hide = local("Hide the first message", "पहला मैसेज छिपाएँ", "पहिला संदेश लपवा", "Pehla message chhupaayein")
    val question = local("What would you do?", "आप क्या करेंगे?", "तुम्ही काय कराल?", "Aap kya karenge?")
    val pause = local("Stop and verify independently", "रुककर खुद पुष्टि करूँगा", "थांबून स्वतः खात्री करेन", "Ruk kar khud check karunga")
    val routine = local("Treat it as a routine update", "सामान्य सूचना मानूँगा", "नेहमीची माहिती समजेन", "Ise routine update maanunga")
    val yes = local("Good call. Stop here and check.", "सही पहचाना। रुककर जाँचें।",
        "योग्य निर्णय. थांबून खात्री करा.", "Sahi pehchaana. Ruk kar check karein.")
    val reconsider = local("Pause before following this request.", "यह बात मानने से पहले रुकें।",
        "मागणी मान्य करण्याआधी थांबा.", "Ye baat maanne se pehle rukein.")
    val careful = local("It’s fine to check. Notice what this message leaves out.",
        "जाँचना ठीक है। ध्यान दें कि क्या नहीं माँगा है।", "खात्री करणे योग्यच आहे. काय मागितलेले नाही ते पाहा.",
        "Check karna theek hai. Dekhein kya nahi maanga gaya.")
    val ordinary = local("You spotted a routine update. The sender is still unverified.",
        "आपने सामान्य सूचना पहचानी। भेजने वाले की पहचान अभी तय नहीं है।",
        "तुम्ही नेहमीची सूचना ओळखली. पाठवणाऱ्याची ओळख अजून पटलेली नाही.",
        "Aapne routine update pehchaana. Sender ki pehchaan abhi pakki nahi hai.")
    val next = local("Compare the other message", "दूसरा मैसेज देखें", "दुसरा संदेश पाहा", "Doosra message dekhein")
    val finish = local("Finish pair", "अभ्यास पूरा करें", "जोडी पूर्ण करा", "Pair poora karein")
}
