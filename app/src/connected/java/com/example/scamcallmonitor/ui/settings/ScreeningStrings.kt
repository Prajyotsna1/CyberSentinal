package com.example.scamcallmonitor.ui.settings

import com.example.scamcallmonitor.ui.AppStrings

internal class ScreeningStrings(private val language: AppStrings) {
    private fun text(en: String, hi: String, mr: String, mix: String) = when (language) {
        AppStrings.HI -> hi
        AppStrings.MR -> mr
        AppStrings.HINGLISH -> mix
        else -> en
    }

    val title = text("Call protection", "कॉल सुरक्षा", "कॉल संरक्षण", "Call protection")
    val incoming = text("Incoming screening", "आने वाली कॉल की जाँच", "येणाऱ्या कॉलची तपासणी", "Incoming call check")
    val active = text("Active", "चालू", "सक्रिय", "Chalu")
    val unavailable = text("Unavailable", "उपलब्ध नहीं", "उपलब्ध नाही", "Available nahin")
    val controls = text("Phone controls", "कॉल नियंत्रण", "कॉल नियंत्रण", "Call controls")
    val audio = text("Speech analysis", "बातचीत की जाँच", "संभाषण तपासणी", "Baatcheet ka check")
    val hangup = text("Automatic ending", "कॉल अपने आप काटना", "आपोआप कॉल संपवणे", "Auto hang-up")
    val boundary = text("Your phone app handles connected calls. CyberSentinel cannot hear or end them.",
        "चालू कॉल आपका फ़ोन ऐप संभालता है। CyberSentinel उसे सुन या काट नहीं सकता।",
        "चालू कॉल तुमचे फोन ॲप हाताळते. CyberSentinel तो ऐकू किंवा संपवू शकत नाही.",
        "Chalu call phone app sambhalta hai. CyberSentinel use sun ya kaat nahin sakta.")
    val disclosure = text("Android shares eligible incoming numbers for an on-device check. Contacts and hidden numbers may skip screening. Caller IDs can be faked. Incoming numbers aren’t saved by this app.",
        "Android कुछ आने वाले नंबर इसी फ़ोन पर जाँच के लिए देता है। संपर्क और छिपे नंबर छूट सकते हैं। नंबर नकली हो सकते हैं। ऐप आने वाले नंबर सहेजता नहीं है।",
        "Android काही येणारे नंबर याच फोनवर तपासण्यासाठी देते. संपर्क व लपवलेले नंबर वगळले जाऊ शकतात. नंबर बनावट असू शकतात. ॲप येणारे नंबर जतन करत नाही.",
        "Android kuch incoming numbers isi phone par check ke liye deta hai. Contacts aur hidden numbers chhoot sakte hain. Caller ID fake ho sakti hai. App incoming numbers save nahin karta.")
    val replace = text("Choosing Connected may replace your current caller ID and spam app. You can switch back in Android’s Default apps.",
        "Connected चुनने पर मौजूदा कॉलर आईडी और स्पैम ऐप बदल सकता है। Android के डिफ़ॉल्ट ऐप में वापस बदल सकते हैं।",
        "Connected निवडल्यास सध्याचे कॉलर आयडी आणि स्पॅम ॲप बदलू शकते. Android च्या डीफॉल्ट ॲपमध्ये परत बदला.",
        "Connected chunne se caller ID aur spam app badal sakta hai. Android ke Default apps mein wapas badal sakte hain.")
    val choose = text("Choose screening app", "कॉल जाँच ऐप चुनें", "कॉल तपासणी ॲप निवडा", "Screening app chunein")
    val enable = text("Enable screening", "जाँच चालू करें", "तपासणी सुरू करा", "Screening chalu karein")
    val stop = text("Turn off screening", "जाँच बंद करें", "तपासणी बंद करा", "Screening band karein")
    val denied = text("Screening is off. Manual checks still work.", "जाँच बंद है। आप खुद जाँच सकते हैं।",
        "तपासणी बंद आहे. तुम्ही स्वतः तपासू शकता.", "Screening band hai. Manual check kar sakte hain.")
    val automatic = text("Reject blocked numbers", "ब्लॉक किए नंबर अस्वीकार करें", "ब्लॉक केलेले नंबर नाकारा", "Blocked numbers reject karein")
    val confirm = text("Reject an exact match before the phone rings? Only numbers you mark Block are affected. When this is off, all calls pass through.",
        "फ़ोन बजने से पहले सिर्फ़ वही नंबर अस्वीकार करें जिन्हें आपने ब्लॉक किया है? बंद करने पर सभी कॉल आने दी जाएँगी।",
        "फोन वाजण्याआधी फक्त तुम्ही ब्लॉक केलेले तंतोतंत जुळणारे नंबर नाकारायचे? बंद असताना सर्व कॉल येऊ दिले जातील.",
        "Ring se pehle aapke Block list ka exact match reject karein? Band hone par sabhi calls aayengi.")
    val allPass = text("All calls pass through until you enable rejection.", "अस्वीकार करना चालू होने तक सभी कॉल आएँगी।",
        "नकार सुरू करेपर्यंत सर्व कॉल येऊ दिले जातील.", "Rejection chalu karne tak sab calls aayengi.")
    val rules = text("Number rules", "नंबर के नियम", "नंबरचे नियम", "Number rules")
    val storage = text("Only rules you enter are saved, encrypted on this device until you remove them or reset the app.",
        "सिर्फ़ आपके बनाए नियम इस फ़ोन पर एन्क्रिप्ट होकर रहते हैं। हटाने या ऐप रीसेट करने पर मिटते हैं।",
        "तुमचे नियम याच फोनवर सांकेतिक स्वरूपात राहतात. नियम हटवल्यास किंवा ॲप रीसेट केल्यास मिटतात.",
        "Sirf aapke rules is device par encrypted rehte hain. Remove ya app reset karne par mit jaate hain.")
    val add = text("Add number", "नंबर जोड़ें", "नंबर जोडा", "Number jodein")
    val number = text("Number with country code", "देश कोड सहित नंबर", "देश कोडसह नंबर", "Country code ke saath number")
    val allow = text("Allow", "आने दें", "येऊ द्या", "Allow")
    val block = text("Block", "ब्लॉक करें", "ब्लॉक करा", "Block")
    val invalid = text("Enter a valid number starting with + and the country code.", "पहले + और देश कोड लिखकर सही नंबर डालें।",
        "सुरुवातीला + आणि देश कोड लिहून वैध नंबर द्या.", "+ aur country code ke saath valid number daalein.")
    val duplicate = text("This number already has a rule. Edit that rule instead.", "इस नंबर का नियम पहले से है। उसे बदलें।",
        "या नंबरचा नियम आधीच आहे. तो बदला.", "Is number ka rule pehle se hai. Use badlein.")
    val failed = text("Couldn’t read or update the rules. Check again before relying on screening.",
        "नियम पढ़े या बदले नहीं जा सके। जाँच की स्थिति दोबारा देखें।", "नियम वाचता किंवा बदलता आले नाहीत. स्थिती पुन्हा तपासा.",
        "Rules padh ya badal nahin paaye. Screening status dobara dekhein.")
    val retry = text("Check again", "फिर जाँचें", "पुन्हा तपासा", "Phir check karein")
}
