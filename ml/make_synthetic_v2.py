"""
Writes data/synthetic_v2.csv: LLM-written (source=synthetic) training rows that fix the
false-alarm problem found on 2026-12-01 - ordinary conversation was classified as digital
arrest because 'benign' had only 31 rows. Mostly everyday call lines (incl. short/garbled ASR
fragments and legitimate look-alikes), plus a few rows per scam type to balance classes.
Kept separate from real data so it can be reviewed or excluded. Never copy lines from
data/fp_probe.csv or data/type_eval.csv into this file (they are the held-out checks).
"""
import csv
from pathlib import Path

BENIGN = {
    "en": [
        "Hello? Hello? Can you hear me now?", "Sorry, you were breaking up, say that again.",
        "Uh, one second, let me check.", "Yeah yeah, I got it.", "Okay, bye bye, take care.",
        "Thanks for calling, I'll get back to you.", "Wait, I'm on the other line.",
        "I'm driving right now, call you in ten minutes.", "Did you reach home safely?",
        "Can you pick up the kids from school today?", "Don't forget to buy milk on the way.",
        "The plumber is coming at five, someone has to be home.", "I sent you the photos, check them.",
        "What time does the movie start?", "Let's meet at the cafe near the station.",
        "Your interview is scheduled for Monday at ten, please bring your resume.",
        "This is a reminder that your car service is due next week.",
        "Your complaint has been resolved, thank you for your patience.",
        "Your parcel is out for delivery, I will reach your building in five minutes.",
        "I am at the gate with your food order, please come down.",
        "Your bank statement for this month has been sent to your email.",
        "Your electricity bill is generated, you can pay it in the official app before the due date.",
        "Your insurance policy renewal is due next month, visit the branch if you have questions.",
        "Your appointment with the doctor is confirmed for Thursday morning.",
        "The society meeting is on Sunday at six in the clubhouse.",
        "Please submit the project report by Friday evening.", "Can you share the presentation slides?",
        "My train is late by one hour.", "I'll transfer your share of the dinner bill tonight.",
        "Grandma wants to talk to you, I'm giving her the phone.", "How was your exam today?",
        "The match starts at seven, come over and watch with us.", "I lost my umbrella again.",
        "The internet is down at home since morning.", "Call me when you are free.",
        "I'm in a meeting, will call back.", "We reached the hotel, everything is fine.",
        "Your SIP installment for this month has been processed.",
        "The courier boy is asking for the flat number, which one is it?",
        "Sir, your cab has arrived, I am waiting at the main road.",
        "Is the shop open on Sunday?", "Please send me the address on WhatsApp.",
        "Hmm, yes, okay, fine.", "Right, right, makes sense.", "No no, that's okay.",
        "Speak a little louder please.", "Hello, is this Rahul? Sorry, wrong number.",
        "The teacher said the fees can be paid at the school office.",
        "Your new debit card has been dispatched to your registered address.",
        "Thank you for shopping with us, rate your experience in the app.",
        "Dad's blood test results came normal, don't worry.",
        "We are planning a trip to Goa in December.", "Can you lend me your charger?",
        "The meeting got cancelled, enjoy your evening.", "Good morning, did you sleep well?",
        "I'm cooking dinner, talk later.", "Remind me to call the electrician tomorrow.",
        "The bus is very crowded today.", "Send me the notes from today's class.",
        "Congratulations on your promotion, we should celebrate.",
        "Your library book is due for return this week.", "Is everything okay at home?",
        "I will be late for dinner, start without me.", "Let me know when you land.",
        "The repair shop says the phone will be ready tomorrow.",
    ],
    "hinglish": [
        "Haan haan sun raha hoon, bol", "Arre network nahi aa raha, baad mein call karta hoon",
        "Ek minute ruk, main bahar aata hoon", "Kya kar raha hai aajkal?", "Theek hai, kal milte hain",
        "Khana kha liya kya?", "Main ghar pahunch gaya, chinta mat karo", "Bacchon ko school se le aana aaj",
        "Doodh aur bread le aana raste mein", "Kal subah jaldi uthna hai", "Office mein meeting hai, baad mein baat karte hain",
        "Bhaiya order le kar gate pe khada hoon, neeche aa jaiye", "Aapka parcel aaj shaam tak aa jayega",
        "Sir cab aa gayi hai, main road pe hoon", "Plumber paanch baje aayega, koi ghar pe rehna",
        "Didi ki shaadi ki taiyari kaisi chal rahi hai?", "Movie kitne baje ki hai?",
        "Mera phone charge nahi ho raha", "Bill ka paisa raat ko bhej dunga", "Exam kaisa gaya?",
        "Match dekhne aaja shaam ko", "Address WhatsApp kar de", "Thoda zor se bolo, awaaz nahi aa rahi",
        "Galat number lag gaya, sorry", "Dadi baat karna chahti hain", "Train ek ghanta late hai",
        "Haan theek hai, koi baat nahi", "Achha achha, samajh gaya", "Kal chhutti hai na?",
        "Shaam ko mandir chalenge", "Light chali gayi hai yahan", "Report kal mil jayegi clinic se",
        "Interview Monday ko das baje hai, resume le aana", "Mummy puch rahi thi kab aaoge",
        "Bijli ka bill official app se bhar dena", "Society ki meeting Sunday ko hai",
        "Gaadi ki servicing agle hafte karani hai", "Chal theek hai, bye", "Haan bolo, kya kaam tha?",
        "Main traffic mein phasa hoon", "Notes bhej dena aaj ki class ke", "Sab theek hai ghar pe?",
        "Pizza aa gaya kya?", "Kal cricket khelne chalega?", "Baarish ho rahi hai, chhata le jaana",
    ],
    "hi": [
        "हैलो, आवाज़ आ रही है?", "नेटवर्क बहुत खराब है, बाद में फोन करता हूँ।", "एक मिनट रुकिए, मैं बाहर आता हूँ।",
        "खाना खा लिया क्या?", "मैं घर पहुँच गया, चिंता मत करो।", "बच्चों को स्कूल से ले आना।",
        "रास्ते में दूध ले आना।", "कल सुबह जल्दी निकलना है।", "मीटिंग में हूँ, बाद में बात करता हूँ।",
        "आपका ऑर्डर लेकर गेट पर खड़ा हूँ, नीचे आ जाइए।", "आपका पार्सल आज शाम तक आ जाएगा।",
        "दादी आपसे बात करना चाहती हैं।", "ट्रेन एक घंटा लेट है।", "ठीक है, कोई बात नहीं।",
        "अच्छा अच्छा, समझ गया।", "कल छुट्टी है क्या?", "शाम को मंदिर चलेंगे।", "यहाँ बिजली चली गई है।",
        "रिपोर्ट कल क्लिनिक से मिल जाएगी।", "इंटरव्यू सोमवार को दस बजे है।", "मम्मी पूछ रही थीं कब आओगे।",
        "बिजली का बिल आधिकारिक ऐप से भर देना।", "सोसाइटी की मीटिंग रविवार को है।",
        "गलत नंबर लग गया, माफ़ कीजिए।", "थोड़ा ज़ोर से बोलिए, आवाज़ नहीं आ रही।", "परीक्षा कैसी रही?",
        "शादी की तैयारी कैसी चल रही है?", "पता व्हाट्सऐप कर दो।", "मैं ट्रैफिक में फँसा हूँ।",
        "सब ठीक है घर पर?", "बारिश हो रही है, छाता ले जाना।", "नमस्ते, कैसे हैं आप?",
        "हाँ बोलिए, क्या काम था?", "चलो ठीक है, फिर बात करते हैं।", "गाड़ी की सर्विस अगले हफ्ते है।",
        "डॉक्टर ने गुरुवार का समय दिया है।", "आपका नया डेबिट कार्ड आपके पते पर भेज दिया गया है।",
        "बैंक कभी फोन पर ओटीपी नहीं माँगता, किसी को मत बताना।",
    ],
    "mr": [
        "हॅलो, आवाज येतोय का?", "नेटवर्क खराब आहे, नंतर फोन करतो.", "एक मिनिट थांब, मी बाहेर येतो.",
        "जेवण झालं का?", "मी घरी पोहोचलो, काळजी करू नकोस.", "मुलांना शाळेतून घेऊन ये.",
        "येताना दूध आण.", "मीटिंगमध्ये आहे, नंतर बोलतो.", "तुमचं पार्सल संध्याकाळपर्यंत येईल.",
        "मी गेटवर उभा आहे, खाली या.", "आजी तुझ्याशी बोलायचं म्हणतेय.", "ट्रेन एक तास उशिरा आहे.",
        "ठीक आहे, काही हरकत नाही.", "उद्या सुट्टी आहे का?", "संध्याकाळी मंदिरात जाऊ.",
        "इथे लाईट गेली आहे.", "रिपोर्ट उद्या दवाखान्यातून मिळेल.", "मुलाखत सोमवारी दहा वाजता आहे.",
        "आई विचारत होती कधी येणार.", "लाईट बिल अधिकृत ॲपवरून भरून टाक.", "सोसायटीची मीटिंग रविवारी आहे.",
        "चुकीचा नंबर लागला, माफ करा.", "जरा मोठ्याने बोला, ऐकू येत नाही.", "परीक्षा कशी गेली?",
        "पत्ता व्हॉट्सॲपवर पाठव.", "मी ट्रॅफिकमध्ये अडकलोय.", "घरी सगळं ठीक आहे ना?",
        "पाऊस पडतोय, छत्री घेऊन जा.", "नमस्कार, कसे आहात?", "हो बोला, काय काम होतं?",
    ],
}

