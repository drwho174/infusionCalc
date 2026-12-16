package com.drwho174.infusioncalc.data

import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import com.drwho174.infusioncalc.data.local.AppDatabase
import com.drwho174.infusioncalc.data.local.FolderEntity
import com.drwho174.infusioncalc.domain.model.ConcentrationMode
import com.drwho174.infusioncalc.domain.model.ConcentrationPreset
import com.drwho174.infusioncalc.domain.model.DoseScheme
import com.drwho174.infusioncalc.domain.model.Drug
import com.drwho174.infusioncalc.domain.repository.ArchiveResult
import com.drwho174.infusioncalc.domain.repository.EditionSaveResult
import com.drwho174.infusioncalc.domain.repository.PermanentDeleteResult
import com.drwho174.infusioncalc.engine.AmountUnit
import com.drwho174.infusioncalc.engine.TimeBase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
class DrugArchiveTest {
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
    fun `built-in cannot be archived or deleted`() =
        runBlocking {
            val builtIn = builtInDrug()
            repository.seedBuiltIn(builtIn)

            assertEquals(ArchiveResult.BuiltIn, repository.archive(builtIn.id))
            assertEquals(ArchiveResult.BuiltIn, repository.delete(builtIn.id))
            assertEquals(PermanentDeleteResult.BuiltIn, repository.deletePermanently(builtIn.id))
            assertFalse(repository.getDrug(builtIn.id)!!.archived)
            assertEquals(1, repository.observeDrugs().first().size)
        }

    @Test
    fun `permanently deleting archived drug removes details and folder links`() =
        runBlocking {
            val user = userDrug()
            repository.save(user)
            db.folderDao().insertFolder(
                FolderEntity(id = "f1", name = "ОРИТ", nameLower = "орит", createdAt = 1),
            )
            db.folderDao().setDrugFolders(user.id, setOf("f1"))
            repository.archive(user.id)

            assertEquals(PermanentDeleteResult.Deleted, repository.deletePermanently(user.id))

            assertNull(repository.getDrug(user.id))
            assertTrue(repository.getArchivedDrugs().isEmpty())
            assertTrue(repository.getAllDrugsIncludingArchived().isEmpty())
            assertTrue(db.folderDao().folderIds(user.id).isEmpty())
        }

    @Test
    fun `permanent delete requires an archived drug`() =
        runBlocking {
            val user = userDrug()
            repository.save(user)

            assertEquals(PermanentDeleteResult.NotArchived, repository.deletePermanently(user.id))
            assertNotNull(repository.getDrug(user.id))
            assertEquals(PermanentDeleteResult.NotFound, repository.deletePermanently("missing"))
        }

    @Test
    fun `generic save rejects built-in but trusted seed works`() =
        runBlocking {
            val builtIn = builtInDrug()
            repository.seedBuiltIn(builtIn)

            val failure = runCatching { repository.save(builtIn.copy(nameRu = "Changed")) }

            assertTrue(failure.isFailure)
            assertEquals("Встроенный", repository.getDrug(builtIn.id)!!.nameRu)
        }

    @Test
    fun `user drug is archived with schemes presets and folders preserved`() =
        runBlocking {
            val user = userDrug()
            repository.save(user)
            db.folderDao().insertFolder(
                FolderEntity(id = "f1", name = "ОРИТ", nameLower = "орит", createdAt = 1),
            )
            db.folderDao().setDrugFolders(user.id, setOf("f1"))

            assertEquals(ArchiveResult.Archived, repository.archive(user.id))

            val archived = repository.getDrug(user.id)!!
            assertTrue(archived.archived)
            assertEquals(listOf("s1"), archived.schemes.map { it.id })
            assertEquals(listOf("p1"), archived.presets.map { it.id })
            assertEquals(setOf("f1"), db.folderDao().folderIds(user.id).toSet())
            assertTrue(repository.observeDrugs().first().none { it.id == user.id })
            assertEquals(listOf(user.id), repository.getArchivedDrugs().map { it.id })
            assertEquals(listOf(user.id), repository.observeArchivedDrugs().first().map { it.id })
        }

