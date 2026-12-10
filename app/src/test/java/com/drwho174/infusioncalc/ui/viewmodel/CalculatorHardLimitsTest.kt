package com.drwho174.infusioncalc.ui.viewmodel

import com.drwho174.infusioncalc.domain.model.DoseScheme
import com.drwho174.infusioncalc.engine.AmountUnit
import com.drwho174.infusioncalc.engine.HardLimitStatus
import com.drwho174.infusioncalc.engine.TimeBase
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.math.BigDecimal
import java.util.Locale

class CalculatorHardLimitsTest {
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
    fun `no limits means both statuses are not set`() {
        val values = calculate(dose = "8")

        assertEquals(HardLimitStatus.NotSet, values.hardLimits.maxDose)
        assertEquals(HardLimitStatus.NotSet, values.hardLimits.maxRate)
    }

    @Test
    fun `dose below limit is within`() {
        val values = calculate(dose = "4", maxDose = "5")
        assertWithin(values.hardLimits.maxDose, "4", "5")
    }

    @Test
    fun `dose equal to limit is within`() {
        val values = calculate(dose = "5", maxDose = "5")
        assertWithin(values.hardLimits.maxDose, "5", "5")
    }

    @Test
    fun `dose above limit is exceeded`() {
        val values = calculate(dose = "6", maxDose = "5")
        assertExceeded(values.hardLimits.maxDose, "6", "5")
    }

    @Test
    fun `rate below limit is within`() {
        val values = calculate(dose = "4", maxRate = "100")
        assertWithin(values.hardLimits.maxRate, "60", "100")
    }

    @Test
    fun `rate equal to limit is within`() {
        val values = calculate(dose = "4", maxRate = "60")
        assertWithin(values.hardLimits.maxRate, "60", "60")
    }

    @Test
    fun `rate above limit is exceeded`() {
        val values = calculate(dose = "4", maxRate = "50")
        assertExceeded(values.hardLimits.maxRate, "60", "50")
    }

    @Test
    fun `both limits can be exceeded`() {
        val values = calculate(dose = "10", maxDose = "5", maxRate = "100")
        assertExceeded(values.hardLimits.maxDose, "10", "5")
        assertExceeded(values.hardLimits.maxRate, "150", "100")
    }

    @Test
    fun `only max dose is exceeded`() {
        val values = calculate(dose = "10", maxDose = "5", maxRate = "200")
        assertExceeded(values.hardLimits.maxDose, "10", "5")
        assertWithin(values.hardLimits.maxRate, "150", "200")
    }

    @Test
    fun `only max rate is exceeded`() {
        val values = calculate(dose = "10", maxDose = "20", maxRate = "100")
        assertWithin(values.hardLimits.maxDose, "10", "20")
        assertExceeded(values.hardLimits.maxRate, "150", "100")
    }

    @Test
    fun `rate mode checks both raw values`() {
        val values =
            calculate(
                source = InputSource.RATE,
                rate = "150",
                maxDose = "20",
                maxRate = "100",
            )

        assertWithin(values.hardLimits.maxDose, "10", "20")
        assertExceeded(values.hardLimits.maxRate, "150", "100")
    }

    @Test
    fun `dose mode checks both raw values`() {
        val values =
            calculate(
                source = InputSource.DOSE,
                dose = "10",
                maxDose = "20",
                maxRate = "100",
            )

        assertWithin(values.hardLimits.maxDose, "10", "20")
        assertExceeded(values.hardLimits.maxRate, "150", "100")
    }

    @Test
    fun `per kg compares normalized dose not absolute dose`() {
        val values =
            calculate(
                dose = "0.1",
                weight = "70",
                concentration = "160",
                perKg = true,
                maxDose = "0.5",
                maxRate = "2",
            )

        assertWithin(values.hardLimits.maxDose, "0.1", "0.5")
        assertExceeded(values.hardLimits.maxRate, "2.625", "2")
    }

    @Test
    fun `absolute scheme compares absolute dose`() {
        val values = calculate(dose = "10", perKg = false, maxDose = "5")

        assertExceeded(values.hardLimits.maxDose, "10", "5")
    }

    @Test
    fun `missing weight makes derived dose unavailable`() {
        val values =
            calculate(
                source = InputSource.RATE,
                rate = "2.625",
                concentration = "160",
                perKg = true,
                maxDose = "0.5",
                maxRate = "100",
            )

        assertEquals(HardLimitStatus.Unavailable, values.hardLimits.maxDose)
        assertWithin(values.hardLimits.maxRate, "2.625", "100")
    }

    @Test
    fun `missing concentration makes derived rate unavailable`() {
        val values =
            calculate(
                source = InputSource.DOSE,
                dose = "0.1",
                concentration = null,
                maxDose = "0.1",
                maxRate = "100",
            )

        assertWithin(values.hardLimits.maxDose, "0.1", "0.1")
        assertEquals(HardLimitStatus.Unavailable, values.hardLimits.maxRate)
    }

    @Test
    fun `invalid limits stay invalid regardless of actual values`() {
        val values = calculate(dose = "1", maxDose = "0", maxRate = "-1")

        assertTrue(values.hardLimits.maxDose is HardLimitStatus.InvalidLimit)
        assertTrue(values.hardLimits.maxRate is HardLimitStatus.InvalidLimit)
    }

    @Test
    fun `small excess above limit is not hidden by display precision`() {
        val values =
            calculate(
                source = InputSource.RATE,
                rate = "1.04",
                concentration = "60",
                doseDecimals = 0,
                maxDose = "1",
            )

        assertEquals("1.040", values.displayDose)
        assertExceeded(values.hardLimits.maxDose, "1.04", "1")
    }

