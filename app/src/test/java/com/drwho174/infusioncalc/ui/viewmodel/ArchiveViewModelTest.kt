package com.drwho174.infusioncalc.ui.viewmodel

import com.drwho174.infusioncalc.domain.model.Drug
import com.drwho174.infusioncalc.domain.repository.ArchiveResult
import com.drwho174.infusioncalc.testutil.FakeDrugRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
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
class ArchiveViewModelTest {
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
    fun `initial state is loading`() =
        runTest(dispatcher) {
            val viewModel = ArchiveViewModel(FakeDrugRepository())

            assertTrue(viewModel.state.value is ArchiveUiState.Loading)
        }

    @Test
    fun `loads non-empty archive`() =
        runTest(dispatcher) {
            val archived = Drug(id = "archived", nameRu = "Архивный", archived = true)
            val viewModel = ArchiveViewModel(FakeDrugRepository(listOf(archived)))
            advanceUntilIdle()

            val state = viewModel.state.value
            assertTrue(state is ArchiveUiState.Success)
            assertEquals(listOf("archived"), (state as ArchiveUiState.Success).drugs.map { it.id })
        }

    @Test
    fun `empty archive has empty state`() =
        runTest(dispatcher) {
            val viewModel = ArchiveViewModel(FakeDrugRepository())
            advanceUntilIdle()

            assertTrue(viewModel.state.value is ArchiveUiState.Empty)
        }

    @Test
    fun `flow error has error state`() =
        runTest(dispatcher) {
            val repository = FakeDrugRepository()
            repository.observeArchivedOverride = { flow { throw IllegalStateException("read failed") } }
            val viewModel = ArchiveViewModel(repository)
            advanceUntilIdle()

            assertTrue(viewModel.state.value is ArchiveUiState.Error)
        }

    @Test
    fun `retry resubscribes after error`() =
        runTest(dispatcher) {
            val archived = Drug(id = "archived", nameRu = "Архивный", archived = true)
            var subscriptions = 0
            val repository = FakeDrugRepository()
            repository.observeArchivedOverride = {
                subscriptions += 1
                if (subscriptions == 1) {
                    flow { throw IllegalStateException("first failure") }
                } else {
                    flowOf(listOf(archived))
                }
            }
            val viewModel = ArchiveViewModel(repository)
            advanceUntilIdle()
            assertTrue(viewModel.state.value is ArchiveUiState.Error)

            viewModel.retry()
            advanceUntilIdle()

            assertEquals(2, subscriptions)
            assertEquals(listOf("archived"), (viewModel.state.value as ArchiveUiState.Success).drugs.map { it.id })
        }

    @Test
    fun `cancellation is not reported as loading error`() =
        runTest(dispatcher) {
            val repository = FakeDrugRepository()
            repository.observeArchivedOverride = {
                flow { throw CancellationException("cancelled") }
            }
            val viewModel = ArchiveViewModel(repository)
            advanceUntilIdle()

            assertFalse(viewModel.state.value is ArchiveUiState.Error)
        }

    @Test
    fun `restore success reports restored`() =
        runTest(dispatcher) {
            val archived = archived("a")
            val viewModel = ArchiveViewModel(FakeDrugRepository(listOf(archived)))
            advanceUntilIdle()

            viewModel.restore("a")
            advanceUntilIdle()

            assertEquals(ArchiveRestoreFeedback.Restored, viewModel.feedback.first())
            assertTrue(viewModel.restoringIds.value.isEmpty())
            assertTrue(viewModel.state.value is ArchiveUiState.Empty)
        }

    @Test
    fun `restore already active is neutral`() =
        runTest(dispatcher) {
            val active = Drug(id = "a", nameRu = "Активный")
            val viewModel = ArchiveViewModel(FakeDrugRepository(listOf(active)))
            advanceUntilIdle()

            viewModel.restore("a")
            advanceUntilIdle()

            assertEquals(ArchiveRestoreFeedback.AlreadyActive, viewModel.feedback.first())
        }

