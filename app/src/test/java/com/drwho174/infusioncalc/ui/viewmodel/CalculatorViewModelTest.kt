package com.drwho174.infusioncalc.ui.viewmodel

import com.drwho174.infusioncalc.domain.WeightStore
import com.drwho174.infusioncalc.domain.model.ConcentrationMode
import com.drwho174.infusioncalc.domain.model.ConcentrationPreset
import com.drwho174.infusioncalc.domain.model.DoseScheme
import com.drwho174.infusioncalc.domain.model.Drug
import com.drwho174.infusioncalc.domain.repository.ArchiveResult
import com.drwho174.infusioncalc.domain.repository.EditionSaveResult
import com.drwho174.infusioncalc.engine.AmountUnit
import com.drwho174.infusioncalc.engine.HardLimitStatus
import com.drwho174.infusioncalc.engine.TimeBase
import com.drwho174.infusioncalc.testutil.FakeDrugRepository
import com.drwho174.infusioncalc.testutil.FakeFolderRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.math.BigDecimal

@OptIn(ExperimentalCoroutinesApi::class)
class CalculatorViewModelTest {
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
    fun `dose is converted to infusion rate`() =
        runTest(dispatcher) {
            val viewModel =
                CalculatorViewModel(
                    "norepinephrine",
                    FakeDrugRepository(listOf(drug())),
                    WeightStore(),
                    FakeFolderRepository(),
                )
            val job = launch { viewModel.state.collect {} }

            viewModel.onDoseChange("8")
            advanceUntilIdle()

            val state = viewModel.state.value
            assertTrue(state.isLoaded)
            assertEquals(0, BigDecimal("120").compareTo(state.resultValue))
            assertTrue(state.resultIsRate)
            job.cancel()
        }

    @Test
    fun `adding a concentration to built-in creates edition and keeps original`() =
        runTest(dispatcher) {
            val repository = FakeDrugRepository(listOf(drug()))
            val viewModel =
                CalculatorViewModel(
                    "norepinephrine",
                    repository,
                    WeightStore(),
                    FakeFolderRepository(),
                )
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()
            var saved = false
            var copyId: String? = null

            viewModel.addPreset(
                amount = BigDecimal("8"),
                amountUnit = AmountUnit.MG,
                volumeMl = BigDecimal("50"),
                onSaved = { saved = true },
                onEditionCreated = { copyId = it },
            )
            advanceUntilIdle()

            assertTrue(saved)
            assertNotNull(copyId)
            assertEquals(1, repository.getDrug("norepinephrine")!!.presets.size)
            assertEquals(2, repository.getDrug(copyId!!)!!.presets.size)
            assertEquals(2, repository.observeDrugs().first().size)
            job.cancel()
        }

    @Test
    fun `repeated preset add keeps one edition`() =
        runTest(dispatcher) {
            val repository = FakeDrugRepository(listOf(drug()))
            val viewModel =
                CalculatorViewModel(
                    "norepinephrine",
                    repository,
                    WeightStore(),
                    FakeFolderRepository(),
                )
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()
            var copyId: String? = null

            viewModel.addPreset(
                amount = BigDecimal("8"),
                amountUnit = AmountUnit.MG,
                volumeMl = BigDecimal("50"),
                onEditionCreated = { copyId = it },
            )
            advanceUntilIdle()
            viewModel.addPreset(
                amount = BigDecimal("16"),
                amountUnit = AmountUnit.MG,
                volumeMl = BigDecimal("100"),
                onEditionCreated = { copyId = it },
            )
            advanceUntilIdle()

            assertNotNull(copyId)
            assertEquals(
                1,
                repository
                    .observeDrugs()
                    .first()
                    .count { it.derivedFromId == "norepinephrine" },
            )
            assertEquals(1, repository.getDrug("norepinephrine")!!.presets.size)
            job.cancel()
        }

