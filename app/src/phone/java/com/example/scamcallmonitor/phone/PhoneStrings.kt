package com.example.scamcallmonitor.phone

import com.example.scamcallmonitor.ui.AppStrings
import com.example.scamcallmonitor.ui.settings.copyFor

internal class PhoneStrings(s: AppStrings) {
    private val t = s::copyFor
    val title = t("Phone preview", "फ़ोन का पूर्वावलोकन", "फोनची झलक", "Phone preview")
    val note = t("Try call controls with test calls. Only Open in Phone passes digits to your phone app. No calls are placed here.",
        "नमूना कॉल पर बटन आज़माएँ। सिर्फ़ फ़ोन में खोलें से नंबर फ़ोन ऐप में जाता है। यहाँ से कॉल नहीं लगती।",
        "नमुना कॉलवर बटणे वापरून पाहा. फक्त फोनमध्ये उघडा हे बटण नंबर फोन ॲपला देते. इथून कॉल केला जात नाही.",
        "Test call par controls aazmaayein. Sirf Phone mein kholein se number phone app mein jaata hai. Yahaan se call nahin lagti.")
    val dialPad = t("Dial pad", "डायल पैड", "डायल पॅड", "Dial pad")
    val open = t("Open in Phone", "फ़ोन में खोलें", "फोनमध्ये उघडा", "Phone mein kholein")
    val unavailable = t("Open your phone app manually.", "अपना फ़ोन ऐप खोलें।", "तुमचे फोन ॲप उघडा.", "Apna phone app kholein.")
    val incoming = t("Simulate incoming call", "नमूना इनकमिंग कॉल", "नमुना येणारा कॉल", "Incoming call aazmaayein")
    val outgoing = t("Simulate outgoing call", "नमूना आउटगोइंग कॉल", "नमुना बाहेर जाणारा कॉल", "Outgoing call aazmaayein")
    val waiting = t("Add a waiting call", "दूसरी कॉल जोड़ें", "दुसरा कॉल जोडा", "Doosri call jodein")
    val answer = t("Answer", "उठाएँ", "स्वीकारा", "Uthaayein")
    val decline = t("Decline", "अस्वीकार करें", "नाकारा", "Mana karein")
    val hold = t("Hold", "होल्ड करें", "होल्ड करा", "Hold karein")
    val resume = t("Resume", "वापस लें", "पुन्हा सुरू करा", "Wapas lein")
    val mute = t("Mute", "म्यूट करें", "म्यूट करा", "Mute karein")
    val earpiece = t("Earpiece", "ईयरपीस", "इअरपीस", "Earpiece")
    val wired = t("Headset", "हेडसेट", "हेडसेट", "Headset")
    val conference = t("Conference", "कॉन्फ़्रेंस", "कॉन्फरन्स", "Conference")
    val split = t("Separate call", "कॉल अलग करें", "कॉल वेगळा करा", "Call alag karein")
    val swap = t("Swap calls", "कॉल बदलें", "कॉल बदला", "Calls swap karein")
    val add = t("Add call", "कॉल जोड़ें", "कॉल जोडा", "Call jodein")
    val participant = t("Participant", "प्रतिभागी", "सहभागी", "Participant")
    val emergency = t("Emergency call", "आपातकालीन कॉल", "आपत्कालीन कॉल", "Emergency call")
    val callback = t("Emergency callback", "आपातकालीन कॉलबैक", "आपत्कालीन कॉलबॅक", "Emergency callback")
    val backToCall = t("Return to call", "कॉल पर लौटें", "कॉलवर परत जा", "Call par lautein")
    val speaker = t("Speaker", "स्पीकर", "स्पीकर", "Speaker")
    val end = t("End call", "कॉल काटें", "कॉल संपवा", "Call kaatein")
    val timeout = t("Simulate no confirmation", "पुष्टि न मिलने का अभ्यास", "पुष्टी न मिळाल्याचा सराव", "Confirmation na milne ka test")
    val pending = t("Waiting for confirmation", "पुष्टि की प्रतीक्षा है", "पुष्टीची प्रतीक्षा आहे", "Confirmation ka intezaar hai")
    val failed = t("Couldn't confirm the call ended", "कॉल कटने की पुष्टि नहीं हुई", "कॉल संपल्याची पुष्टी झाली नाही", "Call katne ki pushti nahin hui")
    val tone = t("Test tone sent", "नमूना टोन भेजी", "नमुना टोन पाठवला", "Test tone bheja")
    fun phase(value: Phase) = when (value) {
        Phase.SELECT_ACCOUNT -> t("Select SIM", "सिम चुनें", "सिम निवडा", "SIM chunein")
        Phase.RINGING -> t("Incoming", "कॉल आ रही है", "कॉल येत आहे", "Call aa rahi hai")
        Phase.DIALING -> t("Dialling", "कॉल लग रही है", "कॉल करत आहे", "Call lag rahi hai")
        Phase.ACTIVE -> t("Connected", "कॉल चालू है", "कॉल सुरू आहे", "Call chal rahi hai")
        Phase.HELD -> t("On hold", "होल्ड पर", "होल्डवर", "Hold par")
        Phase.DISCONNECTING -> pending
        else -> unavailable
    }
}
