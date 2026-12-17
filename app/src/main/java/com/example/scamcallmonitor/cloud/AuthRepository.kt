/*
 * CyberSentinel: account = a Gmail address (Google sign-in) + a verified mobile number (SMS OTP),
 * both on ONE Firebase user: Google signs in, then the phone credential is linked to that user.
 *
 * Registration is complete when the Firebase user has a phone number. Logging out only ends the
 * Firebase session; call records on the phone are never touched.
 */

package com.example.scamcallmonitor.cloud

import android.app.Activity
import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.scamcallmonitor.BuildConfig
import com.example.scamcallmonitor.utils.AppLogger
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.concurrent.TimeUnit

sealed interface AuthState {
    /** No app/google-services.json in the build: app runs without login, as before. */
    data object NotConfigured : AuthState
    data object SignedOut : AuthState
    /** Google done, phone OTP still needed. */
    data class NeedsPhone(val email: String, val name: String) : AuthState
    /** [emailVerified] is false for Gmail+password accounts until the link in the verification mail is opened. */
    data class SignedIn(val email: String, val name: String, val phone: String, val emailVerified: Boolean = true) : AuthState
}

/** Errors the UI shows in the user's language. */
enum class AuthError {
    NOT_GMAIL, GOOGLE_FAILED, NO_WEB_CLIENT_ID, PHONE_INVALID, OTP_WRONG, OTP_EXPIRED, PHONE_IN_USE, TOO_MANY, NETWORK, UNKNOWN,
    EMAIL_IN_USE, WRONG_PASSWORD, NO_USER, WEAK_PASSWORD, EMAIL_PASSWORD_DISABLED, SMS_NOT_ALLOWED
}

class AuthException(val error: AuthError, cause: Throwable? = null) : Exception(error.name, cause)

object AuthRepository {
    private const val TAG = "AUTH"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow<AuthState>(AuthState.NotConfigured)
    val state: StateFlow<AuthState> = _state.asStateFlow()

    /**
     * Set (to the Gmail) when someone taps Continue with Google on the Register tab with an account
     * that is already fully registered. The login screen stays up showing "account already exists"
     * until [dismissAlreadyRegistered] is called from its "Continue to app" button.
     */
    private val _alreadyRegistered = MutableStateFlow<String?>(null)
    val alreadyRegistered: StateFlow<String?> = _alreadyRegistered.asStateFlow()
    fun dismissAlreadyRegistered() { _alreadyRegistered.value = null }

    /** Last cloud sync outcome, for the Settings account row. */
    private val _lastSync = MutableStateFlow<CloudSync.SyncResult?>(null)
    val lastSync: StateFlow<CloudSync.SyncResult?> = _lastSync.asStateFlow()

    private val auth: FirebaseAuth? get() =
        if (BuildConfig.FIREBASE_CONFIGURED) runCatching { FirebaseAuth.getInstance() }.getOrNull() else null

    fun init(context: Context) {
        val a = auth ?: run { _state.value = AuthState.NotConfigured; return }
        refreshState(a.currentUser)
        if (_state.value is AuthState.SignedIn) syncInBackground(context)
    }

    private fun refreshState(user: FirebaseUser?) {
        _state.value = when {
            user == null -> AuthState.SignedOut
            user.phoneNumber.isNullOrBlank() -> AuthState.NeedsPhone(user.email.orEmpty(), user.displayName.orEmpty())
            else -> AuthState.SignedIn(user.email.orEmpty(), user.displayName.orEmpty(), user.phoneNumber.orEmpty(), user.isEmailVerified)
        }
    }

    /**
     * Call listening, recording and the OTP guard run only for a logged-in, fully registered user
     * (Gmail + verified phone). A build without Firebase has no login, so protection stays on there.
     */
    fun isProtectionActive(): Boolean = when (_state.value) {
        is AuthState.SignedIn, AuthState.NotConfigured -> true
        else -> false
    }

