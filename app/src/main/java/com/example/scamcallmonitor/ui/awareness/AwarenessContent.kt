/*
 * CyberSentinel: scam-awareness content for the Tips tab (English / Hindi / Marathi / Roman Hinglish).
 *
 * Kept as data, separate from the screen, so the team can review or extend the advice without
 * touching layout code. Categories match the classifier and Call logs (same colours and names),
 * including the labelling rule that the FedEx "illegal parcel" call is the start of digital arrest.
 */

package com.example.scamcallmonitor.ui.awareness

import com.example.scamcallmonitor.alerts.AlertLanguage
import com.example.scamcallmonitor.history.IncidentCategory

data class ScamGuide(
    val category: IncidentCategory,
    val title: String,
    val howItWorks: String,
    val signs: List<String>,
    val whatToDo: String
)

object AwarenessContent {

    fun rules(lang: AlertLanguage): List<String> = when (lang) {
        AlertLanguage.HINGLISH -> listOf(
            "OTP, PIN, CVV ya password kisi ko na bataayein, bank ke naam par call karne waale ko bhi nahi.",
            "Video call par arrest ki dhamki mile to call kaat dein.",
            "Inaam ya refund lene ke liye pehle paise bhejne ko kahein to ruk jaayein.",
            "Caller ke kehne par koi app install ya screen share na karein.",
            "Shaq ho to call kaat dein. Apne card par likhe number par khud call karein."
        )
        AlertLanguage.ENGLISH -> listOf(
            "Never share an OTP, PIN, CVV or password — not even with \"bank staff\".",
            "Police, CBI or customs never arrest anyone on a phone or video call.",
            "You never have to pay to receive money, a prize, a loan or a job.",
            "Never install AnyDesk, TeamViewer or any app a caller asks you to.",
            "Unsure? Hang up and call back on the official number from the website or your card."
        )
        AlertLanguage.HINDI -> listOf(
            "OTP, PIN, CVV या पासवर्ड कभी किसी को न बताएँ — \"बैंक कर्मचारी\" को भी नहीं।",
            "पुलिस, CBI या कस्टम कभी फ़ोन या वीडियो कॉल पर गिरफ्तार नहीं करते।",
            "पैसा, इनाम, लोन या नौकरी पाने के लिए कभी पैसे नहीं देने पड़ते।",
            "कॉल करने वाले के कहने पर AnyDesk, TeamViewer या कोई भी ऐप इंस्टॉल न करें।",
            "शक हो तो फ़ोन काटें और वेबसाइट या कार्ड पर लिखे आधिकारिक नंबर पर खुद कॉल करें।"
        )
        AlertLanguage.MARATHI -> listOf(
            "OTP, PIN, CVV किंवा पासवर्ड कधीही कोणालाही सांगू नका — \"बँक कर्मचाऱ्यालाही\" नाही.",
            "पोलीस, CBI किंवा कस्टम कधीही फोन किंवा व्हिडिओ कॉलवर अटक करत नाहीत.",
            "पैसे, बक्षीस, कर्ज किंवा नोकरी मिळवण्यासाठी कधीही पैसे भरावे लागत नाहीत.",
            "कॉल करणाऱ्याच्या सांगण्यावरून AnyDesk, TeamViewer किंवा कोणतेही ॲप इंस्टॉल करू नका.",
            "शंका असल्यास फोन कट करा आणि वेबसाइट किंवा कार्डवरील अधिकृत नंबरवर स्वतः कॉल करा."
        )
    }

