package com.example.scamcallmonitor.ui.help

import com.example.scamcallmonitor.ui.AppStrings

internal data class Advice(val request: String, val action: String, val reply: String)

internal data class HelpStrings(
    val title: String, val subtitle: String, val pause: String, val loss: String, val already: String,
    val question: String, val code: Advice, val payment: Advice, val remote: Advice,
    val threat: Advice, val unsure: Advice, val selection: String, val response: String,
    val verify: String, val avoid: String, val bank: String, val bankSteps: String,
    val family: String, val delivery: String, val investment: String, val directory: String,
    val recovery: String, val choose: String, val moneySent: String, val secret: String,
    val screen: String, val disconnect: String, val secure: String, val dial: String,
    val dialHint: String, val noDialler: String, val evidence: String, val report: String, val suspicious: String,
    val noBrowser: String, val testTitle: String, val off: String, val setup: String,
    val consent: String, val enable: String, val stop: String, val phone: String, val allow: String,
    val settings: String, val granted: String, val missing: String, val unavailable: String, val manual: String, val privacy: String
)

internal val AppStrings.help: HelpStrings
    get() = when (this) {
        AppStrings.HI -> hindi
        AppStrings.MR -> marathi
        AppStrings.HINGLISH -> hinglish
        else -> english
    }

private val english = HelpStrings(
    title = "Help now", subtitle = "Stop a scam or report a loss",
    pause = "Pause. Don’t pay or share a code.",
    loss = "I lost money or saw a debit", already = "I already did it",
    question = "What are they asking for?",
    code = Advice("An OTP, PIN or password", "Keep the code private. End the conversation.", "I won’t share a code. I’ll contact the provider myself."),
    payment = Advice("Money or a QR payment", "Don’t approve a payment to receive money. Leave the payment app.", "I’ll check the request before I pay."),
    remote = Advice("Access to my screen", "Decline screen sharing. Don’t install an app at their request.", "I won’t share my screen. I’ll contact support myself."),
    threat = Advice("Secrecy or threats", "End the conversation and speak to someone you trust.", "I’m stopping here. I’ll check this independently."),
    unsure = Advice("I’m not sure", "Take a break. Don’t follow links or act under pressure.", "I need time to check. I’m ending this conversation."),
    selection = "You selected", response = "If you need a reply",
    verify = "Verify independently", avoid = "Ignore the number and links they gave you.",
    bank = "Contact my bank", bankSteps = "Open your bank’s app yourself or call the number printed on your card. Report any unauthorised activity immediately.",
    family = "For family, call a number you already know.",
    delivery = "For a delivery, open the original order and use its support option.",
    investment = "For investments, use SEBI Check to compare payment details for a SEBI-registered intermediary.",
    directory = "Trusted Contact Details · Sanchar Saathi",
    recovery = "Recovery steps", choose = "Select all that apply, or skip to the steps.",
    moneySent = "Money lost", secret = "Shared a code or card", screen = "Screen access",
    disconnect = "Stop sharing. Turn off Wi-Fi and mobile data on the affected device. Use another trusted device for calls and account changes.",
    secure = "Contact the provider through its official app. Block exposed cards, change affected passwords and check recent activity.",
    dial = "Dial 1930", dialHint = "India’s financial fraud helpline. You decide when to call.", noDialler = "No dialler available. Call 1930 from another phone in India.",
    evidence = "Act first. Then note the transaction reference, amount and time for your report.",
    report = "Report at cybercrime.gov.in",
    suspicious = "Suspicious call, SMS or WhatsApp with no loss? Use Chakshu on Sanchar Saathi. For financial fraud, call 1930 immediately.",
    noBrowser = "Couldn’t open a browser. Use this address on a trusted device.",
    testTitle = "Test monitoring", off = "Off", setup = "Setup needed",
    consent = "Allow CyberSentinel to check call state while open so a real call stops a demo. This preview cannot listen to calls.",
    enable = "Enable test setup", stop = "Stop and withdraw consent",
    phone = "Phone access", allow = "Allow call state",
    settings = "Open app settings", granted = "Call state allowed. A supported audio route is still required for live checks.",
    missing = "Permission needed to interrupt demos. You can keep using manual checks.",
    unavailable = "Call state is unavailable on this device. Use manual checks.",
    privacy = "Message and QR checks stay on this device. Opening a reporting site takes you to your browser.",
    manual = "Message checks, QR checks and Help now work offline without phone access."
)