    @Test
    fun `archived drug restores to active catalog`() =
        runBlocking {
            val user = userDrug()
            repository.save(user)
            repository.archive(user.id)

            assertEquals(ArchiveResult.Restored, repository.restore(user.id))

            val restored = repository.getDrug(user.id)!!
            assertFalse(restored.archived)
            assertEquals(listOf(user.id), repository.observeDrugs().first().map { it.id })
            assertTrue(repository.getArchivedDrugs().isEmpty())
        }

    @Test
    fun `repeated archive and restore are predictable`() =
        runBlocking {
            val user = userDrug()
            repository.save(user)

            assertEquals(ArchiveResult.Archived, repository.archive(user.id))
            assertEquals(ArchiveResult.AlreadyArchived, repository.archive(user.id))
            assertEquals(ArchiveResult.Restored, repository.restore(user.id))
            assertEquals(ArchiveResult.AlreadyActive, repository.restore(user.id))
            assertEquals(ArchiveResult.NotFound, repository.archive("missing"))
            assertEquals(ArchiveResult.NotFound, repository.restore("missing"))
        }

    @Test
    fun `archived edition does not create duplicate`() =
        runBlocking {
            val source = builtInDrug()
            repository.seedBuiltIn(source)
            val edition = (repository.saveUserEdition(source.id, source) as EditionSaveResult.Saved).drug
            repository.archive(edition.id)

            val result = repository.saveUserEdition(source.id, source.copy(nameRu = "Другая"))

            assertEquals(EditionSaveResult.ArchivedConflict, result)
            assertEquals(1, repository.getArchivedDrugs().size)
            assertTrue(repository.observeDrugs().first().none { it.derivedFromId == source.id })
            assertEquals(edition.id, repository.getArchivedDrugs().single().id)
        }

    @Test
    fun `archived edition cannot be saved without restore`() =
        runBlocking {
            val source = builtInDrug()
            repository.seedBuiltIn(source)
            val edition = (repository.saveUserEdition(source.id, source) as EditionSaveResult.Saved).drug
            repository.archive(edition.id)

            assertEquals(
                EditionSaveResult.ArchivedConflict,
                repository.saveExistingUserEdition(edition.copy(nameRu = "Changed"), edition.revision),
            )
            assertTrue(runCatching { repository.save(edition.copy(nameRu = "Changed")) }.isFailure)
            assertEquals("Встроенный", repository.getDrug(edition.id)!!.nameRu)

            assertEquals(ArchiveResult.Restored, repository.restore(edition.id))
            assertTrue(
                repository.saveExistingUserEdition(edition.copy(nameRu = "Changed"), edition.revision) is
                    EditionSaveResult.Saved,
            )
        }

    @Test
    fun `archived drug remains available by id`() =
        runBlocking {
            val user = userDrug()
            repository.save(user)
            repository.archive(user.id)

            assertNotNull(repository.getDrug(user.id))
            assertTrue(repository.getDrug(user.id)!!.archived)
        }

    private fun builtInDrug(): Drug =
        Drug(
            id = "builtin",
            nameRu = "Встроенный",
            isBuiltIn = true,
            defaultSchemeId = "s1",
            schemes = listOf(scheme("s1", "builtin")),
            presets = listOf(preset("p1", "builtin")),
        )

    private fun userDrug(): Drug =
        Drug(
            id = "user",
            nameRu = "Пользовательский",
            isBuiltIn = false,
            defaultSchemeId = "s1",
            schemes = listOf(scheme("s1", "user")),
            presets = listOf(preset("p1", "user")),
        )

    private fun scheme(
        id: String,
        drugId: String,
    ) = DoseScheme(
        id = id,
        drugId = drugId,
        amountUnit = AmountUnit.MCG,
        perKg = false,
        perTime = TimeBase.PER_MINUTE,
    )

    private fun preset(
        id: String,
        drugId: String,
    ) = ConcentrationPreset(
        id = id,
        drugId = drugId,
        mode = ConcentrationMode.MASS_VOLUME,
        amount = BigDecimal("4"),
        amountUnit = AmountUnit.MG,
        volumeMl = BigDecimal("1000"),
        isDefault = true,
    )
}
