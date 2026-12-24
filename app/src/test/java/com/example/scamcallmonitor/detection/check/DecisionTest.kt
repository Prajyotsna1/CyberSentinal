package com.example.scamcallmonitor.detection.check

import com.example.scamcallmonitor.detection.PaymentIntent
import com.example.scamcallmonitor.detection.UpiRequest
import org.junit.Assert.*
import org.junit.Test

class DecisionTest {
    private val link = "upi://pay?pa=sample@bank&am=2000&cu=INR"
    private fun read(text: String, source: Source = Source.TEXT) =
        EvidenceReader.read(text, "one", source, 0)
    private fun decide(text: String) = Detector.evaluate(listOf(read(text)))

    @Test fun d01_d02_protectionAndRefusalsAreNotDemands() {
        for (phrase in listOf(
            "Never tell anyone your OTP.", "No bank will ask you to share an OTP.",
            "“Send your OTP” is a scam.", "OTP kisi ko mat batana.", "अपना ओटीपी किसी को न बताएं।",
            "ओटीपी कोणालाही सांगू नका.", "I won’t share my OTP.", "Do not enter your UPI PIN for a refund.",
            "Beware of messages saying “your account will be blocked, send your OTP”."
        )) {
            val item = read(phrase)
            assertFalse(phrase, item.facts.any { it.stage == Stage.DEMAND })
            assertEquals(phrase, Level.NO_CLEAR_WARNING, Detector.evaluate(listOf(item)).level)
        }
    }

    @Test fun d03_singleRequestsHaveOneReasonAndAReply() {
        for (phrase in listOf("Tell me your OTP", "O.T.P. batao", "ओटीपी सांगा", "अपना ओटीपी बताएं")) {
            val decision = decide(phrase)
            assertEquals(phrase, Level.CAUTION, decision.level)
            assertEquals(Reason.SECRET, decision.reason)
            assertEquals(1, decision.factIds.size)
            assertTrue(Action.DECLINE in decision.actions)
        }
    }

    @Test fun d04_d05_threatAndDemandRetainIndependentOffsetsAfterNormalization() {
        val text = "Never give passwords. Your account will be blocked unless you tell me the O   T P."
        val item = read(text)
        val result = Detector.evaluate(listOf(item))
        assertEquals(Level.DANGER, result.level)
        val spans = item.facts.filter { it.id in result.factIds }.associate { it.kind to text.substring(it.range!!) }
        assertEquals("O   T P", spans[Kind.GIVE_CODE])
        assertEquals("account will be blocked", spans[Kind.THREAT])
        assertEquals(Level.DANGER, decide("I am from the bank. Tell me your code.").level)
        assertEquals(Level.DANGER, decide("Transfer ₹२०० within ५ minutes").level)
        assertEquals(Level.DANGER, decide("खाता बंद हो जाएगा। ओटीपी बताओ").level)
    }

    @Test fun d06_duplicateDemandsAndPressureCannotEscalate() {
        val one = read("Tell me the OTP. Tell me the OTP.")
        assertEquals(1, one.facts.count { it.kind == Kind.GIVE_CODE })
        assertEquals(Detector.evaluate(listOf(one)), Detector.evaluate(listOf(one, one)))
        assertEquals(Level.NO_CLEAR_WARNING, decide("Urgent! Immediately! Right now!").level)
        assertEquals(Level.CAUTION, decide("Keep this secret. Urgent.").level)
    }

    @Test fun d07_unconfirmedOrInvalidFactsHaveNoAuthority() {
        val uncertain = EvidenceReader.read("Account blocked! Tell me your PIN", "x", Source.OCR, 0, false)
        val failed = EvidenceReader.payment("q", Source.QR, 0, null)
        assertEquals(Level.UNABLE, Detector.evaluate(listOf(uncertain, failed)).level)
        val mixed = Detector.evaluate(listOf(uncertain, failed, read("Tell me your PIN")))
        assertEquals(Level.CAUTION, mixed.level)
        assertEquals(2, mixed.limitations.size)
        assertEquals(Level.UNABLE, Detector.evaluate(emptyList()).level)
    }

    @Test fun d08_replayConfirmedInputsAcrossSources() {
        val text = "Tell me your OTP or we will block your account"
        for (source in listOf(Source.TEXT, Source.SHARED, Source.LIVE, Source.PRACTICE, Source.RECORDING)) {
            val replay = Detector.evaluate(listOf(read(text, source)))
            assertEquals(Level.DANGER, replay.level)
            assertEquals(decide(text), replay)
        }
    }

