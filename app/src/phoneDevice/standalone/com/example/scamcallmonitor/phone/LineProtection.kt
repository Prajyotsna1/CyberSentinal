package com.example.scamcallmonitor.phone

import android.telecom.Call
import androidx.compose.runtime.Composable
import kotlinx.coroutines.CoroutineScope

/** The standalone Phone build never requests usage access or runs Guard checks. */
@Suppress("UNUSED_PARAMETER")
internal class SimAlerts(phone: PhoneService) {
    fun observe(scope: CoroutineScope) = Unit
    fun clear() = Unit
}

/** The isolated device test dialler has no screening rules or network. */
@Composable
internal fun LineProtection(phone: PhoneService, row: CallView, call: Call, single: Boolean,
                            revision: Int, onWarning: suspend () -> Unit) = Unit
