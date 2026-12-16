package com.drwho174.infusioncalc.ui.screens

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.drwho174.infusioncalc.domain.WeightStore
import com.drwho174.infusioncalc.domain.model.Drug
import com.drwho174.infusioncalc.domain.repository.ArchiveResult
import com.drwho174.infusioncalc.testutil.FakeDrugRepository
import com.drwho174.infusioncalc.testutil.FakeFolderRepository
import com.drwho174.infusioncalc.ui.navigation.ArchiveUndoEvent
import com.drwho174.infusioncalc.ui.theme.InfusionCalcTheme
import com.drwho174.infusioncalc.ui.viewmodel.ArchiveViewModel
import com.drwho174.infusioncalc.ui.viewmodel.CatalogViewModel
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class ArchiveScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `empty archive shows empty state`() {
        val viewModel = ArchiveViewModel(FakeDrugRepository())

        composeRule.setContent {
            InfusionCalcTheme {
                ArchiveScreen(viewModel = viewModel, onBack = {})
            }
        }
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Archive is empty").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithText("Archive is empty").assertIsDisplayed()
        composeRule.onNodeWithText("Drugs moved to the archive appear here.").assertIsDisplayed()
    }

    @Test
    fun `archive shows archived drugs and edition badge`() {
        val archived =
            Drug(
                id = "archived",
                nameRu = "Архивный",
                nameEn = "Archived drug",
                derivedFromId = "source",
                archived = true,
            )
        val viewModel = ArchiveViewModel(FakeDrugRepository(listOf(archived)))

        composeRule.setContent {
            InfusionCalcTheme {
                ArchiveScreen(viewModel = viewModel, onBack = {})
            }
        }
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Archived drug").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithText("Archived drug").assertIsDisplayed()
        composeRule.onNodeWithText("My edition").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Back").assertIsDisplayed()
    }

    @Test
    fun `permanent delete requires confirmation and removes the drug`() {
        val archived =
            Drug(
                id = "archived",
                nameRu = "Архивный",
                nameEn = "Archived drug",
                archived = true,
            )
        val viewModel = ArchiveViewModel(FakeDrugRepository(listOf(archived)))

        composeRule.setContent {
            InfusionCalcTheme {
                ArchiveScreen(viewModel = viewModel, onBack = {})
            }
        }
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Archived drug").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithText("Delete permanently").performClick()
        composeRule.onNodeWithText("Delete drug permanently?").assertIsDisplayed()
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.onNodeWithText("Archived drug").assertIsDisplayed()

        composeRule.onNodeWithText("Delete permanently").performClick()
        composeRule.onNodeWithTag("archive_delete_confirm").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Archive is empty").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithText("Archive is empty").assertIsDisplayed()
    }

    @Test
    fun `restore removes drug from archive through flow`() {
        val archived =
            Drug(
                id = "archived",
                nameRu = "Архивный",
                nameEn = "Archived drug",
                archived = true,
            )
        val viewModel = ArchiveViewModel(FakeDrugRepository(listOf(archived)))

        composeRule.setContent {
            InfusionCalcTheme {
                ArchiveScreen(viewModel = viewModel, onBack = {})
            }
        }
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Archived drug").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithText("Restore").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Archive is empty").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithText("Archive is empty").assertIsDisplayed()
    }

    @Test
    fun `restore button is replaced by progress while request is running`() {
        val archived =
            Drug(
                id = "archived",
                nameRu = "Архивный",
                nameEn = "Archived drug",
                archived = true,
            )
        val repository = FakeDrugRepository(listOf(archived))
        val gate = CompletableDeferred<ArchiveResult>()
        repository.restoreOverride = { gate.await() }
        val viewModel = ArchiveViewModel(repository)

        composeRule.setContent {
            InfusionCalcTheme {
                ArchiveScreen(viewModel = viewModel, onBack = {})
            }
        }
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Archived drug").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithText("Restore").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithContentDescription("Restoring…").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithText("Restore").assertDoesNotExist()
        gate.complete(ArchiveResult.AlreadyActive)
    }

    @Test
    fun `restore error is shown in snackbar`() {
        val archived =
            Drug(
                id = "archived",
                nameRu = "Архивный",
                nameEn = "Archived drug",
                archived = true,
            )
        val repository = FakeDrugRepository(listOf(archived))
        repository.restoreFailure = IllegalStateException("db failure")
        val viewModel = ArchiveViewModel(repository)

        composeRule.setContent {
            InfusionCalcTheme {
                ArchiveScreen(viewModel = viewModel, onBack = {})
            }
        }
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Archived drug").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithText("Restore").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Could not restore the drug").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithText("Could not restore the drug").assertIsDisplayed()
        composeRule.onNodeWithText("Archived drug").assertIsDisplayed()
    }

    @Test
    fun `already active result is neutral and not a success message`() {
        val archived =
            Drug(
                id = "archived",
                nameRu = "Архивный",
                nameEn = "Archived drug",
                archived = true,
            )
        val repository = FakeDrugRepository(listOf(archived))
        repository.restoreOverride = { ArchiveResult.AlreadyActive }
        val viewModel = ArchiveViewModel(repository)

        composeRule.setContent {
            InfusionCalcTheme {
                ArchiveScreen(viewModel = viewModel, onBack = {})
            }
        }
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Archived drug").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithText("Restore").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Drug is already active").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithText("Drug is already active").assertIsDisplayed()
        composeRule.onNodeWithText("Drug restored").assertDoesNotExist()
    }

    @Test
    fun `undo snackbar restores the archived drug`() {
        val archived =
            Drug(
                id = "archived",
                nameRu = "Архивный",
                nameEn = "Archived drug",
                archived = true,
            )
        val repository = FakeDrugRepository(listOf(archived))
        val viewModel = CatalogViewModel(repository, FakeFolderRepository(), WeightStore())
        val event = ArchiveUndoEvent(drugId = "archived", drugName = "Archived drug", token = 1)

        composeRule.setContent {
            InfusionCalcTheme {
                CatalogScreen(
                    viewModel = viewModel,
                    onOpenDrug = {},
                    onOpenTci = {},
                    onAddDrug = {},
                    onOpenSettings = {},
                    pendingUndo = event,
                    onUndoConsumed = { true },
                )
            }
        }
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Undo").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithText("Undo").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Archiving undone").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithText("Archived drug").assertIsDisplayed()
    }

    @Test
    fun `undo success is not shown before repository returns`() {
        val archived =
            Drug(
                id = "archived",
                nameRu = "Архивный",
                nameEn = "Archived drug",
                archived = true,
            )
        val gate = CompletableDeferred<ArchiveResult>()
        val repository = FakeDrugRepository(listOf(archived))
        repository.restoreOverride = { gate.await() }
        val viewModel = CatalogViewModel(repository, FakeFolderRepository(), WeightStore())

        composeRule.setContent {
            InfusionCalcTheme {
                CatalogScreen(
                    viewModel = viewModel,
                    onOpenDrug = {},
                    onOpenTci = {},
                    onAddDrug = {},
                    onOpenSettings = {},
                    pendingUndo = ArchiveUndoEvent("archived", "Archived drug", 1),
                    onUndoConsumed = { true },
                )
            }
        }
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Undo").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithText("Undo").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Archiving undone").assertDoesNotExist()

        gate.complete(ArchiveResult.Restored)
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Archiving undone").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun `newer restore result replaces older result`() {
        val first = Drug(id = "a", nameRu = "A", archived = true)
        val second = Drug(id = "b", nameRu = "B", archived = true)
        val firstGate = CompletableDeferred<ArchiveResult>()
        val secondGate = CompletableDeferred<ArchiveResult>()
        val repository = FakeDrugRepository(listOf(first, second))
        repository.restoreOverride = { id ->
            if (id == "a") firstGate.await() else secondGate.await()
        }
        val viewModel = CatalogViewModel(repository, FakeFolderRepository(), WeightStore())

        composeRule.setContent {
            InfusionCalcTheme {
                CatalogScreen(
                    viewModel = viewModel,
                    onOpenDrug = {},
                    onOpenTci = {},
                    onAddDrug = {},
                    onOpenSettings = {},
                    onUndoConsumed = { true },
                )
            }
        }

        viewModel.restoreArchived("a")
        firstGate.complete(ArchiveResult.NotFound)
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Drug not found").fetchSemanticsNodes().isNotEmpty()
        }

        viewModel.restoreArchived("b")
        secondGate.complete(ArchiveResult.AlreadyActive)
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Drug is already active").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithText("Drug not found").assertDoesNotExist()
    }

    @Test
    fun `undo displaced by restore feedback is cleared by its token`() {
        val repository = FakeDrugRepository()
        val viewModel = CatalogViewModel(repository, FakeFolderRepository(), WeightStore())
        var consumedToken: Long? = null

        composeRule.setContent {
            InfusionCalcTheme {
                CatalogScreen(
                    viewModel = viewModel,
                    onOpenDrug = {},
                    onOpenTci = {},
                    onAddDrug = {},
                    onOpenSettings = {},
                    pendingUndo = ArchiveUndoEvent("old", "Old", 42),
                    onUndoConsumed = { token ->
                        consumedToken = token
                        true
                    },
                )
            }
        }

        viewModel.restoreArchived("missing")
        composeRule.waitUntil(5_000) { consumedToken == 42L }

        composeRule.onNodeWithText("Drug archived").assertDoesNotExist()
        composeRule.onNodeWithText("Drug not found").assertIsDisplayed()
    }

    @Test
    fun `new undo event replaces pending event`() {
        val first =
            Drug(
                id = "first",
                nameRu = "Первый",
                nameEn = "First drug",
                archived = true,
            )
        val second =
            Drug(
                id = "second",
                nameRu = "Второй",
                nameEn = "Second drug",
                archived = true,
            )
        val repository = FakeDrugRepository(listOf(first, second))
        val viewModel = CatalogViewModel(repository, FakeFolderRepository(), WeightStore())
        var event by mutableStateOf(ArchiveUndoEvent("first", "First drug", 1))

        composeRule.setContent {
            InfusionCalcTheme {
                CatalogScreen(
                    viewModel = viewModel,
                    onOpenDrug = {},
                    onOpenTci = {},
                    onAddDrug = {},
                    onOpenSettings = {},
                    pendingUndo = event,
                    onUndoConsumed = { true },
                )
            }
        }
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Undo").fetchSemanticsNodes().isNotEmpty()
        }

        event = ArchiveUndoEvent("second", "Second drug", 2)
        composeRule.waitForIdle()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Undo").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Undo").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Archiving undone").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.runOnIdle {
            assertTrue(
                viewModel.state.value.filtered
                    .any { it.id == "second" },
            )
            assertTrue(
                viewModel.state.value.filtered
                    .none { it.id == "first" },
            )
        }
    }

    @Test
    fun `leaving catalog clears pending undo`() {
        var visible by mutableStateOf(true)
        var consumed = false
        val viewModel = CatalogViewModel(FakeDrugRepository(), FakeFolderRepository(), WeightStore())

        composeRule.setContent {
            InfusionCalcTheme {
                if (visible) {
                    CatalogScreen(
                        viewModel = viewModel,
                        onOpenDrug = {},
                        onOpenTci = {},
                        onAddDrug = {},
                        onOpenSettings = {},
                        pendingUndo = ArchiveUndoEvent("a", "A", 1),
                        onUndoConsumed = {
                            consumed = true
                            true
                        },
                    )
                }
            }
        }
        composeRule.runOnIdle { visible = false }
        composeRule.waitForIdle()
        assertTrue(consumed)
    }

    @Test
    fun `rejected undo token does not restore`() {
        val archived =
            Drug(
                id = "archived",
                nameRu = "Архивный",
                nameEn = "Archived drug",
                archived = true,
            )
        val repository = FakeDrugRepository(listOf(archived))
        val viewModel = CatalogViewModel(repository, FakeFolderRepository(), WeightStore())

        composeRule.setContent {
            InfusionCalcTheme {
                CatalogScreen(
                    viewModel = viewModel,
                    onOpenDrug = {},
                    onOpenTci = {},
                    onAddDrug = {},
                    onOpenSettings = {},
                    pendingUndo = ArchiveUndoEvent("archived", "Archived drug", 1),
                    onUndoConsumed = { false },
                )
            }
        }
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Undo").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithText("Undo").performClick()
        composeRule.waitForIdle()

        assertTrue(
            viewModel.state.value.filtered
                .none { it.id == "archived" },
        )
        assertTrue(viewModel.restoringIds.value.isEmpty())
    }

    @Test
    fun `catalog menu opens archive`() {
        var archiveOpened = false
        val viewModel =
            CatalogViewModel(
                FakeDrugRepository(),
                FakeFolderRepository(),
                WeightStore(),
            )

        composeRule.setContent {
            InfusionCalcTheme {
                CatalogScreen(
                    viewModel = viewModel,
                    onOpenDrug = {},
                    onOpenTci = {},
                    onAddDrug = {},
                    onOpenSettings = {},
                    onOpenArchive = { archiveOpened = true },
                )
            }
        }

        composeRule.onNodeWithContentDescription("More actions").performClick()
        composeRule.onNodeWithText("Archive").performClick()

        assertTrue(archiveOpened)
    }
}