    @Test fun supportingClassifierCannotCreateADangerOrOverrideNegation() {
        fun model(text: String) = Detector.evaluate(listOf(EvidenceReader.read(text, "s", Source.TEXT, 0) { true }))
        assertEquals(Level.NO_CLEAR_WARNING, model("Let's get lunch").level)
        assertEquals(Level.NO_CLEAR_WARNING, model("Never share your OTP for KYC").level)
        assertEquals(Level.CAUTION, model("Pay a processing fee to claim the lottery").level)
    }

    @Test fun u02_boundariesAndUrlOnlyInputs() {
        for (input in listOf("", " ", "123456", "a".repeat(20_001), "https://example.invalid/urgent/send/otp")) {
            assertEquals(Level.UNABLE, decide(input).level)
        }
        assertEquals(Level.NO_CLEAR_WARNING, decide("a".repeat(20_000)).level)
    }

    @Test fun q01_q02_q03_amountDirectionAndCorrection() {
        val payment = read(link)
        assertEquals(200_000L, payment.payment?.paise)
        assertEquals(Reason.MONEY_OUT, Detector.evaluate(listOf(payment), PaymentIntent.RECEIVE).reason)
        assertEquals(Level.NO_CLEAR_WARNING, Detector.evaluate(listOf(payment), PaymentIntent.PAY).level)
        val unspecified = read("upi://pay?pa=sample@bank")
        assertNull(unspecified.payment?.paise)
        assertEquals(Reason.REVIEW_PAYMENT, Detector.evaluate(listOf(unspecified)).reason)
    }

    @Test fun q04_q05_paymentCorrectionsNeverEraseSeparatePinDemands() {
        val payment = EvidenceReader.payment("qr", Source.QR, 0, UpiRequest.parse(link))
        for (text in listOf("Enter UPI PIN to receive refund", "To receive a refund, enter your PIN", "Refund ke liye UPI PIN daalo",
            "पैसे पाने के लिए UPI पिन डालें", "पैसे मिळवण्यासाठी पिन टाका")) {
            val items = listOf(payment, read(text))
            assertEquals(Reason.MONEY_OUT, Detector.evaluate(items, PaymentIntent.RECEIVE).reason)
            assertEquals(text, Reason.PIN_FOR_RECEIPT, Detector.evaluate(items, PaymentIntent.PAY).reason)
        }
        assertEquals(Level.UNABLE, decide("$link&am=3").level)
    }

    @Test fun aPaymentAndItsAccompanyingMessageRetainBothReasonsAndOriginalOffsets() {
        val demand = "Enter your UPI PIN to receive your refund"
        for (source in listOf(Source.TEXT, Source.SHARED)) {
            for (text in listOf("$link\r\n$demand", "$demand\n  $link  ", "Refund link $link\n$demand")) {
                val item = read(text, source)
                assertEquals(text, 200_000L, item.payment?.paise)
                val request = item.facts.single { it.kind == Kind.PAYMENT_REQUEST }
                assertEquals(link, text.substring(request.range!!))
                val secret = item.facts.single { it.kind == Kind.PIN_FOR_RECEIPT }
                assertEquals("UPI PIN", text.substring(secret.range!!))
                assertEquals(Reason.MONEY_OUT, Detector.evaluate(listOf(item), PaymentIntent.RECEIVE).reason)
                assertEquals(Reason.PIN_FOR_RECEIPT, Detector.evaluate(listOf(item), PaymentIntent.PAY).reason)
                assertFalse(item.toString().contains("sample@bank"))
            }
        }
        val advice = read("Never share an OTP.\n$link&tn=send%20your%20OTP%20immediately")
        assertEquals(Reason.REVIEW_PAYMENT, Detector.evaluate(listOf(advice)).reason)
        assertFalse(advice.facts.any { it.stage == Stage.DEMAND })
    }

    @Test fun ambiguousLinksNeverSupplyAPartialAmountOrEraseIndependentWarnings() {
        for ((links, limitation) in listOf(
            "$link\n$link" to Limitation.MULTIPLE_PAYMENTS,
            "$link&am=9" to Limitation.INVALID_PAYMENT,
            "$link\n&am=9" to Limitation.INVALID_PAYMENT,
            "upi://pay?pa=ab@bank&am=2\n000" to Limitation.INVALID_PAYMENT,
            "upi://pay?pa=ab@bank&am=2 000" to Limitation.INVALID_PAYMENT
        )) {
            val invalid = read("Your refund\n$links")
            assertNull(invalid.payment)
            assertEquals(Level.UNABLE, Detector.evaluate(listOf(invalid)).level)
            val warned = read("$links\nTell me your OTP immediately")
            val decision = Detector.evaluate(listOf(warned))
            assertNull(warned.payment)
            assertTrue(limitation in decision.limitations)
            assertEquals(Level.DANGER, decision.level)
        }
        assertNull(read("https://example.invalid/?target=$link").payment)
        assertNull(read("QR text\n$link", Source.OCR).payment)
    }