    @Test
    fun `preset added to built-in keeps existing user edition fields`() =
        runTest(dispatcher) {
            val source = drug()
            val repository = FakeDrugRepository(listOf(source))
            val editedSource =
                source.copy(
                    nameRu = "Моя редакция",
                    schemes =
                        source.schemes.map {
                            it.copy(
                                indication = "Моё показание",
                                doseMin = BigDecimal("2"),
                                doseMax = BigDecimal("4"),
                            )
                        },
                    presets = source.presets.map { it.copy(amount = BigDecimal("8")) },
                )
            val edition = (repository.saveUserEdition(source.id, editedSource) as EditionSaveResult.Saved).drug
            val viewModel =
                CalculatorViewModel(
                    source.id,
                    repository,
                    WeightStore(),
                    FakeFolderRepository(),
                )
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()
            var copyId: String? = null

            viewModel.addPreset(
                amount = BigDecimal("16"),
                amountUnit = AmountUnit.MG,
                volumeMl = BigDecimal("100"),
                onEditionCreated = { copyId = it },
            )
            advanceUntilIdle()

            assertEquals(edition.id, copyId)
            val updated = repository.getDrug(edition.id)!!
            assertEquals("Моя редакция", updated.nameRu)
            assertEquals("Моё показание", updated.schemes.single().indication)
            assertEquals(BigDecimal("2"), updated.schemes.single().doseMin)
            assertEquals(edition.defaultSchemeId, updated.defaultSchemeId)
            assertEquals(edition.presets.single().id, updated.presets.first().id)
            assertEquals(BigDecimal("8"), updated.presets.first().amount)
            assertEquals(2, updated.presets.size)
            assertEquals(1, repository.getDrug(source.id)!!.presets.size)
            job.cancel()
        }

    @Test
    fun `failed preset save keeps input and allows retry`() =
        runTest(dispatcher) {
            val repository = FakeDrugRepository(listOf(drug())).apply { failSave = true }
            val viewModel =
                CalculatorViewModel(
                    "norepinephrine",
                    repository,
                    WeightStore(),
                    FakeFolderRepository(),
                )
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()

            viewModel.onDoseChange("8")
            var savedCallback = false
            viewModel.addPreset(BigDecimal("8"), AmountUnit.MG, BigDecimal("50")) { savedCallback = true }
            advanceUntilIdle()

            val failed = viewModel.state.value
            assertTrue(failed.saveError)
            assertEquals("8", failed.displayDose)
            assertEquals("norepinephrine_p1", failed.preset?.id)
            assertEquals(1, repository.getDrug("norepinephrine")!!.presets.size)
            assertFalse(savedCallback)

            repository.failSave = false
            var copyId: String? = null
            viewModel.addPreset(
                amount = BigDecimal("8"),
                amountUnit = AmountUnit.MG,
                volumeMl = BigDecimal("50"),
                onSaved = { savedCallback = true },
                onEditionCreated = { copyId = it },
            )
            advanceUntilIdle()

            assertTrue(savedCallback)
            assertNotNull(copyId)
            assertEquals(1, repository.getDrug("norepinephrine")!!.presets.size)
            assertEquals(2, repository.getDrug(copyId!!)!!.presets.size)
            assertFalse(viewModel.state.value.saveError)
            job.cancel()
        }

    @Test
    fun `preset callback failure is not a save error`() =
        runTest(dispatcher) {
            val repository = FakeDrugRepository(listOf(drug()))
            val viewModel =
                CalculatorViewModel(
                    "norepinephrine",
                    repository,
                    WeightStore(),
                    FakeFolderRepository(),
                )
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()
            var called = false

            viewModel.addPreset(BigDecimal("8"), AmountUnit.MG, BigDecimal("50")) {
                called = true
                error("callback failure")
            }
            advanceUntilIdle()

            assertTrue(called)
            assertFalse(viewModel.state.value.saveError)
            assertEquals(1, repository.getDrug("norepinephrine")!!.presets.size)
            assertEquals(2, repository.observeDrugs().first().size)
            job.cancel()
        }

    @Test
    fun `preset save cancellation is not a save error`() =
        runTest(dispatcher) {
            val repository = FakeDrugRepository(listOf(drug()))
            repository.saveFailure = kotlinx.coroutines.CancellationException("cancelled")
            val viewModel =
                CalculatorViewModel(
                    "norepinephrine",
                    repository,
                    WeightStore(),
                    FakeFolderRepository(),
                )
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()
            viewModel.onDoseChange("8")

            viewModel.addPreset(BigDecimal("8"), AmountUnit.MG, BigDecimal("50"))
            advanceUntilIdle()

            assertFalse(viewModel.state.value.saveError)
            assertEquals("8", viewModel.state.value.displayDose)
            assertEquals(1, repository.getDrug("norepinephrine")!!.presets.size)
            job.cancel()
        }

