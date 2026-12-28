package com.example.scamcallmonitor.pilot

import com.example.scamcallmonitor.ui.AppStrings
import com.example.scamcallmonitor.ui.settings.copyFor

internal class PilotStrings(s: AppStrings) {
    private val t = s::copyFor
    val title = t("Warning pilot", "चेतावनी का परीक्षण", "इशाऱ्यांची चाचणी", "Warning pilot")
    val note = t("Test with a simulated partner on this device. No microphone, network or real phone call.",
        "इसी डिवाइस पर नकली साथी के साथ अभ्यास करें। माइक्रोफ़ोन, इंटरनेट या असली कॉल का उपयोग नहीं होगा।",
        "याच फोनवर काल्पनिक जोडीदारासोबत सराव करा. माइक, इंटरनेट किंवा खरा कॉल वापरला जात नाही.",
        "Isi device par nakli partner ke saath test karein. Mic, internet ya asli call ka istemaal nahin hoga.")
    val disclosure = t("Both sides must agree for each test call. This device checks sample speech for scam requests. Nothing is saved. Either side can stop analysis and stay on the call.",
        "हर नमूना कॉल पर दोनों की सहमति ज़रूरी है। यहीं नमूना आवाज़ में धोखाधड़ी की माँग जाँची जाती है। कुछ भी सेव नहीं होगा। दोनों में से कोई भी कॉल काटे बिना जाँच रोक सकता है।",
        "प्रत्येक नमुना कॉलला दोघांची संमती लागते. या फोनवर नमुना आवाजात फसवणुकीची मागणी तपासली जाते. काहीही जतन होत नाही. कोणीही कॉल न तोडता तपासणी थांबवू शकते.",
        "Har test call par dono ki razamandi chaahiye. Isi device par sample speech mein scam ki maang check hogi. Kuch save nahin hoga. Koi bhi call kaate bina jaanch rok sakta hai.")
    val script = t("English samples with scripted text", "अंग्रेज़ी नमूने और तय टेक्स्ट", "इंग्रजी नमुने व ठरलेला मजकूर", "English samples aur tay text")
    val speech = t("Use the offline English speech pack", "ऑफ़लाइन अंग्रेज़ी आवाज़ पैक इस्तेमाल करें", "ऑफलाइन इंग्रजी आवाज पॅक वापरा", "Offline English speech pack istemaal karein")
    val agree = t("I agree to this test", "इस परीक्षण के लिए मैं सहमत हूँ", "या चाचणीला माझी संमती आहे", "Is test ke liye main raazi hoon")
    val decline = t("Continue without analysis", "बिना जाँच जारी रखें", "तपासणी न करता पुढे जा", "Bina jaanch jaari rakhein")
    val checking = t("Checking samples…", "नमूने जाँच रहे हैं…", "नमुने तपासत आहोत…", "Samples check ho rahe hain…")
    val ready = t("Both test clients agreed", "दोनों नमूना क्लाइंट सहमत हैं", "दोन्ही नमुना क्लायंटची संमती मिळाली", "Dono test clients raazi hain")
    val transfer = t("Test transfer demand", "पैसे भेजने की माँग जाँचें", "पैसे पाठवण्याची मागणी तपासा", "Paise bhejne ki maang jaanchein")
    val advice = t("Test bank advice", "बैंक की सलाह जाँचें", "बँकेचा सल्ला तपासा", "Bank ki salaah jaanchein")
    val warning = t("Don’t approve the transfer. You were asked to ignore a warning.",
        "पैसे भेजने की मंज़ूरी न दें। आपसे चेतावनी अनदेखी करने को कहा गया है।",
        "पैसे पाठवायला मंजुरी देऊ नका. तुम्हाला इशारा दुर्लक्षित करायला सांगितले आहे.",
        "Transfer approve mat karein. Aapse warning ignore karne ko kaha gaya hai.")
    val count = t("Warnings", "चेतावनियाँ", "इशारे", "Warnings")
    val keep = t("Keep call", "कॉल जारी रखें", "कॉल सुरू ठेवा", "Call jaari rakhein")
    val stop = t("Stop analysis", "जाँच रोकें", "तपासणी थांबवा", "Jaanch rokein")
    val end = t("End test call", "नमूना कॉल काटें", "नमुना कॉल संपवा", "Test call kaatein")
    val withdraw = t("Simulate peer withdrawal", "साथी की सहमति हटने का अभ्यास", "जोडीदाराने संमती मागे घेतल्याचा सराव", "Partner ki consent hatne ka test")
    val route = t("Simulate route change", "ऑडियो रूट बदलकर देखें", "ऑडिओ मार्ग बदलून पाहा", "Audio route badal kar dekhein")
    val stopped = t("Analysis off for both. Test call continues.", "दोनों की जाँच बंद है। नमूना कॉल जारी है।",
        "दोघांची तपासणी बंद आहे. नमुना कॉल सुरू आहे.", "Dono ki jaanch band hai. Test call jaari hai.")
    val again = t("New test call", "नई नमूना कॉल", "नवा नमुना कॉल", "Nayi test call")
    val ended = t("Test call ended", "नमूना कॉल समाप्त", "नमुना कॉल संपला", "Test call khatam")
    fun loss(value: Loss) = when (value) {
        Loss.DECLINED -> t("Consent declined", "सहमति नहीं मिली", "संमती मिळाली नाही", "Razamandi nahin mili")
        Loss.WITHDRAWN -> t("Consent withdrawn", "सहमति वापस ली गई", "संमती मागे घेतली", "Razamandi wapas li")
        Loss.ROUTE -> t("Audio route changed", "ऑडियो रूट बदला", "ऑडिओ मार्ग बदलला", "Audio route badla")
        Loss.INELIGIBLE -> t("Call unavailable", "कॉल उपलब्ध नहीं", "कॉल उपलब्ध नाही", "Call uplabdh nahin")
        Loss.ALERTS -> t("Alerts unavailable", "अलर्ट उपलब्ध नहीं", "इशारे उपलब्ध नाहीत", "Alerts nahin mil rahe")
        Loss.MODEL -> t("Speech could not be verified. Check the packs in System.", "आवाज़ की पुष्टि नहीं हुई। सिस्टम में पैक जाँचें।", "आवाज पडताळता आला नाही. सिस्टममध्ये पॅक तपासा.", "Speech verify nahin hui. System mein packs check karein.")
        Loss.LANGUAGE -> t("Choose the same spoken language on both phones next time.", "अगली बार दोनों फ़ोन पर बोलचाल की एक ही भाषा चुनें।", "पुढच्या वेळी दोन्ही फोनवर बोलण्याची तीच भाषा निवडा.", "Agli baar dono phones par ek hi language chunein.")
        Loss.ONE_SIDE -> t("Couldn’t verify both sides", "दोनों ओर की पुष्टि नहीं हुई", "दोन्ही बाजू तपासता आल्या नाहीत", "Dono taraf ki pushti nahin hui")
        Loss.INCOMPLETE -> t("Some speech was unclear or too long to check.", "बात अस्पष्ट या बहुत लंबी थी।",
            "बोलणे अस्पष्ट किंवा खूप लांब होते.", "Baat saaf nahin thi ya bahut lambi thi.")
        Loss.GAP -> t("Missing audio", "आवाज़ का हिस्सा गायब", "आवाजाचा भाग गहाळ", "Audio ka hissa gayab")
        Loss.SILENCE -> t("Too much silence", "लंबी चुप्पी", "बराच वेळ शांतता", "Lambi chuppi")
        Loss.DELAY -> t("Analysis fell behind", "जाँच में देरी हुई", "तपासणीला उशीर झाला", "Jaanch mein deri hui")
    }
}
