package com.example.scamcallmonitor.ui

import android.content.Context
import androidx.core.content.edit
import androidx.compose.runtime.staticCompositionLocalOf
import com.example.scamcallmonitor.alerts.AlertLanguage
import com.example.scamcallmonitor.detection.OfflineScamScorer.Category
import com.example.scamcallmonitor.detection.TimelineSeverity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object AppLanguageState {
    // Preserve the existing selection on a compatible upgrade without loading the speech engine.
    private const val KEY = "spoken_alert_language"
    private fun prefs(context: Context) = context.getSharedPreferences("cybersentinel_alert_prefs", Context.MODE_PRIVATE)
    private fun getLanguage(context: Context) = AlertLanguage.fromCode(prefs(context).getString(KEY, null))

    private val _language = MutableStateFlow(AlertLanguage.HINDI)
    val language: StateFlow<AlertLanguage> = _language.asStateFlow()

    fun init(context: Context) {
        _language.value = getLanguage(context)
    }

    fun set(context: Context, lang: AlertLanguage) {
        prefs(context).edit { putString(KEY, lang.code) }
        _language.value = lang
    }

    fun strings(context: Context): AppStrings = AppStrings.forLanguage(getLanguage(context))
}

val LocalStrings = staticCompositionLocalOf { AppStrings.EN }

/** Short label for the language switch. */
val AlertLanguage.shortLabel: String
    get() = when (this) {
        AlertLanguage.HINDI -> "हिं"
        AlertLanguage.ENGLISH -> "EN"
        AlertLanguage.MARATHI -> "मरा"
        AlertLanguage.HINGLISH -> "Hing"
    }