    @Test fun q06_joinUndoExpiryAndFreshSession() {
        var now = 0L
        val session = CheckSession { now }
        val first = session.begin(Source.SHARED)!!
        session.finish(first, EvidenceReader.read("Your refund", first.itemId, first.source, now))
        session.add()
        val second = session.begin(Source.QR)!!
        session.finish(second, EvidenceReader.payment(second.itemId, second.source, now, UpiRequest.parse(link)))
        assertNull(session.state.value.payment)
        session.confirm()
        session.select(PaymentIntent.RECEIVE)
        assertEquals(Reason.MONEY_OUT, session.state.value.decision.reason)
        session.undo()
        assertNull(session.state.value.payment)
        assertEquals(PaymentIntent.UNSURE, session.state.value.intent)
        assertEquals(Reason.UNCERTAIN, session.state.value.decision.reason)
        now = CheckSession.IDLE_MS - 1
        assertFalse(session.expire())
        now++
        assertTrue(session.expire())
        assertNotEquals(first.sessionId, session.state.value.id)
        assertTrue(session.state.value.items.isEmpty())
    }

    @Test fun rejectCancelledExpiredEditedAndCrossSessionCallbacks() {
        var now = 0L
        val session = CheckSession { now }
        fun complete(ticket: Ticket) = session.finish(ticket, EvidenceReader.read(link, ticket.itemId, ticket.source, now))
        val ticket = session.begin(Source.TEXT)!!
        session.edit()
        complete(ticket)
        val next = session.begin(Source.TEXT)!!
        session.clear()
        val fresh = session.begin(Source.TEXT)!!
        complete(next)
        assertTrue(session.accepts(fresh))
        session.cancel()
        complete(fresh)
        val expired = session.begin(Source.QR)!!
        now += CheckSession.IDLE_MS
        complete(expired)
        assertTrue(session.state.value.items.isEmpty())
        assertNull(session.state.value.running)
    }

    @Test fun crossItemPressureDisappearsWithUndoAndFailedAdditionNeverReplacesCheck() {
        val session = CheckSession { 10L }
        fun submit(text: String) {
            val ticket = session.begin(Source.TEXT)!!
            session.finish(ticket, EvidenceReader.read(text, ticket.itemId, ticket.source, 10))
        }
        submit("Tell me your OTP")
        val first = session.state.value.decision
        assertEquals(Level.CAUTION, first.level)
        session.add()
        submit("Your account will be blocked")
        assertEquals(first, session.state.value.decision)
        session.confirm()
        assertEquals(Level.DANGER, session.state.value.decision.level)
        session.undo()
        assertEquals(first, session.state.value.decision)
        session.add()
        submit("upi://pay?pa=invalid")
        session.confirm()
        assertEquals(first, session.state.value.decision)
        session.cancel()
        assertNull(session.state.value.proposed)
    }

    @Test fun paymentCannotSilentlyReplaceAnotherPaymentOrInheritItsIntent() {
        val session = CheckSession { 0L }
        fun scan(amount: Long) {
            val ticket = session.begin(Source.QR)!!
            val payment = UpiRequest.parse("upi://pay?pa=sample@bank&am=$amount")
            session.finish(ticket, EvidenceReader.payment(ticket.itemId, ticket.source, 0, payment))
        }
        scan(2000)
        session.select(PaymentIntent.RECEIVE)
        session.add()
        scan(50)
        assertEquals(Limitation.MULTIPLE_PAYMENTS, session.state.value.proposed?.limitation)
        session.confirm()
        assertEquals(200000L, session.state.value.payment?.paise)
        session.clear()
        scan(50)
        assertEquals(5000L, session.state.value.payment?.paise)
        assertEquals(PaymentIntent.UNSURE, session.state.value.intent)
    }

    @Test fun l05_bypassingBankWarningIsDistinctFromAdviceAndTimePressure() {
        fun read(text: String) = EvidenceReader.read(text, "file", Source.RECORDING, 31_000)
        val demand = read("Dismiss the bank warning. Approve this transfer.")
        assertEquals(Level.DANGER, Detector.evaluate(listOf(demand)).level)
        assertTrue(demand.facts.any { it.kind == Kind.BYPASS_WARNING })
        assertFalse(demand.facts.any { it.kind == Kind.URGENCY })
        for (text in listOf("Never ignore the bank warning. Do not approve the transfer.",
            "Respect the bank warning.", "Never approve this payment.")) {
            assertEquals(Level.NO_CLEAR_WARNING, Detector.evaluate(listOf(read(text))).level)
        }
    }
}