    @Test
    fun `per kg rate mode yields normalized dose within and above limit`() {
        val atLimit =
            calculate(
                source = InputSource.RATE,
                rate = "2.625",
                concentration = "160",
                weight = "70",
                perKg = true,
                maxDose = "0.1",
            )
        val aboveLimit =
            calculate(
                source = InputSource.RATE,
                rate = "2.625",
                concentration = "160",
                weight = "70",
                perKg = true,
                maxDose = "0.099",
            )

        assertWithin(atLimit.hardLimits.maxDose, "0.1", "0.1")
        assertExceeded(aboveLimit.hardLimits.maxDose, "0.1", "0.099")
    }

    @Test
    fun `per hour dose is compared in the same time dimension`() {
        val atLimit =
            calculate(
                source = InputSource.DOSE,
                dose = "5",
                concentration = "0.1",
                amountUnit = AmountUnit.MG,
                perTime = TimeBase.PER_HOUR,
                maxDose = "5",
                maxRate = "50",
            )
        val aboveLimit =
            calculate(
                source = InputSource.DOSE,
                dose = "5",
                concentration = "0.1",
                amountUnit = AmountUnit.MG,
                perTime = TimeBase.PER_HOUR,
                maxDose = "4",
            )

        assertWithin(atLimit.hardLimits.maxDose, "5", "5")
        assertWithin(atLimit.hardLimits.maxRate, "50", "50")
        assertExceeded(aboveLimit.hardLimits.maxDose, "5", "4")
    }

    @Test
    fun `mg amount unit keeps actual dose in mg`() {
        val values =
            calculate(
                source = InputSource.DOSE,
                dose = "5",
                concentration = "0.1",
                amountUnit = AmountUnit.MG,
                perTime = TimeBase.PER_HOUR,
                maxDose = "4",
            )

        assertExceeded(values.hardLimits.maxDose, "5", "4")
    }

    @Test
    fun `rate mode without concentration keeps rate and makes dose unavailable`() {
        val values =
            calculate(
                source = InputSource.RATE,
                rate = "2.625",
                concentration = null,
                maxDose = "0.1",
                maxRate = "100",
            )

        assertEquals("2.625", values.displayRate)
        assertEquals(HardLimitStatus.Unavailable, values.hardLimits.maxDose)
        assertWithin(values.hardLimits.maxRate, "2.625", "100")
    }

    @Test
    fun `invalid actual values are unavailable rather than within`() {
        val values = calculate(dose = "0", maxDose = "1", maxRate = "100")

        assertEquals(HardLimitStatus.Unavailable, values.hardLimits.maxDose)
        assertEquals(HardLimitStatus.Unavailable, values.hardLimits.maxRate)
    }

    @Test
    fun `hard limits do not modify raw values`() {
        val values =
            calculate(
                dose = "10",
                maxDose = "5",
                maxRate = "100",
            )

        assertEquals(0, BigDecimal("10").compareTo(values.doseValue))
        assertEquals(0, BigDecimal("150").compareTo(values.rateValue))
        assertExceeded(values.hardLimits.maxDose, "10", "5")
        assertExceeded(values.hardLimits.maxRate, "150", "100")
    }

    @Test
    fun `limit check uses raw values not display result`() {
        val values =
            calculate(
                source = InputSource.RATE,
                rate = "1.04",
                concentration = "60",
                doseDecimals = 0,
                maxDose = "1",
            )

        assertEquals("1.040", values.displayResult)
        assertExceeded(values.hardLimits.maxDose, "1.04", "1")
    }

    @Suppress("LongParameterList")
    private fun calculate(
        source: InputSource = InputSource.DOSE,
        dose: String = "",
        rate: String = "",
        concentration: String? = "4",
        weight: String? = null,
        perKg: Boolean = false,
        maxDose: String? = null,
        maxRate: String? = null,
        doseDecimals: Int? = null,
        amountUnit: AmountUnit = AmountUnit.MCG,
        perTime: TimeBase = TimeBase.PER_MINUTE,
    ): ComputedValues =
        computeValues(
            CalculatorForm(
                source = source,
                doseText = dose,
                rateText = rate,
            ),
            scheme(
                perKg = perKg,
                maxDose = maxDose,
                maxRate = maxRate,
                doseDecimals = doseDecimals,
                amountUnit = amountUnit,
                perTime = perTime,
            ),
            concentration?.let(::BigDecimal),
            weight?.let(::BigDecimal),
        )

    @Suppress("LongParameterList")
    private fun scheme(
        perKg: Boolean,
        maxDose: String?,
        maxRate: String?,
        doseDecimals: Int?,
        amountUnit: AmountUnit,
        perTime: TimeBase,
    ) = DoseScheme(
        id = "s1",
        drugId = "d1",
        amountUnit = amountUnit,
        perKg = perKg,
        perTime = perTime,
        maxDose = maxDose?.let(::BigDecimal),
        maxRate = maxRate?.let(::BigDecimal),
        doseDecimals = doseDecimals,
    )

    private fun assertWithin(
        status: HardLimitStatus,
        actual: String,
        limit: String,
    ) {
        assertTrue("expected Within but was $status", status is HardLimitStatus.Within)
        val within = status as HardLimitStatus.Within
        assertEquals(0, BigDecimal(actual).compareTo(within.actual))
        assertEquals(0, BigDecimal(limit).compareTo(within.limit))
    }

    private fun assertExceeded(
        status: HardLimitStatus,
        actual: String,
        limit: String,
    ) {
        assertTrue("expected Exceeded but was $status", status is HardLimitStatus.Exceeded)
        val exceeded = status as HardLimitStatus.Exceeded
        assertEquals(0, BigDecimal(actual).compareTo(exceeded.actual))
        assertEquals(0, BigDecimal(limit).compareTo(exceeded.limit))
    }
}
