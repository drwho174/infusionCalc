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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.math.BigDecimal

@OptIn(ExperimentalCoroutinesApi::class)
class CalculatorWeightLifecycleTest {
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
    fun `switching to another drug keeps the session weight`() =
        runTest(dispatcher) {
            val store = WeightStore().apply { set(BigDecimal("70")) }
            val repository = FakeDrugRepository(listOf(drug("d1"), drug("d2", perKg = true)))
            val folders = FakeFolderRepository()

            val first = CalculatorViewModel("d1", repository, store, folders)
            val firstJob = launch { first.state.collect {} }
            advanceUntilIdle()
            assertEquals(0, BigDecimal("70").compareTo(first.state.value.weight))

            val second = CalculatorViewModel("d2", repository, store, folders)
            val secondJob = launch { second.state.collect {} }
            advanceUntilIdle()
            second.onRateChange("2.625")
            advanceUntilIdle()

            assertEquals(0, BigDecimal("70").compareTo(store.weight.value))
            assertEquals(0, BigDecimal("70").compareTo(second.state.value.weight))
            assertEquals(0, BigDecimal("0.1").compareTo(second.state.value.doseValue))
            firstJob.cancel()
            secondJob.cancel()
        }

    @Test
    fun `reopening the same drug keeps the weight`() =
        runTest(dispatcher) {
            val store = WeightStore().apply { set(BigDecimal("70")) }
            val repository = FakeDrugRepository(listOf(drug("d1")))
            val folders = FakeFolderRepository()

            val first = CalculatorViewModel("d1", repository, store, folders)
            val firstJob = launch { first.state.collect {} }
            advanceUntilIdle()

            val second = CalculatorViewModel("d1", repository, store, folders)
            val secondJob = launch { second.state.collect {} }
            advanceUntilIdle()

            assertEquals(0, BigDecimal("70").compareTo(store.weight.value))
            assertEquals(0, BigDecimal("70").compareTo(second.state.value.weight))
            firstJob.cancel()
            secondJob.cancel()
        }

    @Test
    fun `cleared weight is reported for a per kg scheme`() =
        runTest(dispatcher) {
            val store = WeightStore()
            val viewModel =
                CalculatorViewModel(
                    "d1",
                    FakeDrugRepository(listOf(drug("d1", perKg = true, maxDose = "0.5"))),
                    store,
                    FakeFolderRepository(),
                )
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()

            store.set(BigDecimal("70"))
            advanceUntilIdle()
            viewModel.onRateChange("2.625")
            advanceUntilIdle()
            assertEquals(0, BigDecimal("0.1").compareTo(viewModel.state.value.doseValue))

            store.clear()
            advanceUntilIdle()

            assertNull(viewModel.state.value.weight)
            assertNull(viewModel.state.value.doseValue)
            assertNull(viewModel.state.value.displayResult)
            assertTrue(viewModel.state.value.hardLimits.maxDose is HardLimitStatus.Unavailable)
            job.cancel()
        }

    @Test
    fun `opening a drug with existing weight keeps it`() =
        runTest(dispatcher) {
            val store = WeightStore().apply { set(BigDecimal("70")) }
            val viewModel =
                CalculatorViewModel(
                    "d1",
                    FakeDrugRepository(listOf(drug("d1"))),
                    store,
                    FakeFolderRepository(),
                )
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()

            assertEquals(0, BigDecimal("70").compareTo(store.weight.value))
            assertEquals(0, BigDecimal("70").compareTo(viewModel.state.value.weight))
            job.cancel()
        }

    private fun drug(
        id: String,
        perKg: Boolean = false,
        maxDose: String? = null,
    ): Drug {
        val scheme =
            DoseScheme(
                id = "${id}_s",
                drugId = id,
                amountUnit = AmountUnit.MCG,
                perKg = perKg,
                perTime = TimeBase.PER_MINUTE,
                maxDose = maxDose?.let(::BigDecimal),
            )
        return Drug(
            id = id,
            nameRu = "Тест $id",
            defaultSchemeId = scheme.id,
            schemes = listOf(scheme),
            presets =
                listOf(
                    ConcentrationPreset(
                        id = "${id}_p",
                        drugId = id,
                        mode = ConcentrationMode.MASS_VOLUME,
                        amount = BigDecimal(if (perKg) "160" else "4"),
                        amountUnit = AmountUnit.MG,
                        volumeMl = BigDecimal("1000"),
                        isDefault = true,
                    ),
                ),
        )
    }
}
