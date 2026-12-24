package com.example.scamcallmonitor.ui.help

import com.example.scamcallmonitor.ui.AppStrings

internal class CheckInStrings(private val s: AppStrings) {
    private fun local(en: String, hi: String, mr: String, hinglish: String) = when (s) {
        AppStrings.HI -> hi
        AppStrings.MR -> mr
        AppStrings.HINGLISH -> hinglish
        else -> en
    }

    val title = local("Ask someone you trust", "किसी भरोसेमंद व्यक्ति से पूछें", "विश्वासू व्यक्तीला विचारा", "Kisi bharosemand insaan se poochhein")
    val hint = local("Edit the note below. Choose an app and a person you know before sending.",
        "नीचे दिया संदेश बदल सकते हैं। भेजने से पहले ऐप और अपने परिचित को चुनें।",
        "खालील संदेश बदलू शकता. पाठवण्याआधी ॲप आणि ओळखीची व्यक्ती निवडा.",
        "Neeche note badal sakte hain. Bhejne se pehle app aur kisi jaan-pehchaan waale ko chunein.")
    val edit = local("Ask for", "क्या कहना है", "काय सांगायचे आहे", "Kya kehna hai")
    val reason = local("Mention a topic", "विषय जोड़ें", "विषय जोडा", "Topic jodein")
    val privacy = local("Only this note goes to the share menu. Your check and history stay private.",
        "शेयर मेन्यू में सिर्फ़ यह संदेश जाएगा। आपकी जाँच और रिकॉर्ड साझा नहीं होंगे।",
        "शेअर मेनूमध्ये फक्त हा संदेश जाईल. तुमची तपासणी आणि नोंदी शेअर होणार नाहीत.",
        "Share menu mein sirf ye note jaayega. Aapki jaanch aur history share nahi hogi.")
    val failed = local("Couldn’t open the share menu. Try again or call someone you trust.",
        "शेयर मेन्यू नहीं खुला। फिर कोशिश करें या किसी भरोसेमंद व्यक्ति को कॉल करें।",
        "शेअर मेनू उघडला नाही. पुन्हा प्रयत्न करा किंवा विश्वासू व्यक्तीला फोन करा.",
        "Share menu nahi khula. Phir koshish karein ya kisi bharosemand insaan ko call karein.")
    val choose = local("Choose an app", "ऐप चुनें", "ॲप निवडा", "App chunein")

    fun label(request: Request) = when (request) {
        Request.CALL -> local("Call back", "वापस कॉल", "परत फोन", "Call back")
        Request.TALK -> local("Private chat", "अकेले में बात", "खाजगी चर्चा", "Private baat")
    }

    fun label(subject: Subject) = when (subject) {
        Subject.OMIT -> local("No topic", "कोई विषय नहीं", "विषय नको", "Bina topic")
        Subject.PAYMENT -> local("Payment", "भुगतान", "पेमेंट", "Payment")
        Subject.MESSAGE -> local("Message", "मैसेज", "संदेश", "Message")
        Subject.CALL -> local("Phone call", "फ़ोन कॉल", "फोन", "Phone call")
    }

    fun request(request: Request) = when (request) {
        Request.CALL -> local("Please call me on my usual number.", "कृपया मेरे नियमित नंबर पर कॉल करें।",
            "कृपया माझ्या नेहमीच्या नंबरवर फोन करा.", "Please mere usual number par call karein.")
        Request.TALK -> local("Can we talk privately?", "क्या हम अकेले में बात कर सकते हैं?",
            "आपण एकांतात बोलू शकतो का?", "Kya hum akele mein baat kar sakte hain?")
    }

    fun subject(subject: Subject) = when (subject) {
        Subject.OMIT -> null
        Subject.PAYMENT -> local("I want to check a payment request.", "मुझे भुगतान के एक अनुरोध की जाँच करनी है।",
            "मला पैशांच्या एका मागणीची खात्री करायची आहे.", "Mujhe ek payment request check karni hai.")
        Subject.MESSAGE -> local("I want to check a message.", "मुझे एक मैसेज जाँचना है।",
            "मला एक संदेश तपासायचा आहे.", "Mujhe ek message check karna hai.")
        Subject.CALL -> local("I want to check a call I received.", "मुझे एक फ़ोन कॉल के बारे में पूछना है।",
            "मला आलेल्या एका फोनबद्दल विचारायचे आहे.", "Mujhe ek phone call ke baare mein poochhna hai.")
    }
}
