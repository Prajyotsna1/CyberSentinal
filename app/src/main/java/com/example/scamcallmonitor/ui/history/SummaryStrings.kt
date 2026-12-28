package com.example.scamcallmonitor.ui.history

import com.example.scamcallmonitor.detection.check.Kind
import com.example.scamcallmonitor.detection.check.Source
import com.example.scamcallmonitor.history.Reading
import com.example.scamcallmonitor.ui.AppStrings
import com.example.scamcallmonitor.ui.check

internal class SummaryStrings(private val s: AppStrings) {
    private fun local(en: String, hi: String, mr: String, hinglish: String) = when (s) {
        AppStrings.HI -> hi
        AppStrings.MR -> mr
        AppStrings.HINGLISH -> hinglish
        else -> en
    }

    val preview = local("Preview redacted PDF", "छिपे विवरण वाला PDF देखें", "तपशील लपवलेला PDF पाहा", "Redacted PDF dekhein")
    val sharePdf = local("Share PDF", "PDF शेयर करें", "PDF शेअर करा", "PDF share karein")
    val shareFailure = local("Couldn’t share the PDF.", "PDF शेयर नहीं हुआ।", "PDF शेअर झाला नाही.", "PDF share nahi hua.")
    val expiry = local("Only the lines below will be shared. Access ends when you return or after 5 minutes. Recipients can keep copies.",
        "सिर्फ़ नीचे की पंक्तियाँ शेयर होंगी। आपके लौटने पर या 5 मिनट में ऐक्सेस बंद होगा। पाने वाला कॉपी रख सकता है।",
        "फक्त खालील ओळी शेअर होतील. तुम्ही परत आल्यावर किंवा ५ मिनिटांनी प्रवेश संपेल. प्राप्तकर्ता प्रत ठेवू शकतो.",
        "Sirf neeche ki lines share hongi. Wapas aane par ya 5 minute mein access band hoga. Doosre copy rakh sakte hain.")
    val review = local("Review summary", "सारांश जाँचें", "सारांश तपासा", "Summary dekhein")
    val title = local("Saved checks", "सहेजी गई जाँचें", "जतन केलेल्या तपासण्या", "Save ki hui jaanch")
    val all = local("All", "सभी", "सर्व", "Sabhi")
    val warnings = local("Warnings", "चेतावनियाँ", "इशारे", "Warnings")
    val payments = local("UPI payments", "UPI भुगतान", "UPI पेमेंट", "UPI payments")
    val compareLater = local(
        "Expecting more messages about this offer? Save the labels you want to compare later in Saved checks.",
        "इस प्रस्ताव के और मैसेज आ सकते हैं? बाद में तुलना के लिए चुने हुए संकेत सहेजें।",
        "या ऑफरचे आणखी संदेश येऊ शकतात का? नंतर तुलना करण्यासाठी निवडलेल्या खुणा जतन करा.",
        "Is offer ke aur messages aa sakte hain? Baad mein compare karne ke liye chune hue labels save karein.")
    val saved = local("Check saved", "जाँच सहेजी गई", "तपासणी जतन केली", "Check save ho gaya")
    val empty = local("No saved checks yet", "कोई जाँच नहीं सहेजी", "अजून तपासणी जतन केलेली नाही", "Abhi koi jaanch save nahin hai")
    val privacy = local("Only the details you select are saved. They stay encrypted on this device for 30 days.",
        "सिर्फ़ चुनी हुई जानकारी इस डिवाइस पर 30 दिन तक एन्क्रिप्ट होकर रहेगी।",
        "फक्त निवडलेली माहिती या डिव्हाइसवर ३० दिवस एन्क्रिप्ट करून ठेवली जाईल.",
        "Sirf chuni hui jaankaari is device par 30 din tak encrypted rahegi.")
    val preserve = local("Keep the original message, image and payment receipt separately. They won’t be saved here.",
        "मूल मैसेज, तस्वीर और रसीद अलग रखें। ये यहाँ नहीं सहेजे जाएँगे।",
        "मूळ संदेश, चित्र आणि पावती स्वतंत्र ठेवा. ते इथे जतन होणार नाहीत.",
        "Asli message, photo aur receipt alag rakhein. Ye yahaan save nahin honge.")
    val readings = local("What the app found", "ऐप को क्या मिला", "ॲपला काय दिसले", "App ko kya mila")
    val first = local("First cue", "पहला संकेत", "पहिला संकेत", "Pehla sanket")
    val yours = local("Your account of events", "आपने क्या बताया", "तुम्ही काय सांगितले", "Aapne kya bataya")
    val amount = local("I confirm the amount", "मैं रकम की पुष्टि करता हूँ", "मी रक्कम तपासली आहे", "Maine rakam check ki hai")
    val estimate = local("App assessment", "ऐप का आकलन", "ॲपचे मत", "App ka andaaza")
    val failed = local("Couldn’t access saved checks. Try again.", "सहेजी हुई जाँच नहीं खुली। फिर कोशिश करें।",
        "जतन केलेली तपासणी उघडली नाही. पुन्हा प्रयत्न करा.", "Jaanch nahin khuli. Phir koshish karein.")
    val retry = local("Retry", "फिर कोशिश करें", "पुन्हा प्रयत्न करा", "Phir koshish karein")
    val legacy = local("Older records · Unverified", "पुराने रिकॉर्ड · अपुष्ट", "जुन्या नोंदी · अपुष्ट", "Puraane record · Bina pushti")
    val imported = local("Saved from older records · Unverified", "पुराने रिकॉर्ड से सहेजा गया · अपुष्ट",
        "जुन्या नोंदींमधून जतन केले · अपुष्ट", "Puraane record se save kiya · Bina pushti")
    val reviewOlder = local("Review older records", "पुराने रिकॉर्ड जाँचें", "जुन्या नोंदी तपासा", "Puraane record dekhein")
    val importScope = local("Choose which dates and categories to keep for 30 days. The original records remain until you delete them separately.",
        "30 दिनों के लिए तारीख़ें और श्रेणियाँ चुनें। मूल रिकॉर्ड अलग से मिटाने तक बने रहेंगे।",
        "३० दिवस ठेवायच्या तारखा आणि प्रकार निवडा. मूळ नोंदी स्वतंत्रपणे हटवेपर्यंत तशाच राहतील.",
        "30 din ke liye tareekh aur category chunein. Asli record alag se hataane tak rahenge.")
    val removeOriginals = local("This removes all original older records, including unreadable data. The copies you saved here will remain.",
        "सभी पुराने मूल रिकॉर्ड और अपठनीय डेटा मिट जाएँगे। यहाँ सहेजी कॉपियाँ बनी रहेंगी।",
        "सर्व मूळ जुन्या नोंदी आणि न वाचता येणारा डेटा हटेल. इथे जतन केलेल्या प्रती राहतील.",
        "Saare puraane asli record aur jo data padha nahin gaya woh mit jaayega. Yahaan save ki hui copies rahengi.")
    val damaged = local("Some older data couldn’t be read. The original is unchanged.",
        "पुराना डेटा पूरा नहीं पढ़ सके। मूल डेटा नहीं बदला है।", "जुना डेटा पूर्ण वाचता आला नाही. मूळ डेटा बदललेला नाही.",
        "Kuch puraana data padh nahin paaye. Asli data badla nahin hai.")
    val removeOld = local("Delete all older records", "सभी पुराने रिकॉर्ड हटाएँ", "सर्व जुन्या नोंदी हटवा", "Saare puraane record hataayein")
    val rotate = local("A previous API key was removed. Revoke or rotate it with the provider.",
        "पुरानी API कुंजी हटा दी है। प्रदाता से इसे रद्द या बदलें।", "जुनी API की काढली. प्रदात्याकडे ती रद्द करा किंवा बदला.",
        "Puraani API key hata di hai. Provider ke paas use revoke ya rotate karein.")
    val confirmDelete = local("This permanently removes the selected data from this app. External copies stay unchanged.",
        "चुना हुआ डेटा इस ऐप से हमेशा के लिए हट जाएगा। बाहर की प्रतियाँ नहीं बदलेंगी।",
        "निवडलेला डेटा या ॲपमधून कायमचा हटेल. इतर प्रती बदलणार नाहीत.",
        "Chuna hua data is app se hamesha ke liye hatega. Baahar ki copies nahin badlengi.")

