package com.example.scamcallmonitor.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.scamcallmonitor.detection.PaymentIntent
import com.example.scamcallmonitor.detection.UpiRequest
import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Locale

data class PaymentStrings(
    val title: String, val missingAmount: String, val payee: String, val question: String,
    val pay: String, val receive: String, val unsure: String,
    val stop: String, val verify: String, val ask: String,
    val invalid: String, val tooLong: String, val newCheck: String, val pickQr: String
)

@Composable
internal fun PaymentDetails(request: UpiRequest) {
    val s = LocalStrings.current.payment
    val formatted = remember(request) {
        request.paise?.let { amount ->
            val format = NumberFormat.getNumberInstance(Locale.forLanguageTag("en-IN"))
            format.minimumFractionDigits = 2
            format.maximumFractionDigits = 2
            "₹" + format.format(BigDecimal.valueOf(amount, 2))
        }
    }
    Column(Modifier.fillMaxWidth().glassPanel(CsColors.Safe, vivid = true)
        .padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SectionTitle(s.title, Icons.Outlined.AccountBalanceWallet, CsColors.Safe)
        Text(formatted ?: s.missingAmount, color = CsColors.TextPrimary,
            style = if (formatted == null) MaterialTheme.typography.titleMedium else
                MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = "tnum"))
        Text("${s.payee} ${request.maskedPayee}", color = CsColors.TextSecondary, fontSize = 14.sp)
    }
}

@Composable
internal fun PaymentReview(request: UpiRequest, intent: PaymentIntent, onIntent: (PaymentIntent) -> Unit) {
    val s = LocalStrings.current.payment
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PaymentDetails(request)
        Text(s.question, Modifier.semantics { heading() }, color = CsColors.TextPrimary,
            style = MaterialTheme.typography.titleMedium)
        PaymentChoices(intent, onIntent)
    }
}

@Composable
internal fun PaymentChoices(intent: PaymentIntent, onIntent: (PaymentIntent) -> Unit) {
    val s = LocalStrings.current.payment
    val options = PaymentIntent.entries
    val labels = options.map {
        when (it) {
            PaymentIntent.PAY -> s.pay
            PaymentIntent.RECEIVE -> s.receive
            PaymentIntent.UNSURE -> s.unsure
        }
    }
    GlassSegments(labels, options.indexOf(intent), role = Role.RadioButton) { onIntent(options[it]) }
}
