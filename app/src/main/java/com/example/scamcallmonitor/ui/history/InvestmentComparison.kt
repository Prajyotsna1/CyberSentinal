package com.example.scamcallmonitor.ui.history

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.CompareArrows
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.*
import com.example.scamcallmonitor.history.CheckSummary
import com.example.scamcallmonitor.history.InvestmentReview
import com.example.scamcallmonitor.history.InvestmentReview.Pattern
import com.example.scamcallmonitor.ui.*
import java.util.UUID

internal class InvestmentStrings(s: AppStrings) {
    val title = s.localized("Compare investment checks", "निवेश की जाँचें मिलाएँ", "गुंतवणुकीच्या तपासण्यांची तुलना करा", "Investment checks milaayein")
    val intro = s.localized(
        "Choose at least two checks about the same offer. Only the labels shown here are compared, in the order you saved them. Closing clears the comparison.",
        "एक ही प्रस्ताव की कम से कम दो जाँचें चुनें। केवल यहाँ दिख रहे संकेत सहेजने के क्रम में मिलाए जाएँगे। बंद करने पर तुलना मिट जाएगी।",
        "एकाच ऑफरच्या किमान दोन तपासण्या निवडा. इथे दिसणाऱ्या खुणांची जतन केलेल्या क्रमाने तुलना होईल. बंद केल्यावर तुलना मिटेल.",
        "Ek hi offer ke kam se kam do checks chunein. Sirf yahan dikh rahe labels save karne ke order mein compare honge. Band karte hi comparison mitega.")
    val consent = s.localized("Same offer · Compare now", "एक ही प्रस्ताव है · तुलना करें", "एकच ऑफर आहे · तुलना करा", "Ek hi offer hai · Compare karein")
    private val selected = s.localized("Selected", "चुनी गई जाँचें", "निवडलेल्या तपासण्या", "Chune hue checks")
    fun count(n: Int) = "$selected · $n"
    val edit = s.localized("Change selection", "चयन बदलें", "निवड बदला", "Selection badlein")
    val payment = s.localized(
        "A later check asks for money. A promise of earnings or a blocked withdrawal followed by another payment request can be a scam. Pause and verify before paying.",
        "बाद की जाँच में पैसे माँगे गए हैं। कमाई के वादे या रुकी हुई निकासी के बाद पैसे माँगना धोखा हो सकता है। भुगतान रोककर खुद जाँचें।",
        "पुढच्या तपासणीत पैसे मागितले आहेत. कमाईचे आश्वासन किंवा अडकलेले पैसे यानंतर आणखी पैसे मागणे ही फसवणूक असू शकते. थांबा आणि स्वतः खात्री करा.",
        "Baad ke check mein paise maange hain. Kamaai ke vaade ya atke withdrawal ke baad payment maangna scam ho sakta hai. Ruk kar khud verify karein.")
    val withdrawal = s.localized(
        "An earnings offer was followed by a withdrawal message. Check the terms independently before sending any more money.",
        "कमाई के प्रस्ताव के बाद निकासी का संदेश आया। और पैसे भेजने से पहले शर्तें खुद जाँचें।",
        "कमाईच्या ऑफरनंतर पैसे काढण्याचा संदेश आला. आणखी पैसे पाठवण्यापूर्वी अटी स्वतः तपासा.",
        "Kamaai ke offer ke baad withdrawal ka message aaya. Aur paise bhejne se pehle terms khud check karein.")
    val none = s.localized(
        "These labels don’t show a sequence of an offer and a later demand. The offer is still unverified.",
        "इन संकेतों में प्रस्ताव के बाद माँग का क्रम नहीं दिखा। प्रस्ताव की पुष्टि अभी नहीं हुई है।",
        "या खुणांमध्ये ऑफरनंतर मागणी असा क्रम दिसला नाही. ऑफरची खात्री झालेली नाही.",
        "In labels mein offer ke baad demand ka pattern nahi dikha. Offer abhi verify nahi hua.")
}

@Composable
internal fun InvestmentComparison(rows: List<CheckSummary>, close: () -> Unit) {
    val s = LocalStrings.current
    val copy = remember(s) { InvestmentStrings(s) }
    val labels = remember(s) { SummaryStrings(s) }
    val candidates = remember(rows) {
        val now = System.currentTimeMillis()
        rows.filter { InvestmentReview.eligible(it, now) }.sortedBy { it.savedAt }
    }
    var selected by remember(rows) { mutableStateOf(emptySet<UUID>()) }
    var result by remember(rows) { mutableStateOf<Pattern?>(null) }
    fun back() { if (result != null) result = null else close() }
    fun describe(row: CheckSummary) = date(row.savedAt) + "\n" +
        InvestmentReview.cues(row).joinToString(" · ") { labels.label(it) }
    Dialog(onDismissRequest = ::back, properties = DialogProperties(
        usePlatformDefaultWidth = false, securePolicy = SecureFlagPolicy.SecureOn)) {
        Box(Modifier.fillMaxSize().sentinelBackdrop()) {
            Column(Modifier.safeDrawingPadding().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(copy.title, Modifier.semantics { heading(); paneTitle = copy.title },
                    style = MaterialTheme.typography.headlineSmall)
                val pattern = result
                if (pattern == null) {
                    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        item { Text(copy.intro, Modifier.padding(bottom = 6.dp), color = CsColors.TextSecondary) }
                        items(candidates, key = { it.id }) { row ->
                            Include(describe(row), row.id in selected) {
                                selected = if (it) selected + row.id else selected - row.id
                            }
                        }
                    }
                    Text(copy.count(selected.size), Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        color = CsColors.TextSecondary)
                    GlowButton(copy.consent, onClick = {
                        result = InvestmentReview.compare(rows, selected, confirmed = true, now = System.currentTimeMillis())
                        if (result == null) close()
                    }, enabled = selected.size >= 2, icon = Icons.AutoMirrored.Outlined.CompareArrows)
                } else {
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        val neutral = pattern == Pattern.NO_SEQUENCE
                        val tint = if (neutral) CsColors.Accent else CsColors.Warn
                        Column(Modifier.fillMaxWidth().glassPanel(tint).padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            IconTile(if (neutral) Icons.Outlined.Info else Icons.Outlined.WarningAmber, tint)
                            Text(when (pattern) {
                                Pattern.EXTRA_PAYMENT -> copy.payment
                                Pattern.WITHDRAWAL_PROBLEM -> copy.withdrawal
                                Pattern.NO_SEQUENCE -> copy.none
                            }, Modifier.semantics { heading(); liveRegion = LiveRegionMode.Polite },
                                style = MaterialTheme.typography.titleMedium,
                                color = if (neutral) CsColors.TextPrimary else CsColors.Warn)
                        }
                        SectionTitle(copy.count(selected.size), Icons.Outlined.History)
                        candidates.filter { it.id in selected }.forEach {
                            Text(describe(it), Modifier.fillMaxWidth().glassPanel(radius = 18.dp).padding(14.dp),
                                style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                    OutlinedButton(onClick = ::back, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text(copy.edit)
                    }
                }
                TextButton(onClick = close, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(s.close) }
            }
        }
    }
}