    /** Only real Gmail accounts: Google Workspace / other domains are rejected. */
    fun isGmail(email: String): Boolean =
        Regex("^[a-z0-9](?:[a-z0-9.+_-]*[a-z0-9])?@(gmail|googlemail)\\.com$").matches(email.trim().lowercase())

    /** At least 8 characters with at least one letter and one digit. */
    fun isStrongPassword(pw: String): Boolean =
        pw.length >= 8 && pw.any { it.isLetter() } && pw.any { it.isDigit() }

    // ---------------------------------------------------------------------------------- Gmail + password

    /**
     * Creates the account and mails a verification link to the Gmail address (proves the address is
     * real and belongs to the user). The phone OTP step follows (state becomes [AuthState.NeedsPhone]).
     */
    suspend fun registerWithEmail(name: String, email: String, password: String) {
        val a = auth ?: throw AuthException(AuthError.UNKNOWN)
        val mail = email.trim().lowercase()
        if (!isGmail(mail)) throw AuthException(AuthError.NOT_GMAIL)
        if (!isStrongPassword(password)) throw AuthException(AuthError.WEAK_PASSWORD)
        try {
            val user = a.createUserWithEmailAndPassword(mail, password).await().user ?: throw AuthException(AuthError.UNKNOWN)
            user.updateProfile(
                com.google.firebase.auth.UserProfileChangeRequest.Builder().setDisplayName(name.trim()).build()
            ).await()
            runCatching { user.sendEmailVerification().await() }
                .onFailure { AppLogger.w(TAG, "Verification mail failed: ${it.message}") }
            user.reload().await()
            refreshState(a.currentUser)
        } catch (e: FirebaseAuthUserCollisionException) {
            throw AuthException(AuthError.EMAIL_IN_USE, e)
        } catch (e: Exception) {
            AppLogger.w(TAG, "Register failed: ${e.message}")
            throw mapError(e)
        }
    }

    suspend fun loginWithEmail(context: Context, email: String, password: String) {
        val a = auth ?: throw AuthException(AuthError.UNKNOWN)
        val mail = email.trim().lowercase()
        if (!isGmail(mail)) throw AuthException(AuthError.NOT_GMAIL)
        try {
            a.signInWithEmailAndPassword(mail, password).await()
        } catch (e: Exception) {
            AppLogger.w(TAG, "Login failed: ${e.message}")
            throw when (e) {
                is com.google.firebase.auth.FirebaseAuthInvalidUserException -> AuthException(AuthError.NO_USER, e)
                // Newer Firebase projects (email enumeration protection) report both cases as this.
                is FirebaseAuthInvalidCredentialsException -> AuthException(AuthError.WRONG_PASSWORD, e)
                else -> mapError(e)
            }
        }
        val user = a.currentUser
        refreshState(user)
        val st = _state.value
        if (user != null && st is AuthState.SignedIn) {
            syncInBackground(context.applicationContext)
        }
    }

    suspend fun sendPasswordReset(email: String) {
        val a = auth ?: throw AuthException(AuthError.UNKNOWN)
        val mail = email.trim().lowercase()
        if (!isGmail(mail)) throw AuthException(AuthError.NOT_GMAIL)
        try { a.sendPasswordResetEmail(mail).await() } catch (e: Exception) { throw mapError(e) }
    }

    suspend fun resendEmailVerification() {
        val user = auth?.currentUser ?: return
        try { user.sendEmailVerification().await() } catch (e: Exception) { throw mapError(e) }
    }

    /** Re-reads the account after the user opened the verification link. */
    suspend fun refreshEmailVerified() {
        val user = auth?.currentUser ?: return
        runCatching { user.reload().await() }
        refreshState(auth?.currentUser)
    }

    // ---------------------------------------------------------------------------------- Google

