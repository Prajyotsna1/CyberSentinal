/*
 * CyberSentinel: Register / Login.
 *   Step 1 - Gmail: Google account picker; only @gmail.com accounts are accepted.
 *   Step 2 - Mobile: +91 number -> SMS OTP -> verified number is linked to the same account.
 * Register and Login run the same two steps; Login skips step 2 when the account already has a number.
 */

package com.example.scamcallmonitor.ui.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.scamcallmonitor.cloud.AuthError
import com.example.scamcallmonitor.cloud.AuthException
import com.example.scamcallmonitor.cloud.AuthRepository
import com.example.scamcallmonitor.cloud.AuthState
import com.example.scamcallmonitor.ui.AppStrings
import com.example.scamcallmonitor.ui.CsColors
import com.example.scamcallmonitor.ui.LanguageSwitch
import com.example.scamcallmonitor.ui.LocalStrings
import com.google.firebase.auth.PhoneAuthProvider
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

fun AppStrings.message(e: AuthError): String = when (e) {
    AuthError.NOT_GMAIL -> authNotGmail
    AuthError.GOOGLE_FAILED -> authGoogleFailed
    AuthError.NO_WEB_CLIENT_ID -> authNoWebClient
    AuthError.PHONE_INVALID -> authPhoneInvalid
    AuthError.OTP_WRONG -> authOtpWrong
    AuthError.OTP_EXPIRED -> authOtpExpired
    AuthError.PHONE_IN_USE -> authPhoneInUse
    AuthError.TOO_MANY -> authTooMany
    AuthError.NETWORK -> authNetwork
    AuthError.UNKNOWN -> authUnknown
    AuthError.EMAIL_IN_USE -> authEmailInUse
    AuthError.WRONG_PASSWORD -> authWrongPassword
    AuthError.NO_USER -> authNoUser
    AuthError.WEAK_PASSWORD -> authWeakPassword
    AuthError.EMAIL_PASSWORD_DISABLED -> authEmailPasswordDisabled
    AuthError.SMS_NOT_ALLOWED -> authSmsNotAllowed
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun AuthScreen(startInRegister: Boolean = true, onBack: (() -> Unit)? = null) {
    val s = LocalStrings.current
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val scope = rememberCoroutineScope()
    val authState by AuthRepository.state.collectAsState()

    var isRegister by rememberSaveable { mutableStateOf(startInRegister) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }

    // Gmail + password form
    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var confirm by rememberSaveable { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    // Phone step
    var phone by rememberSaveable { mutableStateOf("") }
    var otp by rememberSaveable { mutableStateOf("") }
    var verificationId by rememberSaveable { mutableStateOf<String?>(null) }
    var sentTo by rememberSaveable { mutableStateOf("") }
    var resendToken by remember { mutableStateOf<PhoneAuthProvider.ForceResendingToken?>(null) }
    var resendIn by remember { mutableIntStateOf(0) }
    LaunchedEffect(resendIn) { if (resendIn > 0) { delay(1000); resendIn-- } }

    val needsPhone = authState as? AuthState.NeedsPhone
    val alreadyRegistered by AuthRepository.alreadyRegistered.collectAsState()

    // Register tab + Google account that is already registered: tell them, then go straight in.
    alreadyRegistered?.let { mail ->
        AlertDialog(
            onDismissRequest = {}, // must choose the button
            icon = { Icon(Icons.Outlined.CheckCircle, null, tint = CsColors.Safe, modifier = Modifier.size(32.dp)) },
            title = { Text(s.authAlreadyRegisteredTitle, fontWeight = FontWeight.Bold) },
            text = { Text(s.authAlreadyRegisteredBody(mail), lineHeight = 20.sp) },
            confirmButton = {
                Button(
                    onClick = { AuthRepository.dismissAlreadyRegistered() },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = CsColors.Accent, contentColor = CsColors.OnAccent)
                ) { Text(s.authContinueToApp, fontWeight = FontWeight.Bold) }
            },
            // Cancel = don't go in with this account: sign out again and stay on Register.
            dismissButton = {
                TextButton(onClick = { scope.launch { AuthRepository.signOut(context) } }) {
                    Text(s.cancel, color = CsColors.TextSecondary)
                }
            },
            containerColor = CsColors.Surface,
            titleContentColor = CsColors.TextPrimary,
            textContentColor = CsColors.TextSecondary
        )
    }

    fun sendOtp(resend: Boolean) {
        val e164 = AuthRepository.normalizeIndianMobile(phone)
        if (e164 == null) { error = s.authPhoneInvalid; return }
        val act = activity ?: return
        error = null; busy = true
        AuthRepository.sendOtp(act, e164, if (resend) resendToken else null, object : AuthRepository.OtpCallbacks {
            override fun onCodeSent(verificationId: String, token: PhoneAuthProvider.ForceResendingToken) {
                act.runOnUiThread {
                    busy = false; verificationIdSetter(verificationId); resendToken = token; sentTo = e164; resendIn = 60
                }
            }
            override fun onAutoVerified() { act.runOnUiThread { busy = false } }
            override fun onError(error: AuthError) { act.runOnUiThread { busy = false; errorSetter(s.message(error)) } }

            // Small indirections so the anonymous object can write Compose state.
            private fun verificationIdSetter(v: String) { verificationId = v; otp = "" }
            private fun errorSetter(m: String) { error = m }
        })
    }

    Box(
        modifier = Modifier.fillMaxSize().background(CsColors.Bg).safeDrawingPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Back to the welcome screens (only before an account exists).
                if (onBack != null && needsPhone == null) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = s.back, tint = CsColors.TextPrimary)
                    }
                } else Spacer(Modifier.width(1.dp))
                LanguageSwitch()
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier.size(64.dp).background(CsColors.AccentContainer, CircleShape),
                    contentAlignment = Alignment.Center
                ) { Icon(Icons.Outlined.Shield, null, tint = CsColors.Accent, modifier = Modifier.size(34.dp)) }
                Text(s.authWelcome, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = CsColors.TextPrimary, textAlign = TextAlign.Center)
                Text(s.authTagline, fontSize = 14.sp, color = CsColors.TextSecondary, textAlign = TextAlign.Center, lineHeight = 19.sp)
            }

            // Register / Login switch (before an account exists)
            if (needsPhone == null) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    listOf(true to s.authRegister, false to s.authLogin).forEachIndexed { i, (reg, label) ->
                        SegmentedButton(
                            selected = isRegister == reg,
                            onClick = { isRegister = reg; error = null; info = null },
                            shape = SegmentedButtonDefaults.itemShape(i, 2),
                            colors = SegmentedButtonDefaults.colors(
                                activeContainerColor = CsColors.AccentContainer,
                                activeContentColor = CsColors.Accent,
                                inactiveContainerColor = CsColors.Surface,
                                inactiveContentColor = CsColors.TextSecondary
                            )
                        ) { Text(label, fontWeight = FontWeight.SemiBold) }
                    }
                }

                val passwordVisual = if (showPassword) VisualTransformation.None else PasswordVisualTransformation()
                val eye: @Composable () -> Unit = {
                    IconButton(onClick = { showPassword = !showPassword }) {
                        Icon(
                            if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                            contentDescription = s.authPassword, tint = CsColors.TextSecondary
                        )
                    }
                }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = CsColors.Surface),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, CsColors.Outline)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (isRegister) {
                            OutlinedTextField(
                                value = name, onValueChange = { name = it.take(60); error = null },
                                modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = !busy,
                                label = { Text(s.authName) },
                                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
                                shape = RoundedCornerShape(12.dp), colors = fieldColors()
                            )
                        }
                        OutlinedTextField(
                            value = email, onValueChange = { email = it.trim(); error = null },
                            modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = !busy,
                            label = { Text(s.authGmailLabel) },
                            placeholder = { Text("name@gmail.com", color = CsColors.TextMuted) },
                            isError = email.isNotEmpty() && email.contains("@") && !AuthRepository.isGmail(email),
                            supportingText = { Text(s.authGmailOnly, fontSize = 12.sp) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                            shape = RoundedCornerShape(12.dp), colors = fieldColors()
                        )
                        OutlinedTextField(
                            value = password, onValueChange = { password = it; error = null },
                            modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = !busy,
                            label = { Text(s.authPassword) },
                            visualTransformation = passwordVisual, trailingIcon = eye,
                            supportingText = if (isRegister) { { Text(s.authPasswordRule, fontSize = 12.sp) } } else null,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = if (isRegister) ImeAction.Next else ImeAction.Done),
                            shape = RoundedCornerShape(12.dp), colors = fieldColors()
                        )

                        if (isRegister) {
                            OutlinedTextField(
                                value = confirm, onValueChange = { confirm = it; error = null },
                                modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = !busy,
                                label = { Text(s.authConfirmPassword) },
                                visualTransformation = passwordVisual,
                                isError = confirm.isNotEmpty() && confirm != password,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Next),
                                shape = RoundedCornerShape(12.dp), colors = fieldColors()
                            )
                            OutlinedTextField(
                                value = phone,
                                onValueChange = { v -> phone = v.filter { it.isDigit() }.take(10); error = null },
                                modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = !busy,
                                label = { Text(s.authPhoneLabel) },
                                prefix = { Text("+91 ", color = CsColors.TextPrimary) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                shape = RoundedCornerShape(12.dp), colors = fieldColors()
                            )
                            PrimaryButton(text = s.authSendOtp, busy = busy, enabled = activity != null) {
                                error = when {
                                    name.isBlank() -> s.authNameRequired
                                    !AuthRepository.isGmail(email) -> s.authNotGmail
                                    !AuthRepository.isStrongPassword(password) -> s.authWeakPassword
                                    password != confirm -> s.authPasswordMismatch
                                    AuthRepository.normalizeIndianMobile(phone) == null -> s.authPhoneInvalid
                                    else -> null
                                }
                                if (error != null) return@PrimaryButton
                                busy = true; info = null
                                scope.launch {
                                    try {
                                        AuthRepository.registerWithEmail(name, email, password)
                                        info = s.authVerifyEmailSent(email.lowercase())
                                        busy = false
                                        sendOtp(resend = false) // account exists now; continue with the phone step
                                    } catch (e: AuthException) {
                                        error = s.message(e.error); busy = false
                                    } catch (e: Exception) {
                                        error = s.authUnknown; busy = false
                                    }
                                }
                            }
                        } else {
                            PrimaryButton(text = s.authLoginButton, busy = busy, enabled = email.isNotBlank() && password.isNotEmpty()) {
                                error = null; info = null; busy = true
                                scope.launch {
                                    try { AuthRepository.loginWithEmail(context, email, password) }
                                    catch (e: AuthException) { error = s.message(e.error) }
                                    catch (e: Exception) { error = s.authUnknown }
                                    busy = false
                                }
                            }
                            TextButton(
                                onClick = {
                                    error = null; info = null
                                    scope.launch {
                                        try { AuthRepository.sendPasswordReset(email); info = s.authResetSent(email.lowercase()) }
                                        catch (e: AuthException) { error = s.message(e.error) }
                                        catch (e: Exception) { error = s.authUnknown }
                                    }
                                },
                                enabled = !busy,
                                modifier = Modifier.align(Alignment.End)
                            ) { Text(s.authForgot, color = CsColors.Accent) }
                        }
                    }
                }

                // --- or Google ---
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Box(Modifier.weight(1f).height(1.dp).background(CsColors.Outline))
                    Text(s.authOr, color = CsColors.TextSecondary, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 12.dp))
                    Box(Modifier.weight(1f).height(1.dp).background(CsColors.Outline))
                }
                OutlinedButton(
                    onClick = {
                        val act = activity ?: return@OutlinedButton
                        error = null; info = null; busy = true
                        scope.launch {
                            try {
                                AuthRepository.signInWithGoogle(act, fromRegister = isRegister)
                            } catch (_: GetCredentialCancellationException) {
                            } catch (e: AuthException) {
                                error = s.message(e.error)
                            } catch (e: Exception) {
                                error = s.authUnknown
                            }
                            busy = false
                        }
                    },
                    enabled = !busy && activity != null,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, CsColors.Outline)
                ) {
                    Text("G", color = CsColors.Accent, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                    Spacer(Modifier.width(10.dp))
                    Text(s.authContinueGoogle, color = CsColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                }
            } else {
                // --- Step 1 done: account created / signed in ---
                StepCard(number = 1, title = s.authStepGmail, done = true) {
                    Text(needsPhone.email, color = CsColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    TextButton(onClick = {
                        scope.launch { AuthRepository.signOut(context); verificationId = null; otp = ""; error = null; info = null }
                    }) { Text(s.authUseOtherAccount, color = CsColors.Accent) }
                }
            }

            // --- Step 2: Mobile number + OTP ---
            if (needsPhone != null) {
                if (!isRegister) Note(s.authNoAccountYet, CsColors.Warn)
                StepCard(number = 2, title = s.authStepPhone, done = false) {
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { v -> phone = v.filter { it.isDigit() }.take(10); error = null },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        enabled = !busy,
                        label = { Text(s.authPhoneLabel) },
                        prefix = { Text("+91 ", color = CsColors.TextPrimary) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        shape = RoundedCornerShape(12.dp),
                        colors = fieldColors()
                    )

                    if (verificationId == null) {
                        PrimaryButton(text = s.authSendOtp, busy = busy, enabled = phone.length == 10) { sendOtp(resend = false) }
                    } else {
                        Text(s.authOtpSent(sentTo), color = CsColors.Safe, fontSize = 13.sp)
                        OutlinedTextField(
                            value = otp,
                            onValueChange = { v -> otp = v.filter { it.isDigit() }.take(6); error = null },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            enabled = !busy,
                            label = { Text(s.authOtpLabel) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            shape = RoundedCornerShape(12.dp),
                            colors = fieldColors()
                        )
                        PrimaryButton(text = s.authVerify, busy = busy, enabled = otp.length == 6) {
                            val id = verificationId ?: return@PrimaryButton
                            error = null; busy = true
                            scope.launch {
                                try { AuthRepository.verifyOtp(context, id, otp) }
                                catch (e: AuthException) { error = s.message(e.error) }
                                catch (e: Exception) { error = s.authUnknown }
                                busy = false
                            }
                        }
                        TextButton(onClick = { sendOtp(resend = true) }, enabled = resendIn == 0 && !busy) {
                            Text(if (resendIn > 0) s.authResendIn(resendIn) else s.authResendOtp, color = if (resendIn == 0) CsColors.Accent else CsColors.TextMuted)
                        }
                    }
                }
            }

            info?.let { Note(it, CsColors.Safe) }
            error?.let { Note(it, CsColors.Danger) }
            Note(s.authLocalDataNote, CsColors.TextSecondary)
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun StepCard(number: Int, title: String, done: Boolean, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = CsColors.Surface),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, if (done) CsColors.Safe.copy(alpha = 0.5f) else CsColors.Outline)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (done) {
                    Icon(Icons.Outlined.CheckCircle, null, tint = CsColors.Safe, modifier = Modifier.size(24.dp))
                } else {
                    Box(
                        modifier = Modifier.size(24.dp).background(CsColors.Accent, CircleShape),
                        contentAlignment = Alignment.Center
                    ) { Text("$number", color = CsColors.OnAccent, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
                }
                Spacer(Modifier.width(10.dp))
                Text(title, color = CsColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
            content()
        }
    }
}

@Composable
private fun PrimaryButton(text: String, busy: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled && !busy,
        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = CsColors.Accent,
            contentColor = CsColors.OnAccent,
            disabledContainerColor = CsColors.Accent.copy(alpha = 0.35f),
            disabledContentColor = CsColors.OnAccent.copy(alpha = 0.7f)
        )
    ) {
        if (busy) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = CsColors.OnAccent)
        else Text(text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun Note(text: String, color: Color) {
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Icons.Outlined.Info, null, tint = color, modifier = Modifier.size(18.dp).padding(top = 1.dp))
        Text(text, color = color, fontSize = 13.sp, lineHeight = 18.sp)
    }
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = CsColors.Accent,
    unfocusedBorderColor = CsColors.Outline,
    focusedTextColor = CsColors.TextPrimary,
    unfocusedTextColor = CsColors.TextPrimary,
    focusedLabelColor = CsColors.Accent,
    unfocusedLabelColor = CsColors.TextSecondary,
    cursorColor = CsColors.Accent
)