data class AppStrings(
    // Navigation
    val navHome: String,
    val navHistory: String,
    val navSystem: String,
    val languageLabel: String,
    // Status hero
    val statusCaption: String,
    val statusIdle: String,
    val statusOnCall: String,
    val statusScam: String,
    val statusDemo: String,
    val statusSubIdle: String,
    val statusSubCall: String,
    val statusSubScam: String,
    // Demo banner
    val demoBanner: String,
    val scenario: String,
    val endDemo: String,
    // Scam banner / actions
    val scamDetected: String,
    val hangUp: String,
    val ok: String,
    // Call card
    val callNone: String,
    val callWaiting: String,
    val callMonitoring: String,
    val callAwaitingAudio: String,
    val callSimulated: String,
    val unknownNumber: String,
    // Threat card
    val threatTitle: String,
    val risk: String,
    val severityLow: String,
    val severityMedium: String,
    val severityHigh: String,
    val severityCritical: String,
    val scamTypeLabel: String,
    val whyLabel: String,
    val signsLabel: String,
    val protectiveAdvice: String,
    val analysingTitle: String,
    val analysingBody: String,
    val standbyTitle: String,
    val standbyBody: String,
    // Transcript
    val transcriptTitle: String,
    val clear: String,
    val transcribing: String,
    val transcriptEmpty: String,
    val speakerCaller: String,
    val speakerYou: String,
    // "Is this a scam?" checker + last alert
    val checkTitle: String,
    val checkSubtitle: String,
    val checkHint: String,
    val checkButton: String,
    val payment: PaymentStrings,
    val checkVerdictScam: String,
    val checkVerdictSuspicious: String,
    val checkVerdictSafe: String,
    val checkSafeBody: String,
    val lastAlert: String,
    // Welcome flow + register / login / account (nested: keeps the constructor under the 255-argument limit)
    val acct: AccountStrings,
    // Scam timeline + translated warning signs (nested: keeps the constructor under the 255-argument limit)
    val det: DetectionStrings,
    // Demo scenarios
    val demoTitle: String,
    val demoSubtitle: String,
    val demoCourierTitle: String,
    val demoCourierSub: String,
    val demoKycTitle: String,
    val demoKycSub: String,
    val demoArrestTitle: String,
    val demoArrestSub: String,
    // History
    val historyTitle: String,
    val historyCount: (Int) -> String,
    val clearAll: String,
    val historyEmptyTitle: String,
    val historyEmptyBody: String,
    val loadSamples: String,
    val detailTitle: String,
    val callerAndTime: String,
    val whatCallerSaid: String,
    val close: String,
    // Emergency overlay
    val stop: String,
    val liveScamBadge: String,
    val doThisNow: String,
    val step1: String,
    val step2: String,
    val step3: String,
    val call1930: String,
    val iKnowCaller: String,
    val otpHeadline: String,
    val otpBody: String,
    // History filters
    val filterAllTime: String,
    val filterToday: String,
    val filter7Days: String,
    val filter30Days: String,
    val filterAllTypes: String,
    val clearFilters: String,
    val showingCount: (Int, Int) -> String,
    val noMatches: String,
    val catCourier: String,
    val catBankKyc: String,
    val catFakePolice: String,
    val catLoanLottery: String,
    val catJobTask: String,
    val catInvestment: String,
    val catOtpDuringCall: String,
    val catOther: String,
    // History: summary, search, grouping, detail actions
    val searchHint: String,
    val statCaught: String,
    val statThisWeek: String,
    val statTopType: String,
    val dayToday: String,
    val dayYesterday: String,
    val calledTimes: (Int) -> String,
    val duration: String,
    val actionsTitle: String,
    val reportCall1930: String,
    val shareReport: String,
    val reportOnline: String,
    val blockNumber: String,
    val blockedDone: String,
    val blockCopied: String,
    val delete: String,
    val deletedMsg: String,
    val undo: String,
    val back: String,
    // Settings (System tab)
    val settingsTitle: String,
    val settingsSubtitle: String,
    val protectionTab: String,
    val protectionsReady: (Int, Int) -> String,
    val secProtection: String,
    val secVoice: String,
    val secCloud: String,
    val secTry: String,
    val secDeveloper: String,
    val devSubtitle: String,
    val rowOverlay: String,
    val rowOverlaySub: String,
    val rowOtp: String,
    val rowOtpSub: String,
    val rowMonitor: String,
    val rowMonitorSub: String,
    val rowSpeech: String,
    val rowSpeechSub: String,
    val rowModel: String,
    val rowModelReady: String,
    val rowModelRulesOnly: String,
    val statusAllow: String,
    val statusOn: String,
    val statusReady: String,
    val statusDownload: String,
    val statusDownloading: (Int) -> String,
    val statusConnected: String,
    val statusSetUp: String,
    val rowLanguage: String,
    val rowSpokenWarning: String,
    val rowSpokenWarningSub: String,
    val previewVoice: String,
    val rowGemini: String,
    val rowGeminiSub: String,
    val geminiNoKey: String,
    val apiKeySaved: String,
    val apiKeyLabel: String,
    val change: String,
    val remove: String,
    val save: String,
    val cancel: String,
    val rowTestOtp: String,
    val rowTestOtpSub: String,
    val tryIt: String,
    // Tips tab
    val navTips: String,
    val tipsTitle: String,
    val tipsSubtitle: String,
    val tipOfDay: String,
    val goldenRules: String,
    val knowTheScams: String,
    val howItWorks: String,
    val whatToDo: String,
    val getHelp: String,
    val getHelpSub: String,
    val reportChakshu: String,
    // Latest scam news
    val latestNews: String,
    val newsLoading: String,
    val newsOffline: String,
    val newsError: String,
    val newsEmpty: String,
    val searchOnGoogle: String,
    val refresh: String,
    val moreNews: String,
    val newsSourceNote: String,
    val minutesAgo: (Long) -> String,
    val hoursAgo: (Long) -> String,
    val daysAgo: (Long) -> String,
) {
    val onbTagline: String get() = acct.onbTagline
    val onbVoiceNote: String get() = acct.onbVoiceNote
    val onbContinue: String get() = acct.onbContinue
    val onbHaveAccount: String get() = acct.onbHaveAccount
    val onbSkip: String get() = acct.onbSkip
    val onbNext: String get() = acct.onbNext
    val onbCreateAccount: String get() = acct.onbCreateAccount
    val onbStepOf: (Int) -> String get() = acct.onbStepOf
    val onbS1Title: String get() = acct.onbS1Title
    val onbS1Body: String get() = acct.onbS1Body
    val onbS1Chip: String get() = acct.onbS1Chip
    val onbS2Title: String get() = acct.onbS2Title
    val onbS2Body: String get() = acct.onbS2Body
    val onbS2ChipSuffix: String get() = acct.onbS2ChipSuffix
    val onbS3Title: String get() = acct.onbS3Title
    val onbS3Body: String get() = acct.onbS3Body
    val onbS3TipLabel: String get() = acct.onbS3TipLabel
    val onbS3Tip: String get() = acct.onbS3Tip
    val onbS3NewsLabel: String get() = acct.onbS3NewsLabel
    val onbS3News: String get() = acct.onbS3News
    val authWelcome: String get() = acct.authWelcome
    val authTagline: String get() = acct.authTagline
    val authRegister: String get() = acct.authRegister
    val authLogin: String get() = acct.authLogin
    val authContinueGoogle: String get() = acct.authContinueGoogle
    val authStepGmail: String get() = acct.authStepGmail
    val authStepPhone: String get() = acct.authStepPhone
    val authGmailOnly: String get() = acct.authGmailOnly
    val authNotGmail: String get() = acct.authNotGmail
    val authGoogleFailed: String get() = acct.authGoogleFailed
    val authNoWebClient: String get() = acct.authNoWebClient
    val authPhoneLabel: String get() = acct.authPhoneLabel
    val authPhoneInvalid: String get() = acct.authPhoneInvalid
    val authSendOtp: String get() = acct.authSendOtp
    val authResendOtp: String get() = acct.authResendOtp
    val authResendIn: (Int) -> String get() = acct.authResendIn
    val authOtpSent: (String) -> String get() = acct.authOtpSent
    val authOtpLabel: String get() = acct.authOtpLabel
    val authVerify: String get() = acct.authVerify
    val authOtpWrong: String get() = acct.authOtpWrong
    val authOtpExpired: String get() = acct.authOtpExpired
    val authPhoneInUse: String get() = acct.authPhoneInUse
    val authTooMany: String get() = acct.authTooMany
    val authNetwork: String get() = acct.authNetwork
    val authUnknown: String get() = acct.authUnknown
    val authNoAccountYet: String get() = acct.authNoAccountYet
    val authLocalDataNote: String get() = acct.authLocalDataNote
    val authUseOtherAccount: String get() = acct.authUseOtherAccount
    val authOr: String get() = acct.authOr
    val authName: String get() = acct.authName
    val authNameRequired: String get() = acct.authNameRequired
    val authGmailLabel: String get() = acct.authGmailLabel
    val authPassword: String get() = acct.authPassword
    val authConfirmPassword: String get() = acct.authConfirmPassword
    val authPasswordRule: String get() = acct.authPasswordRule
    val authPasswordMismatch: String get() = acct.authPasswordMismatch
    val authLoginButton: String get() = acct.authLoginButton
    val authForgot: String get() = acct.authForgot
    val authResetSent: (String) -> String get() = acct.authResetSent
    val authEmailInUse: String get() = acct.authEmailInUse
    val authWrongPassword: String get() = acct.authWrongPassword
    val authNoUser: String get() = acct.authNoUser
    val authWeakPassword: String get() = acct.authWeakPassword
    val authEmailPasswordDisabled: String get() = acct.authEmailPasswordDisabled
    val authSmsNotAllowed: String get() = acct.authSmsNotAllowed
    val authVerifyEmailSent: (String) -> String get() = acct.authVerifyEmailSent
    val authEmailNotVerified: String get() = acct.authEmailNotVerified
    val authResendLink: String get() = acct.authResendLink
    val authLinkSent: String get() = acct.authLinkSent
    val authIveVerified: String get() = acct.authIveVerified
    val authAlreadyRegisteredTitle: String get() = acct.authAlreadyRegisteredTitle
    val authAlreadyRegisteredBody: (String) -> String get() = acct.authAlreadyRegisteredBody
    val authContinueToApp: String get() = acct.authContinueToApp
    val secAccount: String get() = acct.secAccount
    val logout: String get() = acct.logout
    val logoutConfirm: String get() = acct.logoutConfirm
    val cloudBackup: String get() = acct.cloudBackup
    val cloudBackupSub: (Int) -> String get() = acct.cloudBackupSub
    val cloudNotSetUp: String get() = acct.cloudNotSetUp
    val syncNow: String get() = acct.syncNow
    val syncDone: String get() = acct.syncDone
    val syncFailed: String get() = acct.syncFailed

    fun severity(score: Int): String = when {
        score >= 90 -> severityCritical
        score >= 70 -> severityHigh
        score >= 40 -> severityMedium
        else -> severityLow
    }

    companion object {
        fun forLanguage(lang: AlertLanguage) = when (lang) {
            AlertLanguage.HINDI -> HI
            AlertLanguage.MARATHI -> MR
            AlertLanguage.HINGLISH -> HINGLISH
            AlertLanguage.ENGLISH -> EN
        }

        val EN = AppStrings(
            navHome = "Home", navHistory = "Call logs", navSystem = "System",
            languageLabel = "Language",
            statusCaption = "STATUS", statusIdle = "Standby", statusOnCall = "On a call",
            statusScam = "Scam call", statusDemo = "Demo",
            statusSubIdle = "Check a message below or review setup in System.",
            statusSubCall = "Listening to this call for scam signs.",
            statusSubScam = "This call shows signs of fraud. Hang up.",
            demoBanner = "Demo mode · simulated call", scenario = "Scenario", endDemo = "End demo",
            scamDetected = "Scam detected", hangUp = "Hang up", ok = "OK",
            callNone = "No active call", callWaiting = "Waiting for incoming calls",
            callMonitoring = "Monitoring this call", callAwaitingAudio = "Call detected · waiting for audio",
            callSimulated = "Simulated call", unknownNumber = "Unknown number",
            threatTitle = "Scam call detected", risk = "risk",
            severityLow = "Low", severityMedium = "Medium", severityHigh = "High", severityCritical = "Critical",
            scamTypeLabel = "Type of scam", whyLabel = "Why this is a scam", signsLabel = "Warning signs",
            protectiveAdvice = "Do not share any OTP, PIN or bank details. Hang up now.",
            analysingTitle = "Checking this call",
            analysingBody = "Listening for pressure, fake officials and requests for codes.",
            standbyTitle = "Ready", standbyBody = "Live checks require call access and a speech model.",
            transcriptTitle = "Live transcript", clear = "Clear", transcribing = "Transcribing…",
            transcriptEmpty = "During a call or demo, what the caller says appears here.",
            speakerCaller = "Caller", speakerYou = "You",
            acct = AccountStrings(
            onbTagline = "Warns you instantly during a scam call.",
            onbVoiceNote = "The app and the spoken warning will both use this language.",
            onbContinue = "Continue", onbHaveAccount = "Already have an account?",
            onbSkip = "Skip", onbNext = "Next", onbCreateAccount = "Create account",
            onbStepOf = { n -> "STEP $n OF 3" },
            onbS1Title = "Warns you during a scam call",
            onbS1Body = "CyberSentinel listens to the caller and shows a big red alert the moment it hears fake police, KYC threats or OTP requests.",
            onbS1Chip = "Fake police · 98% risk · Hang up",
            onbS2Title = "Guards your OTP",
            onbS2Body = "If an OTP arrives while you are on a call, you get a warning right away, because the caller may be trying to steal it.",
            onbS2ChipSuffix = "don't share",
            onbS3Title = "Tips and latest scam news",
            onbS3Body = "Learn how phone scams work with simple tips, and stay updated with the newest scams reported across India.",
            onbS3TipLabel = "Tip of the day:", onbS3Tip = "banks never ask for your OTP",
            onbS3NewsLabel = "Latest scam news", onbS3News = "from India, updated daily",
            authWelcome = "Welcome to CyberSentinel", authTagline = "Create an account to back up your scam call records to the cloud.",
            authRegister = "Register", authLogin = "Login", authContinueGoogle = "Continue with Google",
            authStepGmail = "Gmail account", authStepPhone = "Mobile number",
            authGmailOnly = "Only Gmail addresses (@gmail.com) are accepted.",
            authNotGmail = "That account is not a Gmail address. Please choose an @gmail.com account.",
            authGoogleFailed = "Google sign-in failed. Please try again.",
            authNoWebClient = "Google sign-in is not set up in Firebase yet (no web client ID).",
            authPhoneLabel = "10-digit mobile number", authPhoneInvalid = "Enter a valid 10-digit Indian mobile number.",
            authSendOtp = "Send OTP", authResendOtp = "Resend OTP", authResendIn = { n -> "Resend OTP in ${n}s" },
            authOtpSent = { p -> "OTP sent to $p" }, authOtpLabel = "6-digit OTP", authVerify = "Verify & continue",
            authOtpWrong = "Wrong OTP. Check the code and try again.", authOtpExpired = "This OTP has expired. Tap Resend OTP.",
            authPhoneInUse = "This number is already linked to another account.",
            authTooMany = "Too many attempts. Please try again later.", authNetwork = "No internet connection.",
            authUnknown = "Something went wrong. Please try again.",
            authNoAccountYet = "No account found for this Gmail yet. Verify your mobile number to finish registering.",
            authLocalDataNote = "Call records already on this phone stay on this phone and are backed up to your account.",
            authUseOtherAccount = "Use a different Gmail",
            authOr = "or", authName = "Full name", authNameRequired = "Please enter your name.",
            authGmailLabel = "Gmail address", authPassword = "Password", authConfirmPassword = "Confirm password",
            authPasswordRule = "At least 8 characters, with a letter and a number.", authPasswordMismatch = "Passwords do not match.",
            authLoginButton = "Login", authForgot = "Forgot password?", authResetSent = { e -> "Password reset link sent to $e." },
            authEmailInUse = "This Gmail is already registered. Please log in.", authWrongPassword = "Wrong Gmail or password.",
            authNoUser = "No account with this Gmail. Please register first.",
            authWeakPassword = "Password is too weak. Use at least 8 characters, with a letter and a number.",
            authEmailPasswordDisabled = "Gmail + password sign-in is not enabled in Firebase yet.",
            authSmsNotAllowed = "OTP SMS to India is not enabled in Firebase yet (SMS region policy).",
            authVerifyEmailSent = { e -> "We sent a verification link to $e. Open it to confirm your Gmail." },
            authEmailNotVerified = "Gmail not verified yet", authResendLink = "Resend link", authLinkSent = "Verification link sent",
            authIveVerified = "I've verified",
            authAlreadyRegisteredTitle = "Account already exists",
            authAlreadyRegisteredBody = { e -> "$e is already registered, so you have been logged in directly." },
            authContinueToApp = "Continue to app",
            secAccount = "Account", logout = "Log out",
            logoutConfirm = "Log out? Your call records stay on this phone and in your cloud backup.",
            cloudBackup = "Cloud backup", cloudBackupSub = { n -> "$n records backed up" },
            cloudNotSetUp = "Cloud backup is not set up in this build.", syncNow = "Sync now", syncDone = "Synced", syncFailed = "Sync failed",
            ),
            det = DetectionStrings(
                timelineTitle = "How the scam developed",
                timelineSub = "Warning signs in the order the caller used them",
                finalAssessment = "Final assessment",
                likelyCategory = "Likely scam category",
                evidence = "Detection evidence",
                evidenceCount = { n -> if (n == 1) "1 suspicious conversation event" else "$n suspicious conversation events" },
                recommendedAction = "Recommended action",
                actionHangUp = "Hang up and report the incident: call 1930 or visit cybercrime.gov.in.",
                actionCaution = "Stay careful: do not share any OTP, money or app access with this caller.",
                sevSuspicious = "Suspicious",
                sevWarning = "Warning",
                sevHighRisk = "High risk",
                sevCritical = "Critical",
                linkedNote = "Linked to something said earlier in the call",
                eventTitles = mapOf(
                    Category.AUTHORITY to "Fake authority detected",
                    Category.ARREST_THREAT to "Threat detected",
                    Category.SECRECY to "Isolation tactic detected",
                    Category.URGENCY to "Pressure tactic detected",
                    Category.BANK_KYC to "Bank / KYC pretext detected",
                    Category.COURIER to "Courier pretext detected",
                    Category.PRIZE to "Prize or refund bait detected",
                    Category.OTP_REQUEST to "OTP request detected",
                    Category.REMOTE_ACCESS to "Remote-access request detected",
                    Category.PAYMENT to "Financial fraud detected",
                    Category.IDENTITY_DOCS to "ID document request detected",
                ),
                signs = emptyMap(),
            ),
            checkTitle = "Is this a scam?", checkSubtitle = "Paste a message, a UPI link or what the caller said",
            checkHint = "e.g. Your FedEx parcel has illegal items, press 1 to talk to the officer", checkButton = "Check",
            payment = PaymentStrings(
                "UPI payment request", "Amount not specified", "Unverified payee", "What did you expect to do?",
                "Pay", "Receive", "Unsure",
                "Stop. This request sends money from your account. You expected to receive it.",
                "You would be paying. Verify the payee and amount independently before continuing.",
                "This is a request to send money. You do not need a UPI PIN to receive money.",
                "Couldn’t read one UPI payment request. Check the original source independently.",
                "Use up to 20,000 characters.", "New check", "Choose a UPI QR image"
            ),
            checkVerdictScam = "Likely a scam", checkVerdictSuspicious = "Be careful · looks suspicious",
            checkVerdictSafe = "No common scam signs found",
            checkSafeBody = "Still, never share an OTP, PIN or bank details, and never pay to receive money.",
            lastAlert = "Previous alert · Unverified",
            demoTitle = "Try a demo scam call", demoSubtitle = "Plays a sample conversation at normal speed.",
            demoCourierTitle = "Courier PIN scam", demoCourierSub = "Fake courier asks for the SMS PIN",
            demoKycTitle = "Bank KYC block threat", demoKycSub = "Threatens to freeze your account unless you share an OTP",
            demoArrestTitle = "Digital arrest", demoArrestSub = "Fake police demand money under legal threat",
            historyTitle = "Call logs", historyCount = { n -> if (n == 1) "1 call recorded" else "$n calls recorded" },
            clearAll = "Clear all", historyEmptyTitle = "No scam calls yet",
            historyEmptyBody = "Demos and manual checks do not create call records.",
            loadSamples = "Load sample incidents", detailTitle = "Incident details",
            callerAndTime = "Caller & time", whatCallerSaid = "What the caller said", close = "Close",
            stop = "Stop!", liveScamBadge = "Live call · scam detected", doThisNow = "Do this now",
            step1 = "Don't send money", step2 = "Never share an OTP or Aadhaar number",
            step3 = "Hang up and tell someone you trust", call1930 = "Call 1930 cyber helpline",
            iKnowCaller = "I know this caller",
            otpHeadline = "An OTP just arrived", otpBody = "Someone on this call may ask for this code.",
            filterAllTime = "All time", filterToday = "Today", filter7Days = "Last 7 days", filter30Days = "Last 30 days",
            filterAllTypes = "All types", clearFilters = "Clear filters",
            showingCount = { shown, total -> "Showing $shown of $total" }, noMatches = "No calls match these filters",
            catCourier = "Courier", catBankKyc = "Bank / KYC", catFakePolice = "Fake police", catLoanLottery = "Loan / Lottery",
            catJobTask = "Job / Task", catInvestment = "Investment", catOtpDuringCall = "OTP during call", catOther = "Other",
            searchHint = "Search number or words", statCaught = "Scams caught", statThisWeek = "Last 7 days",
            statTopType = "Most common", dayToday = "Today", dayYesterday = "Yesterday",
            calledTimes = { n -> "Called ${n}×" }, duration = "Duration", actionsTitle = "What you can do",
            reportCall1930 = "Call 1930 helpline", shareReport = "Share report", reportOnline = "Report at cybercrime.gov.in",
            blockNumber = "Block this number", blockedDone = "Number blocked",
            blockCopied = "Number copied. Add it in your phone's block list.", delete = "Delete",
            deletedMsg = "Incident deleted", undo = "Undo", back = "Back",
            settingsTitle = "Settings", settingsSubtitle = "Protection setup and diagnostics", protectionTab = "Protection",
            protectionsReady = { n, t -> "$n of $t protections ready" },
            secProtection = "Protection", secVoice = "Voice & language", secCloud = "Cloud analysis", secTry = "Try it",
            secDeveloper = "Developer diagnostics", devSubtitle = "Shizuku, audio stream and telemetry",
            rowOverlay = "Warning over dialer", rowOverlaySub = "Shows the alert on top of the call screen",
            rowOtp = "OTP guard", rowOtpSub = "Warns when an OTP arrives during a call",
            rowMonitor = "Call monitoring", rowMonitorSub = "Listens to calls through Shizuku",
            rowSpeech = "Offline speech model", rowSpeechSub = "Turns call audio into text without internet",
            rowModel = "Scam detection model", rowModelReady = "Ours · 7 types", rowModelRulesOnly = "Keyword rules only",
            statusAllow = "Allow", statusOn = "On", statusReady = "Ready", statusDownload = "Download",
            statusDownloading = { p -> "$p%" }, statusConnected = "Connected", statusSetUp = "Set up",
            rowLanguage = "App & voice language", rowSpokenWarning = "Spoken warning",
            rowSpokenWarningSub = "Reads the warning aloud during a scam call", previewVoice = "Preview voice",
            rowGemini = "Gemini (optional cloud mode)", rowGeminiSub = "Clearer transcripts and Hindi · needs internet",
            geminiNoKey = "Add a Gemini API key to turn this on", apiKeySaved = "API key saved", apiKeyLabel = "Gemini API key",
            change = "Change", remove = "Remove", save = "Save", cancel = "Cancel",
            rowTestOtp = "Test OTP alert", rowTestOtpSub = "Shows the warning with a sample OTP", tryIt = "Try",
            navTips = "Tips", tipsTitle = "Stay safe", tipsSubtitle = "How phone scams work and how to stop them",
            tipOfDay = "Tip of the day", goldenRules = "5 ways to spot a scam", knowTheScams = "Know the scams",
            howItWorks = "How it works", whatToDo = "What to do", getHelp = "Get help",
            getHelpSub = "Lost money? Dial 1930 and contact your bank immediately. Use Chakshu for suspicious messages or calls without a loss.",
            reportChakshu = "Report fraud calls / SMS (Chakshu)",
            latestNews = "Latest scam news", newsLoading = "Loading news…", newsOffline = "Offline · showing saved news",
            newsError = "Couldn't load news. Check your internet.", newsEmpty = "No recent news found.",
            searchOnGoogle = "Search on Google", refresh = "Refresh", moreNews = "More on Google News",
            newsSourceNote = "From Google News · last 7 days",
            minutesAgo = { n -> "$n min ago" }, hoursAgo = { n -> "$n h ago" }, daysAgo = { n -> if (n == 1L) "1 day ago" else "$n days ago" },
        )

        val HI = AppStrings(
            navHome = "होम", navHistory = "कॉल लॉग", navSystem = "सिस्टम",
            languageLabel = "भाषा",
            statusCaption = "स्थिति", statusIdle = "स्टैंडबाय", statusOnCall = "कॉल चालू",
            statusScam = "धोखाधड़ी!", statusDemo = "डेमो",
            statusSubIdle = "नीचे मैसेज जाँचें या सिस्टम में सेटअप देखें।",
            statusSubCall = "इस कॉल में धोखाधड़ी के संकेत सुने जा रहे हैं।",
            statusSubScam = "इस कॉल में धोखाधड़ी के संकेत हैं। फ़ोन काटें।",
            demoBanner = "डेमो मोड · नकली कॉल", scenario = "परिदृश्य", endDemo = "डेमो बंद करें",
            scamDetected = "धोखाधड़ी पकड़ी गई", hangUp = "फ़ोन काटें", ok = "ठीक है",
            callNone = "कोई कॉल नहीं", callWaiting = "आने वाली कॉल का इंतज़ार",
            callMonitoring = "इस कॉल की निगरानी", callAwaitingAudio = "कॉल मिली · आवाज़ का इंतज़ार",
            callSimulated = "नकली कॉल", unknownNumber = "अज्ञात नंबर",
            threatTitle = "धोखाधड़ी कॉल पकड़ी गई", risk = "जोखिम",
            severityLow = "कम", severityMedium = "मध्यम", severityHigh = "ज़्यादा", severityCritical = "गंभीर",
            scamTypeLabel = "धोखे का प्रकार", whyLabel = "यह धोखा क्यों है", signsLabel = "चेतावनी संकेत",
            protectiveAdvice = "कोई OTP, PIN या बैंक जानकारी न दें। अभी फ़ोन काटें।",
            analysingTitle = "कॉल की जाँच हो रही है",
            analysingBody = "दबाव, नकली अधिकारी और कोड माँगने पर नज़र।",
            standbyTitle = "तैयार", standbyBody = "लाइव जाँच के लिए कॉल की अनुमति और स्पीच मॉडल चाहिए।",
            transcriptTitle = "लाइव बातचीत", clear = "साफ़ करें", transcribing = "लिखा जा रहा है…",
            transcriptEmpty = "कॉल या डेमो के दौरान कॉल करने वाले की बात यहाँ दिखेगी।",
            speakerCaller = "कॉलर", speakerYou = "आप",
            acct = AccountStrings(
            onbTagline = "धोखाधड़ी कॉल के दौरान आपको तुरंत चेतावनी देता है।",
            onbVoiceNote = "ऐप और आवाज़ वाली चेतावनी, दोनों इसी भाषा में होंगी।",
            onbContinue = "आगे बढ़ें", onbHaveAccount = "पहले से खाता है?",
            onbSkip = "छोड़ें", onbNext = "आगे", onbCreateAccount = "खाता बनाएँ",
            onbStepOf = { n -> "चरण $n / 3" },
            onbS1Title = "धोखाधड़ी कॉल पर तुरंत चेतावनी",
            onbS1Body = "CyberSentinel कॉल करने वाले की बात सुनता है और नकली पुलिस, KYC की धमकी या OTP माँगने पर तुरंत बड़ी लाल चेतावनी दिखाता है।",
            onbS1Chip = "नकली पुलिस · 98% जोखिम · फ़ोन काटें",
            onbS2Title = "आपके OTP की सुरक्षा",
            onbS2Body = "कॉल के दौरान OTP आए तो आपको तुरंत चेतावनी मिलती है, क्योंकि कॉल करने वाला उसे चुराने की कोशिश कर रहा हो सकता है।",
            onbS2ChipSuffix = "किसी को न बताएँ",
            onbS3Title = "सुझाव और ताज़ा धोखाधड़ी ख़बरें",
            onbS3Body = "आसान सुझावों से जानें कि फ़ोन धोखे कैसे होते हैं, और देशभर में सामने आए नए धोखों की जानकारी पाते रहें।",
            onbS3TipLabel = "आज का सुझाव:", onbS3Tip = "बैंक कभी आपका OTP नहीं माँगते",
            onbS3NewsLabel = "ताज़ा धोखाधड़ी ख़बरें", onbS3News = "भारत से, रोज़ अपडेट",
            authWelcome = "CyberSentinel में आपका स्वागत है", authTagline = "अपने धोखाधड़ी कॉल रिकॉर्ड क्लाउड में सुरक्षित रखने के लिए खाता बनाएँ।",
            authRegister = "रजिस्टर", authLogin = "लॉगिन", authContinueGoogle = "Google से आगे बढ़ें",
            authStepGmail = "Gmail खाता", authStepPhone = "मोबाइल नंबर",
            authGmailOnly = "केवल Gmail पते (@gmail.com) स्वीकार किए जाते हैं।",
            authNotGmail = "यह Gmail पता नहीं है। कृपया @gmail.com वाला खाता चुनें।",
            authGoogleFailed = "Google साइन-इन नहीं हुआ। फिर से कोशिश करें।",
            authNoWebClient = "Firebase में Google साइन-इन अभी सेट नहीं है (web client ID नहीं मिला)।",
            authPhoneLabel = "10 अंकों का मोबाइल नंबर", authPhoneInvalid = "सही 10 अंकों का भारतीय मोबाइल नंबर डालें।",
            authSendOtp = "OTP भेजें", authResendOtp = "OTP फिर भेजें", authResendIn = { n -> "${n} सेकंड में फिर भेजें" },
            authOtpSent = { p -> "$p पर OTP भेजा गया" }, authOtpLabel = "6 अंकों का OTP", authVerify = "जाँचें और आगे बढ़ें",
            authOtpWrong = "गलत OTP। कोड जाँचकर फिर कोशिश करें।", authOtpExpired = "OTP की समय सीमा खत्म। OTP फिर भेजें दबाएँ।",
            authPhoneInUse = "यह नंबर पहले से किसी दूसरे खाते से जुड़ा है।",
            authTooMany = "बहुत ज़्यादा कोशिशें। थोड़ी देर बाद कोशिश करें।", authNetwork = "इंटरनेट कनेक्शन नहीं है।",
            authUnknown = "कुछ गड़बड़ हुई। फिर से कोशिश करें।",
            authNoAccountYet = "इस Gmail का खाता अभी नहीं है। रजिस्टर पूरा करने के लिए मोबाइल नंबर जाँचें।",
            authLocalDataNote = "इस फ़ोन पर पहले से सहेजे कॉल रिकॉर्ड फ़ोन पर ही रहेंगे और आपके खाते में बैकअप होंगे।",
            authUseOtherAccount = "दूसरा Gmail इस्तेमाल करें",
            authOr = "या", authName = "पूरा नाम", authNameRequired = "कृपया अपना नाम डालें।",
            authGmailLabel = "Gmail पता", authPassword = "पासवर्ड", authConfirmPassword = "पासवर्ड दोबारा डालें",
            authPasswordRule = "कम से कम 8 अक्षर, जिसमें एक अक्षर और एक अंक हो।", authPasswordMismatch = "पासवर्ड मेल नहीं खाते।",
            authLoginButton = "लॉगिन", authForgot = "पासवर्ड भूल गए?", authResetSent = { e -> "$e पर पासवर्ड बदलने का लिंक भेजा गया।" },
            authEmailInUse = "यह Gmail पहले से रजिस्टर है। कृपया लॉगिन करें।", authWrongPassword = "गलत Gmail या पासवर्ड।",
            authNoUser = "इस Gmail का कोई खाता नहीं। पहले रजिस्टर करें।",
            authWeakPassword = "पासवर्ड कमज़ोर है। कम से कम 8 अक्षर, एक अक्षर और एक अंक के साथ।",
            authEmailPasswordDisabled = "Firebase में Gmail + पासवर्ड लॉगिन अभी चालू नहीं है।",
            authSmsNotAllowed = "Firebase में भारत के लिए OTP SMS अभी चालू नहीं है (SMS region policy)।",
            authVerifyEmailSent = { e -> "$e पर पुष्टि लिंक भेजा गया है। अपना Gmail पुष्टि करने के लिए उसे खोलें।" },
            authEmailNotVerified = "Gmail की पुष्टि अभी नहीं हुई", authResendLink = "लिंक फिर भेजें", authLinkSent = "पुष्टि लिंक भेजा गया",
            authIveVerified = "पुष्टि कर दी",
            authAlreadyRegisteredTitle = "खाता पहले से मौजूद है",
            authAlreadyRegisteredBody = { e -> "$e पहले से रजिस्टर है, इसलिए आपको सीधे लॉगिन कर दिया गया है।" },
            authContinueToApp = "ऐप पर जाएँ",
            secAccount = "खाता", logout = "लॉग आउट",
            logoutConfirm = "लॉग आउट करें? आपके कॉल रिकॉर्ड इस फ़ोन पर और क्लाउड बैकअप में रहेंगे।",
            cloudBackup = "क्लाउड बैकअप", cloudBackupSub = { n -> "$n रिकॉर्ड बैकअप हुए" },
            cloudNotSetUp = "इस बिल्ड में क्लाउड बैकअप सेट नहीं है।", syncNow = "अभी सिंक करें", syncDone = "सिंक हो गया", syncFailed = "सिंक नहीं हुआ",
            ),
            det = DetectionStrings(
                timelineTitle = "धोखा कैसे आगे बढ़ा",
                timelineSub = "चेतावनी संकेत उसी क्रम में जिसमें कॉलर ने उनका इस्तेमाल किया",
                finalAssessment = "अंतिम आकलन",
                likelyCategory = "संभावित धोखाधड़ी का प्रकार",
                evidence = "पहचान के सबूत",
                evidenceCount = { n -> "$n संदिग्ध बातचीत घटनाएँ" },
                recommendedAction = "सुझाया गया कदम",
                actionHangUp = "फ़ोन काटें और घटना की शिकायत करें: 1930 पर कॉल करें या cybercrime.gov.in पर जाएँ।",
                actionCaution = "सावधान रहें: इस कॉलर को कोई OTP, पैसे या ऐप की पहुँच न दें।",
                sevSuspicious = "संदिग्ध",
                sevWarning = "चेतावनी",
                sevHighRisk = "उच्च जोखिम",
                sevCritical = "गंभीर",
                linkedNote = "कॉल में पहले कही गई बात से जुड़ा",
                eventTitles = mapOf(
                    Category.AUTHORITY to "नकली अधिकारी की पहचान",
                    Category.ARREST_THREAT to "धमकी की पहचान",
                    Category.SECRECY to "अकेला करने की चाल की पहचान",
                    Category.URGENCY to "दबाव की चाल की पहचान",
                    Category.BANK_KYC to "बैंक / KYC बहाने की पहचान",
                    Category.COURIER to "कूरियर बहाने की पहचान",
                    Category.PRIZE to "इनाम या रिफंड के लालच की पहचान",
                    Category.OTP_REQUEST to "OTP माँगने की पहचान",
                    Category.REMOTE_ACCESS to "रिमोट-एक्सेस ऐप माँगने की पहचान",
                    Category.PAYMENT to "पैसों की धोखाधड़ी की पहचान",
                    Category.IDENTITY_DOCS to "पहचान दस्तावेज़ माँगने की पहचान",
                ),
                signs = mapOf(
                    "Asks for OTP / PIN / CVV" to "OTP / PIN / CVV माँगता है",
                    "Asks to install screen-sharing app" to "स्क्रीन-शेयरिंग ऐप इंस्टॉल करवाता है",
                    "Impersonates police / govt authority" to "पुलिस / सरकारी अधिकारी बनता है",
                    "Threatens arrest or legal action" to "गिरफ़्तारी या कानूनी कार्रवाई की धमकी",
                    "Bank / KYC / account-block pretext" to "बैंक / KYC / खाता बंद होने का बहाना",
                    "Demands payment or money transfer" to "पैसे भेजने की माँग",
                    "Tells you to keep it secret" to "बात छुपाने को कहता है",
                    "Lottery / prize / refund bait" to "लॉटरी / इनाम / रिफंड का लालच",
                    "Courier / parcel pretext" to "कूरियर / पार्सल का बहाना",
                    "Creates time pressure" to "जल्दबाज़ी का दबाव",
                    "Asks for Aadhaar / PAN details" to "आधार / PAN की जानकारी माँगता है",
                    "Asks for the code mentioned earlier" to "पहले बताया गया कोड माँगता है",
                    "Asks to pay the amount mentioned earlier" to "पहले बताई गई रकम भेजने को कहता है",
                    "Asks to open the app / link mentioned earlier" to "पहले बताया गया ऐप / लिंक खुलवाता है",
                    "Story, then pressure, then a demand" to "पहले कहानी, फिर दबाव, फिर माँग",
                    "Story leads up to a demand" to "कहानी के बाद माँग",
                    "Keeps asking again and again" to "बार-बार माँगता है",
                ),
            ),
            checkTitle = "क्या यह धोखा है?", checkSubtitle = "मैसेज या UPI लिंक पेस्ट करें या कॉलर की बात लिखें",
            checkHint = "जैसे: आपके FedEx पार्सल में गैरकानूनी सामान है, अधिकारी से बात करने के लिए 1 दबाएँ", checkButton = "जाँचें",
            payment = PaymentStrings(
                "UPI भुगतान का अनुरोध", "रकम नहीं बताई गई", "अपुष्ट प्राप्तकर्ता", "आप क्या करना चाहते थे?",
                "भेजना", "पाना", "पता नहीं",
                "रुकें। आप पैसे पाना चाहते थे, लेकिन इस अनुरोध से आपके खाते से पैसे जाएँगे।",
                "आप पैसे भेजेंगे। पहले अलग से प्राप्तकर्ता और रकम जाँचें।",
                "यह पैसे भेजने का अनुरोध है। पैसे पाने के लिए UPI पिन की ज़रूरत नहीं है।",
                "एक मान्य UPI भुगतान अनुरोध नहीं मिला। मूल स्रोत से अलग से जाँचें।",
                "अधिकतम 20,000 अक्षर डालें।", "नई जाँच", "UPI क्यूआर तस्वीर चुनें"
            ),
            checkVerdictScam = "यह धोखा लगता है", checkVerdictSuspicious = "सावधान · संदिग्ध लगता है",
            checkVerdictSafe = "धोखे के आम संकेत नहीं मिले",
            checkSafeBody = "फिर भी कभी OTP, PIN या बैंक जानकारी न दें, और पैसे पाने के लिए कभी भुगतान न करें।",
            lastAlert = "पिछली चेतावनी · अपुष्ट",
            demoTitle = "डेमो स्कैम कॉल चलाएँ", demoSubtitle = "सामान्य गति से नमूना बातचीत चलती है।",
            demoCourierTitle = "कूरियर PIN धोखा", demoCourierSub = "नकली कूरियर SMS PIN माँगता है",
            demoKycTitle = "बैंक KYC बंद होने की धमकी", demoKycSub = "OTP न देने पर खाता बंद करने की धमकी",
            demoArrestTitle = "डिजिटल अरेस्ट", demoArrestSub = "नकली पुलिस कानूनी धमकी देकर पैसे माँगती है",
            historyTitle = "कॉल लॉग", historyCount = { n -> "$n कॉल दर्ज" },
            clearAll = "सब हटाएँ", historyEmptyTitle = "अभी तक कोई धोखाधड़ी कॉल नहीं",
            historyEmptyBody = "डेमो और अपनी जाँच से कॉल रिकॉर्ड नहीं बनते।",
            loadSamples = "नमूना घटनाएँ दिखाएँ", detailTitle = "घटना का विवरण",
            callerAndTime = "कॉलर और समय", whatCallerSaid = "कॉलर ने क्या कहा", close = "बंद करें",
            stop = "रुको!", liveScamBadge = "लाइव कॉल · धोखाधड़ी पकड़ी गई", doThisNow = "अभी यह करें",
            step1 = "पैसे मत भेजो", step2 = "OTP या आधार नंबर किसी को मत बताओ",
            step3 = "कॉल काटो, परिवार को बताओ", call1930 = "1930 साइबर हेल्पलाइन पर कॉल करें",
            iKnowCaller = "यह व्यक्ति परिचित है",
            otpHeadline = "अभी OTP आया है", otpBody = "इस कॉल पर कोई यह कोड माँग सकता है।",
            filterAllTime = "सभी", filterToday = "आज", filter7Days = "पिछले 7 दिन", filter30Days = "पिछले 30 दिन",
            filterAllTypes = "सभी प्रकार", clearFilters = "फ़िल्टर हटाएँ",
            showingCount = { shown, total -> "$total में से $shown" }, noMatches = "इन फ़िल्टर से कोई कॉल नहीं मिली",
            catCourier = "कूरियर", catBankKyc = "बैंक / KYC", catFakePolice = "नकली पुलिस", catLoanLottery = "लोन / लॉटरी",
            catJobTask = "नौकरी / टास्क", catInvestment = "निवेश", catOtpDuringCall = "कॉल के दौरान OTP", catOther = "अन्य",
            searchHint = "नंबर या शब्द खोजें", statCaught = "पकड़े गए धोखे", statThisWeek = "पिछले 7 दिन",
            statTopType = "सबसे ज़्यादा", dayToday = "आज", dayYesterday = "कल",
            calledTimes = { n -> "$n बार कॉल" }, duration = "अवधि", actionsTitle = "आप क्या कर सकते हैं",
            reportCall1930 = "1930 हेल्पलाइन पर कॉल करें", shareReport = "रिपोर्ट भेजें", reportOnline = "cybercrime.gov.in पर शिकायत करें",
            blockNumber = "यह नंबर ब्लॉक करें", blockedDone = "नंबर ब्लॉक हो गया",
            blockCopied = "नंबर कॉपी हो गया। फ़ोन की ब्लॉक सूची में जोड़ें।", delete = "हटाएँ",
            deletedMsg = "घटना हटाई गई", undo = "वापस लाएँ", back = "वापस",
            settingsTitle = "सेटिंग्स", settingsSubtitle = "सुरक्षा सेटअप और जाँच", protectionTab = "सुरक्षा",
            protectionsReady = { n, t -> "$t में से $n सुरक्षा तैयार" },
            secProtection = "सुरक्षा", secVoice = "आवाज़ और भाषा", secCloud = "क्लाउड जाँच", secTry = "आज़माएँ",
            secDeveloper = "डेवलपर जाँच", devSubtitle = "Shizuku, ऑडियो स्ट्रीम और टेलीमेट्री",
            rowOverlay = "डायलर पर चेतावनी", rowOverlaySub = "कॉल स्क्रीन के ऊपर अलर्ट दिखाता है",
            rowOtp = "OTP सुरक्षा", rowOtpSub = "कॉल के दौरान OTP आने पर चेतावनी देता है",
            rowMonitor = "कॉल निगरानी", rowMonitorSub = "Shizuku से कॉल सुनता है",
            rowSpeech = "ऑफ़लाइन स्पीच मॉडल", rowSpeechSub = "बिना इंटरनेट कॉल की आवाज़ को टेक्स्ट बनाता है",
            rowModel = "धोखा पहचान मॉडल", rowModelReady = "हमारा · 7 प्रकार", rowModelRulesOnly = "केवल कीवर्ड नियम",
            statusAllow = "अनुमति दें", statusOn = "चालू", statusReady = "तैयार", statusDownload = "डाउनलोड",
            statusDownloading = { p -> "$p%" }, statusConnected = "जुड़ा है", statusSetUp = "सेटअप करें",
            rowLanguage = "ऐप और आवाज़ की भाषा", rowSpokenWarning = "आवाज़ में चेतावनी",
            rowSpokenWarningSub = "धोखाधड़ी कॉल पर चेतावनी बोलकर सुनाता है", previewVoice = "आवाज़ सुनें",
            rowGemini = "Gemini (वैकल्पिक क्लाउड मोड)", rowGeminiSub = "साफ़ बातचीत और हिंदी · इंटरनेट ज़रूरी",
            geminiNoKey = "चालू करने के लिए Gemini API key जोड़ें", apiKeySaved = "API key सहेजी गई", apiKeyLabel = "Gemini API key",
            change = "बदलें", remove = "हटाएँ", save = "सहेजें", cancel = "रद्द करें",
            rowTestOtp = "OTP अलर्ट जाँचें", rowTestOtpSub = "नमूना OTP के साथ चेतावनी दिखाता है", tryIt = "चलाएँ",
            navTips = "सुझाव", tipsTitle = "सुरक्षित रहें", tipsSubtitle = "फ़ोन धोखे कैसे होते हैं और उनसे कैसे बचें",
            tipOfDay = "आज का सुझाव", goldenRules = "धोखा पहचानने के 5 तरीके", knowTheScams = "धोखों को पहचानें",
            howItWorks = "यह कैसे होता है", whatToDo = "क्या करें", getHelp = "मदद लें",
            getHelpSub = "पैसे गए हैं? तुरंत 1930 पर कॉल करें और बैंक को बताएँ। नुकसान नहीं हुआ तो संदिग्ध कॉल या मैसेज की शिकायत चक्षु पर करें।",
            reportChakshu = "धोखे वाले कॉल / SMS की शिकायत (चक्षु)",
            latestNews = "ताज़ा धोखाधड़ी ख़बरें", newsLoading = "ख़बरें लोड हो रही हैं…", newsOffline = "ऑफ़लाइन · सहेजी गई ख़बरें",
            newsError = "ख़बरें लोड नहीं हुईं। इंटरनेट जाँचें।", newsEmpty = "हाल की कोई ख़बर नहीं मिली।",
            searchOnGoogle = "Google पर खोजें", refresh = "रीफ़्रेश", moreNews = "Google News पर और",
            newsSourceNote = "Google News से · पिछले 7 दिन",
            minutesAgo = { n -> "$n मिनट पहले" }, hoursAgo = { n -> "$n घंटे पहले" }, daysAgo = { n -> "$n दिन पहले" },
        )

        val MR = AppStrings(
            navHome = "होम", navHistory = "कॉल लॉग", navSystem = "सिस्टम",
            languageLabel = "भाषा",
            statusCaption = "स्थिती", statusIdle = "स्टँडबाय", statusOnCall = "कॉल सुरू",
            statusScam = "फसवणूक!", statusDemo = "डेमो",
            statusSubIdle = "खाली संदेश तपासा किंवा सिस्टममध्ये सेटअप पाहा.",
            statusSubCall = "या कॉलमध्ये फसवणुकीची चिन्हे ऐकली जात आहेत.",
            statusSubScam = "या कॉलमध्ये फसवणुकीची चिन्हे आहेत. फोन कट करा.",
            demoBanner = "डेमो मोड · बनावट कॉल", scenario = "प्रसंग", endDemo = "डेमो बंद करा",
            scamDetected = "फसवणूक आढळली", hangUp = "फोन कट करा", ok = "ठीक आहे",
            callNone = "कोणताही कॉल नाही", callWaiting = "येणाऱ्या कॉलची प्रतीक्षा",
            callMonitoring = "या कॉलचे निरीक्षण", callAwaitingAudio = "कॉल आढळला · आवाजाची प्रतीक्षा",
            callSimulated = "बनावट कॉल", unknownNumber = "अज्ञात नंबर",
            threatTitle = "फसवणुकीचा कॉल आढळला", risk = "धोका",
            severityLow = "कमी", severityMedium = "मध्यम", severityHigh = "जास्त", severityCritical = "गंभीर",
            scamTypeLabel = "फसवणुकीचा प्रकार", whyLabel = "ही फसवणूक का आहे", signsLabel = "धोक्याची चिन्हे",
            protectiveAdvice = "कोणताही OTP, PIN किंवा बँक माहिती देऊ नका. आत्ता फोन कट करा.",
            analysingTitle = "कॉल तपासला जात आहे",
            analysingBody = "दबाव, बनावट अधिकारी आणि कोड मागण्यावर लक्ष.",
            standbyTitle = "तयार", standbyBody = "थेट तपासणीसाठी कॉलची परवानगी आणि स्पीच मॉडेल आवश्यक आहे.",
            transcriptTitle = "थेट संभाषण", clear = "साफ करा", transcribing = "लिहिले जात आहे…",
            transcriptEmpty = "कॉल किंवा डेमो दरम्यान कॉल करणाऱ्याचे बोलणे इथे दिसेल.",
            speakerCaller = "कॉलर", speakerYou = "तुम्ही",
            acct = AccountStrings(
            onbTagline = "फसवणुकीच्या कॉलदरम्यान तुम्हाला लगेच इशारा देते.",
            onbVoiceNote = "ॲप आणि आवाजातील इशारा, दोन्ही याच भाषेत असतील.",
            onbContinue = "पुढे जा", onbHaveAccount = "आधीच खाते आहे?",
            onbSkip = "वगळा", onbNext = "पुढे", onbCreateAccount = "खाते तयार करा",
            onbStepOf = { n -> "पायरी $n / 3" },
            onbS1Title = "फसवणुकीच्या कॉलवर लगेच इशारा",
            onbS1Body = "CyberSentinel कॉल करणाऱ्याचे बोलणे ऐकते आणि बनावट पोलीस, KYC ची धमकी किंवा OTP मागणी ऐकताच मोठा लाल इशारा दाखवते.",
            onbS1Chip = "बनावट पोलीस · 98% धोका · फोन कट करा",
            onbS2Title = "तुमच्या OTP चे संरक्षण",
            onbS2Body = "कॉल सुरू असताना OTP आला तर तुम्हाला लगेच इशारा मिळतो, कारण कॉल करणारा तो चोरण्याचा प्रयत्न करत असू शकतो.",
            onbS2ChipSuffix = "कोणालाही सांगू नका",
            onbS3Title = "सल्ला आणि ताज्या फसवणूक बातम्या",
            onbS3Body = "सोप्या सल्ल्यांमधून फोन फसवणूक कशी होते ते शिका, आणि देशभरात समोर आलेल्या नव्या फसवणुकींची माहिती मिळवत राहा.",
            onbS3TipLabel = "आजचा सल्ला:", onbS3Tip = "बँक कधीही तुमचा OTP मागत नाही",
            onbS3NewsLabel = "ताज्या फसवणूक बातम्या", onbS3News = "भारतातून, रोज अपडेट",
            authWelcome = "CyberSentinel मध्ये आपले स्वागत आहे", authTagline = "तुमचे फसवणूक कॉल रेकॉर्ड क्लाउडमध्ये सुरक्षित ठेवण्यासाठी खाते तयार करा.",
            authRegister = "नोंदणी", authLogin = "लॉगिन", authContinueGoogle = "Google ने पुढे जा",
            authStepGmail = "Gmail खाते", authStepPhone = "मोबाइल नंबर",
            authGmailOnly = "फक्त Gmail पत्ते (@gmail.com) स्वीकारले जातात.",
            authNotGmail = "हा Gmail पत्ता नाही. कृपया @gmail.com खाते निवडा.",
            authGoogleFailed = "Google साइन-इन झाले नाही. पुन्हा प्रयत्न करा.",
            authNoWebClient = "Firebase मध्ये Google साइन-इन अजून सेट नाही (web client ID नाही).",
            authPhoneLabel = "10 अंकी मोबाइल नंबर", authPhoneInvalid = "योग्य 10 अंकी भारतीय मोबाइल नंबर टाका.",
            authSendOtp = "OTP पाठवा", authResendOtp = "OTP पुन्हा पाठवा", authResendIn = { n -> "${n} सेकंदांत पुन्हा पाठवा" },
            authOtpSent = { p -> "$p वर OTP पाठवला" }, authOtpLabel = "6 अंकी OTP", authVerify = "तपासा आणि पुढे जा",
            authOtpWrong = "चुकीचा OTP. कोड तपासून पुन्हा प्रयत्न करा.", authOtpExpired = "OTP ची मुदत संपली. OTP पुन्हा पाठवा दाबा.",
            authPhoneInUse = "हा नंबर आधीच दुसऱ्या खात्याशी जोडलेला आहे.",
            authTooMany = "खूप जास्त प्रयत्न. थोड्या वेळाने प्रयत्न करा.", authNetwork = "इंटरनेट कनेक्शन नाही.",
            authUnknown = "काहीतरी चुकले. पुन्हा प्रयत्न करा.",
            authNoAccountYet = "या Gmail चे खाते अजून नाही. नोंदणी पूर्ण करण्यासाठी मोबाइल नंबर तपासा.",
            authLocalDataNote = "या फोनवर आधीच जतन केलेले कॉल रेकॉर्ड फोनवरच राहतील आणि तुमच्या खात्यात बॅकअप होतील.",
            authUseOtherAccount = "दुसरे Gmail वापरा",
            authOr = "किंवा", authName = "पूर्ण नाव", authNameRequired = "कृपया तुमचे नाव टाका.",
            authGmailLabel = "Gmail पत्ता", authPassword = "पासवर्ड", authConfirmPassword = "पासवर्ड पुन्हा टाका",
            authPasswordRule = "किमान 8 अक्षरे, ज्यात एक अक्षर आणि एक अंक असावा.", authPasswordMismatch = "पासवर्ड जुळत नाहीत.",
            authLoginButton = "लॉगिन", authForgot = "पासवर्ड विसरलात?", authResetSent = { e -> "$e वर पासवर्ड बदलण्याची लिंक पाठवली." },
            authEmailInUse = "हे Gmail आधीच नोंदणीकृत आहे. कृपया लॉगिन करा.", authWrongPassword = "चुकीचा Gmail किंवा पासवर्ड.",
            authNoUser = "या Gmail चे खाते नाही. आधी नोंदणी करा.",
            authWeakPassword = "पासवर्ड कमकुवत आहे. किमान 8 अक्षरे, एक अक्षर आणि एक अंक वापरा.",
            authEmailPasswordDisabled = "Firebase मध्ये Gmail + पासवर्ड लॉगिन अजून चालू नाही.",
            authSmsNotAllowed = "Firebase मध्ये भारतासाठी OTP SMS अजून चालू नाही (SMS region policy).",
            authVerifyEmailSent = { e -> "$e वर पुष्टी लिंक पाठवली आहे. तुमचा Gmail पुष्टी करण्यासाठी ती उघडा." },
            authEmailNotVerified = "Gmail ची पुष्टी अजून झाली नाही", authResendLink = "लिंक पुन्हा पाठवा", authLinkSent = "पुष्टी लिंक पाठवली",
            authIveVerified = "पुष्टी केली",
            authAlreadyRegisteredTitle = "खाते आधीच अस्तित्वात आहे",
            authAlreadyRegisteredBody = { e -> "$e आधीच नोंदणीकृत आहे, त्यामुळे तुम्हाला थेट लॉगिन केले आहे." },
            authContinueToApp = "ॲपवर जा",
            secAccount = "खाते", logout = "लॉग आउट",
            logoutConfirm = "लॉग आउट करायचे? तुमचे कॉल रेकॉर्ड या फोनवर आणि क्लाउड बॅकअपमध्ये राहतील.",
            cloudBackup = "क्लाउड बॅकअप", cloudBackupSub = { n -> "$n रेकॉर्ड बॅकअप झाले" },
            cloudNotSetUp = "या बिल्डमध्ये क्लाउड बॅकअप सेट नाही.", syncNow = "आत्ता सिंक करा", syncDone = "सिंक झाले", syncFailed = "सिंक झाले नाही",
            ),
            det = DetectionStrings(
                timelineTitle = "फसवणूक कशी पुढे गेली",
                timelineSub = "कॉलरने वापरलेल्या क्रमाने इशारा देणारी चिन्हे",
                finalAssessment = "अंतिम मूल्यांकन",
                likelyCategory = "संभाव्य फसवणुकीचा प्रकार",
                evidence = "ओळखीचे पुरावे",
                evidenceCount = { n -> "$n संशयास्पद संभाषण घटना" },
                recommendedAction = "सुचवलेली कृती",
                actionHangUp = "फोन कट करा आणि घटनेची तक्रार करा: 1930 वर कॉल करा किंवा cybercrime.gov.in ला भेट द्या.",
                actionCaution = "सावध राहा: या कॉलरला कोणताही OTP, पैसे किंवा ॲपचा ॲक्सेस देऊ नका.",
                sevSuspicious = "संशयास्पद",
                sevWarning = "इशारा",
                sevHighRisk = "जास्त धोका",
                sevCritical = "गंभीर",
                linkedNote = "कॉलमध्ये आधी सांगितलेल्या गोष्टीशी जोडलेले",
                eventTitles = mapOf(
                    Category.AUTHORITY to "बनावट अधिकारी ओळखला",
                    Category.ARREST_THREAT to "धमकी ओळखली",
                    Category.SECRECY to "एकटे पाडण्याची चाल ओळखली",
                    Category.URGENCY to "दबावाची चाल ओळखली",
                    Category.BANK_KYC to "बँक / KYC बहाणा ओळखला",
                    Category.COURIER to "कुरिअर बहाणा ओळखला",
                    Category.PRIZE to "बक्षीस किंवा रिफंडचे आमिष ओळखले",
                    Category.OTP_REQUEST to "OTP मागणी ओळखली",
                    Category.REMOTE_ACCESS to "रिमोट-ॲक्सेस ॲपची मागणी ओळखली",
                    Category.PAYMENT to "पैशांची फसवणूक ओळखली",
                    Category.IDENTITY_DOCS to "ओळखपत्र मागणी ओळखली",
                ),
                signs = mapOf(
                    "Asks for OTP / PIN / CVV" to "OTP / PIN / CVV मागतो",
                    "Asks to install screen-sharing app" to "स्क्रीन-शेअरिंग ॲप इंस्टॉल करायला लावतो",
                    "Impersonates police / govt authority" to "पोलीस / सरकारी अधिकारी असल्याचे भासवतो",
                    "Threatens arrest or legal action" to "अटक किंवा कायदेशीर कारवाईची धमकी",
                    "Bank / KYC / account-block pretext" to "बँक / KYC / खाते बंद होण्याचा बहाणा",
                    "Demands payment or money transfer" to "पैसे पाठवण्याची मागणी",
                    "Tells you to keep it secret" to "गोष्ट लपवायला सांगतो",
                    "Lottery / prize / refund bait" to "लॉटरी / बक्षीस / रिफंडचे आमिष",
                    "Courier / parcel pretext" to "कुरिअर / पार्सलचा बहाणा",
                    "Creates time pressure" to "घाईचा दबाव",
                    "Asks for Aadhaar / PAN details" to "आधार / PAN ची माहिती मागतो",
                    "Asks for the code mentioned earlier" to "आधी सांगितलेला कोड मागतो",
                    "Asks to pay the amount mentioned earlier" to "आधी सांगितलेली रक्कम पाठवायला सांगतो",
                    "Asks to open the app / link mentioned earlier" to "आधी सांगितलेले ॲप / लिंक उघडायला लावतो",
                    "Story, then pressure, then a demand" to "आधी गोष्ट, मग दबाव, मग मागणी",
                    "Story leads up to a demand" to "गोष्टीनंतर मागणी",
                    "Keeps asking again and again" to "पुन्हा पुन्हा मागतो",
                ),
            ),
            checkTitle = "ही फसवणूक आहे का?", checkSubtitle = "संदेश किंवा UPI लिंक पेस्ट करा किंवा कॉलर काय म्हणाला ते लिहा",
            checkHint = "उदा. तुमच्या FedEx पार्सलमध्ये बेकायदेशीर वस्तू आहेत, अधिकाऱ्याशी बोलण्यासाठी 1 दाबा", checkButton = "तपासा",
            payment = PaymentStrings(
                "UPI पेमेंटची विनंती", "रक्कम दिलेली नाही", "ओळख अपुष्ट", "तुम्हाला काय करायचे होते?",
                "पाठवायचे", "घ्यायचे", "माहीत नाही",
                "थांबा. तुम्हाला पैसे मिळणे अपेक्षित होते, पण या विनंतीमुळे तुमच्या खात्यातून पैसे जातील.",
                "तुम्ही पैसे पाठवणार आहात. आधी प्राप्तकर्ता आणि रक्कम स्वतंत्रपणे तपासा.",
                "ही पैसे पाठवण्याची विनंती आहे. पैसे मिळवण्यासाठी UPI पिनची गरज नाही.",
                "एक वैध UPI पेमेंट विनंती वाचता आली नाही. मूळ स्रोत स्वतंत्रपणे तपासा.",
                "कमाल २०,००० अक्षरे वापरा.", "नवीन तपासणी", "UPI क्यूआरचे चित्र निवडा"
            ),
            checkVerdictScam = "ही फसवणूक वाटते", checkVerdictSuspicious = "सावध राहा · संशयास्पद वाटते",
            checkVerdictSafe = "फसवणुकीची सामान्य चिन्हे आढळली नाहीत",
            checkSafeBody = "तरीही कधीही OTP, PIN किंवा बँक माहिती देऊ नका, आणि पैसे मिळवण्यासाठी कधीही पैसे भरू नका.",
            lastAlert = "मागील इशारा · अपुष्ट",
            demoTitle = "डेमो स्कॅम कॉल चालवा", demoSubtitle = "सामान्य वेगाने नमुना संभाषण चालते.",
            demoCourierTitle = "कुरिअर PIN फसवणूक", demoCourierSub = "बनावट कुरिअर SMS PIN मागतो",
            demoKycTitle = "बँक KYC बंद होण्याची धमकी", demoKycSub = "OTP न दिल्यास खाते बंद करण्याची धमकी",
            demoArrestTitle = "डिजिटल अरेस्ट", demoArrestSub = "बनावट पोलीस कायदेशीर धमकी देऊन पैसे मागतात",
            historyTitle = "कॉल लॉग", historyCount = { n -> "$n कॉल नोंदवले" },
            clearAll = "सर्व हटवा", historyEmptyTitle = "अद्याप फसवणुकीचा कॉल नाही",
            historyEmptyBody = "डेमो आणि स्वतः केलेल्या तपासण्या कॉल म्हणून जतन होत नाहीत.",
            loadSamples = "नमुना घटना दाखवा", detailTitle = "घटनेचा तपशील",
            callerAndTime = "कॉलर आणि वेळ", whatCallerSaid = "कॉलर काय म्हणाला", close = "बंद करा",
            stop = "थांबा!", liveScamBadge = "थेट कॉल · फसवणूक आढळली", doThisNow = "आत्ता हे करा",
            step1 = "पैसे पाठवू नका", step2 = "OTP किंवा आधार नंबर कोणालाही सांगू नका",
            step3 = "फोन कट करा, कुटुंबाला सांगा", call1930 = "1930 सायबर हेल्पलाइनला कॉल करा",
            iKnowCaller = "ही व्यक्ती ओळखीची आहे",
            otpHeadline = "आत्ताच OTP आला आहे", otpBody = "या कॉलवर कोणी हा कोड मागू शकतो.",
            filterAllTime = "सर्व", filterToday = "आज", filter7Days = "मागील 7 दिवस", filter30Days = "मागील 30 दिवस",
            filterAllTypes = "सर्व प्रकार", clearFilters = "फिल्टर काढा",
            showingCount = { shown, total -> "$total पैकी $shown" }, noMatches = "या फिल्टरनुसार कोणताही कॉल नाही",
            catCourier = "कुरिअर", catBankKyc = "बँक / KYC", catFakePolice = "बनावट पोलीस", catLoanLottery = "कर्ज / लॉटरी",
            catJobTask = "नोकरी / टास्क", catInvestment = "गुंतवणूक", catOtpDuringCall = "कॉलदरम्यान OTP", catOther = "इतर",
            searchHint = "नंबर किंवा शब्द शोधा", statCaught = "पकडलेल्या फसवणुकी", statThisWeek = "मागील 7 दिवस",
            statTopType = "सर्वाधिक", dayToday = "आज", dayYesterday = "काल",
            calledTimes = { n -> "$n वेळा कॉल" }, duration = "कालावधी", actionsTitle = "तुम्ही काय करू शकता",
            reportCall1930 = "1930 हेल्पलाइनला कॉल करा", shareReport = "अहवाल पाठवा", reportOnline = "cybercrime.gov.in वर तक्रार करा",
            blockNumber = "हा नंबर ब्लॉक करा", blockedDone = "नंबर ब्लॉक झाला",
            blockCopied = "नंबर कॉपी झाला. फोनच्या ब्लॉक यादीत जोडा.", delete = "हटवा",
            deletedMsg = "घटना हटवली", undo = "परत आणा", back = "मागे",
            settingsTitle = "सेटिंग्ज", settingsSubtitle = "सुरक्षा सेटअप आणि तपासणी", protectionTab = "सुरक्षा",
            protectionsReady = { n, t -> "$t पैकी $n सुरक्षा तयार" },
            secProtection = "सुरक्षा", secVoice = "आवाज आणि भाषा", secCloud = "क्लाउड तपासणी", secTry = "वापरून पहा",
            secDeveloper = "डेव्हलपर तपासणी", devSubtitle = "Shizuku, ऑडिओ स्ट्रीम आणि टेलिमेट्री",
            rowOverlay = "डायलरवर इशारा", rowOverlaySub = "कॉल स्क्रीनवर अलर्ट दाखवतो",
            rowOtp = "OTP सुरक्षा", rowOtpSub = "कॉलदरम्यान OTP आल्यास इशारा देतो",
            rowMonitor = "कॉल निरीक्षण", rowMonitorSub = "Shizuku द्वारे कॉल ऐकतो",
            rowSpeech = "ऑफलाइन स्पीच मॉडेल", rowSpeechSub = "इंटरनेटशिवाय कॉलचा आवाज मजकुरात बदलतो",
            rowModel = "फसवणूक ओळख मॉडेल", rowModelReady = "आमचे · 7 प्रकार", rowModelRulesOnly = "फक्त कीवर्ड नियम",
            statusAllow = "परवानगी द्या", statusOn = "चालू", statusReady = "तयार", statusDownload = "डाउनलोड",
            statusDownloading = { p -> "$p%" }, statusConnected = "जोडलेले", statusSetUp = "सेटअप करा",
            rowLanguage = "ॲप आणि आवाजाची भाषा", rowSpokenWarning = "आवाजात इशारा",
            rowSpokenWarningSub = "फसवणुकीच्या कॉलवर इशारा बोलून सांगतो", previewVoice = "आवाज ऐका",
            rowGemini = "Gemini (पर्यायी क्लाउड मोड)", rowGeminiSub = "स्पष्ट संभाषण आणि हिंदी · इंटरनेट आवश्यक",
            geminiNoKey = "चालू करण्यासाठी Gemini API key जोडा", apiKeySaved = "API key जतन केली", apiKeyLabel = "Gemini API key",
            change = "बदला", remove = "काढा", save = "जतन करा", cancel = "रद्द करा",
            rowTestOtp = "OTP अलर्ट तपासा", rowTestOtpSub = "नमुना OTP सह इशारा दाखवतो", tryIt = "चालवा",
            navTips = "सल्ला", tipsTitle = "सुरक्षित राहा", tipsSubtitle = "फोन फसवणूक कशी होते आणि ती कशी टाळावी",
            tipOfDay = "आजचा सल्ला", goldenRules = "फसवणूक ओळखण्याचे 5 मार्ग", knowTheScams = "फसवणूक ओळखा",
            howItWorks = "हे कसे होते", whatToDo = "काय करावे", getHelp = "मदत मिळवा",
            getHelpSub = "पैसे गेले? लगेच 1930 वर फोन करा आणि बँकेला कळवा. नुकसान झाले नसेल तर संशयास्पद कॉल किंवा संदेशाची तक्रार चक्षुवर करा.",
            reportChakshu = "फसवणुकीच्या कॉल / SMS ची तक्रार (चक्षु)",
            latestNews = "ताज्या फसवणुकीच्या बातम्या", newsLoading = "बातम्या लोड होत आहेत…", newsOffline = "ऑफलाइन · जतन केलेल्या बातम्या",
            newsError = "बातम्या लोड झाल्या नाहीत. इंटरनेट तपासा.", newsEmpty = "अलीकडील बातमी सापडली नाही.",
            searchOnGoogle = "Google वर शोधा", refresh = "रिफ्रेश", moreNews = "Google News वर अधिक",
            newsSourceNote = "Google News वरून · मागील 7 दिवस",
            minutesAgo = { n -> "$n मिनिटांपूर्वी" }, hoursAgo = { n -> "$n तासांपूर्वी" }, daysAgo = { n -> "$n दिवसांपूर्वी" },
        )

        // December preview localizes the checker, setup and urgent help first.
        val HINGLISH = EN.copy(
            tipsTitle = "Scam se bachein", tipsSubtitle = "Phone par dhokha kaise pehchaanein aur kya karein",
            tipOfDay = "Aaj ki salaah", goldenRules = "Scam pehchaanne ke 5 tareeke", knowTheScams = "Scam ke tareeke",
            signsLabel = "Khatre ke sanket", whatToDo = "Kya karein", getHelp = "Madad lein",
            getHelpSub = "Paise chale gaye? Turant 1930 par call karein aur bank ko bataayein. Nuksaan nahi hua to sandigdh call ya message ki shikaayat Chakshu par karein.",
            reportCall1930 = "1930 par call karein", reportOnline = "cybercrime.gov.in par report karein",
            reportChakshu = "Chakshu par call ya SMS ki shikaayat karein",
            catCourier = "Delivery", catBankKyc = "Bank ki KYC", catFakePolice = "Nakli police", catLoanLottery = "Loan ya inaam",
            catJobTask = "Naukri", catInvestment = "Nivesh", catOtpDuringCall = "Call par OTP", catOther = "Baaki",
            demoArrestTitle = "Arrest ki dhamki", demoArrestSub = "Nakli police daraakar paise maangti hai.",
            speakerCaller = "Caller", speakerYou = "Aap", callSimulated = "Nakli call",
            languageLabel = "Bhasha", statusCaption = "STATUS", statusIdle = "Standby",
            statusSubIdle = "Neeche message check karein ya System mein setup dekhein.",
            checkTitle = "Kya yeh scam hai?", checkSubtitle = "Message, UPI link ya caller ki baat yahan likhein",
            checkHint = "Jaise, refund ke liye UPI PIN daaliye", checkButton = "Check karein",
            clear = "Hataayein", close = "Band karein", cancel = "Radd karein",
            save = "Save karein", change = "Badlein", delete = "Hataayein",
            payment = PaymentStrings(
                "UPI payment ki request", "Rakam nahin bataayi gayi", "Paise lene waale ki pehchaan pakki nahin hai",
                "Aap kya karna chahte the?", "Paise bhejna", "Paise lena", "Pata nahin",
                "Rukiye. Isse aapke account se paise jaayenge. Aap paise lene ki ummeed kar rahe the.",
                "Aap paise bhejenge. Pehle rakam aur paise lene waale ki alag se jaanch karein.",
                "Yeh paise bhejne ki request hai. Paise lene ke liye UPI PIN ki zaroorat nahi hai.",
                "Ek UPI request padh nahin paaye. Asli source se alag se jaanch karein.",
                "20,000 tak akshar likhein.", "Nayi jaanch", "UPI QR ki photo chunein"
            ),
            checkVerdictSafe = "Scam ke saaf sanket nahin mile",
            checkSafeBody = "Phir bhi OTP, PIN ya bank ki jaankaari na dein. Paise lene ke liye payment na karein.",
            demoCourierTitle = "Courier ke naam par PIN", demoCourierSub = "Nakli courier SMS ka PIN maangta hai.",
            demoKycTitle = "Bank KYC ki dhamki", demoKycSub = "OTP na bataane par account band karne ki dhamki milti hai.",
            demoTitle = "Demo scam call dekhein", demoSubtitle = "Ek misaal ki baatcheet dekhein.",
            endDemo = "Demo rokein", demoBanner = "Demo mode · Nakli call"
        )
    }
}