    @Test
    fun `restore missing reports not found`() =
        runTest(dispatcher) {
            val viewModel = ArchiveViewModel(FakeDrugRepository())
            advanceUntilIdle()

            viewModel.restore("missing")
            advanceUntilIdle()

            assertEquals(ArchiveRestoreFeedback.NotFound, viewModel.feedback.first())
        }

    @Test
    fun `restore built-in reports built-in`() =
        runTest(dispatcher) {
            val builtIn = Drug(id = "b", nameRu = "Встроенный", isBuiltIn = true)
            val viewModel = ArchiveViewModel(FakeDrugRepository(listOf(builtIn)))
            advanceUntilIdle()

            viewModel.restore("b")
            advanceUntilIdle()

            assertEquals(ArchiveRestoreFeedback.BuiltIn, viewModel.feedback.first())
        }

    @Test
    fun `restore archived result is not success`() =
        runTest(dispatcher) {
            val repository = FakeDrugRepository(listOf(archived("a")))
            repository.restoreOverride = { ArchiveResult.Archived }
            val viewModel = ArchiveViewModel(repository)
            advanceUntilIdle()

            viewModel.restore("a")
            advanceUntilIdle()

            assertEquals(ArchiveRestoreFeedback.Failed, viewModel.feedback.first())
        }

    @Test
    fun `restore already archived result is not success`() =
        runTest(dispatcher) {
            val repository = FakeDrugRepository(listOf(archived("a")))
            repository.restoreOverride = { ArchiveResult.AlreadyArchived }
            val viewModel = ArchiveViewModel(repository)
            advanceUntilIdle()

            viewModel.restore("a")
            advanceUntilIdle()

            assertEquals(ArchiveRestoreFeedback.Failed, viewModel.feedback.first())
        }

    @Test
    fun `restore exception reports failure`() =
        runTest(dispatcher) {
            val repository = FakeDrugRepository(listOf(archived("a")))
            repository.restoreFailure = IllegalStateException("db failure")
            val viewModel = ArchiveViewModel(repository)
            advanceUntilIdle()

            viewModel.restore("a")
            advanceUntilIdle()

            assertEquals(ArchiveRestoreFeedback.Failed, viewModel.feedback.first())
            assertTrue(viewModel.restoringIds.value.isEmpty())
        }

    @Test
    fun `restore cancellation is propagated and not reported as failure`() =
        runTest(dispatcher) {
            val repository = FakeDrugRepository(listOf(archived("a")))
            repository.restoreFailure = CancellationException("cancelled")
            val viewModel = ArchiveViewModel(repository)
            advanceUntilIdle()

            viewModel.restore("a")
            advanceUntilIdle()

            assertNull(withTimeoutOrNull(100) { viewModel.feedback.first() })
            assertTrue(viewModel.restoringIds.value.isEmpty())
        }

    @Test
    fun `same id is restored once while operation is in flight`() =
        runTest(dispatcher) {
            var calls = 0
            val repository = FakeDrugRepository(listOf(archived("a")))
            repository.restoreOverride = {
                calls += 1
                delay(100)
                ArchiveResult.Restored
            }
            val viewModel = ArchiveViewModel(repository)
            advanceUntilIdle()

            viewModel.restore("a")
            viewModel.restore("a")
            assertTrue("a" in viewModel.restoringIds.value)
            advanceUntilIdle()

            assertEquals(1, calls)
            assertEquals(ArchiveRestoreFeedback.Restored, viewModel.feedback.first())
        }

    @Test
    fun `different ids restore in parallel`() =
        runTest(dispatcher) {
            val calls = mutableListOf<String>()
            val repository = FakeDrugRepository(listOf(archived("a"), archived("b")))
            repository.restoreOverride = { id ->
                calls += id
                delay(100)
                ArchiveResult.Restored
            }
            val viewModel = ArchiveViewModel(repository)
            advanceUntilIdle()

            viewModel.restore("a")
            viewModel.restore("b")
            assertEquals(setOf("a", "b"), viewModel.restoringIds.value)
            advanceUntilIdle()

            assertEquals(setOf("a", "b"), calls.toSet())
            assertTrue(viewModel.restoringIds.value.isEmpty())
            assertEquals(ArchiveRestoreFeedback.Restored, viewModel.feedback.first())
            assertNull(withTimeoutOrNull(100) { viewModel.feedback.first() })
        }

