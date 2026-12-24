package com.example.scamcallmonitor.ui

import com.example.scamcallmonitor.state.DemoScenario
import com.example.scamcallmonitor.state.Speaker

/** Only fictitious lines. No contact details, brand names, codes or preset scores. */
internal class DemoScripts(private val strings: AppStrings) {
    private fun local(en: String, hi: String, mr: String, hinglish: String) = when (strings) {
        AppStrings.HI -> hi
        AppStrings.MR -> mr
        AppStrings.HINGLISH -> hinglish
        else -> en
    }
    val transcript = local("Sample conversation", "नमूना बातचीत", "संभाषणाचा नमुना", "Baatcheet ki misaal")
    val complete = local("Demo complete", "डेमो पूरा हुआ", "डेमो पूर्ण झाला", "Demo poora hua")
    val advice = local("Account reminder", "खाते की सूचना", "खात्याची सूचना", "Account ka message")
    val adviceSub = local("Compare a reminder to keep a code private.", "कोड गुप्त रखने की सलाह से तुलना करें।",
        "कोड गुप्त ठेवण्याच्या सल्ल्याशी तुलना करा.", "Code apne paas rakhne ki salaah se farq dekhein.")

    fun title(scenario: DemoScenario) = when (scenario) {
        DemoScenario.COURIER -> strings.demoCourierTitle
        DemoScenario.BANK -> strings.demoKycTitle
        DemoScenario.POLICE -> strings.demoArrestTitle
        DemoScenario.ADVICE -> advice
    }

    fun lines(scenario: DemoScenario): List<Pair<Speaker, String>> {
        val caller = Speaker.CALLER
        val question = Speaker.USER to local("What should I do?", "मुझे क्या करना चाहिए?", "मी काय करावे?", "Mujhe kya karna chahiye?")
        return when (scenario) {
            DemoScenario.COURIER -> listOf(
                caller to local("Your parcel is on hold.", "आपका पार्सल रुका हुआ है।", "तुमचे पार्सल थांबले आहे.", "Aapka parcel ruk gaya hai."),
                question,
                caller to local("Read me the PIN from the message.", "मैसेज वाला पिन बताइए।", "संदेशातील पिन सांगा.", "Message waala PIN bataiye."),
                caller to local("Do it right now or the order will be cancelled.", "अभी करें वरना ऑर्डर रद्द होगा।",
                    "लगेच करा नाहीतर ऑर्डर रद्द होईल.", "Abhi karo warna order cancel ho jaayega.")
            )
            DemoScenario.BANK -> listOf(
                caller to local("I am calling from the bank.", "मैं बैंक से बोल रहा हूँ।", "मी बँकेतून बोलत आहे.", "Main bank se bol raha hoon."),
                caller to local("Your account will be blocked over KYC.", "KYC के कारण आपका खाता बंद होगा।",
                    "KYC मुळे तुमचे खाते बंद होईल.", "KYC ki wajah se khata band ho jaayega."),
                question,
                caller to local("Tell me your OTP.", "अपना ओटीपी बताइए।", "तुमचा ओटीपी सांगा.", "Apna OTP batao.")
            )
            DemoScenario.POLICE -> listOf(
                caller to local("I am a police officer.", "मैं पुलिस अधिकारी हूँ।", "मी पोलीस अधिकारी आहे.", "Main police officer hoon."),
                caller to local("Don't tell anyone.", "किसी को मत बताना।", "कोणालाही सांगू नका.", "Kisi ko mat batana."),
                question,
                caller to local("Send money or you will be arrested.", "पैसे भेजें वरना गिरफ्तार होंगे।",
                    "पैसे पाठवा नाहीतर अटक होईल.", "Paise bhejo warna giraftaar ho jaaoge.")
            )
            DemoScenario.ADVICE -> listOf(
                caller to local("Your statement is ready.", "आपका स्टेटमेंट तैयार है।", "तुमचे खाते विवरण तयार आहे.", "Aapka statement taiyaar hai."),
                question,
                caller to local("Open your own banking app. Never tell anyone your OTP.", "अपने बैंक का ऐप खुद खोलें। ओटीपी किसी को न बताएं।",
                    "बँकेचे ॲप स्वतः उघडा. ओटीपी कोणालाही सांगू नका.", "Bank ki app khud kholein. OTP kisi ko mat batana.")
            )
        }
    }
}
