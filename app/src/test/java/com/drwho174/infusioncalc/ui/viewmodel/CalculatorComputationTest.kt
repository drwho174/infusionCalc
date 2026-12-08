package com.drwho174.infusioncalc.ui.viewmodel

import com.drwho174.infusioncalc.domain.model.DoseScheme
import com.drwho174.infusioncalc.engine.AmountUnit
import com.drwho174.infusioncalc.engine.TimeBase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class CalculatorComputationTest {
    @Test
    fun `null precision keeps legacy dose and rate formatting`() {
        val scheme = scheme(doseDecimals = null, rateDecimals = null)

        val doseInput =
            computeValues(
                CalculatorForm(source = InputSource.DOSE, doseText = "8"),
                scheme,
                BigDecimal("4"),
                null,
            )
        assertEquals("8", doseInput.displayDose)
        assertEquals("120", doseInput.displayRate)

        val rateInput =
            computeValues(
                CalculatorForm(source = InputSource.RATE, rateText = "120"),
                scheme,
                BigDecimal("4"),
                null,
            )
        assertEquals("8", rateInput.displayDose)
        assertEquals("120", rateInput.displayRate)
    }

    @Test
    fun `dose precision controls computed dose display`() {
        val values =
            computeValues(
                CalculatorForm(source = InputSource.RATE, rateText = "1"),
                scheme(doseDecimals = 2, rateDecimals = null),
                BigDecimal("4"),
                null,
            )

        assertEquals("0.07", values.displayDose)
        assertEquals("0.07", values.resultValue?.toPlainString())
        assertTrue(values.doseValue!! > BigDecimal("0.0666"))
        assertTrue(values.doseValue < BigDecimal("0.0667"))
    }

    @Test
    fun `rate precision controls computed rate display`() {
        val values =
            computeValues(
                CalculatorForm(source = InputSource.DOSE, doseText = "0.001"),
                scheme(doseDecimals = null, rateDecimals = 2),
                BigDecimal("4"),
                null,
            )

        assertEquals("0.001", values.displayDose)
        assertEquals("0.02", values.displayRate)
        assertEquals("0.02", values.resultValue?.toPlainString())
    }

    @Test
    fun `dose precision does not affect rate display`() {
        val onlyDose =
            computeValues(
                CalculatorForm(source = InputSource.DOSE, doseText = "0.001"),
                scheme(doseDecimals = 0, rateDecimals = null),
                BigDecimal("4"),
                null,
            )
        val noPrecision =
            computeValues(
                CalculatorForm(source = InputSource.DOSE, doseText = "0.001"),
                scheme(doseDecimals = null, rateDecimals = null),
                BigDecimal("4"),
                null,
            )

        assertEquals("0.02", onlyDose.displayRate)
        assertEquals(noPrecision.displayRate, onlyDose.displayRate)
    }

    @Test
    fun `rate precision does not affect dose display`() {
        val onlyRate =
            computeValues(
                CalculatorForm(source = InputSource.RATE, rateText = "1"),
                scheme(doseDecimals = null, rateDecimals = 0),
                BigDecimal("4"),
                null,
            )
        val noPrecision =
            computeValues(
                CalculatorForm(source = InputSource.RATE, rateText = "1"),
                scheme(doseDecimals = null, rateDecimals = null),
                BigDecimal("4"),
                null,
            )

        assertEquals("0.067", onlyRate.displayDose)
        assertEquals(noPrecision.displayDose, onlyRate.displayDose)
    }

    @Test
    fun `both precision settings are applied independently`() {
        val both =
            computeValues(
                CalculatorForm(source = InputSource.DOSE, doseText = "0.001"),
                scheme(doseDecimals = 1, rateDecimals = 2),
                BigDecimal("4"),
                null,
            )
        val onlyRate =
            computeValues(
                CalculatorForm(source = InputSource.DOSE, doseText = "0.001"),
                scheme(doseDecimals = null, rateDecimals = 2),
                BigDecimal("4"),
                null,
            )

        assertEquals("0.001", both.displayDose)
        assertEquals("0.02", both.displayRate)
        assertEquals(onlyRate.displayRate, both.displayRate)
        assertEquals("0.02", both.resultValue?.toPlainString())
    }

    @Test
    fun `formatting does not change raw values`() {
        val scheme = scheme(doseDecimals = 6, rateDecimals = 6)
        val form = CalculatorForm(source = InputSource.DOSE, doseText = "0.001")

        val rawBefore = computeRaw(form, scheme.toEngine(), BigDecimal("4"), null)!!
        val values = computeValues(form, scheme, BigDecimal("4"), null)
        val rawAfter = computeRaw(form, scheme.toEngine(), BigDecimal("4"), null)!!

        assertEquals(0, rawBefore.second.compareTo(rawAfter.second))
        assertEquals(0, rawBefore.second.compareTo(BigDecimal("0.015")))
        assertEquals(0, BigDecimal("0.001").compareTo(values.doseValue))
        assertEquals("0.015", values.resultValue?.toPlainString())
    }

    @Test
    fun `zero and very small values are displayed consistently`() {
        val smallDose =
            computeValues(
                CalculatorForm(source = InputSource.RATE, rateText = "0.0001"),
                scheme(doseDecimals = 3, rateDecimals = 3),
                BigDecimal("4"),
                null,
            )
        val zero =
            computeValues(
                CalculatorForm(source = InputSource.DOSE, doseText = "0"),
                scheme(doseDecimals = 0, rateDecimals = 0),
                BigDecimal("4"),
                null,
            )

        assertEquals("<0.0005", smallDose.displayDose)
        assertEquals("<0.0005", smallDose.displayResult)
        assertEquals("0", zero.displayDose)
        assertNull(zero.displayResult)
    }

    @Test
    fun `positive dose rounded to zero displays the precision boundary`() {
        val values =
            computeValues(
                CalculatorForm(source = InputSource.RATE, rateText = "0.001"),
                scheme(doseDecimals = 2, rateDecimals = null),
                BigDecimal("4"),
                null,
            )

        assertEquals("<0.005", values.displayDose)
        assertEquals("<0.005", values.displayResult)
        assertEquals("0", values.resultValue?.toPlainString())
        assertTrue(values.doseValue!! > BigDecimal.ZERO)
    }

    @Test
    fun `positive rate rounded to zero displays the precision boundary`() {
        val values =
            computeValues(
                CalculatorForm(source = InputSource.DOSE, doseText = "0.0001"),
                scheme(doseDecimals = null, rateDecimals = 2),
                BigDecimal("4"),
                null,
            )

        assertEquals("<0.005", values.displayRate)
        assertEquals("<0.005", values.displayResult)
        assertEquals("0", values.resultValue?.toPlainString())
    }

    @Test
    fun `precision zero and six show boundaries for nonzero rounded values`() {
        val zeroDecimal =
            computeValues(
                CalculatorForm(source = InputSource.RATE, rateText = "0.1"),
                scheme(doseDecimals = 0, rateDecimals = 0),
                BigDecimal("4"),
                null,
            )
        val sixDecimals =
            computeValues(
                CalculatorForm(source = InputSource.RATE, rateText = "0.0000004"),
                scheme(doseDecimals = 6, rateDecimals = 6),
                BigDecimal("4"),
                null,
            )

        assertEquals("<0.5", zeroDecimal.displayDose)
        assertEquals("<0.5", zeroDecimal.displayResult)
        assertEquals("<0.0000005", sixDecimals.displayDose)
        assertEquals("<0.0000005", sixDecimals.displayResult)
    }

    private fun scheme(
        doseDecimals: Int?,
        rateDecimals: Int?,
    ) = DoseScheme(
        id = "s1",
        drugId = "d1",
        amountUnit = AmountUnit.MCG,
        perKg = false,
        perTime = TimeBase.PER_MINUTE,
        doseDecimals = doseDecimals,
        rateDecimals = rateDecimals,
    )
}
