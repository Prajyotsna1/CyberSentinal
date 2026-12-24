package com.example.scamcallmonitor.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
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
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(s.title, color = CsColors.Accent, fontWeight = FontWeight.SemiBold)
        Text(formatted ?: s.missingAmount, color = CsColors.TextPrimary, fontSize = 23.sp, fontWeight = FontWeight.Bold)
        Text("${s.payee} ${request.maskedPayee}", color = CsColors.TextSecondary, fontSize = 14.sp)
    }
}

@Composable
internal fun PaymentReview(request: UpiRequest, intent: PaymentIntent, onIntent: (PaymentIntent) -> Unit) {
    val s = LocalStrings.current.payment
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        PaymentDetails(request)
        Text(s.question, color = CsColors.TextPrimary)
        PaymentChoices(intent, onIntent)
    }
}

@Composable
internal fun PaymentChoices(intent: PaymentIntent, onIntent: (PaymentIntent) -> Unit) {
    val s = LocalStrings.current.payment
    FlowRow(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        PaymentIntent.entries.forEach { option ->
            val label = when (option) {
                PaymentIntent.PAY -> s.pay
                PaymentIntent.RECEIVE -> s.receive
                PaymentIntent.UNSURE -> s.unsure
            }
            FilterChip(
                selected = option == intent,
                onClick = { onIntent(option) },
                modifier = Modifier.heightIn(min = 48.dp),
                label = { Text(label) },
                colors = FilterChipDefaults.filterChipColors(
                    labelColor = CsColors.TextPrimary,
                    selectedContainerColor = CsColors.Accent,
                    selectedLabelColor = CsColors.OnAccent
                )
            )
        }
    }
}
