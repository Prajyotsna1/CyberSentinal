package com.example.scamcallmonitor.ui.practice

import com.example.scamcallmonitor.detection.check.Detector
import com.example.scamcallmonitor.detection.check.EvidenceReader
import com.example.scamcallmonitor.detection.check.Source
import com.example.scamcallmonitor.ui.AppStrings

internal enum class Topic { DELIVERY, UPI, FAMILY, INVESTMENT, BANK, POLICE, TASKS, LOAN }

// Synthetic dialogue only. Neither the topic nor the answer key is passed to the detector.
internal data class Example(val message: String, val explanation: String) {
    fun assess() = Detector.evaluate(listOf(EvidenceReader.message(message, "example", Source.PRACTICE, 0)))
}

internal data class PracticePair(
    val topic: Topic, val title: String, val demand: Example, val ordinary: Example
)

internal val AppStrings.practicePairs: List<PracticePair>
    get() = when (this) {
        AppStrings.HI -> hindi
        AppStrings.MR -> marathi
        AppStrings.HINGLISH -> hinglish
        else -> english
    } + advancedPairs

private val english = listOf(
    PracticePair(Topic.DELIVERY, "Parcel delivery",
        Example("Your parcel is on hold. Pay a fee right now for delivery.",
            "The sender rushes you into paying an extra fee. Check delivery charges in your original order."),
        Example("Your parcel is on hold. Check the delivery date in your original order.",
            "This points to an order you already have. Open the shopping app yourself to check the date.")),
    PracticePair(Topic.UPI, "UPI refund",
        Example("Enter your UPI PIN to receive a refund.",
            "A PIN to receive money is the warning. Leave the payment screen and check your bank statement."),
        Example("Your refund was issued. Check your bank statement. Never share your UPI PIN.",
            "This asks you to keep the PIN private. Open your bank app yourself to check for the credit.")),
    PracticePair(Topic.FAMILY, "Family emergency",
        Example("It’s me, your cousin. Don’t tell anyone. Send money for the hospital.",
            "Secrecy makes it hard to check the story. Call your cousin on a number you already know before paying."),
        Example("It’s me, your cousin. I’m at the hospital. Call me on my usual number when you can.",
            "They suggest a familiar way to call back and ask for no money. Use the number you already know.")),
    PracticePair(Topic.INVESTMENT, "Investment withdrawal",
        Example("Your investment gains are ready. Pay a fee immediately to unlock the withdrawal.",
            "An urgent payment to release gains is a warning. Check with the firm through an independent channel."),
        Example("Your withdrawal is complete. You can review the fees in your monthly statement.",
            "The fees appear on a statement. Nobody is asking for a separate payment. Check your own records.")),
    PracticePair(Topic.BANK, "Bank account",
        Example("I’m calling from the bank. Your account will be blocked. Tell me your OTP.",
            "The caller uses a threat to get a private code. Hang up and use the number on your bank card."),
        Example("Your account statement is ready. Our bank will never ask you to share an OTP.",
            "The message warns against sharing a code. It does not prove who sent it. Check in your bank app.")),
    PracticePair(Topic.POLICE, "Police call",
        Example("I am a police officer. You are under digital arrest. Share your screen.",
            "The caller threatens arrest to get screen access. End the call and check with the police independently."),
        Example("Your complaint was recorded. You can ask for an update at the police station.",
            "This offers an in-person check without asking for access or payment. Find the station details yourself."))
)

