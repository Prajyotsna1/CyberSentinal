package com.example.scamcallmonitor.detection

import com.example.scamcallmonitor.detection.OfflineScamScorer.Category
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConversationContextAnalyzerTest {

    private fun analyze(vararg lines: String) = ConversationContextAnalyzer.analyze(lines.toList())

    @Test
    fun vagueFollowUpAloneIsHarmless() {
        val ctx = analyze("Read it out to me quickly.")
        assertEquals(0, ctx.result.score)
        assertTrue(ctx.linkedFollowUps.isEmpty())
    }

    @Test
    fun followUpIsLinkedToCodeMentionedEarlier() {
        val ctx = analyze(
            "Sir I am calling from your bank, your KYC is pending.",
            "You will get a six digit code on your phone now.",
            "Okay, now read it out to me."
        )
        assertTrue(Category.OTP_REQUEST in ctx.result.matchedCategories)
        assertEquals(1, ctx.linkedFollowUps.size)
        assertEquals(1, ctx.linkedFollowUps[0].topicSentence)
        assertEquals(2, ctx.linkedFollowUps[0].followUpSentence)
        assertTrue(ConversationContextAnalyzer.SIGN_LINKED_CODE in ctx.result.reasons)
        // The last line alone scores 0; in context it is the most suspicious line.
        assertTrue(ctx.sentenceScores[2] >= 60)
    }

    @Test
    fun digitalArrestScriptSpreadOverSentencesGoesRed() {
        val ctx = analyze(
            "This is Mumbai Police crime branch.",
            "A parcel in your name was stopped.",
            "Hello, are you there?",
            "You will be arrested today.",
            "Don't tell your family.",
            "To close the case transfer the money to this safe account."
        )
        // No single sentence is anywhere near red on its own...
        assertTrue("isolated=${ctx.bestIsolatedScore}", ctx.bestIsolatedScore < 60)
        // ...but the whole call is: story -> pressure -> demand.
        assertTrue(ctx.followsScamScript)
        assertTrue("score=${ctx.result.score}", ctx.result.score >= HybridScamDecision.RULES_OVERRIDE)
        assertTrue(ctx.contextLift > 30)
        assertTrue(ConversationContextAnalyzer.SIGN_SCRIPT in ctx.result.reasons)
    }

    @Test
    fun signsFromEarlyInALongCallAreRemembered() {
        val filler = List(20) { "Yes sir, I understand, please continue." }
        val lines = listOf("I am calling from CBI, there is an arrest warrant against you.") + filler +
            listOf("Pay the penalty now.")
        val ctx = ConversationContextAnalyzer.analyze(lines)
        assertTrue(Category.AUTHORITY in ctx.result.matchedCategories)
        assertTrue(Category.ARREST_THREAT in ctx.result.matchedCategories)
        assertTrue(Category.PAYMENT in ctx.result.matchedCategories)
        assertTrue(ctx.result.score >= HybridScamDecision.RULES_OVERRIDE)
    }

    @Test
    fun repeatedDemandsAddInsisting() {
        val ctx = analyze("Tell me the OTP.", "Why are you waiting? Share the OTP now.")
        assertEquals(2, ctx.askCount)
        assertTrue(ConversationContextAnalyzer.SIGN_INSISTING in ctx.result.reasons)
    }

    @Test
    fun followUpTooFarFromTopicIsNotLinked() {
        val lines = listOf("Your code for the gym locker is on the receipt.") +
            List(ConversationContextAnalyzer.FOLLOW_UP_REACH + 1) { "Anyway, how was the trip?" } +
            listOf("Send it to me.")
        assertTrue(ConversationContextAnalyzer.analyze(lines).linkedFollowUps.isEmpty())
    }

    @Test
    fun protectiveOtpMentionDoesNotOpenATopic() {
        val ctx = analyze("Never share your OTP with anyone.", "Tell me that you understood.")
        assertTrue(ctx.linkedFollowUps.isEmpty())
        assertEquals(0, ctx.result.score)
    }

    @Test
    fun harmlessCallStaysSafe() {
        val ctx = analyze(
            "Hi, it's me, I'm fine.",
            "Did you get my message about dinner?",
            "Send it to the group too.",
            "See you at eight."
        )
        assertEquals(0, ctx.result.score)
    }

    @Test
    fun longHarmlessHelplineCallDoesNotPileUpSigns() {
        val early = listOf("Your refund has been processed.", "The delivery was cancelled.", "Please do it urgently.")
        val chat = List(ConversationContextAnalyzer.RECENT_WINDOW) { "Is there anything else I can help with?" }
        val ctx = ConversationContextAnalyzer.analyze(early + chat)
        assertEquals(0, ctx.result.score)
    }

    @Test
    fun moneyAndAppFollowUpsAreLinked() {
        val money = analyze("There is a fee of 5000 rupees for the parcel.", "Send it right now.")
        assertTrue(Category.PAYMENT in money.result.matchedCategories)
        val app = analyze("I am sending you a link for verification.", "Open it and allow the permissions.")
        assertTrue(Category.REMOTE_ACCESS in app.result.matchedCategories)
    }

    @Test
    fun hindiFollowUpIsLinked() {
        val ctx = analyze("आपके फ़ोन पर एक ओटीपी आएगा।", "वो बता दीजिए।")
        assertEquals(1, ctx.linkedFollowUps.size)
        assertEquals(1, ctx.linkedFollowUps[0].followUpSentence)
    }

    @Test
    fun pastedMessageThreadIsReadAsConversation() {
        val text = "Dear customer your KYC is pending. You will receive a 6-digit code. Reply with it here."
        assertEquals(3, ConversationContextAnalyzer.splitSentences(text).size)
        val result = TextScamChecker.check(text, classifier = null)
        assertEquals(TextVerdict.SCAM, result.verdict)
        assertTrue(ConversationContextAnalyzer.SIGN_LINKED_CODE in result.reasons)
    }
}
