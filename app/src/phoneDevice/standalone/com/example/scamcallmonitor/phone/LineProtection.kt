package com.example.scamcallmonitor.phone

import android.telecom.Call
import androidx.compose.runtime.Composable

/** The isolated device test dialler has no screening rules or network. */
@Composable
internal fun LineProtection(phone: PhoneService, row: CallView, call: Call, single: Boolean,
                            revision: Int, onWarning: suspend () -> Unit) = Unit
