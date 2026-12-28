package com.example.scamcallmonitor.ui.practice

import com.example.scamcallmonitor.ui.AppStrings
import com.example.scamcallmonitor.ui.localized

internal val AppStrings.advancedPairs get() = listOf(
    PracticePair(Topic.TASKS, localized("Paid tasks", "कमाई वाले टास्क", "पैसे देणारे टास्क", "Paid tasks"),
        Example(localized("Start paid tasks today. Send a deposit to join.",
            "पेड टास्क मिलेंगे। जुड़ने के लिए पैसे जमा करें।",
            "पेड टास्क मिळतील. सहभागी होण्यासाठी पैसे जमा करा.",
            "Paid tasks milenge. Join karne ke liye deposit karo."),
            localized("They ask you to pay before you can earn. Check who is hiring independently.",
                "कमाई से पहले पैसे माँगे हैं। काम देने वाले की पहचान खुद जाँचें।",
                "कमाईआधी पैसे मागितले आहेत. काम देणाऱ्याची ओळख स्वतः तपासा.",
                "Kamaane se pehle payment maangi hai. Kaam dene waale ko khud verify karein.")),
        Example(localized("The task list is ready. Read the work agreement in your staff portal.",
            "काम की सूची तैयार है। कर्मचारी पोर्टल में अनुबंध पढ़ें।",
            "कामाची यादी तयार आहे. कर्मचारी पोर्टलवर करार वाचा.",
            "Task list ready hai. Staff portal par agreement padhein."),
            localized("There’s no upfront payment. Open the portal you already use.",
                "पहले पैसे नहीं माँगे हैं। अपना जाना हुआ पोर्टल खुद खोलें।",
                "आधी पैसे मागितलेले नाहीत. नेहमीचे पोर्टल स्वतः उघडा.",
                "Advance payment nahi maangi. Apna jaana hua portal khud kholein."))),
    PracticePair(Topic.LOAN, localized("Loan fees", "लोन की फ़ीस", "कर्जाचे शुल्क", "Loan ki fees"),
        Example(localized("Your loan is approved. Send the insurance fee to my account.",
            "कर्ज मंजूर हुआ। मेरे खाते में बीमा शुल्क भरें।",
            "कर्ज मंजूर झाले आहे. माझ्या खात्यात विमा शुल्क भरा.",
            "Loan approved hai. Mere account mein insurance fee bhejo."),
            localized("A request for a separate payment to a person deserves a pause. Contact the lender yourself.",
                "व्यक्ति को अलग से पैसे देने से पहले रुकें। ऋणदाता से खुद बात करें।",
                "एखाद्याला वेगळे पैसे देण्याआधी थांबा. कर्ज देणाऱ्या संस्थेशी स्वतः संपर्क करा.",
                "Kisi ko alag se paise dene se pehle rukein. Lender se khud baat karein.")),
        Example(localized("Review the interest and fees in your loan agreement.",
            "कर्ज के अनुबंध में ब्याज और फ़ीस देखें।",
            "कर्जाच्या करारातील व्याज आणि शुल्क तपासा.",
            "Loan agreement mein interest aur fees dekhein."),
            localized("This points to the terms you can review. Check your own copy.",
                "शर्तें पढ़ने को कहा है। अपनी प्रति से मिलाएँ।",
                "अटी पाहण्यास सांगितले आहे. तुमच्या प्रतीशी पडताळा.",
                "Shartein dekhne ko kaha hai. Apni copy se milaayein.")))
)