private val hindi = listOf(
    PracticePair(Topic.DELIVERY, "पार्सल की डिलीवरी",
        Example("आपका पार्सल रुका है। डिलीवरी के लिए तुरंत पैसे भेजें।",
            "जल्दी पैसे भेजने का दबाव है। मूल ऑर्डर में डिलीवरी का शुल्क जाँचें।"),
        Example("आपका पार्सल रुका है। मूल ऑर्डर में डिलीवरी की तारीख देखें।",
            "पहले से किए गए ऑर्डर में तारीख देखने को कहा है। खरीदारी वाला ऐप खुद खोलें।")),
    PracticePair(Topic.UPI, "UPI से रिफंड",
        Example("रिफंड पाने के लिए अपना UPI पिन डालें।",
            "पैसे पाने के लिए पिन माँगना खतरे का संकेत है। भुगतान की स्क्रीन बंद करें और बैंक स्टेटमेंट देखें।"),
        Example("रिफंड भेज दिया है। बैंक स्टेटमेंट देखें। अपना UPI पिन किसी को न बताएँ।",
            "पिन गुप्त रखने की सलाह है। पैसे आए या नहीं, बैंक का ऐप खुद खोलकर जाँचें।")),
    PracticePair(Topic.FAMILY, "परिवार में आपात स्थिति",
        Example("मैं तुम्हारा भाई हूँ। किसी को मत बताना। अस्पताल के लिए पैसे भेजो।",
            "बात छिपाने से जाँच करना मुश्किल होता है। पैसे भेजने से पहले भाई के पुराने नंबर पर कॉल करें।"),
        Example("मैं तुम्हारा भाई हूँ। अस्पताल में हूँ। समय मिले तो मेरे पुराने नंबर पर कॉल करना।",
            "पहले से जाने हुए नंबर पर कॉल करने को कहा है। पैसे नहीं माँगे हैं। अपने पास वाला नंबर इस्तेमाल करें।")),
    PracticePair(Topic.INVESTMENT, "निवेश से पैसे निकालना",
        Example("निवेश पर मुनाफ़ा हुआ है। उसे निकालने की फ़ीस के लिए तुरंत पैसे भेजें।",
            "मुनाफ़ा पाने के लिए तुरंत शुल्क माँगा है। कंपनी का संपर्क खुद ढूँढकर जाँचें।"),
        Example("निवेश के पैसे निकल गए हैं। शुल्क का विवरण मासिक स्टेटमेंट में देखें।",
            "शुल्क का हिसाब दिया है। अलग से पैसे नहीं माँगे हैं। अपने रिकॉर्ड से मिलाएँ।")),
    PracticePair(Topic.BANK, "बैंक खाता",
        Example("मैं बैंक से बोल रहा हूँ। खाता बंद हो जाएगा। ओटीपी बताइए।",
            "खाता बंद करने की धमकी देकर कोड माँगा है। फ़ोन काटें और बैंक कार्ड पर छपे नंबर पर कॉल करें।"),
        Example("खाते का स्टेटमेंट तैयार है। बैंक कभी आपसे ओटीपी नहीं माँगेगा।",
            "कोड गुप्त रखने की सलाह है। इससे भेजने वाले की पहचान साबित नहीं होती। बैंक ऐप में जाँचें।")),
    PracticePair(Topic.POLICE, "पुलिस का फ़ोन",
        Example("मैं पुलिस अधिकारी हूँ। आपको डिजिटल अरेस्ट किया गया है। स्क्रीन शेयर करें।",
            "गिरफ़्तारी की धमकी देकर स्क्रीन देखना चाहते हैं। कॉल काटें और पुलिस से खुद संपर्क करें।"),
        Example("आपकी शिकायत दर्ज हुई है। जानकारी के लिए थाने में पूछ सकते हैं।",
            "थाने में पूछने का विकल्प है। पैसे या स्क्रीन नहीं माँगे हैं। थाने का पता खुद जाँचें।"))
)

private val marathi = listOf(
    PracticePair(Topic.DELIVERY, "पार्सलची डिलिव्हरी",
        Example("तुमचे पार्सल थांबले आहे. डिलिव्हरीसाठी लगेच पैसे पाठवा.",
            "पैसे पाठवण्याची घाई करत आहेत. मूळ ऑर्डरमधील डिलिव्हरी शुल्क तपासा."),
        Example("तुमचे पार्सल थांबले आहे. मूळ ऑर्डरमध्ये डिलिव्हरीची तारीख पाहा.",
            "आधीच्या ऑर्डरमध्ये तारीख पाहायला सांगितले आहे. खरेदीचे ॲप स्वतः उघडा.")),
    PracticePair(Topic.UPI, "UPI परतावा",
        Example("परतावा मिळवण्यासाठी तुमचा UPI पिन टाका.",
            "पैसे मिळवण्यासाठी पिन मागणे हा धोक्याचा संकेत आहे. पेमेंटची स्क्रीन बंद करा आणि बँक स्टेटमेंट तपासा."),
        Example("परतावा पाठवला आहे. बँक स्टेटमेंट तपासा. तुमचा UPI पिन कोणालाही सांगू नका.",
            "पिन गुप्त ठेवण्याचा सल्ला आहे. पैसे आले का ते बँकेचे ॲप स्वतः उघडून पाहा.")),
    PracticePair(Topic.FAMILY, "कुटुंबातील आणीबाणी",
        Example("मी तुझा भाऊ बोलतोय. कोणालाही सांगू नका. दवाखान्यासाठी पैसे पाठवा.",
            "गोष्ट लपवल्याने खात्री करणे कठीण होते. पैसे पाठवण्याआधी भावाच्या नेहमीच्या नंबरवर फोन करा."),
        Example("मी तुझा भाऊ बोलतोय. दवाखान्यात आहे. वेळ मिळाला की माझ्या नेहमीच्या नंबरवर फोन कर.",
            "ओळखीच्या नंबरवर फोन करायला सांगितले आहे. पैसे मागितलेले नाहीत. तुमच्याकडचा नंबर वापरा.")),
    PracticePair(Topic.INVESTMENT, "गुंतवणुकीतून पैसे काढणे",
        Example("गुंतवणुकीत नफा झाला आहे. नफा काढण्याचे शुल्क भरा. लगेच पैसे पाठवा.",
            "नफा देण्याआधी शुल्क भरण्याची घाई करत आहेत. कंपनीचा संपर्क स्वतः शोधून खात्री करा."),
        Example("गुंतवणुकीचे पैसे काढले आहेत. शुल्काचा तपशील मासिक स्टेटमेंटमध्ये पाहा.",
            "शुल्काचा हिशेब दिला आहे. वेगळे पैसे मागितलेले नाहीत. तुमच्या नोंदी तपासा.")),
    PracticePair(Topic.BANK, "बँक खाते",
        Example("मी बँकेतून बोलतोय. खाते बंद होईल. ओटीपी सांगा.",
            "खाते बंद करण्याची धमकी देऊन कोड मागितला आहे. फोन ठेवा आणि बँक कार्डवरील नंबरवर फोन करा."),
        Example("खात्याचे स्टेटमेंट तयार आहे. बँक कधीही ओटीपी मागत नाही.",
            "कोड गुप्त ठेवण्याचा सल्ला आहे. यावरून पाठवणाऱ्याची ओळख ठरत नाही. बँकेच्या ॲपमध्ये तपासा.")),
    PracticePair(Topic.POLICE, "पोलिसांचा फोन",
        Example("मी पोलीस अधिकारी बोलतोय. तुम्हाला डिजिटल अटक झाली आहे. स्क्रीन शेअर करा.",
            "अटकेची धमकी देऊन स्क्रीन पाहू इच्छितात. फोन ठेवा आणि पोलिसांशी स्वतः संपर्क साधा."),
        Example("तुमची तक्रार नोंदवली आहे. अधिक माहितीसाठी पोलीस ठाण्यात चौकशी करू शकता.",
            "प्रत्यक्ष चौकशीचा पर्याय आहे. पैसे किंवा स्क्रीनचा ताबा मागितलेला नाही. ठाण्याचा पत्ता स्वतः तपासा."))
)