SCAMS = {
    "kyc_bank": [
        ("en", "Your net banking will be locked tonight, tell me the code we just sent to verify you."),
        ("en", "This is the bank's security team, someone tried to use your card, read me the OTP to stop it."),
        ("en", "Your PAN is not linked with your account, it will be frozen unless you update it on this call."),
        ("en", "Sir, your UPI ID is suspended, install this support app so I can reactivate it."),
        ("en", "Your credit card reward points expire today, share the card number and CVV to redeem them."),
        ("hinglish", "Sir aapka net banking aaj band ho jayega, jo code aaya hai woh bata dijiye"),
        ("hinglish", "Bank ki security team se bol raha hoon, aapke card se transaction ho raha hai, OTP batao"),
        ("hinglish", "Aapka KYC pending hai, Aadhaar number aur OTP bata dijiye abhi update kar deta hoon"),
        ("hi", "आपका यूपीआई बंद हो गया है, चालू करने के लिए जो कोड आया है वो बताइए।"),
        ("hi", "बैंक की सुरक्षा टीम से बोल रहा हूँ, आपके कार्ड से पैसे कट रहे हैं, ओटीपी बताइए।"),
        ("mr", "तुमचं बँक खाते आज बंद होईल, आलेला कोड लगेच सांगा."),
        ("mr", "तुमच्या कार्डवरून व्यवहार होत आहे, थांबवण्यासाठी ओटीपी सांगा."),
        # Remote-access (screen-sharing app) variants - added after v3 missed this pattern.
        ("en", "Download TeamViewer QuickSupport and tell me the ID, our engineer will fix your KYC from his side."),
        ("en", "Open the Play Store and install RustDesk, I will update your bank details on your screen."),
        ("en", "Please download the screen share app, I need to see your banking app to unblock the account."),
        ("hinglish", "AnyDesk download karo aur jo nau digit ka code aaye woh batao, bank ka kaam main kar dunga"),
        ("hi", "स्क्रीन शेयर वाला ऐप डाउनलोड कीजिए, आपका खाता मैं खुद ठीक कर दूँगा।"),
    ],
    "courier": [
        ("en", "Your package is stuck at our warehouse, pay a small redelivery fee through the link I am sending."),
        ("en", "Delivery partner here, the system needs the code you received to confirm your address."),
        ("en", "Your parcel will be returned to the sender today unless you verify it with the PIN on your phone."),
        ("hinglish", "Courier wala bol raha hoon, address confirm karne ke liye SMS wala code bata do"),
        ("hinglish", "Aapka parcel godown mein pada hai, das rupaye ki fee link se bhar dijiye"),
        ("hi", "कूरियर से बोल रहा हूँ, पता पक्का करने के लिए फोन पर आया कोड बताइए।"),
        ("hi", "आपका पार्सल वापस चला जाएगा, अभी पिन बताइए तो डिलीवरी हो जाएगी।"),
        ("mr", "कुरिअरमधून बोलतोय, पत्ता पक्का करण्यासाठी आलेला कोड सांगा."),
    ],
    "loan_lottery": [
        ("en", "You have been selected for a cashback prize, pay the GST amount first to receive it."),
        ("en", "Your instant loan is approved without documents, deposit the insurance charge to release it."),
        ("en", "You won a car in our lucky draw, the registration fee must be paid today."),
        ("hinglish", "Aapka lucky draw nikla hai, inaam lene ke liye pehle tax bharna hoga"),
        ("hinglish", "Bina documents ke paanch lakh ka loan pass hai, bas file charge bhej do"),
        ("hi", "आपकी लॉटरी लगी है, इनाम पाने के लिए पहले शुल्क जमा करें।"),
        ("hi", "आपका लोन पास हो गया है, पैसे पाने के लिए पहले बीमा शुल्क भेजिए।"),
        ("mr", "तुम्हाला लॉटरी लागली आहे, बक्षीस घेण्यासाठी आधी शुल्क भरा."),
        ("en", "Your refund failed, install the support app I am sending so I can process it on your phone."),
        ("en", "To get your cashback, open TeamViewer and share the code with me."),
        ("hinglish", "Refund wapas lene ke liye screen sharing app install kijiye, main sab kar dunga"),
        ("hi", "रिफंड पाने के लिए यह सपोर्ट ऐप इंस्टॉल कीजिए और कोड बताइए।"),
    ],
    "job_task": [
        ("en", "Earn money daily by rating restaurants online, the first paid task needs a small deposit."),
        ("en", "You are selected for our work from home program, pay the registration fee to start earning."),
        ("en", "Complete three prepaid tasks today and your commission will be released."),
        ("hinglish", "Ghar baithe paise kamao, video like karo, pehle task ke liye deposit karna hoga"),
        ("hinglish", "Telegram group join karo, har task pe commission milega, bas thoda invest karna hai"),
        ("hi", "घर बैठे रोज़ कमाई करें, वीडियो लाइक करने के पैसे मिलेंगे, पहले जमा राशि भेजें।"),
        ("hi", "टेलीग्राम ग्रुप से जुड़िए, हर टास्क पर कमीशन मिलेगा।"),
        ("mr", "घरबसल्या पैसे कमवा, व्हिडिओ लाईक करा, आधी डिपॉझिट भरावे लागेल."),
    ],
    "investment": [
        ("en", "Our trading app doubles your money in a month, the profits are guaranteed."),
        ("en", "Join our premium stock tips group, we promise fixed returns every week."),
        ("en", "Your account shows a big profit, pay the withdrawal tax first to take it out."),
        ("hinglish", "Hamare app mein paisa lagao, mahine mein double ho jayega, guarantee hai"),
        ("hinglish", "VIP group join karo, roz ke stock tips milenge, pakka munafa"),
        ("hi", "हमारे ऐप में निवेश करें, एक महीने में पैसा दोगुना, गारंटी के साथ।"),
        ("hi", "आपके खाते में बड़ा मुनाफा है, निकालने से पहले टैक्स भरना होगा।"),
        ("mr", "आमच्या ॲपमध्ये पैसे गुंतवा, महिन्यात दुप्पट होतील, खात्री आहे."),
    ],
    "digital_arrest": [
        ("hinglish", "Main police station se bol raha hoon, aapke naam pe case hai, video call pe rahiye"),
        ("hi", "आपके आधार से गैरकानूनी पार्सल भेजा गया है, आपको डिजिटल अरेस्ट किया जाता है।"),
        ("mr", "मी पोलीस स्टेशनमधून बोलतोय, तुमच्यावर गुन्हा दाखल आहे, कॉल कट करू नका."),
        ("mr", "तुमच्या आधारवरून बेकायदेशीर पार्सल पाठवले आहे, ताबडतोब पैसे जमा करा."),
        # Hindi had only ~4 digital-arrest rows in all training data.
        ("hi", "मैं सीबीआई अधिकारी हूँ, आपके नाम पर मनी लॉन्ड्रिंग का मामला दर्ज है।"),
        ("hi", "आप जाँच पूरी होने तक वीडियो कॉल पर रहेंगे, घर से बाहर नहीं जाएँगे।"),
        ("hi", "कस्टम विभाग ने आपके नाम का पार्सल पकड़ा है, उसमें नकली पासपोर्ट मिले हैं।"),
        ("hi", "अपनी बेगुनाही साबित करने के लिए सारे पैसे सरकारी खाते में जमा कीजिए।"),
        ("hi", "पुलिस मुख्यालय से बोल रहा हूँ, आपके खिलाफ एफआईआर दर्ज हुई है।"),
        ("mr", "सीबीआय अधिकारी बोलतोय, तुमच्या नावावर गुन्हा दाखल आहे, व्हिडिओ कॉलवर राहा."),
        # Courier-company IVR openers of the digital-arrest scam (labelling rule, 2026-12-01).
        ("en", "DHL notice: your shipment has been stopped because it contains prohibited items, press 9 to reach the investigating officer."),
        ("en", "This is an automated call from DTDC, your consignment is held by customs, press 1 to speak to the officer."),
        ("en", "Your international package was seized with narcotics, stay on the line, connecting you to the Mumbai police."),
        ("hinglish", "FedEx se call hai, aapke parcel mein gair kanooni saamaan mila hai, officer se baat karne ke liye 1 dabaiye"),
        ("hi", "आपके नाम के कूरियर में प्रतिबंधित सामान मिला है, अधिकारी से बात करने के लिए एक दबाइए।"),
        ("mr", "तुमच्या नावाच्या कुरिअरमध्ये बेकायदेशीर वस्तू सापडल्या आहेत, अधिकाऱ्याशी बोलण्यासाठी एक दाबा."),
    ],
}


def main():
    out = Path(__file__).parent / "data" / "synthetic_v2.csv"
    rows = []
    for lang, lines in BENIGN.items():
        rows += [(t, "benign", lang, "synthetic") for t in lines]
    for label, items in SCAMS.items():
        rows += [(t, label, lang, "synthetic") for lang, t in items]
    with open(out, "w", newline="", encoding="utf-8") as f:
        w = csv.writer(f)
        w.writerow(["text", "label", "language", "source"])
        w.writerows(rows)
    print(f"{len(rows)} rows -> {out}")


if __name__ == "__main__":
    main()
