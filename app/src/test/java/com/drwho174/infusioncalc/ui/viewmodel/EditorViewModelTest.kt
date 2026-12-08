package com.drwho174.infusioncalc.ui.viewmodel

import com.drwho174.infusioncalc.domain.model.ConcentrationMode
import com.drwho174.infusioncalc.domain.model.ConcentrationPreset
import com.drwho174.infusioncalc.domain.model.DoseScheme
import com.drwho174.infusioncalc.domain.model.Drug
import com.drwho174.infusioncalc.engine.AmountUnit
import com.drwho174.infusioncalc.engine.TimeBase
import com.drwho174.infusioncalc.testutil.FakeDrugRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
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
class EditorViewModelTest {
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
    fun `editing a built-in drug updates it in place without a duplicate`() =
        runTest(dispatcher) {
            val repository = FakeDrugRepository(listOf(builtIn()))
            val viewModel = EditorViewModel("norepinephrine", repository)
            advanceUntilIdle()

            assertTrue(viewModel.state.value.valid)
            var savedId: String? = null
            viewModel.save { savedId = it }
            advanceUntilIdle()

            assertEquals("norepinephrine", savedId)
            val drugs = repository.observeDrugs().first()
            assertEquals("editing must not add a second row", 1, drugs.size)
            val updated = drugs.single()
            assertTrue(updated.isBuiltIn)
            assertNull(updated.derivedFromId)
            assertEquals(2, updated.revision)
        }

    @Test
    fun `editing the same built-in twice keeps a single row`() =
        runTest(dispatcher) {
            val repository = FakeDrugRepository(listOf(builtIn()))

            EditorViewModel("norepinephrine", repository).apply {
                advanceUntilIdle()
                save { }
            }
            advanceUntilIdle()
            EditorViewModel("norepinephrine", repository).apply {
                advanceUntilIdle()
                save { }
            }
            advanceUntilIdle()

            assertEquals(1, repository.observeDrugs().first().size)
        }

    @Test
    fun `new drug is saved with the entered name`() =
        runTest(dispatcher) {
            val repository = FakeDrugRepository()
            val viewModel = EditorViewModel(null, repository)
            advanceUntilIdle()

            viewModel.onNameChange("Тестовый")
            viewModel.addPreset(BigDecimal("10"), AmountUnit.MG, BigDecimal("100"))
            advanceUntilIdle()

            var savedId: String? = null
            viewModel.save { savedId = it }
            advanceUntilIdle()

            assertNotNull(savedId)
            assertEquals("Тестовый", repository.getDrug(savedId!!)?.nameRu)
        }

    @Test
    fun `new concentration chip is added selected and saved`() =
        runTest(dispatcher) {
            val repository = FakeDrugRepository()
            val viewModel = EditorViewModel(null, repository)
            advanceUntilIdle()

            viewModel.onNameChange("Тестовый")
            viewModel.onNotesChange("Болюс медленно")
            assertFalse(viewModel.state.value.valid)

            viewModel.addPreset(BigDecimal("2"), AmountUnit.MG, BigDecimal("50"))
            advanceUntilIdle()

            assertTrue(viewModel.state.value.valid)
            val preset =
                viewModel.state.value.presets
                    .single()
            assertEquals(preset.id, viewModel.state.value.selectedPresetId)

            var savedId: String? = null
            viewModel.save { savedId = it }
            advanceUntilIdle()

            val saved = repository.getDrug(savedId!!)!!
            assertEquals(1, saved.presets.size)
            assertTrue(saved.presets.single().isDefault)
            assertEquals(BigDecimal("2"), saved.presets.single().amount)
            assertEquals("Болюс медленно", saved.notes)
        }

    @Test
    fun `last concentration cannot be deleted`() =
        runTest(dispatcher) {
            val repository = FakeDrugRepository()
            val viewModel = EditorViewModel(null, repository)
            advanceUntilIdle()

            viewModel.addPreset(BigDecimal("2"), AmountUnit.MG, BigDecimal("50"))
            val id =
                viewModel.state.value.presets
                    .single()
                    .id
            viewModel.deletePreset(id)

            assertEquals(1, viewModel.state.value.presets.size)
        }

