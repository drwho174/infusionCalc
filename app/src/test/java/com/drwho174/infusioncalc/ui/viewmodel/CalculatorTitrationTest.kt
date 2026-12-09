package com.drwho174.infusioncalc.ui.viewmodel

import com.drwho174.infusioncalc.domain.WeightStore
import com.drwho174.infusioncalc.domain.model.ConcentrationMode
import com.drwho174.infusioncalc.domain.model.ConcentrationPreset
import com.drwho174.infusioncalc.domain.model.DoseScheme
import com.drwho174.infusioncalc.domain.model.Drug
import com.drwho174.infusioncalc.engine.AmountUnit
import com.drwho174.infusioncalc.engine.HardLimitStatus
import com.drwho174.infusioncalc.engine.TimeBase
import com.drwho174.infusioncalc.testutil.FakeDrugRepository
import com.drwho174.infusioncalc.testutil.FakeFolderRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.math.BigDecimal

@OptIn(ExperimentalCoroutinesApi::class)
class CalculatorTitrationTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `immediate dose titration uses current form source`() =
        runTest(dispatcher) {
            val viewModel = viewModel(drug(step = "0.5"))
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()

            viewModel.onDoseChange("1")
            viewModel.titrateUp()
            advanceUntilIdle()

            assertEquals(InputSource.DOSE, viewModel.state.value.source)
            assertDecimal("1.5", viewModel.state.value.doseValue)
            job.cancel()
        }

    @Test
    fun `immediate rate titration uses current form source`() =
        runTest(dispatcher) {
            val viewModel = viewModel(drug(step = "0.5"))
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()

            viewModel.onRateChange("15")
            viewModel.titrateUp()
            advanceUntilIdle()

            assertEquals(InputSource.RATE, viewModel.state.value.source)
            assertDecimal("1.5", viewModel.state.value.doseValue)
            assertDecimal("22.5", viewModel.state.value.rateValue)
            job.cancel()
        }

    @Test
    fun `dose mode increases by one step`() =
        runTest(dispatcher) {
            val viewModel = viewModel(drug(step = "0.5"))
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()
            viewModel.onDoseChange("1")
            advanceUntilIdle()

            viewModel.titrateUp()
            advanceUntilIdle()

            assertEquals(InputSource.DOSE, viewModel.state.value.source)
            assertDecimal("1.5", viewModel.state.value.doseValue)
            assertDecimal("22.5", viewModel.state.value.rateValue)
            job.cancel()
        }

    @Test
    fun `dose mode decreases by one step`() =
        runTest(dispatcher) {
            val viewModel = viewModel(drug(step = "0.5"))
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()
            viewModel.onDoseChange("1")
            advanceUntilIdle()

            viewModel.titrateDown()
            advanceUntilIdle()

            assertDecimal("0.5", viewModel.state.value.doseValue)
            job.cancel()
        }

    @Test
    fun `dose mode keeps raw values across several presses`() =
        runTest(dispatcher) {
            val viewModel = viewModel(drug(step = "0.5"))
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()
            viewModel.onDoseChange("1")
            advanceUntilIdle()

            viewModel.titrateUp()
            viewModel.titrateUp()
            advanceUntilIdle()

            assertDecimal("2", viewModel.state.value.doseValue)
            assertDecimal("30", viewModel.state.value.rateValue)
            job.cancel()
        }

    @Test
    fun `decrease to zero or below does not change form`() =
        runTest(dispatcher) {
            val viewModel = viewModel(drug(step = "0.5"))
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()
            viewModel.onDoseChange("0.5")
            advanceUntilIdle()

            viewModel.titrateDown()
            advanceUntilIdle()

            assertDecimal("0.5", viewModel.state.value.doseValue)
            job.cancel()
        }

    @Test
    fun `missing step does not change form`() =
        runTest(dispatcher) {
            val viewModel = viewModel(drug(step = null))
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()
            viewModel.onDoseChange("1")
            advanceUntilIdle()

            viewModel.titrateUp()
            advanceUntilIdle()

            assertDecimal("1", viewModel.state.value.doseValue)
            job.cancel()
        }

    @Test
    fun `zero and negative step do not change form`() =
        runTest(dispatcher) {
            listOf("0", "-0.5").forEach { step ->
                val viewModel = viewModel(drug(step = step))
                val job = launch { viewModel.state.collect {} }
                advanceUntilIdle()
                viewModel.onDoseChange("1")
                advanceUntilIdle()

                viewModel.titrateUp()
                advanceUntilIdle()

                assertDecimal("1", viewModel.state.value.doseValue)
                job.cancel()
            }
        }

    @Test
    fun `rate mode increases dose and converts back to rate`() =
        runTest(dispatcher) {
            val viewModel = viewModel(drug(step = "0.5"))
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()
            viewModel.onRateChange("15")
            advanceUntilIdle()

            viewModel.titrateUp()
            advanceUntilIdle()

            assertEquals(InputSource.RATE, viewModel.state.value.source)
            assertDecimal("1.5", viewModel.state.value.doseValue)
            assertDecimal("22.5", viewModel.state.value.rateValue)
            job.cancel()
        }

    @Test
    fun `rate mode decreases dose and converts back to rate`() =
        runTest(dispatcher) {
            val viewModel = viewModel(drug(step = "0.5"))
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()
            viewModel.onRateChange("15")
            advanceUntilIdle()

            viewModel.titrateDown()
            advanceUntilIdle()

            assertEquals(InputSource.RATE, viewModel.state.value.source)
            assertDecimal("0.5", viewModel.state.value.doseValue)
            assertDecimal("7.5", viewModel.state.value.rateValue)
            job.cancel()
        }

    @Test
    fun `rate mode keeps source and does not use display rounding`() =
        runTest(dispatcher) {
            val viewModel = viewModel(drug(step = "0.0001"))
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()
            viewModel.onRateChange("0.0006")
            advanceUntilIdle()

            repeat(3) {
                viewModel.titrateUp()
                advanceUntilIdle()
            }

            assertEquals(InputSource.RATE, viewModel.state.value.source)
            assertDecimal("0.00034", viewModel.state.value.doseValue)
            assertDecimal("0.0051", viewModel.state.value.rateValue)
            job.cancel()
        }

    @Test
    fun `rate mode without concentration does not change form`() =
        runTest(dispatcher) {
            val viewModel = viewModel(drug(step = "0.5", includePreset = false))
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()
            viewModel.onRateChange("15")
            advanceUntilIdle()

            viewModel.titrateUp()
            advanceUntilIdle()

            assertEquals(InputSource.RATE, viewModel.state.value.source)
            assertEquals("15", viewModel.state.value.displayRate)
            assertEquals(null, viewModel.state.value.doseValue)
            job.cancel()
        }

    @Test
    fun `rate mode without required weight does not change form`() =
        runTest(dispatcher) {
            val viewModel = viewModel(drug(step = "0.5", perKg = true))
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()
            viewModel.onRateChange("2.625")
            advanceUntilIdle()

            viewModel.titrateUp()
            advanceUntilIdle()

            assertEquals(InputSource.RATE, viewModel.state.value.source)
            assertEquals("2.625", viewModel.state.value.displayRate)
            assertTrue(viewModel.state.value.doseValue == null)
            job.cancel()
        }

    @Test
    fun `invalid rate does not change form`() =
        runTest(dispatcher) {
            val viewModel = viewModel(drug(step = "0.5"))
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()
            viewModel.onRateChange("0")
            advanceUntilIdle()

            viewModel.titrateUp()
            advanceUntilIdle()

            assertEquals("0", viewModel.state.value.displayRate)
            assertDecimal("0", viewModel.state.value.rateValue)
            job.cancel()
        }

    @Test
    fun `titration updates hard limits and keeps calculated values`() =
        runTest(dispatcher) {
            val viewModel = viewModel(drug(step = "0.4", maxDose = "0.5"))
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()
            viewModel.onDoseChange("0.2")
            advanceUntilIdle()

            viewModel.titrateUp()
            advanceUntilIdle()

            assertDecimal("0.6", viewModel.state.value.doseValue)
            assertTrue(viewModel.state.value.hardLimits.maxDose is HardLimitStatus.Exceeded)
            assertEquals(InputSource.DOSE, viewModel.state.value.source)
            job.cancel()
        }

    @Test
    fun `titration can exceed max rate without clamping`() =
        runTest(dispatcher) {
            val viewModel = viewModel(drug(step = "15", maxRate = "100"))
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()
            viewModel.onDoseChange("1")
            advanceUntilIdle()

            viewModel.titrateUp()
            advanceUntilIdle()

            assertDecimal("16", viewModel.state.value.doseValue)
            assertDecimal("240", viewModel.state.value.rateValue)
            assertTrue(viewModel.state.value.hardLimits.maxRate is HardLimitStatus.Exceeded)
            job.cancel()
        }

    @Test
    fun `manual changes still work after titration`() =
        runTest(dispatcher) {
            val viewModel = viewModel(drug(step = "0.5"))
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()
            viewModel.onDoseChange("1")
            advanceUntilIdle()
            viewModel.titrateUp()
            advanceUntilIdle()

            viewModel.onDoseChange("2")
            advanceUntilIdle()

            assertDecimal("2", viewModel.state.value.doseValue)
            assertEquals(InputSource.DOSE, viewModel.state.value.source)
            job.cancel()
        }

    private fun viewModel(drug: Drug): CalculatorViewModel =
        CalculatorViewModel(
            drugId = drug.id,
            repository = FakeDrugRepository(listOf(drug)),
            weightStore = WeightStore(),
            folderRepository = FakeFolderRepository(),
        )

    private fun drug(
        step: String?,
        maxDose: String? = null,
        maxRate: String? = null,
        perKg: Boolean = false,
        includePreset: Boolean = true,
    ): Drug {
        val scheme =
            DoseScheme(
                id = "s1",
                drugId = "d1",
                amountUnit = AmountUnit.MCG,
                perKg = perKg,
                perTime = TimeBase.PER_MINUTE,
                titrationStep = step?.let(::BigDecimal),
                maxDose = maxDose?.let(::BigDecimal),
                maxRate = maxRate?.let(::BigDecimal),
            )
        val presets =
            if (includePreset) {
                listOf(
                    ConcentrationPreset(
                        id = "p1",
                        drugId = "d1",
                        mode = ConcentrationMode.MASS_VOLUME,
                        amount = BigDecimal("4"),
                        amountUnit = AmountUnit.MG,
                        volumeMl = BigDecimal("1000"),
                        isDefault = true,
                    ),
                )
            } else {
                emptyList()
            }
        return Drug(
            id = "d1",
            nameRu = "Тест",
            defaultSchemeId = "s1",
            schemes = listOf(scheme),
            presets = presets,
        )
    }

    private fun assertDecimal(
        expected: String,
        actual: BigDecimal?,
    ) {
        assertNotNull(actual)
        assertEquals(0, BigDecimal(expected).compareTo(actual))
    }
}
