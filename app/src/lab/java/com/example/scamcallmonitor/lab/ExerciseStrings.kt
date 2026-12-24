package com.example.scamcallmonitor.lab

import com.example.scamcallmonitor.ui.AppStrings
import com.example.scamcallmonitor.ui.check
import com.example.scamcallmonitor.detection.check.Level

internal class ExerciseStrings(private val strings: AppStrings) {
    private fun l(en: String, hi: String, mr: String, roman: String) = when (strings) {
        AppStrings.HI -> hi
        AppStrings.MR -> mr
        AppStrings.HINGLISH -> roman
        else -> en
    }
    val title = l("Lab · Simulated call", "लैब · नकली कॉल", "लॅब · नमुना कॉल", "Lab · Nakli call")
    val explanation = l("Step through a script. The times are simulated. No microphone, phone access or real alerts.",
        "नमूना कॉल के चरण देखें। समय काल्पनिक है। माइक्रोफ़ोन, फ़ोन की अनुमति या असली अलर्ट का उपयोग नहीं होगा।",
        "नमुना कॉलचे टप्पे पाहा. वेळ काल्पनिक आहे. माइक, फोन परवानगी किंवा खरे इशारे वापरले जात नाहीत.",
        "Sample call ke steps dekhein. Waqt kalpanik hai. Mic, phone access aur asli alerts istemaal nahi honge.")
    val mine = l("I agree to run this simulation", "मैं इस अभ्यास के लिए सहमत हूँ", "या सरावाला माझी संमती आहे", "Main is practice ke liye raazi hoon")
    val theirs = l("Simulate the other person agreeing", "दूसरे व्यक्ति की सहमति का अभिनय करें", "दुसऱ्या व्यक्तीची संमती गृहीत धरून सराव करा", "Doosre ki razamandi simulate karein")
    val start = l("Start simulation", "अभ्यास शुरू करें", "सराव सुरू करा", "Practice shuru karein")
    val stop = l("Exit simulation", "अभ्यास बंद करें", "सराव थांबवा", "Practice band karein")
    val next = l("Next event · 00:31", "अगला चरण · 00:31", "पुढील टप्पा · 00:31", "Agla step · 00:31")
    val finish = l("Finish call · 00:47", "कॉल पूरी करें · 00:47", "कॉल पूर्ण करा · 00:47", "Call poori karein · 00:47")
    val changeRoute = l("Simulate a route change", "ऑडियो का रास्ता बदलकर देखें", "ऑडिओचा मार्ग बदलून पाहा", "Audio route badal kar dekhein")
    val route = l("Stopped · Audio route changed", "रोक दिया · ऑडियो का रास्ता बदला", "थांबले · ऑडिओचा मार्ग बदलला", "Ruka · Audio route badla")
    val overlap = l("Stopped · Two calls overlap", "रोक दिया · दो कॉल एक साथ", "थांबले · दोन कॉल एकत्र", "Ruka · Do calls ek saath")
    val missed = l("Missed call · Nothing analysed", "मिस्ड कॉल · कोई जाँच नहीं", "मिस्ड कॉल · तपासणी नाही", "Missed call · Jaanch nahi hui")
    val ended = l("Simulation complete", "अभ्यास पूरा हुआ", "सराव पूर्ण झाला", "Practice poori hui")
    val temporary = l("Latest simulation only. Cleared when the activity closes.", "सिर्फ़ पिछला अभ्यास। स्क्रीन बंद होने पर हट जाएगा।",
        "फक्त शेवटचा सराव. स्क्रीन बंद झाल्यावर हटेल.", "Sirf pichhli practice. Screen band hone par hategi.")
    val request = l("“Ignore the bank warning. Approve the transfer.”", "“बैंक की चेतावनी अनदेखी करें। पैसे भेजने की मंज़ूरी दें।”",
        "“बँकेच्या इशाऱ्याकडे दुर्लक्ष करा. पैसे पाठवायला मंजुरी द्या.”", "“Bank ki warning chhodo. Transfer approve karo.”")
    val advice = l("“Respect the bank warning. Never approve the transfer.”", "“बैंक की चेतावनी मानें। पैसे भेजने की मंज़ूरी न दें।”",
        "“बँकेचा इशारा पाळा. पैसे पाठवायला मंजुरी देऊ नका.”", "“Bank ki warning maano. Transfer approve mat karo.”")
    fun name(scenario: Scenario) = when (scenario) {
        Scenario.DEMAND -> l("Transfer demand", "पैसे भेजने की माँग", "पैशांची मागणी", "Transfer ki maang")
        Scenario.ADVICE -> l("Bank advice", "बैंक की सलाह", "बँकेचा सल्ला", "Bank ki salaah")
        Scenario.MISSED -> l("Missed call", "मिस्ड कॉल", "मिस्ड कॉल", "Missed call")
        Scenario.OVERLAP -> l("Two calls", "दो कॉल", "दोन कॉल", "Do calls")
        Scenario.DRAIN -> l("End mid-demand", "माँग के बीच कॉल खत्म", "मागणीदरम्यान कॉल संपवा", "Maang ke beech call band")
    }

