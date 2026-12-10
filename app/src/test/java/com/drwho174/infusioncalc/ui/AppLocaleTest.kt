package com.drwho174.infusioncalc.ui

import android.content.res.Configuration
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.math.BigDecimal
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class AppLocaleTest {
    private lateinit var previousLocale: Locale

    @Before
    fun setUp() {
        previousLocale = Locale.getDefault()
    }

    @After
    fun tearDown() {
        Locale.setDefault(previousLocale)
    }

    @Test
    fun `system English app Russian uses comma`() {
        Locale.setDefault(Locale.US)

        applyAppResourcesLocale("ru")

        assertEquals("2,500", formatDoseDisplay(BigDecimal("2.5")))
    }

    @Test
    fun `system Russian app English uses dot`() {
        Locale.setDefault(Locale.forLanguageTag("ru"))

        applyAppResourcesLocale("en")

        assertEquals("2.500", formatDoseDisplay(BigDecimal("2.5")))
    }

    @Test
    fun `matching system and app locales use that locale`() {
        Locale.setDefault(Locale.forLanguageTag("ru"))
        applyAppResourcesLocale("ru")
        assertEquals("2,500", formatDoseDisplay(BigDecimal("2.5")))

        Locale.setDefault(Locale.US)
        applyAppResourcesLocale("en")
        assertEquals("2.500", formatDoseDisplay(BigDecimal("2.5")))
    }

    @Test
    fun `switching app locale in the same process updates the formatter`() {
        applyAppResourcesLocale("ru")
        assertEquals("2,500", formatDoseDisplay(BigDecimal("2.5")))

        applyAppResourcesLocale("en")
        assertEquals("2.500", formatDoseDisplay(BigDecimal("2.5")))
    }

    private fun applyAppResourcesLocale(language: String) {
        val application = RuntimeEnvironment.getApplication()
        val configuration =
            Configuration(application.resources.configuration).apply {
                setLocale(Locale.forLanguageTag(language))
            }
        val localized = application.createConfigurationContext(configuration)
        applyAppLocale(localized.resources)
    }
}
