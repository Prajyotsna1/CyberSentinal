package com.example.scamcallmonitor.state

import android.content.Context

internal class PhoneStateSource(@Suppress("UNUSED_PARAMETER") context: Context) : CallStateSource {
    override val setupAvailable = false
    override val supported = false
    override val permissionGranted = false
    override fun observe(onCall: (Boolean) -> Unit): () -> Unit = {}
}