    @Test
    fun `new drug with an existing name is rejected`() =
        runTest(dispatcher) {
            val repository = FakeDrugRepository(listOf(builtIn()))
            val viewModel = EditorViewModel(null, repository)
            advanceUntilIdle()

            viewModel.onNameChange("Норадреналин")
            viewModel.addPreset(BigDecimal("4"), AmountUnit.MG, BigDecimal("1000"))
            advanceUntilIdle()

            assertTrue(viewModel.state.value.duplicateName)
            assertFalse(viewModel.state.value.valid)

            var savedId: String? = null
            viewModel.save { savedId = it }
            advanceUntilIdle()
            assertNull(savedId)
        }

    @Test
    fun `empty dose bounds are allowed and saved as null`() =
        runTest(dispatcher) {
            val repository = FakeDrugRepository()
            val viewModel = EditorViewModel(null, repository)
            advanceUntilIdle()
            viewModel.onNameChange("Диапазон")
            viewModel.addPreset(BigDecimal("1"), AmountUnit.MG, BigDecimal("10"))
            advanceUntilIdle()

            assertTrue(viewModel.state.value.valid)
            var savedId: String? = null
            viewModel.save { savedId = it }
            advanceUntilIdle()

            val saved = repository.getDrug(savedId!!)!!.defaultScheme!!
            assertNull(saved.doseMin)
            assertNull(saved.doseMax)
        }

    @Test
    fun `single equal and ascending dose bounds are allowed`() =
        runTest(dispatcher) {
            val repository = FakeDrugRepository()
            val viewModel = EditorViewModel(null, repository)
            advanceUntilIdle()
            viewModel.onNameChange("Диапазон")
            viewModel.addPreset(BigDecimal("1"), AmountUnit.MG, BigDecimal("10"))

            viewModel.onDoseMinChange("1.5")
            assertTrue(viewModel.state.value.valid)
            viewModel.onDoseMaxChange("1.5")
            assertTrue(viewModel.state.value.valid)
            viewModel.onDoseMaxChange("2.5")
            assertTrue(viewModel.state.value.valid)

            var savedId: String? = null
            viewModel.save { savedId = it }
            advanceUntilIdle()

            val saved = repository.getDrug(savedId!!)!!.defaultScheme!!
            assertEquals(0, BigDecimal("1.5").compareTo(saved.doseMin))
            assertEquals(0, BigDecimal("2.5").compareTo(saved.doseMax))
        }

    @Test
    fun `only max dose bound is allowed`() =
        runTest(dispatcher) {
            val repository = FakeDrugRepository()
            val viewModel = EditorViewModel(null, repository)
            advanceUntilIdle()
            viewModel.onNameChange("Диапазон")
            viewModel.addPreset(BigDecimal("1"), AmountUnit.MG, BigDecimal("10"))

            viewModel.onDoseMaxChange("3.5")
            assertTrue(viewModel.state.value.valid)

            var savedId: String? = null
            viewModel.save { savedId = it }
            advanceUntilIdle()

            val saved = repository.getDrug(savedId!!)!!.defaultScheme!!
            assertNull(saved.doseMin)
            assertEquals(0, BigDecimal("3.5").compareTo(saved.doseMax))
        }

    @Test
    fun `dose min greater than max blocks save`() =
        runTest(dispatcher) {
            val repository = FakeDrugRepository()
            val viewModel = EditorViewModel(null, repository)
            advanceUntilIdle()
            viewModel.onNameChange("Диапазон")
            viewModel.addPreset(BigDecimal("1"), AmountUnit.MG, BigDecimal("10"))

            viewModel.onDoseMinChange("5")
            viewModel.onDoseMaxChange("2")

            assertFalse(viewModel.state.value.valid)
            assertTrue(viewModel.state.value.doseOrderError)
            assertFalse(viewModel.state.value.doseMinError)
            assertFalse(viewModel.state.value.doseMaxError)

            var savedId: String? = null
            viewModel.save { savedId = it }
            advanceUntilIdle()

            assertNull(savedId)
            assertTrue(repository.observeDrugs().first().isEmpty())
        }