private val hindi = HelpStrings(
    title = "अभी मदद लें", subtitle = "धोखा रोकें या नुकसान दर्ज करें",
    pause = "रुकें। पैसे न भेजें और कोड न बताएँ।",
    loss = "पैसे गए या खाते से कटे", already = "मैंने यह कर दिया है",
    question = "वे क्या माँग रहे हैं?",
    code = Advice("OTP, पिन या पासवर्ड", "कोड गुप्त रखें। बातचीत बंद करें।", "मैं कोड नहीं बताऊँगा। सेवा प्रदाता से खुद बात करूँगा।"),
    payment = Advice("पैसे या QR से भुगतान", "पैसे पाने के लिए भुगतान मंज़ूर न करें। ऐप बंद करें।", "भुगतान से पहले मैं खुद जाँच करूँगा।"),
    remote = Advice("स्क्रीन का ऐक्सेस", "स्क्रीन साझा न करें। उनके कहने पर ऐप न डालें।", "मैं स्क्रीन साझा नहीं करूँगा। खुद सहायता लूँगा।"),
    threat = Advice("गुप्त रखने का दबाव या धमकी", "बातचीत रोकें और किसी भरोसेमंद व्यक्ति से बात करें।", "मैं अभी रुककर खुद जाँच करूँगा।"),
    unsure = Advice("पक्का नहीं है", "रुकें। दबाव में कुछ न करें और लिंक न खोलें।", "जाँच के लिए समय चाहिए। अभी बात यहीं रोकते हैं।"),
    selection = "आपने चुना", response = "आप यह जवाब दे सकते हैं",
    verify = "खुद पुष्टि करें", avoid = "उनके भेजे नंबर या लिंक इस्तेमाल न करें।",
    bank = "अपने बैंक से संपर्क करें", bankSteps = "खुद बैंक का ऐप खोलें या कार्ड पर छपे नंबर पर कॉल करें। अनधिकृत लेनदेन की तुरंत सूचना दें।",
    family = "परिजन के लिए उनके पहले से परिचित नंबर पर कॉल करें।",
    delivery = "डिलीवरी के लिए मूल ऑर्डर खोलकर सहायता लें।",
    investment = "निवेश के लिए SEBI में पंजीकृत मध्यस्थ के भुगतान विवरण SEBI Check पर मिलाएँ।",
    directory = "भरोसेमंद संपर्क · संचार साथी",
    recovery = "अब क्या करें", choose = "जो लागू हो सब चुनें या सीधे नीचे दिए कदम देखें।",
    moneySent = "पैसे गए", secret = "कोड या कार्ड बताया", screen = "स्क्रीन ऐक्सेस",
    disconnect = "स्क्रीन साझा करना बंद करें। उस डिवाइस का वाई-फ़ाई और मोबाइल डेटा बंद करें। कॉल और खाता सुरक्षित करने के लिए दूसरे भरोसेमंद डिवाइस का उपयोग करें।",
    secure = "आधिकारिक ऐप से सेवा प्रदाता से संपर्क करें। प्रभावित कार्ड बंद कराएँ, पासवर्ड बदलें और हाल की गतिविधि देखें।",
    dial = "1930 डायल करें", dialHint = "भारत की आर्थिक धोखाधड़ी हेल्पलाइन। कॉल आप खुद शुरू करेंगे।", noDialler = "डायलर नहीं मिला। भारत में दूसरे फ़ोन से 1930 पर कॉल करें।",
    evidence = "पहले मदद लें। फिर शिकायत के लिए लेनदेन का संदर्भ नंबर, राशि और समय लिख लें।",
    report = "cybercrime.gov.in पर रिपोर्ट करें",
    suspicious = "बिना नुकसान के संदिग्ध कॉल, SMS या WhatsApp की सूचना संचार साथी के चक्षु पर दें। आर्थिक धोखाधड़ी पर तुरंत 1930 पर कॉल करें।",
    noBrowser = "ब्राउज़र नहीं खुला। भरोसेमंद डिवाइस पर यह पता खोलें।",
    testTitle = "परीक्षण निगरानी", off = "बंद", setup = "सेटअप ज़रूरी है",
    consent = "ऐप खुला होने पर कॉल की स्थिति देखने दें ताकि असली कॉल पर डेमो रुक जाए। यह संस्करण कॉल नहीं सुन सकता।",
    enable = "परीक्षण सेटअप चालू करें", stop = "रोकें और सहमति वापस लें",
    phone = "फ़ोन की अनुमति", allow = "कॉल की स्थिति देखने दें",
    settings = "ऐप सेटिंग्स खोलें", granted = "अनुमति मिली। लाइव जाँच के लिए समर्थित ऑडियो मार्ग चाहिए।",
    missing = "डेमो रोकने के लिए अनुमति चाहिए। खुद जाँच कर सकते हैं।",
    unavailable = "इस डिवाइस पर कॉल की स्थिति उपलब्ध नहीं है। खुद जाँच करें।",
    privacy = "मैसेज और QR की जाँच इसी डिवाइस पर होती है। रिपोर्ट करने की साइट ब्राउज़र में खुलती है।",
    manual = "मैसेज, QR जाँच और तुरंत मदद बिना फ़ोन अनुमति के ऑफलाइन उपलब्ध हैं।"
)

