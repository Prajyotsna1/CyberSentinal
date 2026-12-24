package com.example.scamcallmonitor.ui

import com.example.scamcallmonitor.alerts.AlertLanguage
import com.example.scamcallmonitor.ui.awareness.AwarenessContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Loads every language table. AppStrings once grew past the 255-argument limit for one method:
 * it compiled, but Android refused to load the class and the app crashed on launch.
 */
class AppStringsTest {

    @Test
    fun allLanguagesLoad() {
        listOf(AppStrings.EN, AppStrings.HI, AppStrings.MR, AppStrings.HINGLISH).forEach { s ->
            assertTrue(s.navHome.isNotBlank())
            assertTrue(s.onbS1Title.isNotBlank())
            assertTrue(s.authLogin.isNotBlank())
            assertEquals(3, listOf(s.onbStepOf(1), s.onbStepOf(2), s.onbStepOf(3)).distinct().size)
        }
    }

    @Test fun u03_offlineTipsIncludeEveryTopicAndExplainTheSmsLimit() {
        val en = AwarenessContent.guides(AlertLanguage.ENGLISH)
        for (language in AlertLanguage.entries) {
            val rules = AwarenessContent.rules(language)
            val guides = AwarenessContent.guides(language)
            assertEquals(5, rules.size)
            assertEquals(7, guides.size)
            assertEquals(en.map { it.category }, guides.map { it.category })
            assertTrue(guides.last().whatToDo.contains("CyberSentinel"))
            assertTrue(guides.last().whatToDo.contains("SMS"))
            assertTrue(AppStrings.forLanguage(language).getHelpSub.contains("1930"))
            if (language != AlertLanguage.ENGLISH) {
                assertTrue(rules.none { it in AwarenessContent.rules(AlertLanguage.ENGLISH) })
                assertTrue(guides.none { it in en })
            }
        }
    }

    @Test
    fun constructorStaysUnderArgumentLimit() {
        // Leave room for copy$default's extra mask/marker arguments.
        val params = AppStrings::class.java.declaredConstructors.maxOf { it.parameterCount }
        assertTrue("AppStrings has $params constructor parameters", params <= 200)
    }
}
