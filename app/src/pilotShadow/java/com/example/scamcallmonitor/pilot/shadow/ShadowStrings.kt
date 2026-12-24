package com.example.scamcallmonitor.pilot.shadow

import com.example.scamcallmonitor.ui.AppStrings
import com.example.scamcallmonitor.ui.settings.copyFor

internal class ShadowStrings(strings: AppStrings) {
    private val t = strings::copyFor
    val title = t("Automatic ending · practice", "अपने आप कॉल काटने का अभ्यास",
        "कॉल आपोआप संपवण्याचा सराव", "Auto-end ka abhyas")
    val off = t("Automatic ending is off. Try a countdown with a simulated caller. No calls will be cut.",
        "अपने आप कॉल काटना बंद है। नकली कॉल पर उलटी गिनती आज़माएँ। कोई कॉल नहीं कटेगी।",
        "कॉल आपोआप संपवणे बंद आहे. नमुना कॉलवर उलट गणना करून पाहा. कॉल कट होणार नाही.",
        "Auto-end band hai. Nakli caller ke saath countdown dekhein. Koi call nahin kategi.")
    val learn = t("How it works", "यह कैसे काम करता है", "हे कसे चालते", "Kaise kaam karta hai")
    val explanation = t("If the caller pressures you to send money, you may see a 10-second countdown. Checks can be wrong. Keep call cancels it for this call. End now ends the practice call yourself. The timer only shows what would happen.",
        "पैसे भेजने का दबाव पड़ने पर 10 सेकंड की उलटी गिनती दिख सकती है। जाँच गलत भी हो सकती है। कॉल जारी रखें चुनने पर इस कॉल के लिए गिनती बंद हो जाएगी। अभी काटें से आप नमूना कॉल खुद काट सकते हैं। समय पूरा होने पर केवल नतीजा दिखेगा।",
        "पैसे पाठवण्याचा दबाव आल्यास १० सेकंदांची उलट गणना दिसू शकते. तपासणी चुकू शकते. कॉल सुरू ठेवा निवडल्यास या कॉलसाठी गणना थांबेल. आत्ता संपवा निवडून तुम्ही नमुना कॉल संपवू शकता. वेळ संपल्यावर फक्त निकाल दिसेल.",
        "Paise bhejne ka dabaav ho toh 10 second ka countdown dikh sakta hai. Galti ho sakti hai. Call jaari rakhein se is call ke liye timer band hoga. Abhi kaatein se aap test call khud kaat sakte hain. Timer sirf nateeja dikhayega.")
    val enable = t("Enable practice", "अभ्यास चालू करें", "सराव सुरू करा", "Practice chalu karein")
    val arm = t("Arm for this test call", "इस नमूना कॉल के लिए चालू करें", "या नमुना कॉलसाठी चालू करा", "Is test call ke liye chalu karein")
    val armed = t("Countdown ready for this test call", "इस नमूना कॉल के लिए गिनती तैयार है",
        "या नमुना कॉलसाठी गणना तयार आहे", "Is test call ke liye countdown taiyaar hai")
    val simulation = t("Simulation only", "सिर्फ़ अभ्यास", "फक्त सराव", "Sirf practice")
    val pending = t("Checking the warning display…", "चेतावनी की जाँच हो रही है…",
        "इशारा दिसत आहे का ते तपासत आहोत…", "Warning dikh rahi hai ya nahin, jaanch jaari hai…")
    fun countdown(seconds: Int) = t("Ending this call in $seconds " + if (seconds == 1) "second" else "seconds",
        "$seconds सेकंड में कॉल कटेगी", "$seconds सेकंदांत कॉल संपेल", "$seconds second mein call kategi")
    val endNow = t("End now", "अभी काटें", "आत्ता संपवा", "Abhi kaatein")
    val kept = t("Call kept. Countdown off for the rest of this call.",
        "कॉल जारी है। इस कॉल के लिए गिनती बंद है।", "कॉल सुरू आहे. या कॉलसाठी गणना बंद आहे.",
        "Call jaari hai. Is call ke liye timer band hai.")
    val cancelled = t("Countdown off. You can still end the test call yourself.",
        "गिनती बंद है। आप नमूना कॉल खुद काट सकते हैं।", "गणना बंद आहे. तुम्ही नमुना कॉल स्वतः संपवू शकता.",
        "Timer band hai. Test call aap khud kaat sakte hain.")
    val outcome = t("The timer would have ended this call. The test call is still open.",
        "समय पूरा होने पर कॉल कट जाती। नमूना कॉल अभी जारी है।",
        "वेळ संपल्यावर कॉल संपला असता. नमुना कॉल अजून सुरू आहे.",
        "Timer se call kat jaati. Test call abhi jaari hai.")
    val revoke = t("Simulate approval loss", "अनुमति हटाकर देखें", "परवानगी काढून पाहा", "Approval hata kar dekhein")
}
