package com.drwho174.infusioncalc.ui.viewmodel

import com.drwho174.infusioncalc.domain.model.DoseScheme
import com.drwho174.infusioncalc.engine.AmountUnit
import com.drwho174.infusioncalc.engine.TimeBase
import com.drwho174.infusioncalc.ui.DOSE_DISPLAY_DECIMALS
import com.drwho174.infusioncalc.ui.formatDoseDisplay
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.math.BigDecimal
import java.util.Locale

class DoseDisplayPrecisionTest {
    private lateinit var previousLocale: Locale

    @Before
    fun setUp() {
        previousLocale = Locale.getDefault()
        Locale.setDefault(Locale.US)
    }

    @After
    fun tearDown() {
        Locale.setDefault(previousLocale)
    }

    @Test
    fun `dose is displayed with exactly three fractional digits`() {
        assertEquals(3, DOSE_DISPLAY_DECIMALS)
        assertEquals("2.000", formatDoseDisplay(BigDecimal("2"), Locale.US))
        assertEquals("2.500", formatDoseDisplay(BigDecimal("2.5"), Locale.US))
        assertEquals("2.345", formatDoseDisplay(BigDecimal("2.345"), Locale.US))
        assertEquals("0.000", formatDoseDisplay(BigDecimal("0"), Locale.US))
    }

    @Test
    fun `dose uses HALF_UP and preserves trailing zeros`() {
        assertEquals("2.346", formatDoseDisplay(BigDecimal("2.3456"), Locale.US))
        assertEquals("0.000", formatDoseDisplay(BigDecimal("0.0004"), Locale.US))
        assertEquals("0.001", formatDoseDisplay(BigDecimal("0.0005"), Locale.US))
    }

    @Test
    fun `dose formatter uses the locale decimal separator`() {
        val russian = Locale.forLanguageTag("ru")
        assertEquals("2,000", formatDoseDisplay(BigDecimal("2"), russian))
        assertEquals("2,346", formatDoseDisplay(BigDecimal("2.3456"), russian))
        assertEquals("0,001", formatDoseDisplay(BigDecimal("0.0005"), russian))
        assertEquals("2.000", formatDoseDisplay(BigDecimal("2"), Locale.US))
    }

    @Test
    fun `dose formatter does not mutate the source value`() {
        val value = BigDecimal("2.3456")
        val before = value.toPlainString()
        val beforeScale = value.scale()

        formatDoseDisplay(value, Locale.US)

        assertEquals(before, value.toPlainString())
        assertEquals(beforeScale, value.scale())
    }

    @Test
    fun `doseDecimals does not affect computed dose display`() {
        val zero = scheme(doseDecimals = 0)
        val six = scheme(doseDecimals = 6)

        val zeroValues = computeValues(form(rate = "1"), zero, BigDecimal("4"), null)
        val sixValues = computeValues(form(rate = "1"), six, BigDecimal("4"), null)

        assertEquals("0.067", zeroValues.displayDose)
        assertEquals("0.067", sixValues.displayDose)
        assertEquals("0.067", zeroValues.displayResult)
        assertEquals("0.067", sixValues.displayResult)
        assertEquals(0, zeroValues.doseValue!!.compareTo(sixValues.doseValue))
    }

    @Test
    fun `dose input field remains raw text`() {
        val values = computeValues(form(dose = "2.5"), scheme(doseDecimals = 3), BigDecimal("4"), null)

        assertEquals("2.5", values.displayDose)
        assertEquals(0, BigDecimal("2.5").compareTo(values.doseValue))
    }

    @Test
    fun `rate mode keeps raw dose and formats only its display`() {
        val form = form(rate = "1")
        val values = computeValues(form, scheme(), BigDecimal("4"), null)

        assertEquals("0.067", values.displayDose)
        assertTrue(values.doseValue!! > BigDecimal("0.0666"))
        assertTrue(values.doseValue < BigDecimal("0.0667"))
        assertEquals(InputSource.RATE, form.source)
    }

    private fun form(
        dose: String = "",
        rate: String = "",
    ) = CalculatorForm(
        doseText = dose,
        rateText = rate,
        source = if (rate.isNotEmpty()) InputSource.RATE else InputSource.DOSE,
    )

    private fun scheme(doseDecimals: Int? = null) =
        DoseScheme(
            id = "s1",
            drugId = "d1",
            amountUnit = AmountUnit.MCG,
            perKg = false,
            perTime = TimeBase.PER_MINUTE,
            doseDecimals = doseDecimals,
        )
}
