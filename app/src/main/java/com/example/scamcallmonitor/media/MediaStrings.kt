package com.example.scamcallmonitor.media

import com.example.scamcallmonitor.ui.AppStrings

internal class MediaStrings(private val s: AppStrings) {
    private fun local(en: String, hi: String, mr: String, hinglish: String) = when (s) {
        AppStrings.HI -> hi
        AppStrings.MR -> mr
        AppStrings.HINGLISH -> hinglish
        else -> en
    }

    val title = local("Screenshot text", "स्क्रीनशॉट का टेक्स्ट", "स्क्रीनशॉटमधील मजकूर", "Screenshot ka text")
    val audioTitle = local("Audio file", "ऑडियो फ़ाइल", "ऑडिओ फाइल", "Audio file")
    val audioPick = local("Check an audio file", "ऑडियो जाँचें", "ऑडिओ तपासा", "Audio check karein")
    val audioSource = local("Reviewed audio", "जाँचा गया ऑडियो", "तपासलेला ऑडिओ", "Check kiya audio")
    val partialAudio = local("Reviewed audio · incomplete", "जाँचा गया ऑडियो · अधूरा", "तपासलेला ऑडिओ · अपूर्ण", "Check kiya audio · adhoora")
    val partialHint = local("Only some words were recognized. Even “never” may be missing. Listen to the original and correct each line before confirming.",
        "सिर्फ़ कुछ शब्द पहचाने गए। “मत” भी छूट सकता है। पुष्टि से पहले मूल रिकॉर्डिंग सुनकर हर पंक्ति सुधारें।",
        "फक्त काही शब्द ओळखले. “नका” हा शब्दही सुटू शकतो. पुष्टी करण्यापूर्वी मूळ रेकॉर्डिंग ऐकून प्रत्येक ओळ दुरुस्त करा.",
        "Sirf kuch words samajh aaye. “Mat” bhi chhoot sakta hai. Confirm karne se pehle recording sunkar har line theek karein.")
    val gap = local("No transcript", "आवाज़ का टेक्स्ट नहीं मिला", "आवाजाचा मजकूर नाही", "Transcript nahi mila")
    val gapHint = local("Some sections have no transcript. They may be pauses or missed speech. Check the original separately.",
        "कुछ हिस्सों का टेक्स्ट नहीं मिला। वहाँ चुप्पी हो सकती है या शब्द छूटे होंगे। मूल रिकॉर्डिंग जाँचें।",
        "काही भागांचा मजकूर नाही. तिथे शांतता असेल किंवा शब्द सुटले असतील. मूळ रेकॉर्डिंग तपासा.",
        "Kuch hisson ka transcript nahi mila. Khamoshi ho sakti hai ya baat chhoot gayi ho. Asli recording check karein.")
    val speech = local("Offline speech", "ऑफ़लाइन आवाज़ पहचान", "ऑफलाइन आवाज ओळख", "Offline speech")
    val audioLimits = local("WAV (PCM, float32) or AAC in M4A · up to 10 minutes and 50 MB. Audio stays on this device.",
        "WAV (PCM, float32) या M4A में AAC · 10 मिनट और 50 MB तक। ऑडियो इसी फ़ोन पर रहेगा।",
        "WAV (PCM, float32) किंवा M4A मधील AAC · १० मिनिटे व ५० MB पर्यंत. ऑडिओ याच फोनवर राहील.",
        "WAV (PCM, float32) ya M4A mein AAC · 10 minute aur 50 MB tak. Audio isi phone par rahega.")
    val languageLabel = local("Language in the recording", "रिकॉर्डिंग की भाषा", "रेकॉर्डिंगची भाषा", "Recording ki bhasha")
    val experimental = local("Hindi, Marathi and Hinglish are experimental. Check English terms, names and missing words against the recording.",
        "हिंदी, मराठी और हिंग्लिश का परीक्षण चल रहा है। रिकॉर्डिंग से अंग्रेज़ी शब्द, नाम और छूटे शब्द मिलाएँ।",
        "हिंदी, मराठी आणि हिंग्लिशची चाचणी सुरू आहे. रेकॉर्डिंग ऐकून इंग्रजी शब्द, नावे आणि सुटलेले शब्द तपासा.",
        "Hindi, Marathi aur Hinglish testing mein hain. Recording se English terms, naam aur chhoote words check karein.")
    val useOriginal = local("Use original spelling", "मूल वर्तनी चुनें", "मूळ लेखन वापरा", "Original spelling use karein")
    val useMixed = local("Use English spellings", "अंग्रेज़ी वर्तनी चुनें", "इंग्रजी लेखन वापरा", "English spelling use karein")
    val useBalanced = local("Use mixed spelling", "मिली-जुली वर्तनी चुनें", "मिश्र लेखन वापरा", "Mixed spelling use karein")
    val speechMissing = local("Import a speech pack below or type the message.",
        "नीचे आवाज़ का पैक जोड़ें या मैसेज लिखें।", "खाली आवाजाचा पॅक जोडा किंवा संदेश लिहा.",
        "Neeche speech pack jodein ya message likhein.")
    val audioFailed = local("Couldn’t read this recording. Try a shorter, clearer file or type the message.",
        "ऑडियो पढ़ नहीं पाए। छोटी और साफ़ फ़ाइल चुनें या मैसेज लिखें।",
        "ऑडिओ वाचता आला नाही. छोटी व स्पष्ट फाइल निवडा किंवा संदेश लिहा.",
        "Audio padh nahi paaye. Chhoti, saaf file chunein ya message likhein.")
    val included = local("Included in this app. Used automatically for this language.",
        "ऐप में शामिल है। इस भाषा के लिए अपने आप इस्तेमाल होगा।",
        "अ‍ॅपमध्ये समाविष्ट आहे. या भाषेसाठी आपोआप वापरले जाईल.",
        "App mein shaamil hai. Is bhasha ke liye apne aap use hoga.")
    fun packFile(model: SpeechModel) = local("Choose ${model.fileName}. The file and a test phrase must pass before activation.",
        "${model.fileName} चुनें। फ़ाइल और नमूना वाक्य की जाँच के बाद ही पैक चालू होगा।",
        "${model.fileName} निवडा. फाइल आणि नमुना वाक्य तपासल्यावरच पॅक सुरू होईल.",
        "${model.fileName} chunein. File aur sample line check hone par hi pack chalega.")
    val amount = local("Possible amount in ₹ · unverified", "संभावित रकम ₹ · अपुष्ट", "अंदाजे रक्कम ₹ · अपुष्ट", "Mumkin amount ₹ · bina pushti")
    val amountHint = local("Correct or erase this reading. It won’t verify a payment or appear in your summary.",
        "रकम सुधारें या हटाएँ। इससे भुगतान की पुष्टि नहीं होती। सारांश में रकम नहीं जाएगी।",
        "रक्कम दुरुस्त करा किंवा पुसा. याने पेमेंट सिद्ध होत नाही. सारांशात रक्कम जाणार नाही.",
        "Amount sudhaarein ya mita dein. Isse payment verify nahi hota. Summary mein yeh nahi jaayega.")
    val pick = local("Check a screenshot", "स्क्रीनशॉट जाँचें", "स्क्रीनशॉट तपासा", "Screenshot check karein")
    val source = local("Reviewed screenshot", "जाँचा गया स्क्रीनशॉट", "तपासलेला स्क्रीनशॉट", "Check kiya screenshot")
    val language = local("English", "अंग्रेज़ी", "इंग्रजी", "English")
    val size = "$language · 4.1 MB · v${EnglishPack.VERSION}"
    val detail = local("Choose eng.traineddata from Tesseract fast. The app checks the file and reads a test phrase before using it.",
        "Tesseract fast की eng.traineddata फ़ाइल चुनें। ऐप पहले फ़ाइल जाँचकर एक नमूना वाक्य पढ़ेगा।",
        "Tesseract fast मधील eng.traineddata फाइल निवडा. ॲप आधी फाइल तपासून नमुना वाक्य वाचेल.",
        "Tesseract fast ki eng.traineddata file chunein. App pehle file check karke ek test line padhega.")
    val import = local("Import pack", "पैक जोड़ें", "पॅक जोडा", "Pack jodein")
    val remove = local("Remove pack", "पैक हटाएँ", "पॅक काढा", "Pack hataayein")
    val installed = local("Installed on this device", "इस फ़ोन पर उपलब्ध है", "या फोनवर उपलब्ध आहे", "Is phone par installed hai")
    val absent = local("No working pack", "पैक उपलब्ध नहीं है", "पॅक उपलब्ध नाही", "Pack available nahi hai")
    val packError = local("Couldn’t verify the pack. Check the version and available space. You can still paste a message.",
        "पैक की जाँच नहीं हुई। संस्करण और खाली जगह जाँचें। आप मैसेज पेस्ट कर सकते हैं।",
        "पॅक तपासता आला नाही. आवृत्ती आणि मोकळी जागा तपासा. संदेश पेस्ट करू शकता.",
        "Pack verify nahi hua. Version aur khaali space check karein. Message paste kar sakte hain.")
    val removalError = local("Couldn’t remove the pack.", "पैक नहीं हटा।", "पॅक काढता आला नाही.", "Pack nahi hata.")
    val missing = local("Import the English pack below or paste the message.",
        "नीचे अंग्रेज़ी पैक जोड़ें या मैसेज पेस्ट करें।", "खाली इंग्रजी पॅक जोडा किंवा संदेश पेस्ट करा.",
        "Neeche English pack jodein ya message paste karein.")
    val busy = local("Checking on this device…", "इस फ़ोन पर जाँच जारी है…", "या फोनवर तपासत आहे…", "Is phone par check ho raha hai…")
    val limits = local("Choose one English PNG or JPEG, up to 10 MB and 20 megapixels. The image won’t be saved.",
        "अंग्रेज़ी की एक PNG या JPEG तस्वीर चुनें। सीमा 10 MB और 20 मेगापिक्सेल है। तस्वीर सहेजी नहीं जाएगी।",
        "इंग्रजीतील एक PNG किंवा JPEG चित्र निवडा. मर्यादा 10 MB व 20 मेगापिक्सेल आहे. चित्र जतन होणार नाही.",
        "Ek English PNG ya JPEG chunein. Limit 10 MB aur 20 megapixel hai. Image save nahi hogi.")
    val failed = local("Couldn’t read this screenshot. Try a clearer English image or paste the message.",
        "स्क्रीनशॉट नहीं पढ़ पाए। अंग्रेज़ी की साफ़ तस्वीर चुनें या मैसेज पेस्ट करें।",
        "स्क्रीनशॉट वाचता आला नाही. इंग्रजीतील स्पष्ट चित्र निवडा किंवा संदेश पेस्ट करा.",
        "Screenshot padh nahi paaye. Saaf English image chunein ya message paste karein.")
    val review = local("Review the text", "टेक्स्ट जाँचें", "मजकूर तपासा", "Text check karein")
    val caution = local("The reading may be wrong. Fix missing words like “never”. Leave out names and codes. Use the QR tool to check a payment.",
        "पढ़ने में गलती हो सकती है। “मत” और “नहीं” जैसे छूटे शब्द जोड़ें। नाम और कोड न डालें। भुगतान के लिए QR जाँचें।",
        "वाचताना चूक होऊ शकते. “नका” आणि “नाही” सारखे सुटलेले शब्द जोडा. नाव आणि कोड टाकू नका. पेमेंटसाठी QR तपासा.",
        "Reading galat ho sakti hai. “Mat” ya “nahi” jaise chhoote words theek karein. Naam aur code na daalein. Payment ke liye QR check karein.")
    fun region(draft: ScreenshotDraft): String {
        val range = "${draft.topPercent}–${draft.bottomPercent}%"
        return local("Text area · $range from the top", "टेक्स्ट का भाग · ऊपर से $range",
            "मजकुराचा भाग · वरून $range", "Text area · upar se $range")
    }
    val confirm = local("Confirm and check", "पुष्टि करके जाँचें", "खात्री करून तपासा", "Confirm karke check karein")
}
