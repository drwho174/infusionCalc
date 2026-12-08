package com.drwho174.infusioncalc.data

import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import com.drwho174.infusioncalc.data.local.AppDatabase
import com.drwho174.infusioncalc.domain.model.ConcentrationMode
import com.drwho174.infusioncalc.domain.model.ConcentrationPreset
import com.drwho174.infusioncalc.domain.model.DoseScheme
import com.drwho174.infusioncalc.domain.model.Drug
import com.drwho174.infusioncalc.engine.AmountUnit
import com.drwho174.infusioncalc.engine.TimeBase
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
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