    @Test
    fun `hard limits are exposed in ui state`() =
        runTest(dispatcher) {
            val base = drug()
            val limited =
                base.copy(
                    schemes =
                        base.schemes.map {
                            it.copy(maxDose = BigDecimal("0.5"), maxRate = BigDecimal("100"))
                        },
                )
            val viewModel =
                CalculatorViewModel(
                    "norepinephrine",
                    FakeDrugRepository(listOf(limited)),
                    WeightStore(),
                    FakeFolderRepository(),
                )
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()

            viewModel.onDoseChange("8")
            advanceUntilIdle()

            val limits = viewModel.state.value.hardLimits
            assertTrue(limits.maxDose is HardLimitStatus.Exceeded)
            assertTrue(limits.maxRate is HardLimitStatus.Exceeded)
            job.cancel()
        }

    @Test
    fun `rate is converted back to dose`() =
        runTest(dispatcher) {
            val viewModel =
                CalculatorViewModel(
                    "norepinephrine",
                    FakeDrugRepository(listOf(drug())),
                    WeightStore(),
                    FakeFolderRepository(),
                )
            val job = launch { viewModel.state.collect {} }

            viewModel.onRateChange("120")
            advanceUntilIdle()

            val state = viewModel.state.value
            assertEquals(0, BigDecimal("8").compareTo(state.resultValue))
            assertFalse(state.resultIsRate)
            job.cancel()
        }

    @Test
    fun `dose input with more than four decimals is rejected`() =
        runTest(dispatcher) {
            val viewModel =
                CalculatorViewModel(
                    "norepinephrine",
                    FakeDrugRepository(listOf(drug())),
                    WeightStore(),
                    FakeFolderRepository(),
                )
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()

            viewModel.onDoseChange("1.23456")
            advanceUntilIdle()

            assertEquals("", viewModel.state.value.displayDose)
            assertNull(viewModel.state.value.doseValue)
            job.cancel()
        }

    @Test
    fun `rate input with more than four decimals is rejected`() =
        runTest(dispatcher) {
            val viewModel =
                CalculatorViewModel(
                    "norepinephrine",
                    FakeDrugRepository(listOf(drug())),
                    WeightStore(),
                    FakeFolderRepository(),
                )
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()

            viewModel.onRateChange("18.51756")
            advanceUntilIdle()

            assertEquals("", viewModel.state.value.displayRate)
            assertNull(viewModel.state.value.rateValue)
            job.cancel()
        }

    @Test
    fun `four decimal dose stays exact in raw calculation`() =
        runTest(dispatcher) {
            val viewModel =
                CalculatorViewModel(
                    "norepinephrine",
                    FakeDrugRepository(listOf(drug())),
                    WeightStore(),
                    FakeFolderRepository(),
                )
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()

            viewModel.onDoseChange("1.2345")
            advanceUntilIdle()

            assertEquals("1.2345", viewModel.state.value.displayDose)
            assertEquals(0, BigDecimal("1.2345").compareTo(viewModel.state.value.doseValue))
            assertEquals(0, BigDecimal("18.5175").compareTo(viewModel.state.value.rateValue))
            job.cancel()
        }

    @Test
    fun `accepted dose is not truncated after rejected fifth digit`() =
        runTest(dispatcher) {
            val viewModel =
                CalculatorViewModel(
                    "norepinephrine",
                    FakeDrugRepository(listOf(drug())),
                    WeightStore(),
                    FakeFolderRepository(),
                )
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()

            viewModel.onDoseChange("1.2345")
            advanceUntilIdle()
            viewModel.onDoseChange("1.23456")
            advanceUntilIdle()

            assertEquals("1.2345", viewModel.state.value.displayDose)
            assertEquals(0, BigDecimal("1.2345").compareTo(viewModel.state.value.doseValue))
            job.cancel()
        }

    @Test
    fun `dose above range is flagged`() =
        runTest(dispatcher) {
            val viewModel =
                CalculatorViewModel(
                    "norepinephrine",
                    FakeDrugRepository(listOf(drug())),
                    WeightStore(),
                    FakeFolderRepository(),
                )
            val job = launch { viewModel.state.collect {} }

            viewModel.onDoseChange("5")
            advanceUntilIdle()

            assertTrue(viewModel.state.value.aboveRange)
            job.cancel()
        }

    @Test
    fun `delete archives a user-created drug`() =
        runTest(dispatcher) {
            val userDrug = drug().copy(id = "custom", isBuiltIn = false)
            val repository = FakeDrugRepository(listOf(userDrug))
            val viewModel = CalculatorViewModel("custom", repository, WeightStore(), FakeFolderRepository())
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()

            var deleted = false
            viewModel.delete { deleted = true }
            advanceUntilIdle()

            assertTrue(deleted)
            assertTrue(repository.getDrug("custom")!!.archived)
            assertEquals(listOf("custom"), repository.getArchivedDrugs().map { it.id })
            job.cancel()
        }

