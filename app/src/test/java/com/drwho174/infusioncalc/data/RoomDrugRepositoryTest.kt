package com.drwho174.infusioncalc.data

import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import com.drwho174.infusioncalc.data.local.AppDatabase
import com.drwho174.infusioncalc.domain.model.ConcentrationMode
import com.drwho174.infusioncalc.domain.model.ConcentrationPreset
import com.drwho174.infusioncalc.domain.model.DoseScheme
import com.drwho174.infusioncalc.domain.model.Drug
import com.drwho174.infusioncalc.domain.model.toUserEdition
import com.drwho174.infusioncalc.domain.repository.EditionSaveResult
import com.drwho174.infusioncalc.engine.AmountUnit
import com.drwho174.infusioncalc.engine.TimeBase
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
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
class RoomDrugRepositoryTest {
    private lateinit var db: AppDatabase
    private lateinit var repository: RoomDrugRepository

    @Before
    fun setUp() {
        val context = RuntimeEnvironment.getApplication()
        db =
            Room
                .inMemoryDatabaseBuilder<AppDatabase>(context)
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
    fun `scheme order tie is stable by id`() =
        runBlocking {
            repository.save(
                drug(
                    defaultSchemeId = "s1",
                    schemes = listOf(scheme("s2", order = 0), scheme("s1", order = 0)),
                ),
            )

            val loaded = repository.getDrug("d1")!!
            assertEquals(listOf("s1", "s2"), loaded.schemes.map { it.id })
            assertEquals("s1", loaded.defaultScheme?.id)
        }

    @Test
    fun `valid default scheme id is accepted`() =
        runBlocking {
            repository.save(drug(defaultSchemeId = "s1", schemes = listOf(scheme("s1"))))

            assertNotNull(repository.getDrug("d1"))
        }

    @Test
    fun `missing default scheme id is rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                repository.save(drug(defaultSchemeId = null, schemes = listOf(scheme("s1"))))
            }
        }
    }

    @Test
    fun `unknown default scheme id is rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                repository.save(drug(defaultSchemeId = "missing", schemes = listOf(scheme("s1"))))
            }
        }
    }

    @Test
    fun `empty schemes with null default scheme id is allowed`() =
        runBlocking {
            repository.save(drug(defaultSchemeId = null, schemes = emptyList()))

            val loaded = repository.getDrug("d1")!!
            assertEquals(emptyList<DoseScheme>(), loaded.schemes)
            assertNull(loaded.defaultSchemeId)
        }

    @Test
    fun `empty schemes with non-null default scheme id is rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                repository.save(drug(defaultSchemeId = "s1", schemes = emptyList()))
            }
        }
    }

    @Test
    fun `duplicate scheme ids are rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                repository.save(
                    drug(
                        defaultSchemeId = "s1",
                        schemes = listOf(scheme("s1"), scheme("s1")),
                    ),
                )
            }
        }
    }

    @Test
    fun `foreign scheme drug id is rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                repository.save(
                    drug(
                        defaultSchemeId = "s1",
                        schemes = listOf(scheme("s1", drugId = "other")),
                    ),
                )
            }
        }
    }

    @Test
    fun `doseDecimals outside range is rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                repository.save(
                    drug(
                        defaultSchemeId = "s1",
                        schemes = listOf(scheme("s1", doseDecimals = -1)),
                    ),
                )
            }
        }
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                repository.save(
                    drug(
                        defaultSchemeId = "s1",
                        schemes = listOf(scheme("s1", doseDecimals = 7)),
                    ),
                )
            }
        }
    }

    @Test
    fun `rateDecimals outside range is rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                repository.save(
                    drug(
                        defaultSchemeId = "s1",
                        schemes = listOf(scheme("s1", rateDecimals = -1)),
                    ),
                )
            }
        }
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                repository.save(
                    drug(
                        defaultSchemeId = "s1",
                        schemes = listOf(scheme("s1", rateDecimals = 7)),
                    ),
                )
            }
        }
    }

    @Test
    fun `invalid precision does not write to dao`() {
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                repository.save(
                    drug(
                        defaultSchemeId = "s1",
                        schemes = listOf(scheme("s1", doseDecimals = 7)),
                    ),
                )
            }
        }

        assertNull(runBlocking { repository.getDrug("d1") })
    }

    @Test
    fun `user edition is persisted without touching source`() =
        runBlocking {
            val source =
                drug(defaultSchemeId = "s1", schemes = listOf(scheme("s1")))
                    .copy(
                        isBuiltIn = true,
                        presets = listOf(preset("p1", "d1")),
                    )
            repository.seedBuiltIn(source)
            val copy = source.toUserEdition(newId = "copy-id")
            repository.save(copy)

            val original = repository.getDrug("d1")!!
            val savedCopy = repository.getDrug("copy-id")!!
            assertTrue(original.isBuiltIn)
            assertEquals("s1", original.defaultSchemeId)
            assertEquals("p1", original.presets.single().id)
            assertFalse(savedCopy.isBuiltIn)
            assertEquals("d1", savedCopy.derivedFromId)
            assertEquals(1, savedCopy.revision)
            assertEquals(1, savedCopy.schemes.size)
            assertEquals(savedCopy.schemes.single().id, savedCopy.defaultSchemeId)
            assertNotEquals("s1", savedCopy.schemes.single().id)
            assertNotEquals("p1", savedCopy.presets.single().id)
            assertEquals("copy-id", savedCopy.presets.single().drugId)

            repository.delete("copy-id")
            assertTrue(repository.getDrug("copy-id")!!.archived)
            assertEquals(listOf("copy-id"), repository.getArchivedDrugs().map { it.id })
            assertNotNull(repository.getDrug("d1"))
        }

    @Test
    fun `saveUserEdition creates copy and leaves source intact`() =
        runBlocking {
            val source =
                drug(defaultSchemeId = "s1", schemes = listOf(scheme("s1")))
                    .copy(isBuiltIn = true, presets = listOf(preset("p1", "d1")))
            repository.seedBuiltIn(source)

            val result = repository.saveUserEdition("d1", source.copy(nameRu = "Edited"))
            val saved = (result as EditionSaveResult.Saved).drug

            assertEquals("Edited", saved.nameRu)
            assertNotEquals("d1", saved.id)
            assertEquals("d1", saved.derivedFromId)
            assertEquals(2, repository.observeDrugs().first().size)
            assertEquals("Тест", repository.getDrug("d1")!!.nameRu)
            assertEquals("s1", repository.getDrug("d1")!!.defaultSchemeId)
        }

    @Test
    fun `saveUserEdition adds preset to existing copy without overwriting it`() =
        runBlocking {
            val source =
                drug(defaultSchemeId = "s1", schemes = listOf(scheme("s1")))
                    .copy(isBuiltIn = true, presets = listOf(preset("p1", "d1")))
            repository.seedBuiltIn(source)
            val first = (repository.saveUserEdition("d1", source) as EditionSaveResult.Saved).drug

            val second =
                (
                    repository.saveUserEdition(
                        "d1",
                        source.copy(
                            presets =
                                source.presets +
                                    preset("p2", "d1").copy(amount = BigDecimal("2")),
                        ),
                    ) as EditionSaveResult.Saved
                ).drug

            assertEquals(first.id, second.id)
            assertEquals(first.schemes.single().id, second.schemes.single().id)
            assertEquals(first.presets.single().id, second.presets.first().id)
            assertEquals(2, second.presets.size)
            assertEquals(2, second.revision)
            assertEquals(2, repository.observeDrugs().first().size)
            assertEquals("Тест", repository.getDrug(first.id)!!.nameRu)
            assertEquals("Тест", repository.getDrug("d1")!!.nameRu)
        }

    @Test
    fun `saveUserEdition returns conflict for multiple copies and writes nothing`() =
        runBlocking {
            val source =
                drug(defaultSchemeId = "s1", schemes = listOf(scheme("s1")))
                    .copy(isBuiltIn = true, presets = listOf(preset("p1", "d1")))
            repository.seedBuiltIn(source)
            repository.save(source.toUserEdition(newId = "copy-1"))
            repository.save(source.toUserEdition(newId = "copy-2"))

            val result = repository.saveUserEdition("d1", source.copy(nameRu = "Edited"))

            assertEquals(EditionSaveResult.Conflict, result)
            assertEquals(3, repository.observeDrugs().first().size)
            assertEquals("Тест", repository.getDrug("d1")!!.nameRu)
            assertEquals("Тест", repository.getDrug("copy-1")!!.nameRu)
        }

    @Test
    fun `concurrent saveUserEdition creates one copy`() =
        runBlocking {
            val source =
                drug(defaultSchemeId = "s1", schemes = listOf(scheme("s1")))
                    .copy(isBuiltIn = true, presets = listOf(preset("p1", "d1")))
            repository.seedBuiltIn(source)

            val results =
                listOf(
                    async { repository.saveUserEdition("d1", source.copy(nameRu = "A")) },
                    async { repository.saveUserEdition("d1", source.copy(nameRu = "B")) },
                ).awaitAll()

            assertTrue(results.all { it is EditionSaveResult.Saved })
            assertEquals(2, repository.observeDrugs().first().size)
            assertEquals(1, repository.observeDrugs().first().count { it.derivedFromId == "d1" })
        }

    @Test
    fun `two repository instances do not create duplicate copy`() =
        runBlocking {
            val source =
                drug(defaultSchemeId = "s1", schemes = listOf(scheme("s1")))
                    .copy(isBuiltIn = true, presets = listOf(preset("p1", "d1")))
            repository.seedBuiltIn(source)
            val second = RoomDrugRepository(db.drugDao())

            val results =
                listOf(
                    async { repository.saveUserEdition("d1", source.copy(nameRu = "A")) },
                    async { second.saveUserEdition("d1", source.copy(nameRu = "B")) },
                ).awaitAll()

            assertEquals(1, results.count { it is EditionSaveResult.Saved })
            assertEquals(1, results.count { it == EditionSaveResult.Conflict })
            assertEquals(1, repository.observeDrugs().first().count { it.derivedFromId == "d1" })
            assertEquals(2, repository.observeDrugs().first().size)
        }

    @Test
    fun `stale revision cannot overwrite newer copy`() =
        runBlocking {
            val source =
                drug(defaultSchemeId = "s1", schemes = listOf(scheme("s1")))
                    .copy(isBuiltIn = true, presets = listOf(preset("p1", "d1")))
            repository.seedBuiltIn(source)
            val copy = (repository.saveUserEdition("d1", source) as EditionSaveResult.Saved).drug

            val first = repository.saveExistingUserEdition(copy.copy(nameRu = "A", revision = 2), 1)
            val stale =
                repository.saveExistingUserEdition(copy.copy(nameRu = "B", revision = 2), 1)

            assertTrue(first is EditionSaveResult.Saved)
            assertEquals(EditionSaveResult.Conflict, stale)
            val stored = repository.getDrug(copy.id)!!
            assertEquals("A", stored.nameRu)
            assertEquals(2, stored.revision)
        }

    @Test
    fun `concurrent updates of one copy have one winner`() =
        runBlocking {
            val source =
                drug(defaultSchemeId = "s1", schemes = listOf(scheme("s1")))
                    .copy(isBuiltIn = true, presets = listOf(preset("p1", "d1")))
            repository.seedBuiltIn(source)
            val copy = (repository.saveUserEdition("d1", source) as EditionSaveResult.Saved).drug

            val results =
                listOf(
                    async { repository.saveExistingUserEdition(copy.copy(nameRu = "A", revision = 2), 1) },
                    async { repository.saveExistingUserEdition(copy.copy(nameRu = "B", revision = 2), 1) },
                ).awaitAll()

            assertEquals(1, results.count { it is EditionSaveResult.Saved })
            assertEquals(1, results.count { it == EditionSaveResult.Conflict })
            assertEquals(2, repository.observeDrugs().first().size)
            assertEquals(2, repository.getDrug(copy.id)!!.revision)
        }

    @Test
    fun `retry after revision conflict does not create duplicate`() =
        runBlocking {
            val source =
                drug(defaultSchemeId = "s1", schemes = listOf(scheme("s1")))
                    .copy(isBuiltIn = true, presets = listOf(preset("p1", "d1")))
            repository.seedBuiltIn(source)
            val copy = (repository.saveUserEdition("d1", source) as EditionSaveResult.Saved).drug
            repository.saveExistingUserEdition(copy.copy(nameRu = "A", revision = 2), 1)
            val stale =
                repository.saveExistingUserEdition(copy.copy(nameRu = "B", revision = 2), 1)
            assertEquals(EditionSaveResult.Conflict, stale)

            val retry = repository.saveExistingUserEdition(copy.copy(nameRu = "B", revision = 3), 2)

            assertTrue(retry is EditionSaveResult.Saved)
            assertEquals("B", repository.getDrug(copy.id)!!.nameRu)
            assertEquals(3, repository.getDrug(copy.id)!!.revision)
            assertEquals(2, repository.observeDrugs().first().size)
        }

    @Test
    fun `preset update for empty scheme drug is allowed`() =
        runBlocking {
            val legacy = drug(defaultSchemeId = null, schemes = emptyList())
            repository.save(legacy)

            repository.save(legacy.copy(presets = listOf(preset("p1", "d1"))))

            assertEquals(
                listOf("p1"),
                repository.getDrug("d1")!!.presets.map { it.id },
            )
        }

    private fun drug(
        defaultSchemeId: String?,
        schemes: List<DoseScheme>,
    ) = Drug(
        id = "d1",
        nameRu = "Тест",
        defaultSchemeId = defaultSchemeId,
        schemes = schemes,
    )

    private fun scheme(
        id: String,
        order: Int = 0,
        drugId: String = "d1",
        doseDecimals: Int? = null,
        rateDecimals: Int? = null,
    ) = DoseScheme(
        id = id,
        drugId = drugId,
        amountUnit = AmountUnit.MCG,
        perKg = false,
        perTime = TimeBase.PER_MINUTE,
        schemeOrder = order,
        doseDecimals = doseDecimals,
        rateDecimals = rateDecimals,
    )

    private fun preset(
        id: String,
        drugId: String,
    ) = ConcentrationPreset(
        id = id,
        drugId = drugId,
        mode = ConcentrationMode.MASS_VOLUME,
        amount = BigDecimal("1"),
        amountUnit = AmountUnit.MG,
        volumeMl = BigDecimal("10"),
    )
}
