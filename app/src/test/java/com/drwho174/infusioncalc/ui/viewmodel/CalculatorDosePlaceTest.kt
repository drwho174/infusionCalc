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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.math.BigDecimal

@Suppress("LargeClass")
@OptIn(ExperimentalCoroutinesApi::class)
class CalculatorDosePlaceTest {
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
    fun `changes integer place without changing fractional part`() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()

            viewModel.onDoseChange("12.345")
            advanceUntilIdle()
            viewModel.changeDoseAtPlace(0, DoseDigitDirection.INCREASE)
            advanceUntilIdle()
            assertDecimal("13.345", viewModel.state.value.doseValue)

            viewModel.onDoseChange("12.345")
            advanceUntilIdle()
            viewModel.changeDoseAtPlace(0, DoseDigitDirection.DECREASE)
            advanceUntilIdle()
            assertDecimal("11.345", viewModel.state.value.doseValue)
            assertEquals(InputSource.DOSE, viewModel.state.value.source)
            job.cancel()
        }

    @Test
    fun `changes tenths hundredths and thousandths independently`() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()

            viewModel.onDoseChange("12.345")
            advanceUntilIdle()
            viewModel.changeDoseAtPlace(1, DoseDigitDirection.INCREASE)
            advanceUntilIdle()
            assertDecimal("12.445", viewModel.state.value.doseValue)

            viewModel.onDoseChange("12.345")
            advanceUntilIdle()
            viewModel.changeDoseAtPlace(2, DoseDigitDirection.DECREASE)
            advanceUntilIdle()
            assertDecimal("12.335", viewModel.state.value.doseValue)

            viewModel.onDoseChange("12.345")
            advanceUntilIdle()
            viewModel.changeDoseAtPlace(3, DoseDigitDirection.INCREASE)
            advanceUntilIdle()
            assertDecimal("12.346", viewModel.state.value.doseValue)
            job.cancel()
        }

    @Test
    fun `carries through all fractional digits`() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()

            viewModel.onDoseChange("12.999")
            advanceUntilIdle()
            viewModel.changeDoseAtPlace(3, DoseDigitDirection.INCREASE)
            advanceUntilIdle()

            assertDecimal("13.000", viewModel.state.value.doseValue)
            job.cancel()
        }

    @Test
    fun `borrows through all fractional digits`() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()

            viewModel.onDoseChange("12.000")
            advanceUntilIdle()
            viewModel.changeDoseAtPlace(3, DoseDigitDirection.DECREASE)
            advanceUntilIdle()

            assertDecimal("11.999", viewModel.state.value.doseValue)
            job.cancel()
        }

    @Test
    fun `allows positive zero and keeps zero dose on exact decrease`() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()

            viewModel.onDoseChange("0.001")
            advanceUntilIdle()
            viewModel.changeDoseAtPlace(3, DoseDigitDirection.DECREASE)
            advanceUntilIdle()
            assertDecimal("0.000", viewModel.state.value.doseValue)
            assertEquals(InputSource.DOSE, viewModel.state.value.source)

            viewModel.onDoseChange("0")
            advanceUntilIdle()
            viewModel.changeDoseAtPlace(1, DoseDigitDirection.INCREASE)
            advanceUntilIdle()
            assertDecimal("0.1", viewModel.state.value.doseValue)
            job.cancel()
        }

    @Test
    fun `does not allow negative dose`() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()

            viewModel.onDoseChange("0.001")
            advanceUntilIdle()
            viewModel.changeDoseAtPlace(2, DoseDigitDirection.DECREASE)
            advanceUntilIdle()
            assertDecimal("0.001", viewModel.state.value.doseValue)

            viewModel.onDoseChange("0.5")
            advanceUntilIdle()
            viewModel.changeDoseAtPlace(0, DoseDigitDirection.DECREASE)
            advanceUntilIdle()
            assertDecimal("0.5", viewModel.state.value.doseValue)
            job.cancel()
        }

    @Test
    fun `rejects place outside zero to three`() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()

            viewModel.onDoseChange("1.5")
            advanceUntilIdle()
            listOf(-1, 4, 10).forEach { place ->
                viewModel.changeDoseAtPlace(place, DoseDigitDirection.INCREASE)
                viewModel.changeDoseAtPlace(place, DoseDigitDirection.DECREASE)
            }
            advanceUntilIdle()

            assertDecimal("1.5", viewModel.state.value.doseValue)
            job.cancel()
        }

    @Test
    fun `dose change does not use display rounding`() =
        runTest(dispatcher) {
            val viewModel = viewModel(doseDecimals = 0)
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()

            viewModel.onDoseChange("12.345")
            advanceUntilIdle()
            viewModel.changeDoseAtPlace(3, DoseDigitDirection.INCREASE)
            advanceUntilIdle()

            assertDecimal("12.346", viewModel.state.value.doseValue)
            job.cancel()
        }

    @Test
    fun `rate mode changes dose and converts it back to rate`() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()

            viewModel.onRateChange("15")
            advanceUntilIdle()
            viewModel.changeDoseAtPlace(1, DoseDigitDirection.INCREASE)
            advanceUntilIdle()

            assertEquals(InputSource.RATE, viewModel.state.value.source)
            assertDecimal("1.1", viewModel.state.value.doseValue)
            assertDecimal("16.5", viewModel.state.value.rateValue)
            job.cancel()
        }

    @Test
    fun `rate mode carries and borrows through the dose`() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()

            viewModel.onRateChange("14.985")
            advanceUntilIdle()
            viewModel.changeDoseAtPlace(3, DoseDigitDirection.INCREASE)
            advanceUntilIdle()
            assertEquals(InputSource.RATE, viewModel.state.value.source)
            assertDecimal("1.000", viewModel.state.value.doseValue)
            assertDecimal("15", viewModel.state.value.rateValue)

            viewModel.onRateChange("15")
            advanceUntilIdle()
            viewModel.changeDoseAtPlace(3, DoseDigitDirection.DECREASE)
            advanceUntilIdle()
            assertEquals(InputSource.RATE, viewModel.state.value.source)
            assertDecimal("0.999", viewModel.state.value.doseValue)
            assertDecimal("14.985", viewModel.state.value.rateValue)
            job.cancel()
        }

    @Test
    fun `rate mode never uses rounded dose between operations`() =
        runTest(dispatcher) {
            val viewModel = viewModel(doseDecimals = 0)
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()

            viewModel.onRateChange("15")
            advanceUntilIdle()
            viewModel.changeDoseAtPlace(3, DoseDigitDirection.INCREASE)
            advanceUntilIdle()
            viewModel.changeDoseAtPlace(3, DoseDigitDirection.INCREASE)
            advanceUntilIdle()

            assertDecimal("1.002", viewModel.state.value.doseValue)
            assertEquals(InputSource.RATE, viewModel.state.value.source)
            job.cancel()
        }

    @Test
    fun `rate mode uses newly selected preset immediately`() =
        runTest(dispatcher) {
            val viewModel = viewModel(presetAmounts = listOf("4", "8"))
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()

            viewModel.onRateChange("15")
            advanceUntilIdle()
            val secondPreset =
                viewModel.state.value.drug!!
                    .presets[1]
            viewModel.onPresetSelected(secondPreset)
            viewModel.changeDoseAtPlace(0, DoseDigitDirection.INCREASE)
            advanceUntilIdle()

            assertEquals(InputSource.RATE, viewModel.state.value.source)
            assertDecimal("3", viewModel.state.value.doseValue)
            assertDecimal("22.5", viewModel.state.value.rateValue)
            job.cancel()
        }

    @Test
    fun `missing selected preset is a no-op in rate mode`() =
        runTest(dispatcher) {
            val viewModel = viewModel(presetAmounts = listOf("4"))
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()

            viewModel.onRateChange("15")
            advanceUntilIdle()
            val missingPreset =
                ConcentrationPreset(
                    id = "missing",
                    drugId = "d1",
                    mode = ConcentrationMode.MASS_VOLUME,
                    amount = BigDecimal("8"),
                    amountUnit = AmountUnit.MG,
                    volumeMl = BigDecimal("1000"),
                )
            viewModel.onPresetSelected(missingPreset)
            viewModel.changeDoseAtPlace(0, DoseDigitDirection.INCREASE)
            advanceUntilIdle()

            assertEquals(InputSource.RATE, viewModel.state.value.source)
            assertEquals("15", viewModel.state.value.displayRate)
            assertDecimal("15", viewModel.state.value.rateValue)
            assertDecimal("1", viewModel.state.value.doseValue)
            job.cancel()
        }

    @Test
    fun `rate mode uses newly changed weight immediately`() =
        runTest(dispatcher) {
            val weightStore = WeightStore().apply { set(BigDecimal("70")) }
            val viewModel = viewModel(perKg = true, weightStore = weightStore)
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()

            viewModel.onRateChange("15")
            advanceUntilIdle()
            weightStore.set(BigDecimal("140"))
            viewModel.changeDoseAtPlace(0, DoseDigitDirection.INCREASE)
            advanceUntilIdle()

            assertEquals(InputSource.RATE, viewModel.state.value.source)
            assertDecimal("2115", viewModel.state.value.rateValue)
            job.cancel()
        }

    @Test
    fun `rate mode with perKg and fractional weight round-trips to the target dose`() =
        runTest(dispatcher) {
            val weightStore = WeightStore().apply { set(BigDecimal("72.5")) }
            val viewModel = viewModel(perKg = true, weightStore = weightStore)
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()

            viewModel.onRateChange("15")
            advanceUntilIdle()
            val target =
                viewModel.state.value.doseValue!!
                    .add(BigDecimal("0.1"))
            viewModel.changeDoseAtPlace(1, DoseDigitDirection.INCREASE)
            advanceUntilIdle()

            assertEquals(InputSource.RATE, viewModel.state.value.source)
            assertClose(target, viewModel.state.value.doseValue)
            job.cancel()
        }

    @Test
    fun `rate mode with non-integer concentration round-trips to the target dose`() =
        runTest(dispatcher) {
            val viewModel = viewModel(presetAmounts = listOf("2.5"))
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()

            viewModel.onRateChange("15")
            advanceUntilIdle()
            val target =
                viewModel.state.value.doseValue!!
                    .add(BigDecimal("0.01"))
            viewModel.changeDoseAtPlace(2, DoseDigitDirection.INCREASE)
            advanceUntilIdle()

            assertEquals(InputSource.RATE, viewModel.state.value.source)
            assertClose(target, viewModel.state.value.doseValue)
            job.cancel()
        }

    @Test
    fun `several rate changes without waiting use raw rate each time`() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()

            viewModel.onRateChange("15")
            advanceUntilIdle()
            viewModel.changeDoseAtPlace(3, DoseDigitDirection.INCREASE)
            viewModel.changeDoseAtPlace(3, DoseDigitDirection.INCREASE)
            advanceUntilIdle()

            assertEquals(InputSource.RATE, viewModel.state.value.source)
            assertDecimal("1.002", viewModel.state.value.doseValue)
            assertDecimal("15.03", viewModel.state.value.rateValue)
            job.cancel()
        }

    @Test
    fun `rate mode without concentration is a no-op`() =
        runTest(dispatcher) {
            val viewModel = viewModel(includePreset = false)
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()

            viewModel.onRateChange("15")
            advanceUntilIdle()
            viewModel.changeDoseAtPlace(1, DoseDigitDirection.INCREASE)
            advanceUntilIdle()

            assertEquals(InputSource.RATE, viewModel.state.value.source)
            assertEquals("15", viewModel.state.value.displayRate)
            assertNull(viewModel.state.value.doseValue)
            job.cancel()
        }

    @Test
    fun `manual dose input accepts up to three fractional digits`() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()

            listOf("2", "2.5", "2,5", "2.345").forEach { input ->
                viewModel.onDoseChange(input)
                advanceUntilIdle()
                val expected = input.replace(',', '.')
                assertEquals(expected, viewModel.state.value.displayDose)
                assertDecimal(expected, viewModel.state.value.doseValue)
            }
            job.cancel()
        }

    @Test
    fun `fourth fractional digit is rejected without changing previous input`() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()

            viewModel.onDoseChange("2.345")
            advanceUntilIdle()
            viewModel.onDoseChange("2.3456")
            advanceUntilIdle()

            assertEquals("2.345", viewModel.state.value.displayDose)
            assertDecimal("2.345", viewModel.state.value.doseValue)
            job.cancel()
        }

    @Test
    fun `negative dose is rejected without changing previous input`() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()

            viewModel.onDoseChange("2.345")
            advanceUntilIdle()
            viewModel.onDoseChange("-1")
            advanceUntilIdle()

            assertEquals("2.345", viewModel.state.value.displayDose)
            assertDecimal("2.345", viewModel.state.value.doseValue)
            job.cancel()
        }

    @Test
    fun `rate input still accepts four fractional digits`() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()

            viewModel.onRateChange("2.3456")
            advanceUntilIdle()
            assertEquals("2.3456", viewModel.state.value.displayRate)

            viewModel.onRateChange("2.34567")
            advanceUntilIdle()
            assertEquals("2.3456", viewModel.state.value.displayRate)
            job.cancel()
        }

    @Test
    fun `empty dose input is a no-op`() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()

            viewModel.changeDoseAtPlace(0, DoseDigitDirection.INCREASE)
            advanceUntilIdle()

            assertEquals("", viewModel.state.value.displayDose)
            assertNull(viewModel.state.value.doseValue)
            job.cancel()
        }

    @Test
    fun `max dose is recomputed without clamping the value`() =
        runTest(dispatcher) {
            val viewModel = viewModel(maxDose = "0.5")
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()

            viewModel.onDoseChange("0.2")
            advanceUntilIdle()
            viewModel.changeDoseAtPlace(0, DoseDigitDirection.INCREASE)
            advanceUntilIdle()

            assertDecimal("1.2", viewModel.state.value.doseValue)
            assertTrue(viewModel.state.value.hardLimits.maxDose is HardLimitStatus.Exceeded)
            job.cancel()
        }

    @Test
    fun `max rate is recomputed without clamping the value`() =
        runTest(dispatcher) {
            val viewModel = viewModel(maxRate = "20")
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()

            viewModel.onDoseChange("1")
            advanceUntilIdle()
            viewModel.changeDoseAtPlace(0, DoseDigitDirection.INCREASE)
            advanceUntilIdle()

            assertDecimal("2", viewModel.state.value.doseValue)
            assertTrue(viewModel.state.value.hardLimits.maxRate is HardLimitStatus.Exceeded)
            job.cancel()
        }

    @Suppress("LongParameterList")
    @Test
    fun `wheel whole selection preserves fractional digits`() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()

            viewModel.onDoseChange("12.345")
            advanceUntilIdle()
            viewModel.selectDoseAtPlace(0, 13L)
            advanceUntilIdle()

            assertDecimal("13.345", viewModel.state.value.doseValue)
            job.cancel()
        }

    @Test
    fun `wheel fractional selection preserves other digits`() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()

            viewModel.onDoseChange("12.345")
            advanceUntilIdle()

            viewModel.selectDoseAtPlace(1, 9L)
            advanceUntilIdle()
            assertDecimal("12.945", viewModel.state.value.doseValue)

            viewModel.selectDoseAtPlace(2, 0L)
            advanceUntilIdle()
            assertDecimal("12.905", viewModel.state.value.doseValue)

            viewModel.selectDoseAtPlace(3, 1L)
            advanceUntilIdle()
            assertDecimal("12.901", viewModel.state.value.doseValue)
            job.cancel()
        }

    @Test
    fun `wheel selection supports zero digits and values beyond twenty`() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()

            viewModel.onDoseChange("2.000")
            advanceUntilIdle()
            viewModel.selectDoseAtPlace(1, 5L)
            advanceUntilIdle()
            assertDecimal("2.500", viewModel.state.value.doseValue)

            viewModel.selectDoseAtPlace(2, 0L)
            viewModel.selectDoseAtPlace(3, 0L)
            advanceUntilIdle()
            assertDecimal("2.500", viewModel.state.value.doseValue)

            viewModel.selectDoseAtPlace(0, 1000L)
            advanceUntilIdle()
            assertDecimal("1000.500", viewModel.state.value.doseValue)
            job.cancel()
        }

    @Test
    fun `wheel selection in RATE mode preserves RATE source`() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()

            viewModel.onRateChange("15")
            advanceUntilIdle()
            viewModel.selectDoseAtPlace(1, 2L)
            advanceUntilIdle()

            assertEquals(InputSource.RATE, viewModel.state.value.source)
            assertDecimal("1.2", viewModel.state.value.doseValue)
            assertDecimal("18", viewModel.state.value.rateValue)
            job.cancel()
        }

    @Suppress("LongParameterList")
    @Test
    fun `whole wheel respects carry in displayed value`() =
        runTest(dispatcher) {
            val viewModel = viewModel(presetAmounts = listOf("7.79976"))
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()

            viewModel.onRateChange("100")
            advanceUntilIdle()
            assertNear("12.9996", viewModel.state.value.doseValue)

            viewModel.selectDoseAtPlace(0, 13L)
            advanceUntilIdle()
            assertNear("12.9996", viewModel.state.value.doseValue)

            viewModel.selectDoseAtPlace(0, 14L)
            advanceUntilIdle()
            assertNear("13.9996", viewModel.state.value.doseValue)
            assertEquals(InputSource.RATE, viewModel.state.value.source)
            val rate = viewModel.state.value.rateValue!!
            assertTrue(rate > BigDecimal("100"))
            job.cancel()
        }

    @Test
    fun `whole wheel respects carry near zero`() =
        runTest(dispatcher) {
            val viewModel = viewModel(presetAmounts = listOf("0.59976"))
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()

            viewModel.onRateChange("100")
            advanceUntilIdle()
            assertNear("0.9996", viewModel.state.value.doseValue)

            viewModel.selectDoseAtPlace(0, 1L)
            advanceUntilIdle()
            assertNear("0.9996", viewModel.state.value.doseValue)

            viewModel.selectDoseAtPlace(0, 2L)
            advanceUntilIdle()
            assertNear("1.9996", viewModel.state.value.doseValue)
            assertEquals(InputSource.RATE, viewModel.state.value.source)
            job.cancel()
        }

    @Test
    fun `whole wheel without hidden remainder is unchanged`() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()

            viewModel.onDoseChange("12.345")
            advanceUntilIdle()
            viewModel.selectDoseAtPlace(0, 13L)
            advanceUntilIdle()

            assertDecimal("13.345", viewModel.state.value.doseValue)
            job.cancel()
        }

    @Test
    fun `whole wheel preserves hidden fractional precision`() =
        runTest(dispatcher) {
            val viewModel = viewModel(presetAmounts = listOf("7.4074068"))
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()

            viewModel.onRateChange("100")
            advanceUntilIdle()
            assertNear("12.345678", viewModel.state.value.doseValue)

            viewModel.selectDoseAtPlace(0, 13L)
            advanceUntilIdle()

            assertEquals(InputSource.RATE, viewModel.state.value.source)
            assertNear("13.345678", viewModel.state.value.doseValue)
            val rate = viewModel.state.value.rateValue!!
            assertTrue(rate.compareTo(BigDecimal("108.1")) > 0)
            job.cancel()
        }

    @Test
    fun `fraction wheels preserve hidden precision`() =
        runTest(dispatcher) {
            val viewModel = viewModel(presetAmounts = listOf("7.4074068"))
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()

            viewModel.onRateChange("100")
            advanceUntilIdle()
            assertNear("12.345678", viewModel.state.value.doseValue)

            viewModel.selectDoseAtPlace(1, 4L)
            advanceUntilIdle()
            assertNear("12.445678", viewModel.state.value.doseValue)

            viewModel.onRateChange("100")
            advanceUntilIdle()
            viewModel.selectDoseAtPlace(2, 5L)
            advanceUntilIdle()
            assertNear("12.355678", viewModel.state.value.doseValue)

            viewModel.onRateChange("100")
            advanceUntilIdle()
            viewModel.selectDoseAtPlace(3, 7L)
            advanceUntilIdle()
            assertNear("12.346678", viewModel.state.value.doseValue)
            assertEquals(InputSource.RATE, viewModel.state.value.source)
            job.cancel()
        }

    @Test
    fun `fraction wheel keeps three-decimal dose behavior unchanged`() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()

            viewModel.onDoseChange("12.345")
            advanceUntilIdle()
            viewModel.selectDoseAtPlace(1, 4L)
            advanceUntilIdle()

            assertDecimal("12.445", viewModel.state.value.doseValue)
            job.cancel()
        }

    @Suppress("LongParameterList")
    private fun viewModel(
        doseDecimals: Int? = null,
        maxDose: String? = null,
        maxRate: String? = null,
        includePreset: Boolean = true,
        perKg: Boolean = false,
        presetAmounts: List<String> = listOf("4"),
        weightStore: WeightStore = WeightStore(),
    ): CalculatorViewModel =
        CalculatorViewModel(
            drugId = "d1",
            repository =
                FakeDrugRepository(
                    listOf(drug(doseDecimals, maxDose, maxRate, includePreset, perKg, presetAmounts)),
                ),
            weightStore = weightStore,
            folderRepository = FakeFolderRepository(),
        )

    @Suppress("LongParameterList")
    private fun drug(
        doseDecimals: Int?,
        maxDose: String?,
        maxRate: String?,
        includePreset: Boolean,
        perKg: Boolean,
        presetAmounts: List<String>,
    ): Drug {
        val scheme =
            DoseScheme(
                id = "s1",
                drugId = "d1",
                amountUnit = AmountUnit.MCG,
                perKg = perKg,
                perTime = TimeBase.PER_MINUTE,
                maxDose = maxDose?.let(::BigDecimal),
                maxRate = maxRate?.let(::BigDecimal),
                doseDecimals = doseDecimals,
            )
        val presets =
            if (includePreset) {
                presetAmounts.mapIndexed { index, amount ->
                    ConcentrationPreset(
                        id = "p${index + 1}",
                        drugId = "d1",
                        mode = ConcentrationMode.MASS_VOLUME,
                        amount = BigDecimal(amount),
                        amountUnit = AmountUnit.MG,
                        volumeMl = BigDecimal("1000"),
                        isDefault = index == 0,
                    )
                }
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

    private fun assertNear(
        expected: String,
        actual: BigDecimal?,
    ) {
        assertNotNull(actual)
        val difference = BigDecimal(expected).subtract(actual).abs()
        assertTrue("expected $expected, actual $actual", difference <= BigDecimal("1E-9"))
    }

    private fun assertClose(
        expected: BigDecimal,
        actual: BigDecimal?,
    ) {
        assertNotNull(actual)
        val tolerance = BigDecimal("1E-24")
        assertTrue(
            "expected $expected, actual $actual",
            expected.subtract(actual).abs() <= tolerance,
        )
    }
}
