package com.drwho174.infusioncalc.data.local

import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class DrugDaoTest {
    private lateinit var db: AppDatabase
    private lateinit var dao: DrugDao

    @Before
    fun setUp() {
        val context = RuntimeEnvironment.getApplication()
        db =
            Room
                .inMemoryDatabaseBuilder<AppDatabase>(context)
                .setDriver(AndroidSQLiteDriver())
                .allowMainThreadQueries()
                .build()
        dao = db.drugDao()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `saveWithDetails stores drug with schemes and presets`() =
        runBlocking {
            dao.saveWithDetails(drug("d1"), schemes("s1"), presets("p1"))

            val loaded = dao.getDrug("d1")
            assertNotNull(loaded)
            assertEquals(listOf("s1"), loaded!!.schemes.map { it.id })
            assertEquals(listOf("p1"), loaded.presets.map { it.id })
        }

    @Test
    fun `saveWithDetails replaces previous schemes and presets`() =
        runBlocking {
            dao.saveWithDetails(drug("d1"), schemes("s1"), presets("p1"))
            dao.saveWithDetails(drug("d1"), schemes("s2"), presets("p2"))

            val loaded = dao.getDrug("d1")
            assertEquals(listOf("s2"), loaded!!.schemes.map { it.id })
            assertEquals(listOf("p2"), loaded.presets.map { it.id })
        }

    @Test
    fun `saveWithDetails round-trips optional scheme fields`() =
        runBlocking {
            val scheme =
                schemes("s1")
                    .single()
                    .copy(
                        titrationStep = "0.005",
                        maxDose = "0.02",
                        maxRate = "120",
                        roundingOverride = 3,
                    )
            dao.saveWithDetails(drug("d1"), listOf(scheme), presets("p1"))

            val loaded = dao.getDrug("d1")!!.schemes.single()
            assertEquals("0.005", loaded.titrationStep)
            assertEquals("0.02", loaded.maxDose)
            assertEquals("120", loaded.maxRate)
            assertEquals(3, loaded.roundingOverride)
        }

    @Test
    fun `saveWithDetails round-trips display precision`() =
        runBlocking {
            val scheme =
                schemes("s1")
                    .single()
                    .copy(
                        doseDecimals = 0,
                        rateDecimals = 6,
                    )
            dao.saveWithDetails(drug("d1"), listOf(scheme), presets("p1"))

            val loaded = dao.getDrug("d1")!!.schemes.single()
            assertEquals(0, loaded.doseDecimals)
            assertEquals(6, loaded.rateDecimals)
        }

    @Test
    fun `saveWithDetails round-trips indication and editedByUser`() =
        runBlocking {
            val scheme =
                schemes("s1")
                    .single()
                    .copy(
                        indication = "Инфузия",
                        editedByUser = true,
                    )
            dao.saveWithDetails(drug("d1"), listOf(scheme), presets("p1"))

            val loaded = dao.getDrug("d1")!!.schemes.single()
            assertEquals("Инфузия", loaded.indication)
            assertEquals(true, loaded.editedByUser)
        }

    @Test
    fun `saveWithDetails rolls back drug when related write fails`() =
        runBlocking {
            dao.saveWithDetails(drug("d1"), schemes("s1"), presets("p1"))

            val failure =
                runCatching {
                    dao.saveWithDetails(
                        drug("d2"),
                        schemes("s2", drugId = "d2"),
                        presets("p2", drugId = "missing"),
                    )
                }

            assertTrue(failure.isFailure)
            assertNull(dao.getDrug("d2"))
            assertNotNull(dao.getDrug("d1"))
            assertEquals(listOf("s1"), dao.getDrug("d1")!!.schemes.map { it.id })
            assertEquals(listOf("p1"), dao.getDrug("d1")!!.presets.map { it.id })
        }

    private fun drug(id: String) =
        DrugEntity(
            id = id,
            nameRu = "Тест",
            nameEn = null,
            drugClass = "OTHER",
            highAlert = false,
            route = "в/в",
            defaultSchemeId = null,
            isBuiltIn = false,
            derivedFromId = null,
            verification = "USER",
            notes = null,
            incompatibilities = null,
            revision = 1,
            catalogVersion = 0,
            updatedAt = 0L,
            archived = false,
        )

    private fun schemes(
        id: String,
        drugId: String = "d1",
    ) = listOf(
        DoseSchemeEntity(
            id = id,
            drugId = drugId,
            amountUnit = "MCG",
            perKg = false,
            perTime = "PER_MINUTE",
            indication = null,
            doseMin = "0.1",
            doseMax = "1",
            titrationStep = null,
            maxDose = null,
            maxRate = null,
            editedByUser = false,
            schemeOrder = 0,
            roundingOverride = null,
        ),
    )

    private fun presets(
        id: String,
        drugId: String = "d1",
    ) = listOf(
        ConcentrationPresetEntity(
            id = id,
            drugId = drugId,
            mode = "MASS_VOLUME",
            amount = "4",
            amountUnit = "MG",
            volumeMl = "1000",
            ampouleConcentration = null,
            ampouleVolumeMl = null,
            isDefault = true,
            label = null,
        ),
    )
}
