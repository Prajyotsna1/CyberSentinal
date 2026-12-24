package com.example.scamcallmonitor.ui

internal data class CheckStrings(
    val shared: String, val text: String, val qr: String, val link: String,
    val add: String, val confirm: String, val undo: String, val prompt: String,
    val unable: String, val unsupported: String, val duplicate: String, val interrupted: String,
    val danger: String, val caution: String, val hiddenCode: String, val pressuredCode: String, val pin: String, val pressure: String,
    val code: String, val screen: String, val money: String, val manipulation: String, val script: String
)

internal val AppStrings.check: CheckStrings
    get() = when (this) {
        AppStrings.HI -> hindi
        AppStrings.MR -> marathi
        AppStrings.HINGLISH -> hinglish
        else -> english
    }

private val english = CheckStrings(
    "Shared text", "Message", "QR image", "UPI link",
    "Add to this check", "Link items", "Undo link", "Do these belong to the same request?",
    "Unable to check", "Use one plain text message or choose a UPI QR image. A link alone isn’t enough.",
    "Check each payment separately.", "The file check was interrupted. Choose the file again in a new check.",
    "Danger", "Caution", "Code hidden",
    "Stop. Someone is pressuring you to reveal a private code. Keep it to yourself.",
    "Don’t enter your UPI PIN. You don’t need it to receive money.",
    "Stop. Someone is using pressure or a claim of authority to get you to act.",
    "Someone is asking for a private code. Keep it to yourself.",
    "Someone wants access to your screen. Decline the request.",
    "This message asks for money. Check with the recipient independently.",
    "Several pressure tactics appear together. Pause and verify the story.",
    "This resembles a common scam script. Verify it through a contact you trust."
)

private val hindi = CheckStrings(
    "साझा किया गया मैसेज", "मैसेज", "QR की तस्वीर", "UPI लिंक",
    "इसी जाँच में जोड़ें", "साथ जोड़ें", "जोड़ना रद्द करें", "क्या दोनों एक ही अनुरोध से जुड़े हैं?",
    "जाँच नहीं हो सकी", "एक सादा मैसेज या UPI QR की तस्वीर चुनें। सिर्फ़ लिंक काफ़ी नहीं है।",
    "हर भुगतान अलग जाँचें।", "जाँच बीच में रुक गई। नई जाँच में फ़ाइल फिर से चुनें।",
    "ख़तरा", "सावधान", "कोड छिपाया गया है",
    "रुकें। आप पर गुप्त कोड बताने का दबाव डाला जा रहा है। कोड अपने पास रखें।",
    "पैसे पाने के लिए UPI पिन की ज़रूरत नहीं है। पिन न डालें।",
    "रुकें। आप पर दबाव डालकर या अधिकारी बनकर कुछ करने को कहा जा रहा है।",
    "कोई आपका गुप्त कोड माँग रहा है। इसे अपने पास रखें।",
    "कोई आपकी स्क्रीन देखना चाहता है। मना करें।",
    "इस मैसेज में पैसे माँगे हैं। जिसे पैसे देने हैं, उससे अलग से पुष्टि करें।",
    "दबाव डालने के कई तरीके दिखे। रुकें और अलग से जाँच करें।",
    "यह धोखाधड़ी में इस्तेमाल होने वाली बातों जैसा है। किसी भरोसेमंद व्यक्ति से पुष्टि करें।"
)

private val marathi = CheckStrings(
    "शेअर केलेला संदेश", "संदेश", "QR चे चित्र", "UPI लिंक",
    "याच तपासणीत जोडा", "एकत्र जोडा", "जोडणी रद्द करा", "दोन्ही एकाच विनंतीशी संबंधित आहेत का?",
    "तपासता आले नाही", "एक साधा संदेश किंवा UPI QR चे चित्र निवडा. फक्त लिंक पुरेशी नाही.",
    "प्रत्येक देयक स्वतंत्रपणे तपासा.", "तपासणी थांबली. नवीन तपासणीत फाइल पुन्हा निवडा.",
    "धोका", "सावध राहा", "कोड लपवला आहे",
    "थांबा. गुप्त कोड सांगण्यासाठी तुमच्यावर दबाव आणला जात आहे. तो स्वतःकडेच ठेवा.",
    "पैसे मिळवण्यासाठी UPI पिनची गरज नाही. पिन टाकू नका.",
    "थांबा. तुमच्यावर दबाव टाकून किंवा अधिकारी असल्याचे सांगून कृती करायला सांगितले आहे.",
    "कोणीतरी तुमचा गुप्त कोड मागत आहे. तो स्वतःकडेच ठेवा.",
    "कोणाला तरी तुमची स्क्रीन पाहायची आहे. नकार द्या.",
    "या संदेशात पैसे मागितले आहेत. पैसे घेणाऱ्याशी स्वतंत्रपणे खात्री करा.",
    "दबाव आणण्याचे अनेक प्रकार दिसले. थांबा आणि स्वतंत्रपणे खात्री करा.",
    "हे फसवणुकीच्या परिचित पद्धतीसारखे दिसते. विश्वासू व्यक्तीकडे खात्री करा."
)

private val hinglish = CheckStrings(
    "Share kiya message", "Message", "QR ki photo", "UPI link",
    "Isi jaanch mein jodein", "Saath jodein", "Alag karein", "Kya dono ek hi request ke liye hain?",
    "Jaanch nahin ho paayi", "Ek saada message ya UPI QR ki photo chunein. Sirf link kaafi nahi hai.",
    "Har payment alag check karein.", "Jaanch ruk gayi. Nayi jaanch mein file phir se chunein.",
    "Khatra", "Saavdhaan", "Code chhupa hai",
    "Rukiye. Koi aap par code bataane ka dabaav daal raha hai. Code apne paas rakhein.",
    "Paise lene ke liye UPI PIN ki zaroorat nahi hai. PIN mat daaliye.",
    "Rukiye. Koi aap par dabaav daal kar ya afsar ban kar aapse kuch karwaana chahta hai.",
    "Koi aapka secret code maang raha hai. Ise kisi ko mat bataaiye.",
    "Koi aapki screen dekhna chahta hai. Mana kar dein.",
    "Is message mein paise maange gaye hain. Paise lene waale se alag se baat karein.",
    "Dabaav ke kai sanket mile. Ruk kar alag se jaanch karein.",
    "Yeh ek jaane-maane scam jaisa lagta hai. Kisi bharosemand insaan se jaanch karein."
)