/** Welcome-flow, register / login and account strings (see [AppStrings.acct]). */
data class AccountStrings(
    val onbTagline: String,
    val onbVoiceNote: String,
    val onbContinue: String,
    val onbHaveAccount: String,
    val onbSkip: String,
    val onbNext: String,
    val onbCreateAccount: String,
    val onbStepOf: (Int) -> String,
    val onbS1Title: String,
    val onbS1Body: String,
    val onbS1Chip: String,
    val onbS2Title: String,
    val onbS2Body: String,
    val onbS2ChipSuffix: String,
    val onbS3Title: String,
    val onbS3Body: String,
    val onbS3TipLabel: String,
    val onbS3Tip: String,
    val onbS3NewsLabel: String,
    val onbS3News: String,
    val authWelcome: String,
    val authTagline: String,
    val authRegister: String,
    val authLogin: String,
    val authContinueGoogle: String,
    val authStepGmail: String,
    val authStepPhone: String,
    val authGmailOnly: String,
    val authNotGmail: String,
    val authGoogleFailed: String,
    val authNoWebClient: String,
    val authPhoneLabel: String,
    val authPhoneInvalid: String,
    val authSendOtp: String,
    val authResendOtp: String,
    val authResendIn: (Int) -> String,
    val authOtpSent: (String) -> String,
    val authOtpLabel: String,
    val authVerify: String,
    val authOtpWrong: String,
    val authOtpExpired: String,
    val authPhoneInUse: String,
    val authTooMany: String,
    val authNetwork: String,
    val authUnknown: String,
    val authNoAccountYet: String,
    val authLocalDataNote: String,
    val authUseOtherAccount: String,
    val authOr: String,
    val authName: String,
    val authNameRequired: String,
    val authGmailLabel: String,
    val authPassword: String,
    val authConfirmPassword: String,
    val authPasswordRule: String,
    val authPasswordMismatch: String,
    val authLoginButton: String,
    val authForgot: String,
    val authResetSent: (String) -> String,
    val authEmailInUse: String,
    val authWrongPassword: String,
    val authNoUser: String,
    val authWeakPassword: String,
    val authEmailPasswordDisabled: String,
    val authSmsNotAllowed: String,
    val authVerifyEmailSent: (String) -> String,
    val authEmailNotVerified: String,
    val authResendLink: String,
    val authLinkSent: String,
    val authIveVerified: String,
    val authAlreadyRegisteredTitle: String,
    val authAlreadyRegisteredBody: (String) -> String,
    val authContinueToApp: String,
    val secAccount: String,
    val logout: String,
    val logoutConfirm: String,
    val cloudBackup: String,
    val cloudBackupSub: (Int) -> String,
    val cloudNotSetUp: String,
    val syncNow: String,
    val syncDone: String,
    val syncFailed: String,
)

