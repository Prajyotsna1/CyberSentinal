package com.example.scamcallmonitor.ui

import com.example.scamcallmonitor.detection.check.Exposure

internal fun AppStrings.localized(en: String, hi: String, mr: String, mixed: String) = when (this) {
    AppStrings.HI -> hi
    AppStrings.MR -> mr
    AppStrings.HINGLISH -> mixed
    else -> en
}

internal val AppStrings.amountConflict get() = localized(
    "The amounts differ. Check the request against the original. The screenshot amount is unverified.",
    "रकम अलग है। मूल अनुरोध से मिलाएँ। स्क्रीनशॉट की रकम की पुष्टि नहीं हुई है।",
    "रकमा वेगळ्या आहेत. मूळ विनंतीशी तुलना करा. स्क्रीनशॉटमधील रकमेची खात्री झालेली नाही.",
    "Rakam alag hai. Original request se milaayein. Screenshot ki rakam verify nahin hui hai.")

internal fun AppStrings.recoveryQuestion(exposures: Set<Exposure>) = when (exposures.singleOrNull()) {
    Exposure.SECRET -> localized("Did you share a private code or password?", "क्या आपने निजी कोड या पासवर्ड बताया?",
        "तुम्ही गुप्त कोड किंवा पासवर्ड सांगितला का?", "Kya aapne private code ya password bataya?")
    Exposure.MONEY -> localized("Did you pay or see a debit?", "क्या आपने भुगतान किया या पैसे कटे?",
        "तुम्ही पैसे दिले किंवा खात्यातून पैसे गेले का?", "Kya aapne payment ki ya paise kate?")
    Exposure.SCREEN -> localized("Did you give someone access to your screen?", "क्या आपने किसी को अपनी स्क्रीन दिखाई?",
        "तुम्ही कोणाला स्क्रीनचा ॲक्सेस दिला का?", "Kya aapne kisi ko screen ka access diya?")
    null -> localized("Did this happen to you?", "क्या यह आपके साथ हुआ?", "हे तुमच्यासोबत घडले का?", "Kya aapke saath aisa hua?")
}
internal val AppStrings.openRecovery get() = localized("Yes, show recovery steps", "हाँ, अब क्या करें दिखाएँ",
    "होय, पुढील उपाय दाखवा", "Haan, agle steps dikhaayein")
internal val AppStrings.linkUnchecked get() = localized("Link destination not checked", "लिंक कहाँ जाता है इसकी जाँच नहीं हुई",
    "लिंक कुठे जाते हे तपासलेले नाही", "Link kahaan jaata hai, check nahin hua")