    @Test
    fun `concurrent restore calls for one id start one repository operation`() =
        runTest(dispatcher) {
            val calls = AtomicInteger()
            val gate = CompletableDeferred<ArchiveResult>()
            val repository = FakeDrugRepository(listOf(archived("a")))
            repository.restoreOverride = {
                calls.incrementAndGet()
                gate.await()
            }
            val viewModel = ArchiveViewModel(repository)
            advanceUntilIdle()

            withContext(Dispatchers.Default) {
                coroutineScope {
                    repeat(8) {
                        launch { viewModel.restore("a") }
                    }
                }
            }
            advanceUntilIdle()

            assertEquals(1, calls.get())
            assertTrue("a" in viewModel.restoringIds.value)

            gate.complete(ArchiveResult.Restored)
            advanceUntilIdle()

            assertEquals(1, calls.get())
            assertTrue(viewModel.restoringIds.value.isEmpty())
        }

    @Test
    fun `conflated feedback keeps only latest pending result`() =
        runTest(dispatcher) {
            val repository = FakeDrugRepository(listOf(archived("a"), archived("b")))
            repository.restoreOverride = { id ->
                if (id == "a") ArchiveResult.NotFound else ArchiveResult.BuiltIn
            }
            val viewModel = ArchiveViewModel(repository)
            advanceUntilIdle()

            viewModel.restore("a")
            advanceUntilIdle()
            viewModel.restore("b")
            advanceUntilIdle()

            assertEquals(ArchiveRestoreFeedback.BuiltIn, viewModel.feedback.first())
            assertNull(withTimeoutOrNull(100) { viewModel.feedback.first() })
        }

    @Test
    fun `permanent delete success removes archived drug`() =
        runTest(dispatcher) {
            val viewModel = ArchiveViewModel(FakeDrugRepository(listOf(archived("a"))))
            advanceUntilIdle()

            viewModel.deletePermanently("a")
            advanceUntilIdle()

            assertEquals(ArchiveDeleteFeedback.Deleted, viewModel.deleteFeedback.first())
            assertTrue(viewModel.deletingIds.value.isEmpty())
            assertTrue(viewModel.state.value is ArchiveUiState.Empty)
        }

    @Test
    fun `permanent delete of active drug is not archived`() =
        runTest(dispatcher) {
            val viewModel =
                ArchiveViewModel(FakeDrugRepository(listOf(Drug(id = "a", nameRu = "Активный"))))
            advanceUntilIdle()

            viewModel.deletePermanently("a")
            advanceUntilIdle()

            assertEquals(ArchiveDeleteFeedback.NotArchived, viewModel.deleteFeedback.first())
        }

    @Test
    fun `permanent delete missing and built-in are distinct`() =
        runTest(dispatcher) {
            val repository =
                FakeDrugRepository(
                    listOf(Drug(id = "b", nameRu = "Встроенный", isBuiltIn = true)),
                )
            val viewModel = ArchiveViewModel(repository)
            advanceUntilIdle()

            viewModel.deletePermanently("missing")
            advanceUntilIdle()
            assertEquals(ArchiveDeleteFeedback.NotFound, viewModel.deleteFeedback.first())

            viewModel.deletePermanently("b")
            advanceUntilIdle()
            assertEquals(ArchiveDeleteFeedback.BuiltIn, viewModel.deleteFeedback.first())
        }

    @Test
    fun `permanent delete failure is reported and clears in-flight id`() =
        runTest(dispatcher) {
            val repository = FakeDrugRepository(listOf(archived("a")))
            repository.permanentDeleteFailure = IllegalStateException("db failure")
            val viewModel = ArchiveViewModel(repository)
            advanceUntilIdle()

            viewModel.deletePermanently("a")
            advanceUntilIdle()

            assertEquals(ArchiveDeleteFeedback.Failed, viewModel.deleteFeedback.first())
            assertTrue(viewModel.deletingIds.value.isEmpty())
            assertTrue(viewModel.state.value is ArchiveUiState.Success)
        }

    private fun archived(id: String) = Drug(id = id, nameRu = "Архивный $id", archived = true)
}
