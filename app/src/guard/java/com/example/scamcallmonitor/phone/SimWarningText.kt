package com.example.scamcallmonitor.phone

import com.example.scamcallmonitor.ui.AppStrings
import com.example.scamcallmonitor.ui.settings.copyFor

/** Put the action first so it survives a collapsed heads-up notification. */
internal fun AppRisk.message(strings: AppStrings): String {
    val t = strings::copyFor
    return when (this) {
        AppRisk.PAYMENT -> t("Verify before paying. A payment app opened during this call. If the caller asked you to pay, hang up and check independently.",
            "पैसे भेजने से पहले जाँचें। कॉल के दौरान भुगतान ऐप खुला। अगर कॉलर ने पैसे माँगे हैं तो कॉल काटकर खुद पुष्टि करें।",
            "पैसे पाठवण्याआधी खात्री करा. कॉलदरम्यान पेमेंट ॲप उघडले. कॉलवर पैसे मागितले असल्यास कॉल संपवून स्वतः तपासा.",
            "Payment se pehle verify karein. Call par payment app khula. Agar caller ne paise maange hain, call kaat kar khud check karein.")
        AppRisk.SUPPORT -> t("Don’t share your screen. A remote support app opened during this call. Decline requests for access.",
            "स्क्रीन शेयर न करें। कॉल के दौरान रिमोट सपोर्ट ऐप खुला। कॉलर को फ़ोन का ऐक्सेस न दें।",
            "स्क्रीन शेअर करू नका. कॉलदरम्यान रिमोट सपोर्ट ॲप उघडले. कॉलरला फोनचा ताबा देऊ नका.",
            "Screen share na karein. Call par remote support app khula. Caller ko phone ka access na dein.")
        AppRisk.AUTHENTICATOR -> t("Keep codes private. An authenticator opened during this call. Reject unexpected sign-ins.",
            "कोड न बताएँ। कॉल के दौरान ऑथेंटिकेटर खुला। अनजान साइन-इन को मना करें।",
            "कोड सांगू नका. कॉलदरम्यान ऑथेंटिकेटर उघडले. अनपेक्षित साइन-इन नाकारा.",
            "Code na bataayein. Call par authenticator khula. Unexpected sign-in reject karein.")
        AppRisk.COMBINED -> t("Stop any screen sharing. Don’t pay or share codes. Remote support and a payment or code app opened during this call.",
            "स्क्रीन शेयरिंग बंद करें। पैसे या कोड न दें। इस कॉल में रिमोट सपोर्ट और भुगतान या कोड वाला ऐप खुला।",
            "स्क्रीन शेअरिंग थांबवा. पैसे किंवा कोड देऊ नका. या कॉलवर रिमोट सपोर्ट आणि पेमेंट किंवा कोडचे ॲप उघडले.",
            "Screen sharing rokein. Paise ya code na dein. Call par remote support aur payment ya code app khule.")
    }
}