// Follow-ups use different messages for the same skill. No history or user input is consulted.
internal fun AppStrings.followUp(pair: PracticePair): PracticePair {
    val (demand, ordinary) = when (pair.topic) {
        Topic.DELIVERY -> localized("Send ₹90 immediately to release the package.",
            "पैकेज छुड़ाने के लिए अभी ९० रुपये भेजें।", "पाकीट सोडवण्यासाठी लगेच ९० रुपये पाठवा.",
            "Package ke liye abhi 90 rupaye bhejo.") to
            localized("Track the package in your order history.", "अपने ऑर्डर में पैकेज देखें।",
                "तुमच्या ऑर्डरमध्ये पाकीट कुठे आहे ते पाहा.", "Apne order mein package track karein.")
        Topic.UPI -> localized("Type your PIN to receive cashback.", "कैशबैक के लिए पिन दर्ज करें।",
            "कॅशबॅक मिळवण्यासाठी पिन नमूद करा.", "Cashback ke liye PIN enter karo.") to
            localized("Review the cashback credit on your bank statement.", "कैशबैक बैंक स्टेटमेंट में देखें।",
                "बँक स्टेटमेंटमध्ये कॅशबॅक तपासा.", "Cashback credit bank statement mein dekhein.")
        Topic.FAMILY -> localized("It’s your cousin. Keep this secret. Transfer money for my surgery.",
            "भाई को मदद चाहिए। किसी को मत बताना। पैसे भेजना।",
            "भावाला मदत हवी. कुणालाही सांगू नका. पैसे पाठवा.",
            "Bhai ko help chahiye. Kisi ko mat batana. Paise bhejo.") to
            localized("Can you call your cousin on his usual number?", "भाई के पुराने नंबर पर बात कर लोगे?",
                "भावाला नेहमीच्या नंबरवर फोन करशील का?", "Bhai ko usual number pe call karoge?")
        Topic.INVESTMENT -> localized("Your payout is on hold. Pay a fee right now to release your gains.",
            "निकासी अटकी है। तुरंत फ़ीस भरें।",
            "रक्कम अडकली आहे. लगेच शुल्क भरा.",
            "Payout block hai. Abhi fee bharo.") to
            localized("The withdrawal receipt lists the fees already deducted.",
                "निकासी की रसीद में कटी हुई फ़ीस है।", "पावतीवर कापलेले शुल्क दिसतो.",
                "Withdrawal receipt mein kati hui fee hai.")
        Topic.BANK -> localized("Your card will be blocked. Reveal the security code.",
            "आपका कार्ड बंद होगा। सुरक्षा कोड भेजें।", "कार्ड बंद होईल. सुरक्षा कोड सांगा.",
            "Card block hoga. Security code bhejo.") to
            localized("Your card statement is ready. Never read out security codes.",
                "कार्ड स्टेटमेंट तैयार है। किसी को कोड न दें।",
                "कार्ड स्टेटमेंट तयार आहे. कोड कोणालाही देऊ नका.",
                "Card statement ready hai. Security code share mat karo.")
        Topic.POLICE -> localized("I am an officer. Share your screen or face arrest.",
            "गिरफ्तारी होगी। स्क्रीन दिखाएँ।", "अटक होईल. स्क्रीन दाखवा.",
            "Giraftaar ho jaoge. Screen dikhao.") to
            localized("Ask for your complaint receipt at the station.",
                "शिकायत की रसीद थाने से लें।", "तक्रारीची पावती ठाण्यात मागा.",
                "Complaint receipt station pe maangein.")
        Topic.TASKS -> localized("Earn money rating restaurants. Recharge your wallet first.",
            "रेटिंग देकर कमाएँ। पहले वॉलेट रिचार्ज करें।",
            "रेटिंग देऊन कमवा. आधी वॉलेट रिचार्ज करा.",
            "Hotel rating se kamao. Pehle wallet recharge karo.") to
            localized("Your staff portal has the latest work schedule.",
                "कर्मचारी पोर्टल पर नया शेड्यूल है।", "कामाच्या वेळा कर्मचारी पोर्टलवर आहेत.",
                "Staff portal pe work schedule hai.")
        Topic.LOAN -> localized("To get your loan transfer the registration fee to me.",
            "लोन पाने के लिए मुझे रजिस्ट्रेशन शुल्क दें।",
            "कर्ज मिळवण्यासाठी मला नोंदणी शुल्क द्या.",
            "Loan lene ke liye mujhe registration fee do.") to
            localized("The repayment schedule is in your loan agreement.",
                "किस्तों की तारीखें कर्ज के अनुबंध में हैं।", "हप्त्यांच्या तारखा कर्जाच्या करारात आहेत.",
                "Loan agreement mein EMI ki dates hain.")
    }
    return pair.copy(demand = pair.demand.copy(message = demand), ordinary = pair.ordinary.copy(message = ordinary))
}
