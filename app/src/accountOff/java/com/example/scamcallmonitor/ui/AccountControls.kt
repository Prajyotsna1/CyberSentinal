package com.example.scamcallmonitor.ui

import androidx.compose.runtime.Composable
import com.example.scamcallmonitor.history.CheckSummary

// The public variants have no account screen, network permission or transport.
@Composable internal fun AccountSettings() = Unit
@Composable internal fun AccountResetNotice() = Unit
@Composable internal fun SyncChoice(@Suppress("UNUSED_PARAMETER") row: CheckSummary) = Unit