    fun guides(lang: AlertLanguage): List<ScamGuide> = when (lang) {
        AlertLanguage.HINGLISH -> listOf(
            ScamGuide(
                IncidentCategory.FAKE_POLICE, "Nakli police aur digital arrest",
                "Koi kehta hai ki aapke naam ke parcel mein gairkaanooni saamaan hai. Phir police ke naam par daraakar paise maangta hai.",
                listOf("Arrest ki dhamki", "Video call par rehne aur baat chhupaane ka dabaav", "Paise doosre account mein bhejne ki maang"),
                "Call kaat dein. Paise na bhejein. Paise chale gaye hain to turant 1930 par call karein aur bank ko bataayein."
            ),
            ScamGuide(
                IncidentCategory.COURIER, "Parcel ke naam par dhokha",
                "Caller kehta hai ki delivery ruk gayi hai. Woh link par address bharne ya chhoti fee dene ko kehta hai.",
                listOf("Phone par OTP ya PIN maangna", "Dobara delivery ke liye payment link", "Aisa parcel jo aapne mangaaya hi nahi"),
                "Caller ko code na bataayein. Shopping app khud kholkar apna order dekhein."
            ),
            ScamGuide(
                IncidentCategory.BANK_KYC, "KYC aur account band hone ki dhamki",
                "Bank ke naam par koi kehta hai ki KYC poori nahi hai. Woh OTP maangta hai ya app install karwaata hai.",
                listOf("Aaj hi account band karne ki dhamki", "OTP, CVV ya PIN ki maang", "KYC ke liye anjaan link"),
                "Call kaat dein. KYC ke liye apne bank ki app khud kholein ya branch jaayein."
            ),
            ScamGuide(
                IncidentCategory.LOAN_LOTTERY, "Lottery, loan ya refund ka laalach",
                "Paise dene ka vaada karke pehle tax, fee ya UPI PIN maanga jaata hai.",
                listOf("Bina apply kiye loan ya inaam", "Pehle fee dene ka dabaav", "Paise lene ke liye PIN daalne ko kehna"),
                "Paise lene ke liye UPI PIN ki zaroorat nahi hai. Payment screen band karein."
            ),
            ScamGuide(
                IncidentCategory.JOB_TASK, "Nakli naukri aur online task",
                "Video like karne ke thode paise milte hain. Phir agle task ke liye badi rakam jama karne ko kehte hain.",
                listOf("Bina maange job offer", "Rating dene ke paise", "Agla task kholne ke liye deposit"),
                "Paise jama na karein. Group chhod dein aur company se seedhe jaanch karein."
            ),
            ScamGuide(
                IncidentCategory.INVESTMENT, "Trading mein pakke munaafe ka vaada",
                "Nakli app mein bada munaafa dikhta hai. Paise nikaalne ke liye alag se tax ya fee maangi jaati hai.",
                listOf("Pakka munaafa", "Chat mein bheji trading app", "Paise nikaalne se pehle aur payment"),
                "Ruk jaayein. Broker ka registration SEBI se alag se check karein."
            ),
            ScamGuide(
                IncidentCategory.OTP_DURING_CALL, "Call ke dauraan OTP aana",
                "Caller aapke account mein login ki koshish karke OTP bhijwa sakta hai. Phir woh aapse code padhne ko kehta hai.",
                listOf("Bina maange OTP", "Verification ya cancellation ka bahaana", "Jaldi code bataane ka dabaav"),
                "Code na bataayein. Call kaatkar apni app mein activity dekhein. CyberSentinel aapke SMS nahi padhta."
            )
        )
        AlertLanguage.ENGLISH -> listOf(
            ScamGuide(
                IncidentCategory.FAKE_POLICE, "Fake police / digital arrest",
                "Starts as a FedEx or courier message about a parcel with drugs or fake passports in your name. Then a fake police, CBI or customs officer threatens arrest and asks for money to \"clear your name\".",
                listOf("A parcel with illegal items in your name", "Told to stay on a video call and tell no one", "Asked to move money to a \"safe\" or \"RBI\" account"),
                "Hang up. Don’t transfer money. If you lost money, dial 1930 and contact your bank immediately."
            ),
            ScamGuide(
                IncidentCategory.COURIER, "Courier / delivery scam",
                "A \"delivery agent\" says your parcel is stuck and asks for a small fee, your address through a link, or the code sent to your phone.",
                listOf("Asks for the OTP or PIN \"to confirm delivery\"", "A small redelivery fee through a link", "You weren't expecting a parcel"),
                "Never share a code for a delivery. Track parcels only in the courier's own app or website."
            ),
            ScamGuide(
                IncidentCategory.BANK_KYC, "Bank KYC / account block",
                "A caller posing as your bank says your KYC has expired or your card is blocked, then asks for the OTP or CVV, or asks you to install an app to \"fix\" it.",
                listOf("Your account will be \"blocked today\"", "Asks for OTP, CVV, PIN or card number", "Sends a link or app to update KYC"),
                "Banks never ask for these on a call. Update KYC only at the branch or in the official app."
            ),
            ScamGuide(
                IncidentCategory.LOAN_LOTTERY, "Lottery, loan & refund bait",
                "You \"won\" KBC or a lucky draw, have a pre-approved loan, or a refund is waiting — but first you must pay a fee or tax, or enter your UPI PIN.",
                listOf("A prize or loan you never applied for", "Pay a fee, GST or \"clearance\" charge first", "Enter your UPI PIN to \"receive\" money"),
                "You never pay or enter a PIN to receive money. Ignore and block."
            ),
            ScamGuide(
                IncidentCategory.JOB_TASK, "Fake job / online tasks",
                "Easy money for liking videos or rating hotels. Small payouts build trust, then \"prepaid tasks\" need bigger and bigger deposits that you can never withdraw.",
                listOf("An unsolicited WhatsApp or Telegram job offer", "Paid for likes, reviews or ratings", "A deposit to unlock the next task"),
                "Real employers never ask you to pay. Leave the group and report it."
            ),
            ScamGuide(
                IncidentCategory.INVESTMENT, "Investment / trading scam",
                "A \"VIP\" stock or crypto group promises guaranteed returns. A fake app shows big profits, but withdrawing needs a \"tax\" or \"service fee\" — and the money is gone.",
                listOf("Guaranteed or very high monthly returns", "A trading app sent on WhatsApp, not from the Play Store", "A fee before you can withdraw"),
                "No real investment is guaranteed. Use only SEBI-registered brokers."
            ),
            ScamGuide(
                IncidentCategory.OTP_DURING_CALL, "An OTP arrives during a call",
                "While talking to you, the scammer triggers a real OTP from your bank, UPI or WhatsApp, then asks you to read it out. That code lets them into your account.",
                listOf("An OTP SMS arrives while a stranger is on the line", "The code is for \"verification\" or \"cancellation\"", "Pressure to read it out quickly"),
                "Never read out a code during a call. Hang up and check the account in your own app. CyberSentinel does not read your SMS."
            )
        )
        AlertLanguage.HINDI -> listOf(
            ScamGuide(
                IncidentCategory.FAKE_POLICE, "नकली पुलिस / डिजिटल अरेस्ट",
                "FedEx या कूरियर संदेश से शुरू होता है कि आपके नाम के पार्सल में ड्रग्स या नकली पासपोर्ट हैं। फिर नकली पुलिस, CBI या कस्टम अधिकारी गिरफ्तारी की धमकी देकर \"नाम साफ़ करने\" के पैसे माँगते हैं।",
                listOf("आपके नाम के पार्सल में गैरकानूनी सामान", "वीडियो कॉल पर बने रहने और किसी को न बताने को कहना", "\"सुरक्षित\" या \"RBI\" खाते में पैसे भेजने को कहना"),
                "फ़ोन काटें। पैसे न भेजें। पैसे गए हैं तो तुरंत 1930 पर कॉल करें और बैंक को बताएँ।"
            ),
            ScamGuide(
                IncidentCategory.COURIER, "कूरियर / डिलीवरी धोखा",
                "एक \"डिलीवरी एजेंट\" कहता है कि आपका पार्सल अटका है और छोटी फीस, लिंक से पता, या फ़ोन पर आया कोड माँगता है।",
                listOf("\"डिलीवरी पक्की करने\" के लिए OTP या PIN माँगना", "लिंक से छोटी डिलीवरी फीस", "आपने कोई पार्सल मँगाया ही नहीं"),
                "डिलीवरी के लिए कभी कोड न बताएँ। पार्सल केवल कूरियर के अपने ऐप या वेबसाइट पर ट्रैक करें।"
            ),
            ScamGuide(
                IncidentCategory.BANK_KYC, "बैंक KYC / खाता बंद",
                "बैंक बनकर कोई कहता है कि आपका KYC खत्म हो गया है या कार्ड बंद है, फिर OTP या CVV माँगता है, या \"ठीक करने\" के लिए ऐप डलवाता है।",
                listOf("खाता \"आज ही बंद\" हो जाएगा", "OTP, CVV, PIN या कार्ड नंबर माँगना", "KYC के लिए लिंक या ऐप भेजना"),
                "बैंक कॉल पर ये कभी नहीं माँगता। KYC केवल शाखा में या आधिकारिक ऐप में करें।"
            ),
            ScamGuide(
                IncidentCategory.LOAN_LOTTERY, "लॉटरी, लोन और रिफंड का लालच",
                "आपने KBC या लकी ड्रॉ \"जीता\" है, लोन पहले से मंज़ूर है, या रिफंड आने वाला है — पर पहले फीस या टैक्स भरना होगा, या UPI PIN डालना होगा।",
                listOf("ऐसा इनाम या लोन जिसके लिए आवेदन ही नहीं किया", "पहले फीस, GST या \"क्लीयरेंस\" शुल्क", "पैसे \"पाने\" के लिए UPI PIN डालना"),
                "पैसे पाने के लिए कभी पैसे नहीं देने पड़ते, न PIN डालना होता है। अनदेखा करें और ब्लॉक करें।"
            ),
            ScamGuide(
                IncidentCategory.JOB_TASK, "नकली नौकरी / ऑनलाइन टास्क",
                "वीडियो लाइक करने या होटल रेटिंग पर आसान कमाई। पहले छोटी रकम देकर भरोसा जीतते हैं, फिर \"प्रीपेड टास्क\" में बढ़ती रकम जमा करवाते हैं जो कभी वापस नहीं मिलती।",
                listOf("बिना माँगे WhatsApp या Telegram पर नौकरी का ऑफ़र", "लाइक, रिव्यू या रेटिंग के पैसे", "अगला टास्क खोलने के लिए जमा राशि"),
                "असली नौकरी देने वाला कभी पैसे नहीं माँगता। ग्रुप छोड़ें और शिकायत करें।"
            ),
            ScamGuide(
                IncidentCategory.INVESTMENT, "निवेश / ट्रेडिंग धोखा",
                "\"VIP\" शेयर या क्रिप्टो ग्रुप पक्के मुनाफ़े का वादा करता है। नकली ऐप बड़ा मुनाफ़ा दिखाता है, पर निकालने के लिए \"टैक्स\" या \"सर्विस फीस\" माँगी जाती है — और पैसा डूब जाता है।",
                listOf("पक्का या बहुत ज़्यादा मासिक मुनाफ़ा", "ट्रेडिंग ऐप Play Store से नहीं, WhatsApp पर भेजा गया", "पैसे निकालने से पहले फीस"),
                "कोई भी असली निवेश पक्का नहीं होता। केवल SEBI-पंजीकृत ब्रोकर इस्तेमाल करें।"
            ),
            ScamGuide(
                IncidentCategory.OTP_DURING_CALL, "कॉल के दौरान OTP आना",
                "धोखेबाज़ आपसे बात करते हुए आपके बैंक, UPI या WhatsApp से असली OTP भिजवाता है, फिर उसे पढ़कर सुनाने को कहता है। उसी कोड से वह आपके खाते में घुस जाता है।",
                listOf("किसी अनजान से बात करते समय OTP SMS आना", "कोड \"वेरिफिकेशन\" या \"कैंसिल\" करने के लिए बताया जाना", "जल्दी पढ़कर बताने का दबाव"),
                "कॉल पर कभी कोड न पढ़ें। फ़ोन काटें और अपने ऐप में खाते की गतिविधि देखें। CyberSentinel आपके SMS नहीं पढ़ता।"
            )
        )
        AlertLanguage.MARATHI -> listOf(
            ScamGuide(
                IncidentCategory.FAKE_POLICE, "बनावट पोलीस / डिजिटल अरेस्ट",
                "FedEx किंवा कुरिअरच्या संदेशाने सुरू होते की तुमच्या नावाच्या पार्सलमध्ये ड्रग्स किंवा बनावट पासपोर्ट आहेत. मग बनावट पोलीस, CBI किंवा कस्टम अधिकारी अटकेची धमकी देऊन \"नाव साफ करण्यासाठी\" पैसे मागतात.",
                listOf("तुमच्या नावाच्या पार्सलमध्ये बेकायदेशीर वस्तू", "व्हिडिओ कॉलवर राहण्यास आणि कोणालाही न सांगण्यास सांगणे", "\"सुरक्षित\" किंवा \"RBI\" खात्यात पैसे पाठवण्यास सांगणे"),
                "फोन कट करा. पैसे पाठवू नका. पैसे गेले असतील तर लगेच 1930 वर फोन करा आणि बँकेला कळवा."
            ),
            ScamGuide(
                IncidentCategory.COURIER, "कुरिअर / डिलिव्हरी फसवणूक",
                "एक \"डिलिव्हरी एजंट\" सांगतो की तुमचे पार्सल अडकले आहे आणि छोटी फी, लिंकवरून पत्ता किंवा फोनवर आलेला कोड मागतो.",
                listOf("\"डिलिव्हरी पक्की करण्यासाठी\" OTP किंवा PIN मागणे", "लिंकवरून छोटी डिलिव्हरी फी", "तुम्ही कोणतेही पार्सल मागवलेले नाही"),
                "डिलिव्हरीसाठी कधीही कोड सांगू नका. पार्सल फक्त कुरिअरच्या स्वतःच्या ॲप किंवा वेबसाइटवर ट्रॅक करा."
            ),
            ScamGuide(
                IncidentCategory.BANK_KYC, "बँक KYC / खाते बंद",
                "बँकेचा कर्मचारी असल्याचे भासवून कोणी सांगतो की तुमचे KYC संपले आहे किंवा कार्ड बंद आहे, मग OTP किंवा CVV मागतो, किंवा \"दुरुस्तीसाठी\" ॲप टाकायला लावतो.",
                listOf("खाते \"आजच बंद\" होईल", "OTP, CVV, PIN किंवा कार्ड नंबर मागणे", "KYC साठी लिंक किंवा ॲप पाठवणे"),
                "बँक कॉलवर हे कधीच मागत नाही. KYC फक्त शाखेत किंवा अधिकृत ॲपमध्ये करा."
            ),
            ScamGuide(
                IncidentCategory.LOAN_LOTTERY, "लॉटरी, कर्ज आणि रिफंडचे आमिष",
                "तुम्ही KBC किंवा लकी ड्रॉ \"जिंकला\" आहे, कर्ज आधीच मंजूर आहे किंवा रिफंड येणार आहे — पण आधी फी किंवा कर भरावा लागेल, किंवा UPI PIN टाकावा लागेल.",
                listOf("ज्यासाठी अर्जच केला नाही असे बक्षीस किंवा कर्ज", "आधी फी, GST किंवा \"क्लिअरन्स\" शुल्क", "पैसे \"मिळवण्यासाठी\" UPI PIN टाकणे"),
                "पैसे मिळवण्यासाठी कधीही पैसे भरावे लागत नाहीत किंवा PIN टाकावा लागत नाही. दुर्लक्ष करा आणि ब्लॉक करा."
            ),
            ScamGuide(
                IncidentCategory.JOB_TASK, "बनावट नोकरी / ऑनलाइन टास्क",
                "व्हिडिओ लाईक करणे किंवा हॉटेल रेटिंगसाठी सोपी कमाई. आधी छोटी रक्कम देऊन विश्वास जिंकतात, मग \"प्रीपेड टास्क\"मध्ये वाढती रक्कम भरायला लावतात जी कधीच परत मिळत नाही.",
                listOf("न मागता WhatsApp किंवा Telegram वर नोकरीची ऑफर", "लाईक, रिव्ह्यू किंवा रेटिंगसाठी पैसे", "पुढचा टास्क उघडण्यासाठी डिपॉझिट"),
                "खरा नियोक्ता कधीही पैसे मागत नाही. ग्रुप सोडा आणि तक्रार करा."
            ),
            ScamGuide(
                IncidentCategory.INVESTMENT, "गुंतवणूक / ट्रेडिंग फसवणूक",
                "\"VIP\" शेअर किंवा क्रिप्टो ग्रुप खात्रीशीर नफ्याचे वचन देतो. बनावट ॲप मोठा नफा दाखवते, पण पैसे काढण्यासाठी \"कर\" किंवा \"सर्व्हिस फी\" मागतात — आणि पैसे बुडतात.",
                listOf("खात्रीशीर किंवा खूप जास्त मासिक नफा", "ट्रेडिंग ॲप Play Store ऐवजी WhatsApp वर पाठवले", "पैसे काढण्यापूर्वी फी"),
                "कोणतीही खरी गुंतवणूक खात्रीशीर नसते. फक्त SEBI-नोंदणीकृत ब्रोकर वापरा."
            ),
            ScamGuide(
                IncidentCategory.OTP_DURING_CALL, "कॉलदरम्यान OTP येणे",
                "फसवणूक करणारा तुमच्याशी बोलताना तुमच्या बँक, UPI किंवा WhatsApp वरून खरा OTP पाठवायला लावतो, मग तो वाचून दाखवायला सांगतो. त्याच कोडने तो तुमच्या खात्यात शिरतो.",
                listOf("अनोळखी व्यक्तीशी बोलताना OTP SMS येणे", "कोड \"व्हेरिफिकेशन\" किंवा \"रद्द\" करण्यासाठी असल्याचे सांगणे", "पटकन वाचून सांगण्याचा दबाव"),
                "कॉलवर कधीही कोड वाचू नका. फोन ठेवा आणि स्वतःच्या ॲपमध्ये खात्याचे व्यवहार तपासा. CyberSentinel तुमचे SMS वाचत नाही."
            )
        )
    }
}