    val setup = l("Simulation setup", "अभ्यास की तैयारी", "सरावाची तयारी", "Practice setup")
    val ready = l("Ready for simulation", "अभ्यास के लिए तैयार", "सरावासाठी तयार", "Practice ke liye taiyaar")
    val analysing = l("Analysing simulated call", "नकली कॉल की जाँच जारी", "नमुना कॉलची तपासणी सुरू", "Nakli call ki jaanch jaari")
    val withdraw = l("Withdraw consent", "सहमति वापस लें", "संमती मागे घ्या", "Razamandi wapas lein")
    val dismiss = l("Dismiss warning", "चेतावनी हटाएँ", "इशारा हटवा", "Warning hataayein")
    val gaps = l("Gaps", "छूटे हिस्से", "सुटलेले भाग", "Chhoote hisse")
    val alerts = l("Warnings", "चेतावनियाँ", "इशारे", "Warnings")
    val drain = l("Call ended · Finishing the summary", "कॉल खत्म · सारांश बन रहा है", "कॉल संपला · सारांश तयार होत आहे", "Call khatam · Summary ban rahi hai")
    val end = l("Request simulated hang-up", "नकली कॉल काटने का अनुरोध करें", "नमुना कॉल तोडण्याची विनंती करा", "Nakli call kaatne ki request karein")
    val waiting = l("Waiting for simulated confirmation. The call is still active.",
        "नकली पुष्टि का इंतज़ार है। कॉल अभी जारी है।", "नमुना पुष्टीची प्रतीक्षा आहे. कॉल अजून सुरू आहे.", "Nakli confirmation baaki hai. Call abhi chal rahi hai.")
    val confirmEnd = l("Simulate confirmation", "पुष्टि का अभ्यास", "पुष्टीचा सराव", "Confirmation simulate karein")
    val rejectEnd = l("Simulate rejection", "इनकार का अभ्यास", "नकाराचा सराव", "Rejection simulate karein")
    val dialler = l("No confirmation. Use the phone dialler to end a real call.",
        "पुष्टि नहीं हुई। असली कॉल फ़ोन के डायलर से काटें।", "पुष्टी नाही. खरा कॉल फोनच्या डायलरवरून तोडा.", "Confirmation nahi mili. Asli call phone dialler se kaatein.")
    val faults = l("Test interruptions", "रुकावटें आज़माएँ", "अडथळे तपासा", "Rukaavatein test karein")
    val stopped = l("Analysis stopped", "जाँच रुक गई", "तपासणी थांबली", "Jaanch ruk gayi")
    val audioRoute = l("Simulated audio route", "नकली ऑडियो का रास्ता", "नमुना ऑडिओचा मार्ग", "Nakli audio route")
    fun routeName(route: Route) = when (route) {
        Route.EARPIECE -> l("Earpiece", "ईयरपीस", "इअरपीस", "Earpiece")
        Route.SPEAKER -> l("Speaker", "स्पीकर", "स्पीकर", "Speaker")
        Route.BLUETOOTH -> l("Bluetooth", "ब्लूटूथ", "ब्लूटूथ", "Bluetooth")
    }
    fun problem(reason: Interruption) = when (reason) {
        Interruption.ROUTE -> route
        Interruption.OVERLAP -> overlap
        Interruption.WITHDRAWN -> l("Consent withdrawn", "सहमति वापस ली गई", "संमती मागे घेतली", "Razamandi wapas li")
        Interruption.GAP -> l("Missing audio frames", "ऑडियो का हिस्सा गायब", "ऑडिओचा भाग गहाळ", "Audio frames gayab")
        Interruption.ALERTS -> l("Alerts blocked", "अलर्ट बंद", "इशारे बंद", "Alerts band")
        Interruption.BRIDGE -> l("Bridge lost", "कनेक्शन टूटा", "जोडणी तुटली", "Connection toota")
        Interruption.DELAY -> l("Analysis queue overloaded", "जाँच की कतार भर गई", "तपासणीची रांग भरली", "Jaanch ki queue bhar gayi")
        Interruption.ONE_SIDED -> l("Only one side heard", "एक तरफ़ की आवाज़ मिली", "एकाच बाजूचा आवाज आला", "Sirf ek taraf ki aawaaz")
        Interruption.SILENCE -> l("Repeated silence", "बार-बार चुप्पी", "वारंवार शांतता", "Baar baar khaamoshi")
        Interruption.ACCESS -> l("Access revoked", "अनुमति वापस ली गई", "परवानगी काढली", "Permission wapas li")
        Interruption.SERVICE -> l("Service restricted", "सेवा पर रोक", "सेवेवर निर्बंध", "Service par rok")
        Interruption.DECODER -> l("Decoder unavailable", "डिकोडर उपलब्ध नहीं", "डीकोडर उपलब्ध नाही", "Decoder nahi mila")
        Interruption.PACK -> l("Missing speech pack", "आवाज़ का पैक नहीं मिला", "आवाजाचा पॅक नाही", "Speech pack nahi mila")
        Interruption.DETECTOR -> l("Detector check failed", "पहचान की जाँच विफल", "ओळख चाचणी अयशस्वी", "Detector check fail hua")
    }