private val marathi = HelpStrings(
    title = "आत्ता मदत घ्या", subtitle = "फसवणूक थांबवा किंवा नुकसान नोंदवा",
    pause = "थांबा. पैसे पाठवू नका किंवा कोड सांगू नका.",
    loss = "पैसे गेले किंवा खात्यातून वजा झाले", already = "मी हे आधीच केले आहे",
    question = "ते काय मागत आहेत?",
    code = Advice("OTP, पिन किंवा पासवर्ड", "कोड गुप्त ठेवा. संभाषण थांबवा.", "मी कोड सांगणार नाही. मी स्वतः सेवा पुरवठादाराशी बोलेन."),
    payment = Advice("पैसे किंवा QR पेमेंट", "पैसे मिळवण्यासाठी पेमेंट मंजूर करू नका. अ‍ॅप बंद करा.", "पेमेंट करण्याआधी मी तपासून घेईन."),
    remote = Advice("स्क्रीनचा ताबा", "स्क्रीन शेअर करू नका. त्यांनी सांगितलेले अ‍ॅप इन्स्टॉल करू नका.", "मी स्क्रीन शेअर करणार नाही. मी स्वतः मदत घेईन."),
    threat = Advice("गुप्त ठेवण्याचा दबाव किंवा धमकी", "संभाषण थांबवा आणि विश्वासू व्यक्तीशी बोला.", "मी थांबून स्वतः खात्री करून घेईन."),
    unsure = Advice("खात्री नाही", "थांबा. दबावाखाली काही करू नका. लिंक उघडू नका.", "तपासण्यासाठी वेळ हवा आहे. आता बोलणे थांबवूया."),
    selection = "तुम्ही निवडले", response = "असे उत्तर देऊ शकता",
    verify = "स्वतः खात्री करा", avoid = "त्यांनी दिलेला नंबर किंवा लिंक वापरू नका.",
    bank = "बँकेशी संपर्क करा", bankSteps = "बँकेचे अ‍ॅप स्वतः उघडा किंवा कार्डवरील नंबरवर कॉल करा. अनधिकृत व्यवहार त्वरित कळवा.",
    family = "नातेवाइकाला आधीपासून माहीत असलेल्या नंबरवर कॉल करा.",
    delivery = "डिलिव्हरीसाठी मूळ ऑर्डर उघडून मदत घ्या.",
    investment = "गुंतवणुकीसाठी SEBI नोंदणीकृत मध्यस्थाचे पेमेंट तपशील SEBI Check वर तपासा.",
    directory = "विश्वसनीय संपर्क · संचार साथी",
    recovery = "पुढील पावले", choose = "लागू असलेले सर्व पर्याय निवडा किंवा थेट पुढील पावले पहा.",
    moneySent = "पैसे गेले", secret = "कोड किंवा कार्ड सांगितले", screen = "स्क्रीनचा ताबा",
    disconnect = "स्क्रीन शेअर करणे थांबवा. त्या डिव्हाइसवरील वाय-फाय आणि मोबाइल डेटा बंद करा. कॉल व खाते सुरक्षित करण्यासाठी दुसरे विश्वासू डिव्हाइस वापरा.",
    secure = "अधिकृत अ‍ॅपमधून सेवा पुरवठादाराशी संपर्क करा. संबंधित कार्ड बंद करा, पासवर्ड बदला आणि अलीकडील व्यवहार पहा.",
    dial = "1930 डायल करा", dialHint = "भारतातील आर्थिक फसवणूक हेल्पलाइन. कॉल तुम्ही स्वतः सुरू कराल.", noDialler = "डायलर उपलब्ध नाही. भारतात दुसऱ्या फोनवरून 1930 वर कॉल करा.",
    evidence = "प्रथम मदत घ्या. नंतर तक्रारीसाठी व्यवहाराचा संदर्भ क्रमांक, रक्कम आणि वेळ नोंदवा.",
    report = "cybercrime.gov.in वर तक्रार करा",
    suspicious = "नुकसान न झाल्यास संशयास्पद कॉल, SMS किंवा WhatsApp ची माहिती संचार साथीच्या चक्षूवर द्या. आर्थिक फसवणूक झाल्यास त्वरित 1930 वर कॉल करा.",
    noBrowser = "ब्राउझर उघडला नाही. विश्वासू डिव्हाइसवर हा पत्ता उघडा.",
    testTitle = "चाचणी निरीक्षण", off = "बंद", setup = "सेटअप आवश्यक",
    consent = "अ‍ॅप उघडे असताना कॉलची स्थिती तपासू द्या जेणेकरून खरा कॉल आल्यावर डेमो थांबेल. ही आवृत्ती कॉल ऐकू शकत नाही.",
    enable = "चाचणी सेटअप सुरू करा", stop = "थांबवा आणि संमती मागे घ्या",
    phone = "फोनची परवानगी", allow = "कॉलची स्थिती पाहू द्या",
    settings = "अ‍ॅप सेटिंग्ज उघडा", granted = "परवानगी मिळाली. थेट तपासणीसाठी समर्थित ऑडिओ मार्ग आवश्यक आहे.",
    missing = "डेमो थांबवण्यासाठी परवानगी हवी. स्वतः तपासणी करू शकता.",
    unavailable = "या डिव्हाइसवर कॉलची स्थिती उपलब्ध नाही. स्वतः तपासणी करा.",
    privacy = "संदेश आणि QR तपासणी याच डिव्हाइसवर होते. तक्रारीची साइट ब्राउझरमध्ये उघडते.",
    manual = "संदेश आणि QR तपासणी व तातडीची मदत फोनच्या परवानगीशिवाय ऑफलाइन उपलब्ध आहेत."
)