    /** Shows the Google account picker, checks it is a Gmail address, signs in to Firebase. */
    suspend fun signInWithGoogle(activity: Activity, fromRegister: Boolean = false) {
        val a = auth ?: throw AuthException(AuthError.UNKNOWN)
        if (BuildConfig.GOOGLE_WEB_CLIENT_ID.isBlank()) throw AuthException(AuthError.NO_WEB_CLIENT_ID)

        val option = GetSignInWithGoogleOption.Builder(BuildConfig.GOOGLE_WEB_CLIENT_ID).build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
        val credential = try {
            CredentialManager.create(activity).getCredential(activity, request).credential
        } catch (e: GetCredentialCancellationException) {
            throw e // user closed the picker: not an error to show
        } catch (e: Exception) {
            AppLogger.w(TAG, "Google credential failed: ${e.message}")
            throw AuthException(AuthError.GOOGLE_FAILED, e)
        }
        if (credential !is CustomCredential || credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            throw AuthException(AuthError.GOOGLE_FAILED)
        }
        val google = GoogleIdTokenCredential.createFrom(credential.data)
        if (!isGmail(google.id)) throw AuthException(AuthError.NOT_GMAIL)

        try {
            a.signInWithCredential(GoogleAuthProvider.getCredential(google.idToken, null)).await()
        } catch (e: Exception) {
            AppLogger.w(TAG, "Firebase Google sign-in failed: ${e.message}")
            throw mapError(e).takeIf { it.error == AuthError.NETWORK } ?: AuthException(AuthError.GOOGLE_FAILED, e)
        }
        // Google has verified the address; double-check what Firebase stored.
        val user = a.currentUser
        if (user == null || !isGmail(user.email.orEmpty()) || !user.isEmailVerified) {
            a.signOut()
            throw AuthException(AuthError.NOT_GMAIL)
        }
        // Fully registered already (phone verified earlier): on the Register tab, say so before
        // letting them in. Set before the state flips so the login gate never closes in between.
        if (fromRegister && !user.phoneNumber.isNullOrBlank()) _alreadyRegistered.value = user.email.orEmpty()
        refreshState(user)
        if (_state.value is AuthState.SignedIn) syncInBackground(activity.applicationContext)
    }

    // ---------------------------------------------------------------------------------- Phone OTP

    /** "+91" + 10 digits starting 6-9 (Indian mobile). Returns E.164 or null. */
    fun normalizeIndianMobile(input: String): String? {
        val digits = input.filter { it.isDigit() }.let { d ->
            when {
                d.length == 12 && d.startsWith("91") -> d.drop(2)
                d.length == 11 && d.startsWith("0") -> d.drop(1)
                else -> d
            }
        }
        return if (Regex("^[6-9]\\d{9}$").matches(digits)) "+91$digits" else null
    }

    interface OtpCallbacks {
        fun onCodeSent(verificationId: String, token: PhoneAuthProvider.ForceResendingToken)
        /** Android read the SMS itself; registration already finished. */
        fun onAutoVerified()
        fun onError(error: AuthError)
    }

