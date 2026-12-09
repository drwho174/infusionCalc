package com.drwho174.infusioncalc.ui.viewmodel

import com.drwho174.infusioncalc.domain.model.Drug
import com.drwho174.infusioncalc.domain.model.Folder
import com.drwho174.infusioncalc.domain.repository.ArchiveResult
import com.drwho174.infusioncalc.testutil.FakeDrugRepository
import com.drwho174.infusioncalc.testutil.FakeFolderRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

@OptIn(ExperimentalCoroutinesApi::class)
class CatalogViewModelTest {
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
    fun `renames and deletes a folder`() =
        runTest(dispatcher) {
            val folderRepository = FakeFolderRepository(listOf(Folder(id = "f1", name = "Old")))
            val viewModel = CatalogViewModel(FakeDrugRepository(), folderRepository)
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()

            viewModel.onRenameFolder("f1", "New")
            advanceUntilIdle()
            assertEquals(
                "New",
                viewModel.state.value.folders
                    .single()
                    .name,
            )

            viewModel.onDeleteFolder("f1")
            advanceUntilIdle()
            assertTrue(
                viewModel.state.value.folders
                    .isEmpty(),
            )
            job.cancel()
        }

    @Test
    fun `filters drugs by folder`() =
        runTest(dispatcher) {
            val repository =
                FakeDrugRepository(
                    listOf(
                        Drug(id = "a", nameRu = "Адреналин", isBuiltIn = true),
                        Drug(id = "b", nameRu = "Допамин", isBuiltIn = true),
                    ),
                )
            val folderRepository = FakeFolderRepository(listOf(Folder(id = "f1", name = "ОРИТ")))
            val viewModel = CatalogViewModel(repository, folderRepository)
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()
            assertEquals(2, viewModel.state.value.filtered.size)

            folderRepository.setDrugFolders("a", setOf("f1"))
            viewModel.onFolderSelected("f1")
            advanceUntilIdle()
            assertEquals(
                listOf("a"),
                viewModel.state.value.filtered
                    .map { it.id },
            )

            viewModel.onFolderSelected(null)
            advanceUntilIdle()
            assertEquals(2, viewModel.state.value.filtered.size)

            job.cancel()
        }

    @Test
    fun `adds drugs to selected folder`() =
        runTest(dispatcher) {
            val repository =
                FakeDrugRepository(
                    listOf(
                        Drug(id = "a", nameRu = "Адреналин", isBuiltIn = true),
                        Drug(id = "b", nameRu = "Допамин", isBuiltIn = true),
                    ),
                )
            val folderRepository = FakeFolderRepository(listOf(Folder(id = "f1", name = "ОРИТ")))
            val viewModel = CatalogViewModel(repository, folderRepository)
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()

            viewModel.onFolderSelected("f1")
            advanceUntilIdle()
            assertTrue(
                viewModel.state.value.filtered
                    .isEmpty(),
            )
            assertEquals(
                listOf("a", "b"),
                viewModel.state.value.availableForFolder
                    .map { it.id },
            )

            viewModel.onAddDrugsToFolder("f1", setOf("a"))
            advanceUntilIdle()
            assertEquals(
                listOf("a"),
                viewModel.state.value.filtered
                    .map { it.id },
            )
            assertEquals(
                listOf("b"),
                viewModel.state.value.availableForFolder
                    .map { it.id },
            )

            job.cancel()
        }

    @Test
    fun `creates folder and selects it`() =
        runTest(dispatcher) {
            val folderRepository = FakeFolderRepository()
            val viewModel = CatalogViewModel(FakeDrugRepository(), folderRepository)
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()

            viewModel.onCreateFolder("ОРИТ")
            advanceUntilIdle()

            val state = viewModel.state.value
            assertEquals(listOf("ОРИТ"), state.folders.map { it.name })
            assertEquals(state.folders.first().id, state.selectedFolderId)

            job.cancel()
        }

    @Test
    fun `search matches russian and english names`() =
        runTest(dispatcher) {
            val repository =
                FakeDrugRepository(
                    listOf(
                        Drug(id = "a", nameRu = "Адреналин", nameEn = "Epinephrine", isBuiltIn = true),
                        Drug(id = "b", nameRu = "Допамин", nameEn = "Dopamine", isBuiltIn = true),
                    ),
                )
            val viewModel = CatalogViewModel(repository, FakeFolderRepository())
            val job = launch { viewModel.state.collect {} }

            viewModel.onQueryChange("epi")
            advanceUntilIdle()
            assertEquals(
                listOf("a"),
                viewModel.state.value.filtered
                    .map { it.id },
            )

            job.cancel()
        }

    @Test
    fun `adds TCI card to selected folder`() =
        runTest(dispatcher) {
            val folderRepository = FakeFolderRepository(listOf(Folder(id = "f1", name = "ОРИТ")))
            val viewModel = CatalogViewModel(FakeDrugRepository(), folderRepository)
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()

            viewModel.onFolderSelected("f1")
            viewModel.onAddTciToFolder("f1")
            advanceUntilIdle()

            assertTrue(viewModel.state.value.tciInSelectedFolder)
            assertFalse(
                viewModel.state.value.filtered
                    .any { it.id == Folder.TCI_ITEM_ID },
            )

            viewModel.onRemoveTciFromFolder("f1")
            advanceUntilIdle()
            assertFalse(viewModel.state.value.tciInSelectedFolder)

            job.cancel()
        }