    fun origin(row: Reading) = when (row.source) {
        Source.IMPORTED -> local("Imported summary", "इंपोर्ट किया गया सारांश", "आयात केलेला सारांश", "Import ki gayi summary")
        Source.SHARED -> s.check.shared
        Source.QR -> s.check.qr
        Source.RECORDING -> com.example.scamcallmonitor.media.MediaStrings(s).run { if (row.audioGap) partialAudio else audioSource }
        Source.OCR -> com.example.scamcallmonitor.media.MediaStrings(s).source
        else -> if (row.kind == Kind.PAYMENT_REQUEST) s.check.link else s.check.text
    }

    fun label(kind: Kind): String = when (kind) {
        Kind.MESSAGE -> s.check.text
        Kind.PROTECTIVE -> local("Protective advice", "सुरक्षा सलाह", "सुरक्षेचा सल्ला", "Bachaav ki salaah")
        Kind.PAYMENT_REQUEST -> s.payment.title
        Kind.DISCLOSURE -> local("Reported action", "बताई गई कार्रवाई", "सांगितलेली कृती", "Bataaya hua kadam")
        Kind.REFUND -> local("Money offered", "पैसे मिलने की बात", "पैसे देण्याचे आश्वासन", "Paise milne ki baat")
        Kind.INVESTMENT_OFFER -> local("Investment pitch or first payout", "निवेश का प्रस्ताव या पहला भुगतान",
            "गुंतवणुकीची ऑफर किंवा पहिला मोबदला", "Investment offer ya pehla payout")
        Kind.RETURN_PROMISE -> local("Promised returns", "मुनाफ़े का वादा", "नफ्याचे आश्वासन", "Profit ka vaada")
        Kind.WITHDRAWAL -> local("Withdrawing money", "रकम निकालने की बात", "पैसे काढण्याचा उल्लेख", "Paise nikaalne ki baat")
        Kind.TASK_OFFER -> local("Task or commission offer", "टास्क या कमीशन का प्रस्ताव", "काम किंवा कमिशनची ऑफर", "Task ya commission ka offer")
        Kind.PRIZE_OFFER -> local("Prize offer", "इनाम का प्रस्ताव", "बक्षिसाचे आमिष", "Inaam ka offer")
        Kind.JOB_OR_LOAN -> local("Job or loan offer", "नौकरी या कर्ज का प्रस्ताव", "नोकरी किंवा कर्जाची ऑफर", "Job ya loan ka offer")
        Kind.SAFE_ACCOUNT -> local("Claim of a safe account", "सुरक्षित खाते का दावा", "सुरक्षित खात्याचा दावा", "Safe account ka daava")
        Kind.SCRIPT -> local("Common scam pattern", "धोखे का तरीका", "फसवणुकीची पद्धत", "Scam ka tareeka")
        Kind.CLAIMED_ROLE -> local("Claim of authority", "अधिकारी होने का दावा", "अधिकारी असल्याचा दावा", "Afsar hone ka daava")
        Kind.THREAT -> local("Threat", "धमकी", "धमकी", "Dhamki")
        Kind.BYPASS_WARNING -> local("Asked to ignore a warning", "चेतावनी अनदेखी करने को कहा",
            "इशाऱ्याकडे दुर्लक्ष करायला सांगितले", "Warning ignore karne ko kaha")
        Kind.URGENCY -> local("Time pressure", "जल्दी का दबाव", "घाईचा दबाव", "Jaldi ka dabaav")
        Kind.SECRECY -> local("Secrecy request", "गुप्त रखने को कहा", "गुप्त ठेवण्यास सांगितले", "Chhupane ko kaha")
        Kind.GIVE_CODE, Kind.GIVE_PIN -> local("Private code requested", "गुप्त कोड माँगा", "गुप्त कोड मागितला", "Code maanga")
        Kind.SEND_MONEY -> local("Money requested", "पैसे माँगे", "पैसे मागितले", "Paise maange")
        Kind.SHARE_SCREEN -> local("Screen access requested", "स्क्रीन का ऐक्सेस माँगा", "स्क्रीनचा प्रवेश मागितला", "Screen access maanga")
        Kind.PIN_FOR_RECEIPT -> local("PIN requested to receive money", "पैसे पाने के लिए पिन माँगा", "पैसे मिळवण्यासाठी पिन मागितला", "Paise lene ke liye PIN maanga")
    }
}