private val hinglish = HelpStrings(
    title = "Abhi madad lein", subtitle = "Scam rokein ya nuksaan report karein",
    pause = "Rukiye. Paise ya code mat bhejiye.",
    loss = "Mere paise gaye ya account se kate", already = "Main yeh kar chuka hoon",
    question = "Woh kya maang rahe hain?",
    code = Advice("OTP, PIN ya password", "Code kisi ko mat bataaiye. Baatcheet band kar dein.", "Main code nahin bataunga. Main khud company se baat karunga."),
    payment = Advice("Paise ya QR payment", "Paise lene ke liye payment approve mat karein. Payment app band karein.", "Pehle main request ki jaanch karunga."),
    remote = Advice("Meri screen ka access", "Screen share karne se mana karein. Unke kehne par app install na karein.", "Main screen share nahin karunga. Main khud support se baat karunga."),
    threat = Advice("Raaz rakhne ka dabaav ya dhamki", "Baatcheet band karein aur kisi bharosemand insaan se baat karein.", "Abhi main ruk raha hoon. Main khud jaanch karunga."),
    unsure = Advice("Mujhe pata nahin", "Thoda rukiye. Dabaav mein aakar link na kholein aur koi kadam na uthayein.", "Mujhe jaanch ke liye waqt chahiye. Main baat khatam kar raha hoon."),
    selection = "Aapne chuna", response = "Aap yeh keh sakte hain",
    verify = "Alag se jaanch karein", avoid = "Unke diye number ya link ka istemaal na karein.",
    bank = "Apne bank se baat karein", bankSteps = "Khud bank ki app kholein ya card par chhape number par call karein. Anjaan len-den ki turant shikaayat karein.",
    family = "Parivaar ko unke pehle se jaane hue number par call karein.",
    delivery = "Delivery ke liye asli order kholkar uska support chunein.",
    investment = "Nivesh ke liye SEBI Check par SEBI-registered intermediary ki payment details milaayein.",
    directory = "Bharosemand number · Sanchar Saathi",
    recovery = "Ab kya karein", choose = "Jo bhi hua woh chunein, ya seedhe kadam dekhein.",
    moneySent = "Paise gaye", secret = "Code ya card ki jaankaari di", screen = "Screen ka access diya",
    disconnect = "Screen share karna rokein. Is device ka Wi-Fi aur mobile data band karein. Zaroori calls aur account mein badlaav ke liye doosra bharosemand device lein.",
    secure = "Official app se provider se baat karein. Card block karein, password badlein aur haal ke len-den dekhein.",
    dial = "1930 dial karein", dialHint = "Bharat ki financial fraud helpline. Call karna aapke haath mein hai.",
    noDialler = "Dialler nahin mila. Bharat mein doosre phone se 1930 par call karein.",
    evidence = "Pehle zaroori kadam lein. Phir report ke liye transaction reference, rakam aur samay likhein.",
    report = "cybercrime.gov.in par report karein",
    suspicious = "Sirf shaq waali call, SMS ya WhatsApp aaya? Sanchar Saathi par Chakshu dekhein. Paise ki dhokhaadhadi ke liye turant 1930 par call karein.",
    noBrowser = "Browser nahin khula. Is address ko bharosemand device par kholein.",
    testTitle = "Test monitoring", off = "Band", setup = "Setup baaki hai",
    consent = "App khuli ho toh call ki haalat dekhne dein, taaki asli call par demo ruk jaaye. Yeh preview call sun nahin sakta.",
    enable = "Test setup shuru karein", stop = "Rokein aur sahmati waapas lein",
    phone = "Phone ka access", allow = "Call ki haalat dekhne dein",
    settings = "App ki settings kholein", granted = "Call ki haalat dekhne ki permission hai. Live jaanch ke liye audio ka sahi raasta bhi chahiye.",
    missing = "Demo rokne ke liye permission chahiye. Aap khud jaanch kar sakte hain.",
    unavailable = "Is device par call ki haalat nahin milti. Khud jaanch karein.",
    privacy = "Message aur QR ki jaanch isi device par hoti hai. Report ki website browser mein khulti hai.",
    manual = "Message, QR aur madad bina phone access ke offline bhi milte hain."
)

