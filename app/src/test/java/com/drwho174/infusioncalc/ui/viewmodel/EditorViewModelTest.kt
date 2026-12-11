package com.drwho174.infusioncalc.ui.viewmodel

import com.drwho174.infusioncalc.domain.model.ConcentrationMode
import com.drwho174.infusioncalc.domain.model.ConcentrationPreset
import com.drwho174.infusioncalc.domain.model.DoseScheme
import com.drwho174.infusioncalc.domain.model.Drug
import com.drwho174.infusioncalc.domain.model.Verification
import com.drwho174.infusioncalc.domain.model.toUserEdition
import com.drwho174.infusioncalc.domain.repository.EditionSaveResult
import com.drwho174.infusioncalc.engine.AmountUnit
import com.drwho174.infusioncalc.engine.TimeBase
import com.drwho174.infusioncalc.testutil.FakeDrugRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.math.BigDecimal

@OptIn(ExperimentalCoroutinesApi::class)
@Suppress("LargeClass")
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
    fun `editing a built-in drug creates a user copy and keeps the original`() =
        runTest(dispatcher) {
            val repository = FakeDrugRepository(listOf(builtIn()))
            val viewModel = EditorViewModel("norepinephrine", repository)
            advanceUntilIdle()

            assertTrue(viewModel.state.value.valid)
            var savedId: String? = null
            viewModel.save { savedId = it }
            advanceUntilIdle()

            assertNotNull(savedId)
            val original = repository.getDrug("norepinephrine")!!
            val copy = repository.getDrug(savedId!!)!!
            assertTrue(original.isBuiltIn)
            assertEquals(1, original.revision)
            assertNull(original.derivedFromId)
            assertEquals(listOf("s1"), original.schemes.map { it.id })
            assertEquals(listOf("p1"), original.presets.map { it.id })
            assertFalse(copy.isBuiltIn)
            assertEquals("norepinephrine", copy.derivedFromId)
            assertEquals(1, copy.revision)
            assertEquals(Verification.USER, copy.verification)
            assertEquals(2, repository.observeDrugs().first().size)
        }

    @Test
    fun `editing the same built-in twice opens and updates the existing copy`() =
        runTest(dispatcher) {
            val repository = FakeDrugRepository(listOf(builtIn()))
            var copyId: String? = null
            EditorViewModel("norepinephrine", repository).apply {
                advanceUntilIdle()
                save { copyId = it }
            }
            advanceUntilIdle()

            val second = EditorViewModel("norepinephrine", repository)
            advanceUntilIdle()
            assertTrue(second.state.value.isEditing)
            second.onNameChange("Норадреналин 2")
            second.save { }
            advanceUntilIdle()

            val drugs = repository.observeDrugs().first()
            assertEquals(2, drugs.size)
            val copy = drugs.single { it.derivedFromId == "norepinephrine" }
            assertEquals(copyId, copy.id)
            assertEquals("norepinephrine", copy.derivedFromId)
            assertEquals("Норадреналин 2", copy.nameRu)
            assertEquals(2, copy.revision)
            assertEquals("Норадреналин", drugs.single { it.isBuiltIn }.nameRu)
        }

    @Test
    fun `multiple copies block editing instead of choosing one`() =
        runTest(dispatcher) {
            val original = builtIn()
            val repository =
                FakeDrugRepository(
                    listOf(
                        original,
                        original.toUserEdition(newId = "copy-1"),
                        original.toUserEdition(newId = "copy-2"),
                    ),
                )
            val viewModel = EditorViewModel("norepinephrine", repository)
            advanceUntilIdle()

            assertTrue(viewModel.state.value.editionConflict)
            assertFalse(viewModel.state.value.valid)
            var savedId: String? = null
            viewModel.save { savedId = it }
            advanceUntilIdle()

            assertNull(savedId)
            assertEquals(3, repository.observeDrugs().first().size)
        }

    @Test
    fun `legacy edited built-in is updated in place`() =
        runTest(dispatcher) {
            val legacy = builtIn().copy(revision = 2)
            val repository = FakeDrugRepository(listOf(legacy))
            val viewModel = EditorViewModel("norepinephrine", repository)
            advanceUntilIdle()
            viewModel.onNameChange("Legacy")

            var savedId: String? = null
            viewModel.save { savedId = it }
            advanceUntilIdle()

            assertEquals("norepinephrine", savedId)
            val saved = repository.getDrug("norepinephrine")!!
            assertTrue(saved.isBuiltIn)
            assertEquals("Legacy", saved.nameRu)
            assertEquals(3, saved.revision)
            assertNull(saved.derivedFromId)
            assertEquals(1, repository.observeDrugs().first().size)
        }

    @Test
    fun `cancel without save does not create a copy`() =
        runTest(dispatcher) {
            val repository = FakeDrugRepository(listOf(builtIn()))
            val viewModel = EditorViewModel("norepinephrine", repository)
            advanceUntilIdle()
            viewModel.onNameChange("Не сохранять")

            assertEquals(1, repository.observeDrugs().first().size)
            assertTrue(repository.getDrug("norepinephrine")!!.isBuiltIn)
        }

    @Test
    fun `double save creates one copy and calls onSaved once`() =
        runTest(dispatcher) {
            val repository = FakeDrugRepository(listOf(builtIn()))
            val viewModel = EditorViewModel("norepinephrine", repository)
            advanceUntilIdle()
            var calls = 0

            viewModel.save { calls++ }
            viewModel.save { calls++ }
            advanceUntilIdle()

            assertEquals(1, calls)
            assertEquals(2, repository.observeDrugs().first().size)
            assertFalse(viewModel.state.value.isSaving)
        }

    @Test
    fun `copy created after editor opened is updated instead of duplicated`() =
        runTest(dispatcher) {
            val original = builtIn()
            val repository = FakeDrugRepository(listOf(original))
            val viewModel = EditorViewModel("norepinephrine", repository)
            advanceUntilIdle()
            val created = repository.saveUserEdition("norepinephrine", original)
            val externalId = (created as EditionSaveResult.Saved).drug.id
            viewModel.onNameChange("Копия")

            var savedId: String? = null
            viewModel.save { savedId = it }
            advanceUntilIdle()

            assertEquals(externalId, savedId)
            val drugs = repository.observeDrugs().first()
            assertEquals(2, drugs.size)
            val copy = drugs.single { it.derivedFromId == "norepinephrine" }
            assertEquals("Копия", copy.nameRu)
            assertEquals(2, copy.revision)
            assertEquals("Норадреналин", drugs.single { it.isBuiltIn }.nameRu)
        }

    @Test
    fun `multiple copies created after editor opened block save`() =
        runTest(dispatcher) {
            val original = builtIn()
            val repository = FakeDrugRepository(listOf(original))
            val viewModel = EditorViewModel("norepinephrine", repository)
            advanceUntilIdle()
            repository.save(original.toUserEdition(newId = "copy-1"))
            repository.save(original.toUserEdition(newId = "copy-2"))

            var savedId: String? = null
            viewModel.save { savedId = it }
            advanceUntilIdle()

            assertNull(savedId)
            assertTrue(viewModel.state.value.editionConflict)
            assertFalse(viewModel.state.value.isSaving)
            assertEquals(3, repository.observeDrugs().first().size)
        }

    @Test
    fun `save failure resets isSaving`() =
        runTest(dispatcher) {
            val repository = FakeDrugRepository(listOf(builtIn())).apply { failSave = true }
            val viewModel = EditorViewModel("norepinephrine", repository)
            advanceUntilIdle()

            viewModel.save { }
            advanceUntilIdle()

            assertTrue(viewModel.state.value.saveError)
            assertFalse(viewModel.state.value.isSaving)
            assertEquals(1, repository.observeDrugs().first().size)
        }

    @Test
    fun `stale copy editor conflicts instead of overwriting newer save`() =
        runTest(dispatcher) {
            val original = builtIn()
            val repository = FakeDrugRepository(listOf(original))
            val created =
                repository.saveUserEdition("norepinephrine", original) as EditionSaveResult.Saved
            val copyId = created.drug.id
            val first = EditorViewModel(copyId, repository)
            val stale = EditorViewModel(copyId, repository)
            advanceUntilIdle()
            first.onNameChange("Первая версия")
            stale.onNameChange("Устаревшая версия")

            var firstSaved: String? = null
            first.save { firstSaved = it }
            advanceUntilIdle()
            var staleSaved: String? = null
            stale.save { staleSaved = it }
            advanceUntilIdle()

            assertEquals(copyId, firstSaved)
            assertNull(staleSaved)
            assertTrue(stale.state.value.revisionConflict)
            assertEquals("Устаревшая версия", stale.state.value.name)
            assertEquals("Первая версия", repository.getDrug(copyId)!!.nameRu)
            assertEquals(2, repository.getDrug(copyId)!!.revision)
        }

    @Test
    fun `copy appearing after editor open returns conflict without new copy`() =
        runTest(dispatcher) {
            val original = builtIn()
            val repository = FakeDrugRepository(listOf(original))
            val viewModel = EditorViewModel("norepinephrine", repository)
            advanceUntilIdle()
            repository.save(original.toUserEdition(newId = "external-copy"))
            viewModel.onNameChange("Мои правки")

            var savedId: String? = null
            viewModel.save { savedId = it }
            advanceUntilIdle()

            assertNull(savedId)
            assertTrue(viewModel.state.value.editionConflict)
            assertEquals("Мои правки", viewModel.state.value.name)
            assertFalse(viewModel.state.value.isSaving)
            assertEquals(2, repository.observeDrugs().first().size)
            assertEquals(
                "external-copy",
                repository
                    .observeDrugs()
                    .first()
                    .single { it.derivedFromId == "norepinephrine" }
                    .id,
            )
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

            assertNotEquals("norepinephrine", savedId)
            val original = repository.getDrug("norepinephrine")!!
            assertEquals(0, BigDecimal("-1").compareTo(original.defaultScheme!!.doseMin))
            val copy = repository.getDrug(savedId!!)!!
            assertEquals("norepinephrine", copy.derivedFromId)
            assertEquals(0, BigDecimal("1").compareTo(copy.defaultScheme!!.doseMin))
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

    @Test
    fun `editing preserves unsupported scheme fields`() =
        runTest(dispatcher) {
            val repository = FakeDrugRepository(listOf(drugWithUnsupportedFields()))
            val viewModel = EditorViewModel("norepinephrine", repository)
            advanceUntilIdle()

            var savedId: String? = null
            viewModel.save { savedId = it }
            advanceUntilIdle()

            val scheme = repository.getDrug(savedId!!)!!.defaultScheme!!
            assertEquals(0, BigDecimal("0.005").compareTo(scheme.titrationStep))
            assertEquals(0, BigDecimal("0.02").compareTo(scheme.maxDose))
            assertEquals(0, BigDecimal("120").compareTo(scheme.maxRate))
            assertEquals(3, scheme.roundingOverride)
        }

    @Test
    fun `editing other fields preserves unsupported scheme fields`() =
        runTest(dispatcher) {
            val repository = FakeDrugRepository(listOf(drugWithUnsupportedFields()))
            val viewModel = EditorViewModel("norepinephrine", repository)
            advanceUntilIdle()

            viewModel.onNameChange("Норадреналин 2")
            viewModel.onUnitChange(AmountUnit.MG)
            viewModel.onDoseMinChange("0.5")
            viewModel.onDoseMaxChange("2")
            var savedId: String? = null
            viewModel.save { savedId = it }
            advanceUntilIdle()

            val scheme = repository.getDrug(savedId!!)!!.defaultScheme!!
            assertEquals(AmountUnit.MG, scheme.amountUnit)
            assertEquals(0, BigDecimal("0.5").compareTo(scheme.doseMin))
            assertEquals(0, BigDecimal("2").compareTo(scheme.doseMax))
            assertEquals(0, BigDecimal("0.005").compareTo(scheme.titrationStep))
            assertNull(scheme.maxDose)
            assertEquals(0, BigDecimal("120").compareTo(scheme.maxRate))
            assertEquals(3, scheme.roundingOverride)
        }

    @Test
    fun `multiple schemes keep their own unsupported fields`() =
        runTest(dispatcher) {
            val first =
                builtIn().defaultScheme!!.copy(
                    id = "s1",
                    doseMin = BigDecimal("0.1"),
                    titrationStep = BigDecimal("0.005"),
                    maxDose = BigDecimal("0.02"),
                    maxRate = BigDecimal("120"),
                    roundingOverride = 3,
                )
            val second =
                builtIn().defaultScheme!!.copy(
                    id = "s2",
                    doseMin = BigDecimal("1"),
                    titrationStep = BigDecimal("0.5"),
                    maxDose = BigDecimal("2"),
                    maxRate = BigDecimal("40"),
                    roundingOverride = 2,
                )
            val repository =
                FakeDrugRepository(
                    listOf(
                        builtIn().copy(
                            defaultSchemeId = "s2",
                            schemes = listOf(first, second),
                        ),
                    ),
                )
            val viewModel = EditorViewModel("norepinephrine", repository)
            advanceUntilIdle()

            var savedId: String? = null
            viewModel.save { savedId = it }
            advanceUntilIdle()

            val original = repository.getDrug("norepinephrine")!!
            assertEquals("s2", original.defaultSchemeId)
            assertEquals(2, original.schemes.size)
            val copy = repository.getDrug(savedId!!)!!
            assertEquals(2, copy.schemes.size)
            val firstCopy = copy.schemes.single { it.doseMin?.compareTo(BigDecimal("0.1")) == 0 }
            val secondCopy = copy.schemes.single { it.doseMin?.compareTo(BigDecimal("1")) == 0 }
            assertEquals(0, BigDecimal("0.005").compareTo(firstCopy.titrationStep))
            assertEquals(3, firstCopy.roundingOverride)
            assertEquals(0, BigDecimal("0.5").compareTo(secondCopy.titrationStep))
            assertEquals(2, secondCopy.roundingOverride)
            assertEquals(0, BigDecimal("0.02").compareTo(firstCopy.maxDose))
            assertEquals(0, BigDecimal("2").compareTo(secondCopy.maxDose))
            assertEquals(0, BigDecimal("120").compareTo(firstCopy.maxRate))
            assertEquals(0, BigDecimal("40").compareTo(secondCopy.maxRate))
            assertEquals(secondCopy.id, copy.defaultSchemeId)
        }

    @Test
    fun `custom drug with multiple schemes keeps all schemes and their fields`() =
        runTest(dispatcher) {
            val first =
                builtIn().defaultScheme!!.copy(
                    id = "s1",
                    doseMin = BigDecimal("0.1"),
                    titrationStep = BigDecimal("0.005"),
                    maxDose = BigDecimal("0.02"),
                    maxRate = BigDecimal("120"),
                    roundingOverride = 3,
                )
            val second =
                builtIn().defaultScheme!!.copy(
                    id = "s2",
                    doseMin = BigDecimal("1"),
                    titrationStep = BigDecimal("0.5"),
                    maxDose = BigDecimal("2"),
                    maxRate = BigDecimal("40"),
                    roundingOverride = 2,
                )
            val custom =
                builtIn().copy(
                    id = "custom",
                    isBuiltIn = false,
                    defaultSchemeId = "s2",
                    schemes = listOf(first, second),
                )
            val repository = FakeDrugRepository(listOf(custom))
            val viewModel = EditorViewModel("custom", repository)
            advanceUntilIdle()

            viewModel.onNameChange("Пользовательский")
            viewModel.save { }
            advanceUntilIdle()

            val saved = repository.getDrug("custom")!!
            assertEquals(2, saved.schemes.size)
            val byId = saved.schemes.associateBy { it.id }
            assertEquals(0, BigDecimal("0.005").compareTo(byId.getValue("s1").titrationStep))
            assertEquals(0, BigDecimal("0.02").compareTo(byId.getValue("s1").maxDose))
            assertEquals(0, BigDecimal("120").compareTo(byId.getValue("s1").maxRate))
            assertEquals(3, byId.getValue("s1").roundingOverride)
            assertEquals(0, BigDecimal("0.5").compareTo(byId.getValue("s2").titrationStep))
            assertEquals(0, BigDecimal("2").compareTo(byId.getValue("s2").maxDose))
            assertEquals(0, BigDecimal("40").compareTo(byId.getValue("s2").maxRate))
            assertEquals(2, byId.getValue("s2").roundingOverride)
            assertEquals("s2", saved.defaultSchemeId)
        }

    @Test
    fun `new drug leaves unsupported scheme fields null`() =
        runTest(dispatcher) {
            val repository = FakeDrugRepository()
            val viewModel = EditorViewModel(null, repository)
            advanceUntilIdle()
            viewModel.onNameChange("Новый")
            viewModel.addPreset(BigDecimal("1"), AmountUnit.MG, BigDecimal("10"))
            viewModel.save { }
            advanceUntilIdle()

            val saved =
                repository
                    .observeDrugs()
                    .first()
            assertEquals(1, saved.size)
            assertEquals(1, saved.single().schemes.size)
            val scheme = saved.single().defaultScheme!!
            assertNull(scheme.titrationStep)
            assertNull(scheme.maxDose)
            assertNull(scheme.maxRate)
            assertNull(scheme.roundingOverride)
            assertNull(scheme.doseDecimals)
            assertNull(scheme.rateDecimals)
        }

    @Test
    fun `editing preserves indication and editedByUser`() =
        runTest(dispatcher) {
            val repository =
                FakeDrugRepository(
                    listOf(
                        builtIn().copy(
                            schemes =
                                builtIn().schemes.map {
                                    it.copy(
                                        indication = "Инфузия",
                                        editedByUser = true,
                                    )
                                },
                        ),
                    ),
                )
            val viewModel = EditorViewModel("norepinephrine", repository)
            advanceUntilIdle()

            viewModel.onNameChange("Норадреналин 2")
            var savedId: String? = null
            viewModel.save { savedId = it }
            advanceUntilIdle()

            val scheme = repository.getDrug(savedId!!)!!.defaultScheme!!
            assertEquals("Инфузия", scheme.indication)
            assertTrue(scheme.editedByUser)
        }

    @Test
    fun `other schemes keep indication and editedByUser`() =
        runTest(dispatcher) {
            val first =
                builtIn().defaultScheme!!.copy(
                    id = "s1",
                    indication = "Поддержание",
                    editedByUser = true,
                )
            val second =
                builtIn().defaultScheme!!.copy(
                    id = "s2",
                    indication = "Индукция",
                    editedByUser = false,
                )
            val repository =
                FakeDrugRepository(
                    listOf(
                        builtIn().copy(
                            defaultSchemeId = "s1",
                            schemes = listOf(first, second),
                        ),
                    ),
                )
            val viewModel = EditorViewModel("norepinephrine", repository)
            advanceUntilIdle()

            var savedId: String? = null
            viewModel.save { savedId = it }
            advanceUntilIdle()

            val copy = repository.getDrug(savedId!!)!!
            val saved = copy.schemes.associateBy { it.indication }
            assertEquals("Поддержание", saved.getValue("Поддержание").indication)
            assertTrue(saved.getValue("Поддержание").editedByUser)
            assertEquals("Индукция", saved.getValue("Индукция").indication)
            assertFalse(saved.getValue("Индукция").editedByUser)
        }

    @Test
    fun `existing drug with empty schemes gets one valid default scheme`() =
        runTest(dispatcher) {
            val repository =
                FakeDrugRepository(
                    listOf(
                        builtIn().copy(
                            defaultSchemeId = "missing",
                            schemes = emptyList(),
                        ),
                    ),
                )
            val viewModel = EditorViewModel("norepinephrine", repository)
            advanceUntilIdle()

            var savedId: String? = null
            viewModel.save { savedId = it }
            advanceUntilIdle()

            assertEquals(emptyList<DoseScheme>(), repository.getDrug("norepinephrine")!!.schemes)
            val copy = repository.getDrug(savedId!!)!!
            assertEquals(1, copy.schemes.size)
            assertEquals(copy.schemes.single().id, copy.defaultSchemeId)
            assertNotNull(copy.defaultScheme)
        }

    @Test
    fun `save failure keeps form and allows retry`() =
        runTest(dispatcher) {
            val repository = FakeDrugRepository(listOf(builtIn())).apply { failSave = true }
            val viewModel = EditorViewModel("norepinephrine", repository)
            advanceUntilIdle()
            viewModel.onNameChange("Норадреналин 2")

            var savedId: String? = null
            viewModel.save { savedId = it }
            advanceUntilIdle()

            assertNull(savedId)
            assertTrue(viewModel.state.value.saveError)
            assertFalse(viewModel.state.value.isSaving)
            assertEquals("Норадреналин 2", viewModel.state.value.name)
            assertEquals(1, repository.getDrug("norepinephrine")!!.revision)
            assertEquals(1, repository.observeDrugs().first().size)

            repository.failSave = false
            viewModel.save { savedId = it }
            advanceUntilIdle()

            assertNotEquals("norepinephrine", savedId)
            assertEquals("Норадреналин 2", repository.getDrug(savedId!!)!!.nameRu)
            assertEquals("Норадреналин", repository.getDrug("norepinephrine")!!.nameRu)
            assertFalse(viewModel.state.value.saveError)
        }

    @Test
    fun `deleting a user copy leaves the original built-in intact`() =
        runTest(dispatcher) {
            val repository = FakeDrugRepository(listOf(builtIn()))
            var copyId: String? = null
            EditorViewModel("norepinephrine", repository).apply {
                advanceUntilIdle()
                save { copyId = it }
            }
            advanceUntilIdle()

            repository.delete(copyId!!)
            advanceUntilIdle()

            assertNotNull(repository.getDrug("norepinephrine"))
            assertTrue(repository.getDrug(copyId)!!.archived)
            assertEquals(1, repository.observeDrugs().first().size)
        }

    @Test
    fun `onSaved failure is not reported as save error`() =
        runBlocking {
            val callbackDispatcher = UnconfinedTestDispatcher()
            Dispatchers.setMain(callbackDispatcher)
            try {
                val repository = FakeDrugRepository(listOf(builtIn()))
                val viewModel = EditorViewModel("norepinephrine", repository)
                viewModel.onNameChange("Норадреналин 2")
                var called = false

                runCatching {
                    viewModel.save {
                        called = true
                        error("callback failure")
                    }
                }

                assertTrue(called)
                assertFalse(viewModel.state.value.saveError)
                assertNotNull(repository.getDrug("norepinephrine"))
            } finally {
                Dispatchers.resetMain()
            }
        }

    @Test
    fun `save cancellation is not reported as save error`() =
        runTest(dispatcher) {
            val repository = FakeDrugRepository(listOf(builtIn()))
            repository.saveFailure = kotlinx.coroutines.CancellationException("cancelled")
            val viewModel = EditorViewModel("norepinephrine", repository)
            advanceUntilIdle()
            viewModel.onNameChange("Норадреналин 2")

            viewModel.save { }
            advanceUntilIdle()

            assertFalse(viewModel.state.value.saveError)
            assertFalse(viewModel.state.value.isSaving)
            assertEquals("Норадреналин 2", viewModel.state.value.name)
            assertEquals(1, repository.observeDrugs().first().size)
        }

    @Test
    fun `editing preserves display precision`() =
        runTest(dispatcher) {
            val repository = FakeDrugRepository(listOf(drugWithUnsupportedFields()))
            val viewModel = EditorViewModel("norepinephrine", repository)
            advanceUntilIdle()

            viewModel.onNameChange("Норадреналин 2")
            var savedId: String? = null
            viewModel.save { savedId = it }
            advanceUntilIdle()

            val scheme = repository.getDrug(savedId!!)!!.defaultScheme!!
            assertEquals(0, scheme.doseDecimals)
            assertEquals(6, scheme.rateDecimals)
        }

    @Test
    fun `editing preserves display precision of other schemes`() =
        runTest(dispatcher) {
            val first =
                builtIn().defaultScheme!!.copy(
                    id = "s1",
                    doseDecimals = 0,
                    rateDecimals = 6,
                )
            val second =
                builtIn().defaultScheme!!.copy(
                    id = "s2",
                    doseDecimals = 2,
                    rateDecimals = 3,
                )
            val repository =
                FakeDrugRepository(
                    listOf(
                        builtIn().copy(
                            defaultSchemeId = "s1",
                            schemes = listOf(first, second),
                        ),
                    ),
                )
            val viewModel = EditorViewModel("norepinephrine", repository)
            advanceUntilIdle()

            var savedId: String? = null
            viewModel.save { savedId = it }
            advanceUntilIdle()

            val copy = repository.getDrug(savedId!!)!!
            val saved = copy.schemes.associateBy { it.doseDecimals }
            assertEquals(0, saved.getValue(0).doseDecimals)
            assertEquals(6, saved.getValue(0).rateDecimals)
            assertEquals(2, saved.getValue(2).doseDecimals)
            assertEquals(3, saved.getValue(2).rateDecimals)
        }

    @Test
    fun `changing amount unit clears max dose and keeps max rate`() =
        runTest(dispatcher) {
            val viewModel = EditorViewModel("norepinephrine", FakeDrugRepository(listOf(builtIn())))
            advanceUntilIdle()
            viewModel.onMaxDoseChange("0.5")
            viewModel.onMaxRateChange("120")

            viewModel.onUnitChange(AmountUnit.MG)

            assertEquals("", viewModel.state.value.maxDose)
            assertEquals("120", viewModel.state.value.maxRate)
            assertTrue(viewModel.state.value.maxDoseClearedNotice)
        }

    @Test
    fun `changing perKg clears max dose`() =
        runTest(dispatcher) {
            val viewModel = EditorViewModel("norepinephrine", FakeDrugRepository(listOf(builtIn())))
            advanceUntilIdle()
            viewModel.onMaxDoseChange("0.5")
            viewModel.onMaxRateChange("120")

            viewModel.onPerKgChange(true)

            assertEquals("", viewModel.state.value.maxDose)
            assertEquals("120", viewModel.state.value.maxRate)
            assertTrue(viewModel.state.value.maxDoseClearedNotice)
        }

    @Test
    fun `changing time base clears max dose`() =
        runTest(dispatcher) {
            val viewModel = EditorViewModel("norepinephrine", FakeDrugRepository(listOf(builtIn())))
            advanceUntilIdle()
            viewModel.onMaxDoseChange("0.5")
            viewModel.onMaxRateChange("120")

            viewModel.onTimeBaseChange(TimeBase.PER_HOUR)

            assertEquals("", viewModel.state.value.maxDose)
            assertEquals("120", viewModel.state.value.maxRate)
            assertTrue(viewModel.state.value.maxDoseClearedNotice)
        }

    @Test
    fun `selecting the same dimension does not clear max dose`() =
        runTest(dispatcher) {
            val viewModel = EditorViewModel("norepinephrine", FakeDrugRepository(listOf(builtIn())))
            advanceUntilIdle()
            viewModel.onMaxDoseChange("0.5")

            viewModel.onUnitChange(AmountUnit.MCG)
            viewModel.onPerKgChange(false)
            viewModel.onTimeBaseChange(TimeBase.PER_MINUTE)

            assertEquals("0.5", viewModel.state.value.maxDose)
            assertFalse(viewModel.state.value.maxDoseClearedNotice)
        }

    @Test
    fun `empty max dose is not marked as cleared`() =
        runTest(dispatcher) {
            val viewModel = EditorViewModel("norepinephrine", FakeDrugRepository(listOf(builtIn())))
            advanceUntilIdle()

            viewModel.onUnitChange(AmountUnit.MG)

            assertEquals("", viewModel.state.value.maxDose)
            assertFalse(viewModel.state.value.maxDoseClearedNotice)
        }

    @Test
    fun `cleared max dose can be set again and saved`() =
        runTest(dispatcher) {
            val repository = FakeDrugRepository(listOf(builtIn()))
            val viewModel = EditorViewModel("norepinephrine", repository)
            advanceUntilIdle()
            viewModel.onMaxDoseChange("0.5")
            viewModel.onUnitChange(AmountUnit.MG)
            assertTrue(viewModel.state.value.maxDoseClearedNotice)

            viewModel.onMaxDoseChange("0.3")
            var savedId: String? = null
            viewModel.save { savedId = it }
            advanceUntilIdle()

            val saved = repository.getDrug(savedId!!)!!.defaultScheme!!
            assertEquals(0, BigDecimal("0.3").compareTo(saved.maxDose))
            assertEquals(AmountUnit.MG, saved.amountUnit)
        }

    @Test
    fun `repeated dimension changes do not restore max dose`() =
        runTest(dispatcher) {
            val repository = FakeDrugRepository(listOf(builtIn()))
            val viewModel = EditorViewModel("norepinephrine", repository)
            advanceUntilIdle()
            viewModel.onMaxDoseChange("0.5")
            viewModel.onUnitChange(AmountUnit.MG)
            viewModel.onPerKgChange(true)
            viewModel.onTimeBaseChange(TimeBase.PER_HOUR)

            assertEquals("", viewModel.state.value.maxDose)
            var savedId: String? = null
            viewModel.save { savedId = it }
            advanceUntilIdle()

            assertNull(repository.getDrug(savedId!!)!!.defaultScheme!!.maxDose)
        }

    @Test
    fun `dimension change sets editedByUser after save`() =
        runTest(dispatcher) {
            val repository = FakeDrugRepository(listOf(builtIn()))
            val viewModel = EditorViewModel("norepinephrine", repository)
            advanceUntilIdle()
            viewModel.onMaxDoseChange("0.5")
            viewModel.onUnitChange(AmountUnit.MG)
            var savedId: String? = null
            viewModel.save { savedId = it }
            advanceUntilIdle()

            assertTrue(repository.getDrug(savedId!!)!!.defaultScheme!!.editedByUser)
        }

    @Test
    fun `cancel after dimension change does not modify stored scheme`() =
        runTest(dispatcher) {
            val repository = FakeDrugRepository(listOf(builtIn()))
            val viewModel = EditorViewModel("norepinephrine", repository)
            advanceUntilIdle()
            viewModel.onMaxDoseChange("0.5")
            viewModel.onUnitChange(AmountUnit.MG)

            val stored = repository.getDrug("norepinephrine")!!.defaultScheme!!
            assertEquals(AmountUnit.MCG, stored.amountUnit)
            assertNull(stored.maxDose)
        }

    @Test
    fun `max dose and rate are saved and cleared`() =
        runTest(dispatcher) {
            val repository = FakeDrugRepository(listOf(builtIn()))
            val viewModel = EditorViewModel("norepinephrine", repository)
            advanceUntilIdle()

            viewModel.onMaxDoseChange("0.5")
            viewModel.onMaxRateChange("120")
            assertTrue(viewModel.state.value.valid)

            var savedId: String? = null
            viewModel.save { savedId = it }
            advanceUntilIdle()

            val saved = repository.getDrug(savedId!!)!!.defaultScheme!!
            assertEquals(0, BigDecimal("0.5").compareTo(saved.maxDose))
            assertEquals(0, BigDecimal("120").compareTo(saved.maxRate))

            val reopen = EditorViewModel(savedId, repository)
            advanceUntilIdle()
            reopen.onMaxDoseChange("")
            reopen.onMaxRateChange("")
            var updatedId: String? = null
            reopen.save { updatedId = it }
            advanceUntilIdle()

            val updated = repository.getDrug(updatedId!!)!!.defaultScheme!!
            assertNull(updated.maxDose)
            assertNull(updated.maxRate)
        }

    @Test
    fun `max dose is saved for perKg scheme`() =
        runTest(dispatcher) {
            val perKgDrug =
                builtIn().copy(
                    schemes = builtIn().schemes.map { it.copy(perKg = true) },
                )
            val repository = FakeDrugRepository(listOf(perKgDrug))
            val viewModel = EditorViewModel("norepinephrine", repository)
            advanceUntilIdle()

            viewModel.onMaxDoseChange("0.02")
            var savedId: String? = null
            viewModel.save { savedId = it }
            advanceUntilIdle()

            val saved = repository.getDrug(savedId!!)!!.defaultScheme!!
            assertTrue(saved.perKg)
            assertEquals(0, BigDecimal("0.02").compareTo(saved.maxDose))
        }

    @Test
    fun `invalid max dose and rate do not change previous values`() =
        runTest(dispatcher) {
            val repository = FakeDrugRepository(listOf(builtIn()))
            val viewModel = EditorViewModel("norepinephrine", repository)
            advanceUntilIdle()

            viewModel.onMaxDoseChange("0.5")
            viewModel.onMaxRateChange("120")
            viewModel.onMaxDoseChange("-1")
            viewModel.onMaxRateChange("abc")

            assertTrue(viewModel.state.value.maxDoseError)
            assertTrue(viewModel.state.value.maxRateError)
            assertFalse(viewModel.state.value.valid)
            assertEquals("0.5", viewModel.state.value.maxDose)
            assertEquals("120", viewModel.state.value.maxRate)
        }

    @Test
    fun `editing max limits sets editedByUser only after real change`() =
        runTest(dispatcher) {
            val unchangedRepository = FakeDrugRepository(listOf(builtIn()))
            val unchanged = EditorViewModel("norepinephrine", unchangedRepository)
            advanceUntilIdle()
            var unchangedId: String? = null
            unchanged.save { unchangedId = it }
            advanceUntilIdle()
            val unchangedScheme = unchangedRepository.getDrug(unchangedId!!)!!.defaultScheme!!
            assertFalse(unchangedScheme.editedByUser)

            val changedRepository = FakeDrugRepository(listOf(builtIn()))
            val changed = EditorViewModel("norepinephrine", changedRepository)
            advanceUntilIdle()
            changed.onMaxDoseChange("0.5")
            var changedId: String? = null
            changed.save { changedId = it }
            advanceUntilIdle()
            val changedScheme = changedRepository.getDrug(changedId!!)!!.defaultScheme!!
            assertTrue(changedScheme.editedByUser)
        }

    @Test
    fun `saving unchanged user edition preserves editedByUser`() =
        runTest(dispatcher) {
            val userEdition = builtIn().toUserEdition()
            val copy =
                userEdition.copy(
                    schemes =
                        userEdition.schemes.map {
                            it.copy(editedByUser = true)
                        },
                )
            val repository = FakeDrugRepository(listOf(builtIn(), copy))
            val viewModel = EditorViewModel("norepinephrine", repository)
            advanceUntilIdle()

            var savedId: String? = null
            viewModel.save { savedId = it }
            advanceUntilIdle()

            val saved = repository.getDrug(savedId!!)!!.defaultScheme!!
            assertTrue(saved.editedByUser)
        }

    @Test
    fun `invalid legacy max limits block save`() =
        runTest(dispatcher) {
            val repository =
                FakeDrugRepository(
                    listOf(
                        builtIn().copy(
                            schemes =
                                builtIn().schemes.map {
                                    it.copy(maxDose = BigDecimal("-1"))
                                },
                        ),
                    ),
                )
            val viewModel = EditorViewModel("norepinephrine", repository)
            advanceUntilIdle()

            assertTrue(viewModel.state.value.maxDoseError)
            assertFalse(viewModel.state.value.valid)
        }

    @Test
    fun `max limits update preserves other scheme fields`() =
        runTest(dispatcher) {
            val repository = FakeDrugRepository(listOf(drugWithUnsupportedFields()))
            val viewModel = EditorViewModel("norepinephrine", repository)
            advanceUntilIdle()

            viewModel.onMaxDoseChange("0.3")
            viewModel.onMaxRateChange("90")
            var savedId: String? = null
            viewModel.save { savedId = it }
            advanceUntilIdle()

            val scheme = repository.getDrug(savedId!!)!!.defaultScheme!!
            assertEquals(0, BigDecimal("0.3").compareTo(scheme.maxDose))
            assertEquals(0, BigDecimal("90").compareTo(scheme.maxRate))
            assertEquals(0, BigDecimal("0.005").compareTo(scheme.titrationStep))
            assertEquals(3, scheme.roundingOverride)
            assertEquals(0, scheme.doseDecimals)
            assertEquals(6, scheme.rateDecimals)
        }

    @Suppress("LongMethod")
    @Test
    fun `incompatible and unknown presets require save confirmation`() =
        runTest(dispatcher) {
            val incompatible =
                builtIn().copy(
                    schemes = builtIn().schemes.map { it.copy(amountUnit = AmountUnit.UNIT) },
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
            val incompatibleViewModel =
                EditorViewModel("norepinephrine", FakeDrugRepository(listOf(incompatible)))
            advanceUntilIdle()
            val incompatibleResult = incompatibleViewModel.save {}
            assertTrue(incompatibleResult is SaveRequestResult.ConfirmationRequired)

            val unknown =
                builtIn().copy(
                    presets =
                        listOf(
                            ConcentrationPreset(
                                id = "p1",
                                drugId = "norepinephrine",
                                mode = ConcentrationMode.MASS_VOLUME,
                                amount = BigDecimal("4"),
                                volumeMl = BigDecimal("1000"),
                                isDefault = true,
                            ),
                        ),
                )
            val unknownViewModel = EditorViewModel("norepinephrine", FakeDrugRepository(listOf(unknown)))
            advanceUntilIdle()
            assertTrue(unknownViewModel.save {} is SaveRequestResult.ConfirmationRequired)
        }

    @Test
    fun `matching confirmation starts save`() =
        runTest(dispatcher) {
            val drug =
                builtIn().copy(
                    schemes = builtIn().schemes.map { it.copy(amountUnit = AmountUnit.UNIT) },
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
            val repository = FakeDrugRepository(listOf(drug))
            val viewModel = EditorViewModel("norepinephrine", repository)
            advanceUntilIdle()
            val required = viewModel.save {} as SaveRequestResult.ConfirmationRequired
            var savedId: String? = null

            val result = viewModel.save(confirmation = required.confirmation, onSaved = { savedId = it })
            advanceUntilIdle()

            assertTrue(result is SaveRequestResult.Started)
            assertNotNull(savedId)
        }

    @Test
    fun `stale confirmation after amount unit change is rejected`() =
        runTest(dispatcher) {
            val drug =
                builtIn().copy(
                    schemes = builtIn().schemes.map { it.copy(amountUnit = AmountUnit.UNIT) },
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
            val viewModel = EditorViewModel("norepinephrine", FakeDrugRepository(listOf(drug)))
            advanceUntilIdle()
            val old =
                (viewModel.save {} as SaveRequestResult.ConfirmationRequired).confirmation

            viewModel.onUnitChange(AmountUnit.MCG)
            var savedId: String? = null
            val result = viewModel.save(confirmation = old, onSaved = { savedId = it })

            assertTrue(result is SaveRequestResult.ConfirmationRequired)
            assertNull(savedId)
        }

    @Test
    fun `stale confirmation after preset content change is rejected`() =
        runTest(dispatcher) {
            val viewModel = incompatiblePresetViewModel()
            advanceUntilIdle()
            val old =
                (viewModel.save {} as SaveRequestResult.ConfirmationRequired).confirmation

            viewModel.updatePreset(
                id = "p1",
                amount = BigDecimal("8"),
                amountUnit = AmountUnit.MG,
                volumeMl = BigDecimal("1000"),
            )
            var savedId: String? = null
            val result = viewModel.save(confirmation = old, onSaved = { savedId = it })

            assertTrue(result is SaveRequestResult.ConfirmationRequired)
            assertNull(savedId)
        }

    @Test
    fun `stale confirmation after preset deletion is rejected`() =
        runTest(dispatcher) {
            val drug =
                builtIn().copy(
                    schemes = builtIn().schemes.map { it.copy(amountUnit = AmountUnit.UNIT) },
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
                            ConcentrationPreset(
                                id = "p2",
                                drugId = "norepinephrine",
                                mode = ConcentrationMode.READY,
                                amount = BigDecimal("1"),
                                amountUnit = AmountUnit.UNIT,
                                isDefault = false,
                            ),
                        ),
                )
            val viewModel = EditorViewModel("norepinephrine", FakeDrugRepository(listOf(drug)))
            advanceUntilIdle()
            val old =
                (viewModel.save {} as SaveRequestResult.ConfirmationRequired).confirmation

            viewModel.deletePreset("p1")
            var savedId: String? = null
            val result = viewModel.save(confirmation = old, onSaved = { savedId = it })

            assertTrue(result is SaveRequestResult.ConfirmationRequired)
            assertNull(savedId)
        }

    @Test
    fun `stale confirmation after adding incompatible preset is rejected`() =
        runTest(dispatcher) {
            val viewModel = incompatiblePresetViewModel()
            advanceUntilIdle()
            val old =
                (viewModel.save {} as SaveRequestResult.ConfirmationRequired).confirmation

            viewModel.addPreset(BigDecimal("8"), AmountUnit.MG, BigDecimal("1000"))
            var savedId: String? = null
            val result = viewModel.save(confirmation = old, onSaved = { savedId = it })

            assertTrue(result is SaveRequestResult.ConfirmationRequired)
            assertNull(savedId)
        }

    @Test
    fun `stale confirmation after selected preset change is rejected`() =
        runTest(dispatcher) {
            val drug =
                builtIn().copy(
                    schemes = builtIn().schemes.map { it.copy(amountUnit = AmountUnit.UNIT) },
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
                            ConcentrationPreset(
                                id = "p2",
                                drugId = "norepinephrine",
                                mode = ConcentrationMode.READY,
                                amount = BigDecimal("1"),
                                amountUnit = AmountUnit.UNIT,
                                isDefault = false,
                            ),
                        ),
                )
            val viewModel = EditorViewModel("norepinephrine", FakeDrugRepository(listOf(drug)))
            advanceUntilIdle()
            val old =
                (viewModel.save {} as SaveRequestResult.ConfirmationRequired).confirmation

            viewModel.onPresetSelected("p2")
            var savedId: String? = null
            val result = viewModel.save(confirmation = old, onSaved = { savedId = it })

            assertTrue(result is SaveRequestResult.ConfirmationRequired)
            assertNull(savedId)
        }

    @Test
    fun `invalid form is not saved`() =
        runTest(dispatcher) {
            val repository = FakeDrugRepository(listOf(builtIn()))
            val viewModel = EditorViewModel("norepinephrine", repository)
            advanceUntilIdle()
            viewModel.onNameChange("")

            var savedId: String? = null
            val result = viewModel.save { savedId = it }
            advanceUntilIdle()

            assertEquals(SaveRequestResult.Invalid, result)
            assertNull(savedId)
        }

    @Test
    fun `already saving does not start a second save`() =
        runTest(dispatcher) {
            val repository = FakeDrugRepository(listOf(builtIn()))
            val viewModel = EditorViewModel("norepinephrine", repository)
            advanceUntilIdle()

            val first = viewModel.save {}
            val second = viewModel.save {}
            advanceUntilIdle()

            assertTrue(first is SaveRequestResult.Started)
            assertEquals(SaveRequestResult.AlreadySaving, second)
        }

    private fun incompatiblePresetViewModel(): EditorViewModel {
        val drug =
            builtIn().copy(
                schemes = builtIn().schemes.map { it.copy(amountUnit = AmountUnit.UNIT) },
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
        return EditorViewModel("norepinephrine", FakeDrugRepository(listOf(drug)))
    }

    @Suppress("LongMethod")
    @Test
    fun `preset compatibility follows the current amount unit`() =
        runTest(dispatcher) {
            val massPreset =
                ConcentrationPreset(
                    id = "mass",
                    drugId = "norepinephrine",
                    mode = ConcentrationMode.MASS_VOLUME,
                    amount = BigDecimal("4"),
                    amountUnit = AmountUnit.MG,
                    volumeMl = BigDecimal("1000"),
                    isDefault = true,
                )
            val readyPreset =
                ConcentrationPreset(
                    id = "ready",
                    drugId = "norepinephrine",
                    mode = ConcentrationMode.READY,
                    amount = BigDecimal("4"),
                    amountUnit = AmountUnit.MG,
                )
            val ampoulePreset =
                ConcentrationPreset(
                    id = "ampoule",
                    drugId = "norepinephrine",
                    mode = ConcentrationMode.AMPOULE,
                    ampouleConcentration = BigDecimal("4"),
                    ampouleVolumeMl = BigDecimal("10"),
                    volumeMl = BigDecimal("1000"),
                    amountUnit = AmountUnit.MG,
                )
            val unknownPreset =
                ConcentrationPreset(
                    id = "unknown",
                    drugId = "norepinephrine",
                    mode = ConcentrationMode.MASS_VOLUME,
                    amount = BigDecimal("4"),
                    volumeMl = BigDecimal("1000"),
                )
            val drug =
                builtIn().copy(
                    schemes = builtIn().schemes.map { it.copy(amountUnit = AmountUnit.MCG) },
                    presets = listOf(massPreset, readyPreset, ampoulePreset, unknownPreset),
                )
            val viewModel = EditorViewModel("norepinephrine", FakeDrugRepository(listOf(drug)))
            advanceUntilIdle()

            assertEquals(
                PresetCompatibility.COMPATIBLE,
                viewModel.state.value.presetCompatibility["mass"],
            )
            assertEquals(
                PresetCompatibility.COMPATIBLE,
                viewModel.state.value.presetCompatibility["ready"],
            )
            assertEquals(
                PresetCompatibility.COMPATIBLE,
                viewModel.state.value.presetCompatibility["ampoule"],
            )
            assertEquals(
                PresetCompatibility.UNKNOWN,
                viewModel.state.value.presetCompatibility["unknown"],
            )

            viewModel.onUnitChange(AmountUnit.UNIT)
            assertEquals(
                PresetCompatibility.INCOMPATIBLE,
                viewModel.state.value.presetCompatibility["mass"],
            )
            assertEquals(
                PresetCompatibility.INCOMPATIBLE,
                viewModel.state.value.presetCompatibility["ready"],
            )
            assertEquals(
                PresetCompatibility.INCOMPATIBLE,
                viewModel.state.value.presetCompatibility["ampoule"],
            )
            assertEquals(
                PresetCompatibility.UNKNOWN,
                viewModel.state.value.presetCompatibility["unknown"],
            )

            viewModel.onUnitChange(AmountUnit.MCG)
            assertEquals(
                PresetCompatibility.COMPATIBLE,
                viewModel.state.value.presetCompatibility["mass"],
            )
        }

    @Test
    fun `preset compatibility classifies missing preset data as unknown`() =
        runTest(dispatcher) {
            val missingData =
                ConcentrationPreset(
                    id = "missing",
                    drugId = "norepinephrine",
                    mode = ConcentrationMode.MASS_VOLUME,
                    amountUnit = AmountUnit.MG,
                )
            val drug = builtIn().copy(presets = listOf(missingData))
            val viewModel = EditorViewModel("norepinephrine", FakeDrugRepository(listOf(drug)))
            advanceUntilIdle()

            assertEquals(
                PresetCompatibility.UNKNOWN,
                viewModel.state.value.presetCompatibility["missing"],
            )
        }

    @Test
    fun `editing and deleting presets refreshes compatibility`() =
        runTest(dispatcher) {
            val massPreset =
                ConcentrationPreset(
                    id = "mass",
                    drugId = "norepinephrine",
                    mode = ConcentrationMode.MASS_VOLUME,
                    amount = BigDecimal("4"),
                    amountUnit = AmountUnit.MG,
                    volumeMl = BigDecimal("1000"),
                    isDefault = true,
                )
            val other =
                ConcentrationPreset(
                    id = "other",
                    drugId = "norepinephrine",
                    mode = ConcentrationMode.READY,
                    amount = BigDecimal("1"),
                    amountUnit = AmountUnit.MG,
                )
            val drug = builtIn().copy(presets = listOf(massPreset, other))
            val viewModel = EditorViewModel("norepinephrine", FakeDrugRepository(listOf(drug)))
            advanceUntilIdle()
            viewModel.onUnitChange(AmountUnit.UNIT)
            assertEquals(
                PresetCompatibility.INCOMPATIBLE,
                viewModel.state.value.presetCompatibility["mass"],
            )

            viewModel.updatePreset(
                id = "mass",
                amount = BigDecimal("4"),
                amountUnit = AmountUnit.UNIT,
                volumeMl = BigDecimal("1000"),
            )
            assertEquals(
                PresetCompatibility.COMPATIBLE,
                viewModel.state.value.presetCompatibility["mass"],
            )

            viewModel.deletePreset("other")
            assertNull(viewModel.state.value.presetCompatibility["other"])
        }

    @Test
    fun `unit to mass preset compatibility is symmetric`() =
        runTest(dispatcher) {
            val unitPreset =
                ConcentrationPreset(
                    id = "unit",
                    drugId = "norepinephrine",
                    mode = ConcentrationMode.READY,
                    amount = BigDecimal("4"),
                    amountUnit = AmountUnit.UNIT,
                    isDefault = true,
                )
            val drug = builtIn().copy(presets = listOf(unitPreset))
            val viewModel = EditorViewModel("norepinephrine", FakeDrugRepository(listOf(drug)))
            advanceUntilIdle()

            viewModel.onUnitChange(AmountUnit.UNIT)
            assertEquals(
                PresetCompatibility.COMPATIBLE,
                viewModel.state.value.presetCompatibility["unit"],
            )
            viewModel.onUnitChange(AmountUnit.MG)
            assertEquals(
                PresetCompatibility.INCOMPATIBLE,
                viewModel.state.value.presetCompatibility["unit"],
            )
        }

    private fun drugWithUnsupportedFields() =
        builtIn().copy(
            schemes =
                builtIn().schemes.map {
                    it.copy(
                        titrationStep = BigDecimal("0.005"),
                        maxDose = BigDecimal("0.02"),
                        maxRate = BigDecimal("120"),
                        roundingOverride = 3,
                        doseDecimals = 0,
                        rateDecimals = 6,
                    )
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