    @Test
    fun `zero dose bounds are rejected`() =
        runTest(dispatcher) {
            val repository = FakeDrugRepository()
            val viewModel = EditorViewModel(null, repository)
            advanceUntilIdle()
            viewModel.onNameChange("Диапазон")
            viewModel.addPreset(BigDecimal("1"), AmountUnit.MG, BigDecimal("10"))

            viewModel.onDoseMinChange("0")
            assertFalse(viewModel.state.value.valid)
            assertTrue(viewModel.state.value.doseMinError)

            viewModel.onDoseMaxChange("0")
            assertFalse(viewModel.state.value.valid)
            assertTrue(viewModel.state.value.doseMaxError)

            var savedId: String? = null
            viewModel.save { savedId = it }
            advanceUntilIdle()
            assertNull(savedId)
            assertTrue(repository.observeDrugs().first().isEmpty())
        }

    @Test
    fun `invalid and negative input is rejected without changing the field`() =
        runTest(dispatcher) {
            val repository = FakeDrugRepository()
            val viewModel = EditorViewModel(null, repository)
            advanceUntilIdle()
            viewModel.onNameChange("Диапазон")
            viewModel.addPreset(BigDecimal("1"), AmountUnit.MG, BigDecimal("10"))

            viewModel.onDoseMinChange("1")
            viewModel.onDoseMinChange("-2")
            viewModel.onDoseMinChange("−2")
            assertEquals("1", viewModel.state.value.doseMin)
            viewModel.onDoseMinChange("abc")
            assertEquals("", viewModel.state.value.doseMin)
            viewModel.onDoseMinChange("1")
            assertTrue(viewModel.state.value.valid)

            viewModel.onDoseMinChange(".")
            assertEquals("0.", viewModel.state.value.doseMin)
            assertTrue(viewModel.state.value.doseMinError)
            assertFalse(viewModel.state.value.valid)
        }

    @Test
    fun `prefilled invalid bounds block save and can be corrected`() =
        runTest(dispatcher) {
            val repository = FakeDrugRepository(listOf(builtInWithRange("-1", "5")))
            val viewModel = EditorViewModel("norepinephrine", repository)
            advanceUntilIdle()

            assertFalse(viewModel.state.value.valid)
            assertTrue(viewModel.state.value.doseMinError)
            var savedId: String? = null
            viewModel.save { savedId = it }
            advanceUntilIdle()
            assertNull(savedId)

            viewModel.onDoseMinChange("1")
            assertTrue(viewModel.state.value.valid)
            viewModel.save { savedId = it }
            advanceUntilIdle()

            assertEquals("norepinephrine", savedId)
            assertEquals(0, BigDecimal("1").compareTo(repository.getDrug("norepinephrine")!!.defaultScheme!!.doseMin))
        }

    private fun builtInWithRange(
        min: String,
        max: String,
    ) = builtIn().copy(
        schemes =
            builtIn().schemes.map {
                it.copy(doseMin = BigDecimal(min), doseMax = BigDecimal(max))
            },
    )

    private fun builtIn() =
        Drug(
            id = "norepinephrine",
            nameRu = "Норадреналин",
            isBuiltIn = true,
            defaultSchemeId = "s1",
            schemes =
                listOf(
                    DoseScheme(
                        id = "s1",
                        drugId = "norepinephrine",
                        amountUnit = AmountUnit.MCG,
                        perKg = false,
                        perTime = TimeBase.PER_MINUTE,
                    ),
                ),
            presets =
                listOf(
                    ConcentrationPreset(
                        id = "p1",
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