    fun sendOtp(activity: Activity, phoneE164: String, resendToken: PhoneAuthProvider.ForceResendingToken?, cb: OtpCallbacks) {
        val a = auth ?: return cb.onError(AuthError.UNKNOWN)
        val builder = PhoneAuthOptions.newBuilder(a)
            .setPhoneNumber(phoneE164)
            .setTimeout(60L, TimeUnit.SECONDS)
            .setActivity(activity)
            .setCallbacks(object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
                override fun onCodeSent(id: String, token: PhoneAuthProvider.ForceResendingToken) = cb.onCodeSent(id, token)
                override fun onVerificationCompleted(credential: PhoneAuthCredential) {
                    scope.launch {
                        try { linkPhone(activity.applicationContext, credential); cb.onAutoVerified() }
                        catch (e: AuthException) { cb.onError(e.error) }
                    }
                }
                override fun onVerificationFailed(e: FirebaseException) {
                    AppLogger.w(TAG, "OTP send failed: ${e.message}")
                    // "Not allowed" here means Phone sign-in is off or the SMS region (India) is blocked.
                    val err = mapError(e).error
                    cb.onError(if (err == AuthError.EMAIL_PASSWORD_DISABLED) AuthError.SMS_NOT_ALLOWED else err)
                }
            })
        if (resendToken != null) builder.setForceResendingToken(resendToken)
        PhoneAuthProvider.verifyPhoneNumber(builder.build())
    }

    suspend fun verifyOtp(context: Context, verificationId: String, code: String) {
        linkPhone(context, PhoneAuthProvider.getCredential(verificationId, code.trim()))
    }

    /** Links the verified number to the signed-in Google user, saves the profile, uploads local records. */
    private suspend fun linkPhone(context: Context, credential: PhoneAuthCredential) {
        val user = auth?.currentUser ?: throw AuthException(AuthError.UNKNOWN)
        val isNew = user.phoneNumber.isNullOrBlank()
        try {
            if (isNew) user.linkWithCredential(credential).await() else user.updatePhoneNumber(credential).await()
            user.reload().await()
        } catch (e: Exception) {
            AppLogger.w(TAG, "Phone link failed: ${e.message}")
            throw mapError(e)
        }
        val fresh = auth?.currentUser ?: user
        refreshState(fresh)
        // Profile + upload run in the app-wide scope: the login screen (and its coroutine) closes
        // the moment the state flips to SignedIn.
        syncInBackground(context.applicationContext)
    }

    // ---------------------------------------------------------------------------------- Session

    fun syncInBackground(context: Context, onDone: ((Result<CloudSync.SyncResult>) -> Unit)? = null) {
        scope.launch {
            // Keep users/{uid} (name, Gmail, phone) up to date on every sync.
            auth?.currentUser?.takeIf { !it.phoneNumber.isNullOrBlank() }?.let { u ->
                runCatching {
                    CloudSync.saveProfile(u.uid, u.displayName.orEmpty(), u.email.orEmpty(), u.phoneNumber.orEmpty(),
                        createdAtMs = u.metadata?.creationTimestamp)
                }.onFailure { AppLogger.w(TAG, "Profile save failed: ${it.message}") }
            }
            val r = runCatching { CloudSync.syncAll(context.applicationContext) }
            r.onSuccess { _lastSync.value = it }.onFailure { AppLogger.w(TAG, "Sync failed: ${it.message}") }
            onDone?.invoke(r)
        }
    }

    /** Ends the session only. Records saved on this phone stay on this phone. */
    suspend fun signOut(context: Context) {
        // Protection stops with the session: end any call recording that is running right now.
        runCatching {
            context.startService(
                android.content.Intent(context, com.example.scamcallmonitor.services.monitor.LiveCallMonitorService::class.java)
                    .setAction(com.example.scamcallmonitor.services.monitor.LiveCallMonitorService.ACTION_STOP_MONITOR)
            )
        }
        auth?.signOut()
        runCatching { CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest()) }
        _lastSync.value = null
        _alreadyRegistered.value = null
        refreshState(null)
    }

    private fun mapError(e: Throwable): AuthException = when (e) {
        is AuthException -> e
        is com.google.firebase.auth.FirebaseAuthWeakPasswordException -> AuthException(AuthError.WEAK_PASSWORD, e)
        is com.google.firebase.auth.FirebaseAuthException
            if e.errorCode == "ERROR_OPERATION_NOT_ALLOWED" -> AuthException(AuthError.EMAIL_PASSWORD_DISABLED, e)
        is FirebaseAuthUserCollisionException -> AuthException(AuthError.PHONE_IN_USE, e)
        is FirebaseAuthInvalidCredentialsException ->
            if (e.errorCode == "ERROR_INVALID_PHONE_NUMBER") AuthException(AuthError.PHONE_INVALID, e)
            else if (e.errorCode == "ERROR_SESSION_EXPIRED") AuthException(AuthError.OTP_EXPIRED, e)
            else AuthException(AuthError.OTP_WRONG, e)
        is FirebaseTooManyRequestsException -> AuthException(AuthError.TOO_MANY, e)
        is com.google.firebase.FirebaseNetworkException -> AuthException(AuthError.NETWORK, e)
        else -> AuthException(AuthError.UNKNOWN, e)
    }
}
