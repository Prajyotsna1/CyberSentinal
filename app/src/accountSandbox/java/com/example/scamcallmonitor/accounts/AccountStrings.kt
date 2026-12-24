package com.example.scamcallmonitor.accounts

import com.example.scamcallmonitor.ui.AppStrings

/** Local emulator disclosures only. Keep wire values and identifiers verbatim. */
internal class AccountStrings(private val language: AppStrings) {
    private fun local(en: String, hi: String, mr: String, hinglish: String) = when (language) {
        AppStrings.HI -> hi
        AppStrings.MR -> mr
        AppStrings.HINGLISH -> hinglish
        else -> en
    }

    val reset get() = local("Reset removes local copies and pending requests. It cannot confirm cloud deletion. To remove cloud data, use Account while connected.",
        "रीसेट से स्थानीय प्रतियाँ और अधूरे अनुरोध मिटते हैं। क्लाउड से मिटने की पुष्टि नहीं होती। इसके लिए ऑनलाइन होकर खाता खोलें।",
        "रीसेट केल्यावर स्थानिक प्रती आणि प्रलंबित विनंत्या मिटतात. क्लाउडमधून हटवल्याची खात्री होत नाही. त्यासाठी ऑनलाइन असताना खाते उघडा.",
        "Reset se local copies aur pending requests mitengi. Cloud se hatne ki pushti nahin hoti. Iske liye online hokar Account kholein.")
    val account get() = local("Account · Local test",
        "खाता · स्थानीय परीक्षण",
        "खाते · स्थानिक चाचणी",
        "Account · Local test")
    val intro get() = local("Use a disposable @example.invalid address and test password. Only the local Auth emulator receives them. Signing in sends no checks. You can keep using the app offline.",
        "सिर्फ़ परीक्षण के लिए @example.invalid पता और पासवर्ड इस्तेमाल करें। ये सिर्फ़ स्थानीय Auth emulator को मिलते हैं। साइन इन करते ही कोई जाँच नहीं जाती। आप ऑफ़लाइन भी रह सकते हैं।",
        "चाचणीसाठीच @example.invalid पत्ता आणि पासवर्ड वापरा. हे फक्त स्थानिक Auth emulator ला मिळतात. साइन इन केल्याने कोणतीही तपासणी पाठवली जात नाही. तुम्ही ऑफलाइनही वापरू शकता.",
        "Sirf test ke liye @example.invalid pata aur password use karein. Ye sirf local Auth emulator ko milte hain. Sign in se koi check nahin jaata. Offline bhi chala sakte hain.")
    val choose get() = local("Use a test account",
        "परीक्षण खाता इस्तेमाल करें",
        "चाचणी खाते वापरा",
        "Test account use karein")
    val offline get() = local("Continue offline",
        "ऑफ़लाइन जारी रखें",
        "ऑफलाइन सुरू ठेवा",
        "Offline jaari rakhein")
    val email get() = local("Test email",
        "परीक्षण ईमेल",
        "चाचणी ईमेल",
        "Test email")
    val password get() = local("Test password",
        "परीक्षण पासवर्ड",
        "चाचणी पासवर्ड",
        "Test password")
    val erase get() = local("Permanently delete this account",
        "यह खाता हमेशा के लिए मिटाएँ",
        "हे खाते कायमचे हटवा",
        "Yeh account hamesha ke liye mitaayein")
    val login get() = local("Sign in",
        "साइन इन करें",
        "साइन इन करा",
        "Sign in karein")
    val register get() = local("Register and verify email",
        "पंजीकरण और ईमेल सत्यापन",
        "नोंदणी आणि ईमेल पडताळणी",
        "Register aur email verify karein")
    val resetPassword get() = local("Reset password",
        "पासवर्ड बदलें",
        "पासवर्ड बदला",
        "Password reset karein")
    val consequence get() = local("Enter the same account again. This permanently removes its identity and all synced summaries. Local copies on each device stay until expiry or deletion.",
        "उसी खाते की जानकारी फिर भरें। खाता और सभी सिंक किए गए सारांश हमेशा के लिए मिटेंगे। हर डिवाइस की स्थानीय प्रतियाँ उनकी अवधि तक या मिटाने तक रहेंगी।",
        "त्याच खात्याची माहिती पुन्हा भरा. खाते आणि सिंक केलेले सर्व सारांश कायमचे हटतील. प्रत्येक डिव्हाइसवरील स्थानिक प्रती मुदत संपेपर्यंत किंवा हटवेपर्यंत राहतील.",
        "Usi account ki jaankari dobara bharein. Account aur synced summaries hamesha ke liye mitengi. Har device par local copies expiry ya deletion tak rahengi.")
    val cancelDeletion get() = local("Cancel deletion",
        "मिटाना रद्द करें",
        "हटवणे रद्द करा",
        "Deletion cancel karein")
    val scope get() = local("Sync is optional. Only summaries approved one at a time in ${language.navHistory} can leave this device. Amounts need separate approval. The original 30-day expiry applies on every device.",
        "सिंक वैकल्पिक है। ${language.navHistory} में अलग-अलग मंज़ूर किए गए सारांश ही भेजे जाते हैं। रकम के लिए अलग अनुमति चाहिए। हर डिवाइस पर वही मूल 30 दिन की अवधि रहेगी।",
        "सिंक ऐच्छिक आहे. ${language.navHistory} मध्ये स्वतंत्रपणे मंजूर केलेले सारांशच पाठवले जातात. रकमेसाठी वेगळी संमती हवी. सर्व डिव्हाइसवर मूळ ३० दिवसांची मुदत लागू होते.",
        "Sync optional hai. ${language.navHistory} mein alag se approve ki hui summaries hi jaayengi. Rakam ke liye alag manzoori chahiye. Har device par wahi 30 din ki expiry rahegi.")
    val enable get() = local("Enable sync",
        "सिंक चालू करें",
        "सिंक सुरू करा",
        "Sync chalu karein")
    val disable get() = local("Disable sync",
        "सिंक बंद करें",
        "सिंक बंद करा",
        "Sync band karein")
    val withdraw get() = local("Disabling sync or signing out cancels pending changes. Unconfirmed online deletions may still be outstanding.",
        "सिंक बंद करने या साइन आउट करने पर अधूरे बदलाव रद्द हो जाते हैं। जिनके मिटने की पुष्टि नहीं हुई है वे क्लाउड में रह सकते हैं।",
        "सिंक बंद केल्यावर किंवा साइन आउट केल्यावर प्रलंबित बदल रद्द होतात. हटवल्याची पुष्टी न मिळालेल्या प्रती क्लाउडवर राहू शकतात.",
        "Sync band karne ya sign out se pending changes cancel honge. Bina pushti wali copies cloud par reh sakti hain.")
    val deletion get() = local("Cloud deletion",
        "क्लाउड से मिटाना",
        "क्लाउडमधून हटवणे",
        "Cloud deletion")
    val summary get() = local("Summary",
        "सारांश",
        "सारांश",
        "Summary")
    val list get() = local("List cloud summaries",
        "क्लाउड के सारांश देखें",
        "क्लाउडवरील सारांश पहा",
        "Cloud summaries dekhein")
    val next get() = local("Next page",
        "अगला पन्ना",
        "पुढील पान",
        "Agla page")
    val local get() = local("An imported copy stays offline until the original expiry or local deletion. Deleting online leaves local copies intact.",
        "आयात की हुई प्रति मूल अवधि तक या इस डिवाइस से मिटाने तक रहेगी। ऑनलाइन मिटाने पर स्थानीय प्रतियाँ रहती हैं।",
        "आयात केलेली प्रत मूळ मुदत संपेपर्यंत किंवा इथून हटवेपर्यंत राहील. ऑनलाइन हटवल्यावर स्थानिक प्रती तशाच राहतात.",
        "Import ki copy pehli expiry ya local deletion tak rahegi. Online mitane par local copies rahengi.")
    val importCopy get() = local("Import a local copy",
        "इस डिवाइस पर प्रति सहेजें",
        "या डिव्हाइसवर प्रत जतन करा",
        "Local copy save karein")
    val confirm get() = local("Confirm cloud deletion",
        "क्लाउड से मिटाने की पुष्टि करें",
        "क्लाउडमधून हटवण्याची पुष्टी करा",
        "Cloud se mitana confirm karein")
    val cancel get() = local("Cancel",
        "रद्द करें",
        "रद्द करा",
        "Cancel")
    val remove get() = local("Delete online",
        "ऑनलाइन मिटाएँ",
        "ऑनलाइन हटवा",
        "Online mitaayein")
    val logout get() = local("Sign out",
        "साइन आउट करें",
        "साइन आउट करा",
        "Sign out karein")
    val deleteAccount get() = local("Delete account and cloud data",
        "खाता और क्लाउड डेटा मिटाएँ",
        "खाते आणि क्लाउड डेटा हटवा",
        "Account aur cloud data mitaayein")
    val fields get() = local("Summary fields",
        "सारांश का विवरण",
        "सारांशाचा तपशील",
        "Summary fields")
    val pending get() = local("Open System → Account to review pending changes, deletions or conflicts.",
        "अधूरे बदलाव, मिटाने के अनुरोध या टकराव देखने के लिए सिस्टम → खाता खोलें।",
        "प्रलंबित बदल, हटवण्याच्या विनंत्या किंवा मतभेद पाहण्यासाठी सिस्टम → खाते उघडा.",
        "Pending changes, deletion ya conflict ke liye System → Account kholein.")
    val review get() = local("Review sync fields",
        "सिंक होने वाला विवरण देखें",
        "सिंक होणारा तपशील पहा",
        "Sync fields dekhein")
    val saved get() = local("This syncs the saved version. Save local edits separately. No text, media or payee is included.",
        "सहेजा हुआ सारांश सिंक होगा। बदलाव अलग से सहेजें। मूल टेक्स्ट, मीडिया या पाने वाले का नाम नहीं भेजा जाता।",
        "जतन केलेला सारांश सिंक होईल. बदल स्वतंत्रपणे जतन करा. मूळ मजकूर, मीडिया किंवा पैसे घेणाऱ्याचे नाव पाठवले जात नाही.",
        "Saved summary sync hogi. Edits alag se save karein. Text, media aur paise paane wale ka naam nahin jaayega.")
    val exclude get() = local("Remove amount",
        "रकम हटाएँ",
        "रक्कम काढा",
        "Rakam hataayein")
    val upload get() = local("Sync this summary",
        "यह सारांश सिंक करें",
        "हा सारांश सिंक करा",
        "Yeh summary sync karein")
    val cancelSync get() = local("Cancel sync",
        "सिंक रद्द करें",
        "सिंक रद्द करा",
        "Sync cancel karein")
    val error get() = local("Could not confirm the request. Check the local emulators.",
        "अनुरोध की पुष्टि नहीं हुई। स्थानीय एमुलेटर जाँचें।",
        "विनंतीची पुष्टी झाली नाही. स्थानिक एम्युलेटर तपासा.",
        "Request confirm nahin hui. Local emulators dekhein.")
    val verify get() = local("Use the verification link in the local Auth emulator, then sign in.",
        "स्थानीय Auth emulator में सत्यापन लिंक खोलें, फिर साइन इन करें।",
        "स्थानिक Auth emulator मधील पडताळणीची लिंक उघडा. मग साइन इन करा.",
        "Local Auth emulator mein verification link kholein, phir sign in karein.")
    val passwordLink get() = local("Check the local Auth emulator for a password reset link.",
        "पासवर्ड बदलने का लिंक स्थानीय Auth emulator में देखें।",
        "पासवर्ड बदलण्याची लिंक स्थानिक Auth emulator मध्ये पहा.",
        "Password reset link local Auth emulator mein dekhein.")
    val signedIn get() = local("Signed in. Sync is off.",
        "साइन इन हो गया। सिंक बंद है।",
        "साइन इन झाले. सिंक बंद आहे.",
        "Sign in ho gaya. Sync band hai.")
    val unverified get() = local("Verify the email in the local Auth emulator, then sign in again.",
        "स्थानीय Auth emulator में ईमेल सत्यापित करें, फिर साइन इन करें।",
        "स्थानिक Auth emulator मध्ये ईमेल पडताळा. पुन्हा साइन इन करा.",
        "Local Auth emulator mein email verify karke sign in karein.")
    val enabled get() = local("Review a saved check in ${language.navHistory} to sync it. Pending changes need a manual retry.",
        "सिंक करने के लिए ${language.navHistory} में सहेजी जाँच खोलें। अधूरे बदलाव दोबारा भेजने होंगे।",
        "सिंक करण्यासाठी ${language.navHistory} मध्ये जतन केलेली तपासणी उघडा. प्रलंबित बदल पुन्हा पाठवा.",
        "Sync ke liye ${language.navHistory} mein saved check kholein. Pending changes dobara bhejein.")
    val clearFailed get() = local("Could not clear pending changes. Clear this test app’s storage.",
        "अधूरे बदलाव नहीं मिटे। परीक्षण ऐप का स्टोरेज साफ़ करें।",
        "प्रलंबित बदल हटले नाहीत. चाचणी ॲपचे स्टोरेज साफ करा.",
        "Pending changes nahin mite. Test app ka storage clear karein.")
    val sessionEnded get() = local("Account access ended. Signed out and cleared sync changes on this device.",
        "खाते का ऐक्सेस समाप्त हुआ। साइन आउट किया और इस डिवाइस से सिंक के बदलाव हटाए।",
        "खात्याचा प्रवेश संपला. साइन आउट करून या डिव्हाइसवरील सिंकचे बदल हटवले.",
        "Account access khatam hua. Sign out karke is device se sync ke changes hata diye.")
    val signedOut get() = local("Signed out.",
        "साइन आउट हो गया।",
        "साइन आउट झाले.",
        "Sign out ho gaya.")
    val disabled get() = local("Sync disabled.",
        "सिंक बंद है।",
        "सिंक बंद आहे.",
        "Sync band hai.")
    val interrupted get() = local("Interrupted cloud changes may already have been applied.",
        "रुके हुए बदलाव क्लाउड में लागू हो चुके हो सकते हैं।",
        "थांबवलेले बदल क्लाउडवर लागू झाले असू शकतात.",
        "Ruke hue changes cloud par lag chuke ho sakte hain.")
    val unconfirmed get() = local("Account deletion is unconfirmed. Check the emulator job.",
        "खाता मिटने की पुष्टि नहीं हुई। एमुलेटर में अनुरोध जाँचें।",
        "खाते हटवल्याची पुष्टी झाली नाही. एम्युलेटरमधील विनंती तपासा.",
        "Account mitne ki pushti nahin hui. Emulator mein request dekhein.")
    val deleted get() = local("Account and cloud data deleted. Local copies are unchanged.",
        "खाता और क्लाउड डेटा मिट गए। स्थानीय प्रतियाँ सुरक्षित हैं।",
        "खाते आणि क्लाउड डेटा हटवला. स्थानिक प्रती तशाच आहेत.",
        "Account aur cloud data mit gaye. Local copies waisi hi hain.")
    val empty get() = local("No summaries on this page.",
        "इस पन्ने पर कोई सारांश नहीं है।",
        "या पानावर सारांश नाहीत.",
        "Is page par koi summary nahin hai.")
    val select get() = local("Select a summary to review.",
        "देखने के लिए एक सारांश चुनें।",
        "पाहण्यासाठी एक सारांश निवडा.",
        "Dekhne ke liye summary chunein.")
    val inspect get() = local("Review the fields before importing or deleting.",
        "आयात करने या मिटाने से पहले विवरण देखें।",
        "आयात करण्यापूर्वी किंवा हटवण्यापूर्वी तपशील पहा.",
        "Import ya delete karne se pehle details dekhein.")
    val declined get() = local("Import declined. Check expiry, revision and existing local copies.",
        "आयात नहीं हुआ। अवधि, संस्करण और स्थानीय प्रतियाँ जाँचें।",
        "आयात झाली नाही. मुदत, आवृत्ती आणि स्थानिक प्रती तपासा.",
        "Import nahin hua. Expiry, version aur local copies dekhein.")
    val imported get() = local("Saved a local copy with its original expiry.",
        "मूल अवधि के साथ स्थानीय प्रति सहेजी गई।",
        "मूळ मुदतीसह स्थानिक प्रत जतन केली.",
        "Pehli expiry ke saath local copy save ho gayi.")
    val synced get() = local("Synced.",
        "सिंक हो गया।",
        "सिंक झाले.",
        "Sync ho gaya.")
    val conflict get() = local("Conflict. Review the cloud version before submitting another edit.",
        "संस्करण अलग हैं। बदलाव फिर भेजने से पहले क्लाउड प्रति देखें।",
        "आवृत्ती वेगळी आहे. बदल पुन्हा पाठवण्यापूर्वी क्लाउडवरील प्रत पहा.",
        "Versions alag hain. Edits phir bhejne se pehle cloud copy dekhein.")
    val retry get() = local("Pending. Retry after reconnecting.",
        "बाकी है। कनेक्शन मिलने पर फिर कोशिश करें।",
        "प्रलंबित आहे. कनेक्शन मिळाल्यावर पुन्हा प्रयत्न करा.",
        "Pending hai. Connect hokar phir koshish karein.")
    val failed get() = local("Failed. Check your account and review the summary again.",
        "असफल। खाता और सारांश फिर जाँचें।",
        "अयशस्वी. खाते आणि सारांश पुन्हा तपासा.",
        "Nahin hua. Account aur summary dobara dekhein.")
    val reviewItem get() = local("Review", "देखें", "पहा", "Dekhein")
    val retryChange get() = local("Retry", "फिर भेजें", "पुन्हा पाठवा", "Phir bhejein")
    val expires get() = local("Expires", "समाप्ति", "मुदत", "Expiry")
    val remain get() = local("Local copies stay until expiry or removal.", "स्थानीय प्रतियाँ अवधि तक या मिटाने तक रहेंगी।",
        "स्थानिक प्रती मुदत संपेपर्यंत किंवा हटवेपर्यंत राहतील.", "Local copies expiry ya deletion tak rahengi.")
    val cloud get() = local("Cloud", "क्लाउड", "क्लाउड", "Cloud")
    fun amount(paise: Long) = local("Also share $paise paise", "$paise पैसे भी भेजें",
        "$paise पैसे सुद्धा पाठवा", "$paise paise bhi bhejein")
    fun outstanding(count: Int) = local("Unconfirmed cloud deletions: $count.", "मिटने की पुष्टि बाकी है · $count",
        "हटवल्याची पुष्टी बाकी आहे · $count", "Cloud se mitne ki pushti baaki hai · $count")
    fun status(value: SyncStatus) = when (value) {
        SyncStatus.PENDING -> local("PENDING", "बाकी", "प्रलंबित", "Pending")
        SyncStatus.SYNCED -> local("SYNCED", "सिंक हुआ", "सिंक झाले", "Synced")
        SyncStatus.CONFLICT -> local("CONFLICT", "टकराव", "मतभेद", "Conflict")
        SyncStatus.FAILED -> local("FAILED", "असफल", "अयशस्वी", "Failed")
    }
}