    @Test
    fun `delete exposes built-in result and does not navigate`() =
        runTest(dispatcher) {
            val repository = FakeDrugRepository(listOf(drug()))
            val viewModel = CalculatorViewModel("norepinephrine", repository, WeightStore(), FakeFolderRepository())
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()
            var deleted = false

            viewModel.delete { deleted = true }
            advanceUntilIdle()

            assertFalse(deleted)
            assertEquals(ArchiveResult.BuiltIn, viewModel.state.value.deleteResult)
            job.cancel()
        }

    @Test
    fun `delete callback failure is not reported as archive failure`() =
        runTest(dispatcher) {
            val userDrug = drug().copy(id = "custom", isBuiltIn = false)
            val repository = FakeDrugRepository(listOf(userDrug))
            val viewModel = CalculatorViewModel("custom", repository, WeightStore(), FakeFolderRepository())
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()
            var called = false

            viewModel.delete {
                called = true
                error("navigation failure")
            }
            advanceUntilIdle()

            assertTrue(called)
            assertFalse(viewModel.state.value.deleteFailed)
            assertEquals(ArchiveResult.Archived, viewModel.state.value.deleteResult)
            assertTrue(repository.getDrug("custom")!!.archived)
            job.cancel()
        }

    @Test
    fun `delete failure is reported and does not navigate`() =
        runTest(dispatcher) {
            val userDrug = drug().copy(id = "custom", isBuiltIn = false)
            val repository =
                FakeDrugRepository(listOf(userDrug)).apply {
                    deleteFailure = IllegalStateException("room failure")
                }
            val viewModel = CalculatorViewModel("custom", repository, WeightStore(), FakeFolderRepository())
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()
            var deleted = false

            viewModel.delete { deleted = true }
            advanceUntilIdle()

            assertFalse(deleted)
            assertTrue(viewModel.state.value.deleteFailed)
            assertNull(viewModel.state.value.deleteResult)
            job.cancel()
        }

    @Test
    fun `repeated delete does not navigate twice`() =
        runTest(dispatcher) {
            val userDrug = drug().copy(id = "custom", isBuiltIn = false)
            val repository = FakeDrugRepository(listOf(userDrug))
            val viewModel = CalculatorViewModel("custom", repository, WeightStore(), FakeFolderRepository())
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()
            var deletions = 0

            viewModel.delete { deletions++ }
            advanceUntilIdle()
            viewModel.delete { deletions++ }
            advanceUntilIdle()

            assertEquals(1, deletions)
            assertEquals(ArchiveResult.AlreadyArchived, viewModel.state.value.deleteResult)
            job.cancel()
        }

    @Test
    fun `delete does not remove a built-in drug`() =
        runTest(dispatcher) {
            val repository = FakeDrugRepository(listOf(drug()))
            val viewModel = CalculatorViewModel("norepinephrine", repository, WeightStore(), FakeFolderRepository())
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()

            var deleted = false
            viewModel.delete { deleted = true }
            advanceUntilIdle()

            assertFalse(deleted)
            assertNotNull(repository.getDrug("norepinephrine"))
            assertFalse(repository.getDrug("norepinephrine")!!.archived)
            job.cancel()
        }

    private fun drug() =
        Drug(
            id = "norepinephrine",
            nameRu = "Норадреналин",
            isBuiltIn = true,
            defaultSchemeId = "norepinephrine_scheme",
            schemes =
                listOf(
                    DoseScheme(
                        id = "norepinephrine_scheme",
                        drugId = "norepinephrine",
                        amountUnit = AmountUnit.MCG,
                        perKg = false,
                        perTime = TimeBase.PER_MINUTE,
                        doseMin = BigDecimal("0.01"),
                        doseMax = BigDecimal("3"),
                    ),
                ),
            presets =
                listOf(
                    ConcentrationPreset(
                        id = "norepinephrine_p1",
                        drugId = "norepinephrine",
                        mode = ConcentrationMode.MASS_VOLUME,
                        amount = BigDecimal("4"),
                        amountUnit = AmountUnit.MG,
                        volumeMl = BigDecimal("1000"),
                        isDefault = true,
                    ),
                ),
        )
}