/** Scam timeline and warning-sign text (see [AppStrings.det]). */
data class DetectionStrings(
    val timelineTitle: String,
    val timelineSub: String,
    val finalAssessment: String,
    val likelyCategory: String,
    val evidence: String,
    val evidenceCount: (Int) -> String,
    val recommendedAction: String,
    val actionHangUp: String,
    val actionCaution: String,
    val sevSuspicious: String,
    val sevWarning: String,
    val sevHighRisk: String,
    val sevCritical: String,
    val linkedNote: String,
    /** Event title per warning sign ("Fake authority detected"). */
    val eventTitles: Map<Category, String>,
    /** English warning-sign chip (as the detectors produce it) -> this language. Empty for English. */
    val signs: Map<String, String>,
) {
    fun severity(sev: TimelineSeverity): String = when (sev) {
        TimelineSeverity.SUSPICIOUS -> sevSuspicious
        TimelineSeverity.WARNING -> sevWarning
        TimelineSeverity.HIGH_RISK -> sevHighRisk
        TimelineSeverity.CRITICAL -> sevCritical
    }

    fun eventTitle(category: Category): String = eventTitles[category] ?: category.label

    /** Translates a warning-sign chip; free text (e.g. from Gemini) is shown as it is. */
    fun sign(english: String): String = signs[english] ?: english
}
