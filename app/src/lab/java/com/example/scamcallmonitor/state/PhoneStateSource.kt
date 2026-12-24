package com.example.scamcallmonitor.state

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager

internal class PhoneStateSource(private val context: Context) : CallStateSource {
    private val phone get() = context.getSystemService(TelephonyManager::class.java)
    @Suppress("DEPRECATION")
    override val supported get() = if (android.os.Build.VERSION.SDK_INT >= 35) {
        phone?.isDeviceVoiceCapable == true
    } else phone?.isVoiceCapable == true
    override val permissionGranted get() =
        context.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED

    override fun observe(onCall: (Boolean) -> Unit): () -> Unit {
        val service = checkNotNull(phone)
        val listener = object : TelephonyCallback(), TelephonyCallback.CallStateListener {
            override fun onCallStateChanged(state: Int) = onCall(state != TelephonyManager.CALL_STATE_IDLE)
        }
        service.registerTelephonyCallback(context.mainExecutor, listener)
        return { service.unregisterTelephonyCallback(listener) }
    }
}