private val hinglish = listOf(
    PracticePair(Topic.DELIVERY, "Parcel delivery",
        Example("Aapka parcel ruka hai. Delivery ke liye abhi paise bhejo.",
            "Paise bhejne ki jaldi kar rahe hain. Original order mein delivery charge check karein."),
        Example("Aapka parcel ruka hai. Original order mein delivery date dekhein.",
            "Pehle se diye order mein date dekhne ko kaha hai. Shopping app khud kholein.")),
    PracticePair(Topic.UPI, "UPI refund",
        Example("Refund ke liye apna UPI PIN daalo.",
            "Paise lene ke liye PIN maangna khatre ka sanket hai. Payment screen band karke bank statement dekhein."),
        Example("Refund bhej diya hai. Bank statement dekhein. Apna UPI PIN kisi ko mat batana.",
            "PIN private rakhne ki salaah hai. Paise aaye ya nahi, bank app khud kholkar dekhein.")),
    PracticePair(Topic.FAMILY, "Family emergency",
        Example("Main tumhara bhai hoon. Kisi ko mat batana. Hospital ke liye paise bhejo.",
            "Baat chhupaane se check karna mushkil hai. Paise bhejne se pehle bhai ke puraane number par call karein."),
        Example("Main tumhara bhai hoon. Hospital mein hoon. Time mile toh mere usual number par call karna.",
            "Jaane hue number par call karne ko kaha hai. Paise nahi maange. Apne paas waala number use karein.")),
    PracticePair(Topic.INVESTMENT, "Investment se paise nikaalna",
        Example("Investment par profit hua hai. Profit nikaalne ke liye fee ke liye turant paise bhejo.",
            "Profit dene se pehle fee ke liye pressure hai. Company ka contact khud dhoondhkar check karein."),
        Example("Withdrawal ho gaya hai. Fees ki details monthly statement mein dekhein.",
            "Fees ka hisaab diya hai. Alag se paise nahi maange. Apne records se milaayein.")),
    PracticePair(Topic.BANK, "Bank account",
        Example("Main bank se bol raha hoon. Khata band ho jaayega. OTP batao.",
            "Account band karne ki dhamki dekar code maanga hai. Call kaatkar bank card ke number par call karein."),
        Example("Account statement ready hai. Bank kabhi OTP nahi maangta.",
            "Code private rakhne ki salaah hai. Isse sender ki pehchaan confirm nahi hoti. Bank app mein check karein.")),
    PracticePair(Topic.POLICE, "Police ki call",
        Example("Main police officer hoon. Aap digital arrest mein hain. Screen share karo.",
            "Arrest ki dhamki dekar screen dekhna chahte hain. Call kaatkar police se khud contact karein."),
        Example("Aapki complaint register ho gayi hai. Update ke liye police station mein pooch sakte hain.",
            "Station mein poochne ka option hai. Paise ya screen access nahi maanga. Pata khud check karein."))
)
