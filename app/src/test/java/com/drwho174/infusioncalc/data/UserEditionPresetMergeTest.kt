package com.drwho174.infusioncalc.data

import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import com.drwho174.infusioncalc.data.local.AppDatabase
import com.drwho174.infusioncalc.domain.model.ConcentrationMode
import com.drwho174.infusioncalc.domain.model.ConcentrationPreset
import com.drwho174.infusioncalc.domain.model.DoseScheme
import com.drwho174.infusioncalc.domain.model.Drug
import com.drwho174.infusioncalc.domain.repository.ArchiveResult
import com.drwho174.infusioncalc.domain.repository.EditionSaveResult
import com.drwho174.infusioncalc.engine.AmountUnit
import com.drwho174.infusioncalc.engine.TimeBase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.math.BigDecimal

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class UserEditionPresetMergeTest {
    private lateinit var db: AppDatabase
    private lateinit var repository: RoomDrugRepository

    @Before
    fun setUp() {
        db =
            Room
                .inMemoryDatabaseBuilder<AppDatabase>(RuntimeEnvironment.getApplication())
                .setDriver(AndroidSQLiteDriver())
                .allowMainThreadQueries()
                .build()
        repository = RoomDrugRepository(db.drugDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    @Suppress("LongMethod")
    fun `adding preset to source keeps all fields of existing edition`() =
        runBlocking {
            val source = builtIn()
            repository.seedBuiltIn(source)
            val original = repository.getDrug(source.id)!!
            val editedDraft =
                original.copy(
                    nameRu = "Пользовательский",
                    schemes =
                        original.schemes.mapIndexed { index, scheme ->
                            scheme.copy(
                                indication = "Показание ${scheme.id}",
                                doseMin = BigDecimal("2"),
                                doseMax = BigDecimal("4"),
                                titrationStep = BigDecimal("0.5"),
                                maxDose = BigDecimal("6"),
                                maxRate = BigDecimal("7"),
                                schemeOrder = index,
                            )
                        },
                    presets =
                        original.presets.map {
                            it.copy(
                                amount = BigDecimal("8"),
                                volumeMl = BigDecimal("50"),
                            )
                        },
                    defaultSchemeId = "s2",
                )
            val userEdition =
                (repository.saveUserEdition(source.id, editedDraft) as EditionSaveResult.Saved).drug
            val userSchemeIds = userEdition.schemes.map { it.id }.toSet()
            val userPresetId = userEdition.presets.single().id

            val newPreset =
                ConcentrationPreset(
                    id = "new-request",
                    drugId = source.id,
                    mode = ConcentrationMode.MASS_VOLUME,
                    amount = BigDecimal("16"),
                    amountUnit = AmountUnit.MG,
                    volumeMl = BigDecimal("100"),
                )
            val result =
                repository.addPresetToUserEdition(original, newPreset) as EditionSaveResult.Saved

            val updated = result.drug
            assertEquals(userEdition.id, updated.id)
            assertEquals("Пользовательский", updated.nameRu)
            assertEquals(userEdition.defaultSchemeId, updated.defaultSchemeId)
            assertEquals(userSchemeIds, updated.schemes.map { it.id }.toSet())
            assertTrue(updated.schemes.all { it.indication?.startsWith("Показание ") == true })
            assertTrue(
                updated.schemes.all {
                    it.doseMin == BigDecimal("2") &&
                        it.doseMax == BigDecimal("4") &&
                        it.titrationStep == BigDecimal("0.5") &&
                        it.maxDose == BigDecimal("6") &&
                        it.maxRate == BigDecimal("7")
                },
            )
            assertEquals(userPresetId, updated.presets.first().id)
            assertEquals(BigDecimal("8"), updated.presets.first().amount)
            assertEquals(BigDecimal("50"), updated.presets.first().volumeMl)
            assertEquals(2, updated.presets.size)
            assertTrue(updated.presets.any { it.amount == BigDecimal("16") && it.volumeMl == BigDecimal("100") })

            val active = repository.observeDrugs().first()
            assertEquals(2, active.size)
            assertEquals(1, active.count { it.derivedFromId == source.id })
            assertEquals(1, repository.getDrug(source.id)!!.presets.size)
            assertEquals("Норадреналин", repository.getDrug(source.id)!!.nameRu)
        }

    @Test
    fun `repeated addPresetToUserEdition is idempotent`() =
        runBlocking {
            val source = builtIn()
            repository.seedBuiltIn(source)
            val edition = (repository.saveUserEdition(source.id, source) as EditionSaveResult.Saved).drug
            val preset =
                ConcentrationPreset(
                    id = "new",
                    drugId = source.id,
                    mode = ConcentrationMode.MASS_VOLUME,
                    amount = BigDecimal("16"),
                    amountUnit = AmountUnit.MG,
                    volumeMl = BigDecimal("100"),
                )

            val first =
                (repository.addPresetToUserEdition(source, preset) as EditionSaveResult.Saved).drug
            val second =
                (repository.addPresetToUserEdition(source, preset) as EditionSaveResult.Saved).drug

            assertEquals(edition.revision + 1, first.revision)
            assertEquals(first.revision, second.revision)
            assertEquals(first.updatedAt, second.updatedAt)
            assertEquals(first.presets, second.presets)
            assertEquals(first.presets.dropLast(1).map { it.id }, edition.presets.map { it.id })
            assertEquals(2, first.presets.size)
        }

    @Test
    fun `archived edition is not overwritten by preset addition`() =
        runBlocking {
            val source = builtIn()
            repository.seedBuiltIn(source)
            val edition = (repository.saveUserEdition(source.id, source) as EditionSaveResult.Saved).drug
            repository.archive(edition.id)

            val result =
                repository.addPresetToUserEdition(
                    source,
                    ConcentrationPreset(
                        id = "new",
                        drugId = source.id,
                        mode = ConcentrationMode.MASS_VOLUME,
                        amount = BigDecimal("16"),
                        amountUnit = AmountUnit.MG,
                        volumeMl = BigDecimal("100"),
                    ),
                )

            assertEquals(EditionSaveResult.ArchivedConflict, result)
            assertTrue(repository.getDrug(edition.id)!!.archived)
            assertEquals(1, repository.getArchivedDrugs().size)
            assertTrue(repository.observeDrugs().first().none { it.derivedFromId == source.id })
            assertEquals(ArchiveResult.AlreadyArchived, repository.archive(edition.id))
        }

    private fun builtIn() =
        Drug(
            id = "builtin",
            nameRu = "Норадреналин",
            isBuiltIn = true,
            defaultSchemeId = "s1",
            schemes =
                listOf(
                    scheme("s1", 0),
                    scheme("s2", 1),
                ),
            presets = listOf(preset("p1")),
        )

    private fun scheme(
        id: String,
        order: Int,
    ) = DoseScheme(
        id = id,
        drugId = "builtin",
        amountUnit = AmountUnit.MCG,
        perKg = false,
        perTime = TimeBase.PER_MINUTE,
        schemeOrder = order,
    )

    private fun preset(id: String) =
        ConcentrationPreset(
            id = id,
            drugId = "builtin",
            mode = ConcentrationMode.MASS_VOLUME,
            amount = BigDecimal("4"),
            amountUnit = AmountUnit.MG,
            volumeMl = BigDecimal("1000"),
            isDefault = true,
        )
}