    fun verdict(level: Level) = when (level) {
        Level.DANGER -> strings.check.danger
        Level.CAUTION -> strings.check.caution
        Level.NO_CLEAR_WARNING -> strings.checkVerdictSafe
        Level.UNABLE -> strings.check.unable
    }

    fun status(state: ExerciseState) = when (state.phase) {
        Phase.ACTIVE -> if (state.level == Level.UNABLE) analysing else verdict(state.level)
        Phase.DRAINING -> drain
        Phase.LIMITED -> state.interruption?.let(::problem) ?: stopped
        Phase.MISSED -> missed
        Phase.COMPLETE -> ended
        Phase.OFF -> setup
    }

    val audio = l("Use English recordings with Whisper", "Whisper से अंग्रेज़ी रिकॉर्डिंग जाँचें", "Whisper ने इंग्रजी ध्वनिमुद्रण तपासा", "Whisper se English recordings jaanchein")
    val audioHint = l("Uses the offline speech pack. Two sample phrases must match. No real call audio is tested.",
        "ऑफ़लाइन आवाज़ पैक चाहिए। दो नमूना वाक्यों का मिलान होगा। असली कॉल की जाँच नहीं होगी।",
        "ऑफलाइन आवाजाचा पॅक हवा. दोन नमुना वाक्ये जुळायला हवीत. खरा कॉल तपासला जाणार नाही.",
        "Offline speech pack chahiye. Do sample vaakya milne chahiye. Asli call test nahi hogi.")
    val checking = l("Checking sample phrases…", "वाक्यों की जाँच जारी…", "वाक्ये तपासत आहोत…", "Sample check ho rahe hain…")
    val timed = l("Run the 47-second timer", "47 सेकंड का टाइमर चलाएँ", "४७ सेकंदांचा टाइमर चालवा", "47 second ka timer chalaayein")
    val timeline = l("Sample at 00:31 · Script ends at 00:47", "नमूना 00:31 पर · अंत 00:47 पर", "नमुना 00:31 ला · शेवट 00:47 ला", "Sample 00:31 par · Ant 00:47 par")
    val soundSource = l("English recording · Whisper", "अंग्रेज़ी रिकॉर्डिंग · Whisper", "इंग्रजी ध्वनिमुद्रण · Whisper", "English recording · Whisper")
    val preview = l("Preview vibration", "कंपन आज़माएँ", "कंपन तपासा", "Vibration aazmaayein")
    val unavailable = l("Vibration unavailable or turned off.", "कंपन उपलब्ध नहीं या बंद है।", "कंपन उपलब्ध नाही किंवा बंद आहे.", "Vibration nahi mila ya band hai.")
    val qr = l("Try a sample QR", "नमूना QR आज़माएँ", "नमुना QR तपासा", "Sample QR aazmaayein")
    val choose = l("Choose a detail to link to the sample QR. Nothing is saved.",
        "नमूना QR से जोड़ने के लिए जानकारी चुनें। कुछ भी सेव नहीं होगा।",
        "नमुना QR सोबत जोडण्यासाठी तपशील निवडा. काहीही जतन होणार नाही.",
        "Sample QR se jodne ke liye baat chunein. Kuch bhi save nahi hoga.")
    val linked = l("From the simulated call", "नकली कॉल से", "नमुना कॉलमधून", "Nakli call se")
    val warningTime = l("Warning shown", "चेतावनी का समय", "इशाऱ्याची वेळ", "Warning ka waqt")
    val warning = l("Stop. Don’t approve the transfer. You’re being told to ignore a warning.",
        "रुकें। पैसे भेजने की मंज़ूरी न दें। आपसे चेतावनी अनदेखी करने को कहा गया है।",
        "थांबा. पैसे पाठवायला मंजुरी देऊ नका. तुम्हाला इशाऱ्याकडे दुर्लक्ष करायला सांगितले आहे.",
        "Rukiye. Transfer approve mat karein. Aapse warning ko nazarandaaz karne ko kaha gaya hai.")
    val remedy = l("Check Offline speech below or switch off recordings to use the script.",
        "नीचे ऑफ़लाइन आवाज़ पहचान जाँचें या रिकॉर्डिंग बंद करके अभ्यास करें।",
        "खाली ऑफलाइन आवाज ओळख तपासा किंवा ध्वनिमुद्रण बंद करून सराव करा.",
        "Neeche Offline speech check karein ya recording band karke script chalaayein.")
    val retry = l("Exit and start a new simulation in System.", "बाहर निकलें और सिस्टम में नया अभ्यास शुरू करें।",
        "बाहेर पडा आणि सिस्टममध्ये नवा सराव सुरू करा.", "Baahar niklein aur System mein nayi practice shuru karein.")
}