internal data class CallHelp(val title: String, val note: String, val returnHint: String, val leave: String)

internal val AppStrings.callHelp: CallHelp
    get() {
        val help = defaultCallHelp
        if (com.example.scamcallmonitor.BuildConfig.FLAVOR != "guard") return help
        if (com.example.scamcallmonitor.BuildConfig.APPLICATION_ID == "dev.cybersentinel.transcript") {
            return help.copy(note = when (this) {
                AppStrings.HI -> "कॉलर ने क्या माँगा, यह यहाँ जाँचें। कॉल की आवाज़ जाँचने के लिए होम पर Live SIM scam detection खोलें।"
                AppStrings.MR -> "कॉलरने काय मागितले ते इथे तपासा. कॉलचा आवाज तपासण्यासाठी होमवर Live SIM scam detection उघडा."
                AppStrings.HINGLISH -> "Caller ne kya maanga, yahan check karein. Caller ki awaaz check karne ke liye Home par Live SIM scam detection kholein."
                else -> "Check what the caller asked for here. Open Live SIM scam detection on Home to check the caller’s speech."
            })
        }
        return help.copy(note = when (this) {
            AppStrings.HI -> "सीधी सिम कॉल की आवाज़ की जाँच नहीं होती। आपसे क्या माँगा गया, यह खुद जाँचें।"
            AppStrings.MR -> "थेट सिम कॉलचा आवाज तपासला जात नाही. तुमच्याकडे काय मागितले ते तपासा."
            AppStrings.HINGLISH -> "Direct SIM audio check nahin hota. Caller ne kya maanga? Khud check karein."
            else -> "Direct SIM calls have no speech checks. You can check what the caller asked for."
        })
    }

private val AppStrings.defaultCallHelp: CallHelp
    get() = when (this) {
        AppStrings.HI -> CallHelp("कॉल के दौरान मदद", "कॉल की आवाज़ उपलब्ध नहीं है। बताएं कि आपसे क्या माँगा गया।",
            "कॉल पर लौटने के लिए फ़ोन की चालू कॉल वाली सूचना खोलें।", "ऐप पीछे करें")
        AppStrings.MR -> CallHelp("कॉल दरम्यान मदत", "कॉलचा आवाज उपलब्ध नाही. तुमच्याकडे काय मागितले ते निवडा.",
            "कॉलवर परत जाण्यासाठी फोनची चालू कॉलची सूचना उघडा.", "ॲप मागे घ्या")
        AppStrings.HINGLISH -> CallHelp("Call ke dauraan madad", "Call audio available nahin hai. Caller ne kya maanga?",
            "Call par lautne ke liye phone ka ongoing call notification kholein.", "App peechhe karein")
        else -> CallHelp("Help during a call", "Call audio unavailable. You can check what the caller asked for.",
            "To return to the call, tap your phone’s ongoing call notification.", "Minimise CyberSentinel")
    }
