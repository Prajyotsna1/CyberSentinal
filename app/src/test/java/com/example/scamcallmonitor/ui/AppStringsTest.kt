package com.example.scamcallmonitor.ui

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
        listOf(AppStrings.EN, AppStrings.HI, AppStrings.MR).forEach { s ->
            assertTrue(s.navHome.isNotBlank())
            assertTrue(s.onbS1Title.isNotBlank())
            assertTrue(s.authLogin.isNotBlank())
            assertEquals(3, listOf(s.onbStepOf(1), s.onbStepOf(2), s.onbStepOf(3)).distinct().size)
        }
    }

    @Test
    fun constructorStaysUnderArgumentLimit() {
        // Leave room for copy$default's extra mask/marker arguments.
        val params = AppStrings::class.java.declaredConstructors.maxOf { it.parameterCount }
        assertTrue("AppStrings has $params constructor parameters", params <= 200)
    }
}
