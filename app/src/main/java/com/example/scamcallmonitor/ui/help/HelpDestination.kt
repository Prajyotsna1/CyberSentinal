package com.example.scamcallmonitor.ui.help

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri

/** No message text, scanned data or caller-supplied address can enter this API. */
internal enum class HelpDestination(val address: String) {
    DIAL("tel:1930"),
    CYBERCRIME("https://cybercrime.gov.in/"),
    SANCHAR_SAATHI("https://www.sancharsaathi.gov.in/"),
    SEBI_CHECK("https://investor.sebi.gov.in/qr-verification.html");

    fun intent() = Intent(if (this == DIAL) Intent.ACTION_DIAL else Intent.ACTION_VIEW, address.toUri())

    fun open(context: Context): Boolean = try {
        context.startActivity(intent())
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }
}
