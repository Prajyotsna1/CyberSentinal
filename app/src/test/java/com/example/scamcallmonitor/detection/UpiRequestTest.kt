package com.example.scamcallmonitor.detection

import org.junit.Assert.*
import org.junit.Test

class UpiRequestTest {
    private val base = "upi://pay?pa=sample%40bank"

    @Test fun refundMismatchIsReversible() {
        val payment = requireNotNull(UpiRequest.parse("$base&pn=Untrusted&am=2000.00&cu=INR"))
        assertEquals(200000L, payment.paise)
        assertEquals(PaymentAdvice.STOP, payment.advice(PaymentIntent.RECEIVE))
        assertEquals(PaymentAdvice.VERIFY, payment.advice(PaymentIntent.PAY))
        assertEquals(PaymentAdvice.ASK, payment.advice(PaymentIntent.UNSURE))
        assertFalse(payment.toString().contains("Untrusted"))
        assertFalse(payment.toString().contains("sample"))
    }

    @Test fun amountIsOptionalAndNeverRounded() {
        assertNull(requireNotNull(UpiRequest.parse(base)).paise)
        assertEquals(1L, UpiRequest.parse("$base&am=0.01")?.paise)
        assertEquals(1234L, UpiRequest.parse("$base&am=12.34")?.paise)
        assertNull(UpiRequest.parse("$base&am=0.009"))
    }

    @Test fun q05_invalidEncodingControlAndDisguisedFields() {
        for (suffix in listOf("&pn=%20", "&pn=%E2%80%AEhidden", "&tn=%C3%28", "&tn=%7F",
            "&am=1%262", "&pa=ab%40bank", "&am=12&am=12", "&cu=INR;", "&am=%2520",
            "&am=2.5&mam=1", "&tn=1%3Fam%3D2", "&am=92233720368547758.08")) {
            assertNull(suffix, UpiRequest.parse(base + suffix))
        }
        assertEquals(Long.MAX_VALUE, UpiRequest.parse("$base&am=92233720368547758.07")?.paise)
    }

    @Test fun ambiguousOrUnsupportedPaymentsAreRejected() {
        listOf("upi://pay", "upi://pay?pa=bad", "upi://pay?pa=foo@@bar", "upi://pay?pa=abc%2540bank",
            "https://pay?pa=sample@bank", "upi://collect?pa=sample@bank", "$base&pa=another@bank",
            "$base&PA=sample@bank", "$base&%70a=sample@bank", "$base&cu=USD", "$base&am=1&am=2",
            "$base&am=-2", "$base&am=0", "$base&am=1e2", "$base&am=+1", "$base&am=",
            "$base&am=10#fragment", "$base&pn=%ZZ", "$base&tn=%0A", "$base&am=922337203685477581",
            "$base&pn=" + "x".repeat(20_000), "$base&tn=%26am%3D12", "$base&cu=INR&cu=INR"
        ).forEach { assertNull(it, UpiRequest.parse(it)) }
    }
}
