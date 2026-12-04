package com.drwho174.infusioncalc.ui.viewmodel

import com.drwho174.infusioncalc.domain.model.Folder
import com.drwho174.infusioncalc.testutil.FakeFolderRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/** Порядок папок в настройках. */
@OptIn(ExperimentalCoroutinesApi::class)
class FolderSettingsViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `moves folder up and down`() =
        runTest(dispatcher) {
            val repository =
                FakeFolderRepository(
                    listOf(
                        Folder(id = "f1", name = "A", sortOrder = 0),
                        Folder(id = "f2", name = "B", sortOrder = 1),
                        Folder(id = "f3", name = "C", sortOrder = 2),
                    ),
                )
            val viewModel = FolderSettingsViewModel(repository)
            val job = launch { viewModel.folders.collect {} }
            advanceUntilIdle()

            viewModel.move("f3", -1)
            advanceUntilIdle()
            assertEquals(listOf("A", "C", "B"), viewModel.folders.value.map { it.name })

            viewModel.move("f1", 1)
            advanceUntilIdle()
            assertEquals(listOf("C", "A", "B"), viewModel.folders.value.map { it.name })

            job.cancel()
        }
}
