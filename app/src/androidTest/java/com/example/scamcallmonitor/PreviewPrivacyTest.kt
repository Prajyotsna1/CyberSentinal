package com.example.scamcallmonitor

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.xmlpull.v1.XmlPullParser

class PreviewPrivacyTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun b02_noCloudSpeechOrBridgeClasses() {
        for (name in listOf("com.google.firebase.FirebaseApp", "org.vosk.Model", "com.whispercpp.whisper.WhisperContext", "rikka.shizuku.Shizuku",
            "com.example.scamcallmonitor.IShellService", "com.example.scamcallmonitor.ILogCallback",
            "com.example.scamcallmonitor.ai.GeminiApiKeyManager", "com.example.scamcallmonitor.cloud.AuthRepository")) {
            assertThrows(ClassNotFoundException::class.java) { context.classLoader.loadClass(name) }
        }
        assertFalse(context.assets.list("").orEmpty().any { it.contains("scrcpy") })
    }

    @Test fun p01_packagedRulesExcludeEachStorageDomainFromBackupAndTransfer() {
        val expected = setOf("root", "file", "database", "sharedpref", "external",
            "device_root", "device_file", "device_database", "device_sharedpref")
        val rules = mutableMapOf<String, MutableSet<String>>()
        context.resources.getXml(R.xml.data_extraction_rules).use { xml ->
            var section = ""
            while (xml.next() != XmlPullParser.END_DOCUMENT) {
                if (xml.eventType != XmlPullParser.START_TAG) continue
                when (xml.depth) {
                    2 -> {
                        section = xml.name
                        rules[section] = mutableSetOf()
                    }
                    3 -> {
                        assertEquals("exclude", xml.name)
                        assertEquals(".", xml.getAttributeValue(null, "path"))
                        rules.getValue(section).add(xml.getAttributeValue(null, "domain"))
                    }
                }
            }
        }
        assertEquals(mapOf("cloud-backup" to expected, "device-transfer" to expected), rules)
    }

    @Suppress("DEPRECATION")
    @Test fun t01a_noBackupOrLiveEntryPoints() {
        assertEquals(0, context.applicationInfo.flags and ApplicationInfo.FLAG_ALLOW_BACKUP)
        val flags = PackageManager.GET_PROVIDERS or PackageManager.GET_SERVICES or
            PackageManager.GET_RECEIVERS or PackageManager.GET_PERMISSIONS
        val info = context.packageManager.getPackageInfo(context.packageName, flags)
        assertFalse(info.providers.orEmpty().any { it.name.endsWith("FirebaseInitProvider") })
        val services = info.services.orEmpty().filter { it.name.startsWith("com.example.scamcallmonitor.") }
        val devicePhone = context.packageName == "com.example.scamcallmonitor.phone.device"
        val devicePilot = context.packageName == "com.example.scamcallmonitor.pilot.device"
        val guard = BuildConfig.FLAVOR == "guard"
        if (guard) {
            assertEquals(2, services.size)
            assertTrue(services.all { it.exported })
            assertEquals(mapOf(
                "com.example.scamcallmonitor.phone.PhoneService" to "android.permission.BIND_INCALL_SERVICE",
                "com.example.scamcallmonitor.screening.IncomingScreeningService" to "android.permission.BIND_SCREENING_SERVICE"
            ), services.associate { it.name to it.permission })
        } else if (devicePhone) {
            val service = services.single()
            assertEquals("com.example.scamcallmonitor.phone.PhoneService", service.name)
            assertTrue(service.exported)
            assertEquals("android.permission.BIND_INCALL_SERVICE", service.permission)
        } else if (devicePilot) {
            val service = services.single()
            assertEquals("com.example.scamcallmonitor.pilot.PeerService", service.name)
            assertFalse(service.exported)
        } else if (BuildConfig.FLAVOR == "connected") {
            val screening = services.single()
            assertEquals("com.example.scamcallmonitor.screening.IncomingScreeningService", screening.name)
            assertTrue(screening.exported)
            assertEquals("android.permission.BIND_SCREENING_SERVICE", screening.permission)
        } else assertTrue(services.isEmpty())
        assertFalse(info.receivers.orEmpty().any { it.name.contains("OtpCallTrap") })
        val prohibited = setOf("READ_CALL_LOG", "RECEIVE_SMS", "READ_CONTACTS", "CALL_PHONE",
            "ANSWER_PHONE_CALLS", "RECORD_AUDIO", "MANAGE_ONGOING_CALLS", "POST_NOTIFICATIONS")
        val permissions = info.requestedPermissions.orEmpty().map { it.substringAfterLast('.') }
        assertEquals(devicePilot || guard, "INTERNET" in permissions)
        assertEquals(guard, "PACKAGE_USAGE_STATS" in permissions)
        assertEquals(devicePhone || guard || BuildConfig.FLAVOR == "lab", "READ_PHONE_STATE" in permissions)
        val exceptions = when {
            devicePhone || guard -> setOf("CALL_PHONE", "POST_NOTIFICATIONS")
            devicePilot -> setOf("RECORD_AUDIO", "POST_NOTIFICATIONS")
            else -> emptySet()
        }
        assertEquals(exceptions, permissions.intersect(prohibited))
    }
}
