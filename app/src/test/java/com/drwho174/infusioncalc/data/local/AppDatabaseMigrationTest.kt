package com.drwho174.infusioncalc.data.local

import android.content.Context
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class AppDatabaseMigrationTest {
    private val context = RuntimeEnvironment.getApplication()
    private val databaseName = "migration-4-5.db"

    @Before
    fun setUp() {
        context.deleteDatabase(databaseName)
    }

    @After
    fun tearDown() {
        context.deleteDatabase(databaseName)
    }

    @Test
    fun `migration 4 to 5 adds precision and preserves existing scheme data`() =
        runBlocking {
            createVersion4Database()

            val database =
                Room
                    .databaseBuilder<AppDatabase>(context, databaseName)
                    .setDriver(AndroidSQLiteDriver())
                    .allowMainThreadQueries()
                    .build()
            try {
                val drug = database.drugDao().getDrug("d1")
                assertNotNull(drug)
                val scheme = drug!!.schemes.single()
                assertNull(scheme.doseDecimals)
                assertNull(scheme.rateDecimals)
                assertEquals(3, scheme.roundingOverride)
                assertEquals("0.005", scheme.titrationStep)
                assertEquals("0.02", scheme.maxDose)
                assertEquals("120", scheme.maxRate)
                assertEquals(1, drug.schemes.size)
                assertEquals(1, drug.presets.size)
            } finally {
                database.close()
            }
        }

    @Suppress("LongMethod")
    private fun createVersion4Database() {
        val database = context.openOrCreateDatabase(databaseName, Context.MODE_PRIVATE, null)
        try {
            database.execSQL(
                "CREATE TABLE IF NOT EXISTS drugs (" +
                    "id TEXT NOT NULL, nameRu TEXT NOT NULL, nameEn TEXT, drugClass TEXT NOT NULL, " +
                    "highAlert INTEGER NOT NULL, route TEXT NOT NULL, defaultSchemeId TEXT, " +
                    "isBuiltIn INTEGER NOT NULL, derivedFromId TEXT, verification TEXT NOT NULL, " +
                    "notes TEXT, incompatibilities TEXT, revision INTEGER NOT NULL, " +
                    "catalogVersion INTEGER NOT NULL, updatedAt INTEGER NOT NULL, archived INTEGER NOT NULL, " +
                    "PRIMARY KEY(id))",
            )
            database.execSQL(
                "CREATE TABLE IF NOT EXISTS dose_schemes (" +
                    "id TEXT NOT NULL, drugId TEXT NOT NULL, amountUnit TEXT NOT NULL, perKg INTEGER NOT NULL, " +
                    "perTime TEXT NOT NULL, indication TEXT, doseMin TEXT, doseMax TEXT, " +
                    "titrationStep TEXT, maxDose TEXT, maxRate TEXT, editedByUser INTEGER NOT NULL, " +
                    "schemeOrder INTEGER NOT NULL, roundingOverride INTEGER, PRIMARY KEY(id), " +
                    "FOREIGN KEY(drugId) REFERENCES drugs(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
            )
            database.execSQL(
                "CREATE TABLE IF NOT EXISTS concentration_presets (" +
                    "id TEXT NOT NULL, drugId TEXT NOT NULL, mode TEXT NOT NULL, amount TEXT, " +
                    "amountUnit TEXT, volumeMl TEXT, ampouleConcentration TEXT, ampouleVolumeMl TEXT, " +
                    "isDefault INTEGER NOT NULL, label TEXT, PRIMARY KEY(id), " +
                    "FOREIGN KEY(drugId) REFERENCES drugs(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
            )
            database.execSQL(
                "CREATE TABLE IF NOT EXISTS folders (" +
                    "id TEXT NOT NULL, name TEXT NOT NULL, nameLower TEXT NOT NULL, " +
                    "createdAt INTEGER NOT NULL, sortOrder INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(id))",
            )
            database.execSQL(
                "CREATE TABLE IF NOT EXISTS drug_folders (" +
                    "drugId TEXT NOT NULL, folderId TEXT NOT NULL, PRIMARY KEY(drugId, folderId), " +
                    "FOREIGN KEY(drugId) REFERENCES drugs(id) ON UPDATE NO ACTION ON DELETE CASCADE, " +
                    "FOREIGN KEY(folderId) REFERENCES folders(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
            )
            database.execSQL(
                "CREATE TABLE IF NOT EXISTS folder_special_items (" +
                    "folderId TEXT NOT NULL, itemId TEXT NOT NULL, PRIMARY KEY(folderId, itemId), " +
                    "FOREIGN KEY(folderId) REFERENCES folders(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
            )
            database.execSQL("CREATE INDEX IF NOT EXISTS index_dose_schemes_drugId ON dose_schemes (drugId)")
            database.execSQL(
                "CREATE INDEX IF NOT EXISTS index_concentration_presets_drugId ON concentration_presets (drugId)",
            )
            database.execSQL("CREATE INDEX IF NOT EXISTS index_drug_folders_folderId ON drug_folders (folderId)")
            database.execSQL(
                "CREATE INDEX IF NOT EXISTS index_folder_special_items_folderId ON folder_special_items (folderId)",
            )
            database.execSQL(
                "CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY, identity_hash TEXT)",
            )
            database.execSQL(
                "INSERT OR REPLACE INTO room_master_table (id, identity_hash) " +
                    "VALUES(42, '4aa8e90556a789f0967e20abe920a297')",
            )

            database.execSQL(
                "INSERT INTO drugs (" +
                    "id, nameRu, nameEn, drugClass, highAlert, route, defaultSchemeId, isBuiltIn, " +
                    "derivedFromId, verification, notes, incompatibilities, revision, catalogVersion, " +
                    "updatedAt, archived) VALUES (" +
                    "'d1', 'Тест', NULL, 'OTHER', 0, 'в/в', 's1', 0, NULL, 'USER', NULL, NULL, " +
                    "1, 0, 0, 0)",
            )
            database.execSQL(
                "INSERT INTO dose_schemes (" +
                    "id, drugId, amountUnit, perKg, perTime, indication, doseMin, doseMax, " +
                    "titrationStep, maxDose, maxRate, editedByUser, schemeOrder, roundingOverride) VALUES (" +
                    "'s1', 'd1', 'MCG', 0, 'PER_MINUTE', NULL, '0.1', '1', '0.005', '0.02', '120', 0, 0, 3)",
            )
            database.execSQL(
                "INSERT INTO concentration_presets (" +
                    "id, drugId, mode, amount, amountUnit, volumeMl, ampouleConcentration, " +
                    "ampouleVolumeMl, isDefault, label) VALUES (" +
                    "'p1', 'd1', 'MASS_VOLUME', '4', 'MG', '1000', NULL, NULL, 1, NULL)",
            )
            database.version = 4
        } finally {
            database.close()
        }
    }
}