    @Test
    fun `undo restore returns drug to active catalog`() =
        runTest(dispatcher) {
            val archived = Drug(id = "a", nameRu = "Архивный", archived = true)
            val repository = FakeDrugRepository(listOf(archived))
            val viewModel = CatalogViewModel(repository, FakeFolderRepository())
            val job = launch { viewModel.state.collect {} }
            advanceUntilIdle()

            viewModel.restoreArchived("a")
            advanceUntilIdle()

            assertEquals(ArchiveRestoreFeedback.Restored, viewModel.restoreFeedback.first())
            assertEquals(
                listOf("a"),
                viewModel.state.value.filtered
                    .map { it.id },
            )
            job.cancel()
        }

    @Test
    fun `undo already active is neutral`() =
        runTest(dispatcher) {
            val active = Drug(id = "a", nameRu = "Активный")
            val viewModel = CatalogViewModel(FakeDrugRepository(listOf(active)), FakeFolderRepository())
            advanceUntilIdle()

            viewModel.restoreArchived("a")
            advanceUntilIdle()

            assertEquals(ArchiveRestoreFeedback.AlreadyActive, viewModel.restoreFeedback.first())
        }

    @Test
    fun `undo not found reports error`() =
        runTest(dispatcher) {
            val viewModel = CatalogViewModel(FakeDrugRepository(), FakeFolderRepository())
            advanceUntilIdle()

            viewModel.restoreArchived("missing")
            advanceUntilIdle()

            assertEquals(ArchiveRestoreFeedback.NotFound, viewModel.restoreFeedback.first())
        }

    @Test
    fun `undo exception reports restore failure`() =
        runTest(dispatcher) {
            val repository = FakeDrugRepository(listOf(Drug(id = "a", nameRu = "Архивный", archived = true)))
            repository.restoreFailure = IllegalStateException("db failure")
            val viewModel = CatalogViewModel(repository, FakeFolderRepository())
            advanceUntilIdle()

            viewModel.restoreArchived("a")
            advanceUntilIdle()

            assertEquals(ArchiveRestoreFeedback.Failed, viewModel.restoreFeedback.first())
        }

    @Test
    fun `undo cancellation is propagated and not reported as failure`() =
        runTest(dispatcher) {
            val repository = FakeDrugRepository(listOf(Drug(id = "a", nameRu = "Архивный", archived = true)))
            repository.restoreFailure = CancellationException("cancelled")
            val viewModel = CatalogViewModel(repository, FakeFolderRepository())
            advanceUntilIdle()

            viewModel.restoreArchived("a")
            advanceUntilIdle()

            assertNull(withTimeoutOrNull(100) { viewModel.restoreFeedback.first() })
            assertTrue(viewModel.restoringIds.value.isEmpty())
        }

    @Test
    fun `different ids restore in parallel and release independently`() =
        runTest(dispatcher) {
            val gates =
                mapOf(
                    "a" to CompletableDeferred<ArchiveResult>(),
                    "b" to CompletableDeferred<ArchiveResult>(),
                )
            val repository =
                FakeDrugRepository(
                    listOf(
                        Drug(id = "a", nameRu = "A", archived = true),
                        Drug(id = "b", nameRu = "B", archived = true),
                    ),
                )
            repository.restoreOverride = { id -> gates.getValue(id).await() }
            val viewModel = CatalogViewModel(repository, FakeFolderRepository())
            advanceUntilIdle()

            viewModel.restoreArchived("a")
            viewModel.restoreArchived("b")
            advanceUntilIdle()
            assertEquals(setOf("a", "b"), viewModel.restoringIds.value)

            gates.getValue("a").complete(ArchiveResult.Restored)
            advanceUntilIdle()
            assertEquals(setOf("b"), viewModel.restoringIds.value)

            gates.getValue("b").complete(ArchiveResult.Restored)
            advanceUntilIdle()
            assertTrue(viewModel.restoringIds.value.isEmpty())
        }

    @Test
    fun `repeated undo for one id starts one restore`() =
        runTest(dispatcher) {
            val calls = AtomicInteger()
            val gate = CompletableDeferred<ArchiveResult>()
            val repository = FakeDrugRepository(listOf(Drug(id = "a", nameRu = "Архивный", archived = true)))
            repository.restoreOverride = {
                calls.incrementAndGet()
                gate.await()
            }
            val viewModel = CatalogViewModel(repository, FakeFolderRepository())
            advanceUntilIdle()

            viewModel.restoreArchived("a")
            viewModel.restoreArchived("a")
            advanceUntilIdle()
            assertEquals(1, calls.get())
            assertTrue("a" in viewModel.restoringIds.value)

            gate.complete(ArchiveResult.Restored)
            advanceUntilIdle()

            assertEquals(1, calls.get())
            assertTrue(viewModel.restoringIds.value.isEmpty())
        }
}
