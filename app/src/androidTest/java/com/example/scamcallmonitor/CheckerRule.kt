package com.example.scamcallmonitor

import android.content.pm.ApplicationInfo
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry

/** The empty ComponentActivity in ui-test-manifest is debug-only. Host isolated
 * release tests inside the existing activity without exporting a test entry point. */
internal fun createCheckerRule(): ComposeContentTestRule {
    val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationInfo
    if (app.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) return createComposeRule()
    val host = createAndroidComposeRule<MainActivity>()
    return object : ComposeContentTestRule by host {
        override fun setContent(composable: @Composable () -> Unit) {
            host.activityRule.scenario.onActivity { it.setContent(content = composable) }
            host.waitForIdle()
        }
    }
}
