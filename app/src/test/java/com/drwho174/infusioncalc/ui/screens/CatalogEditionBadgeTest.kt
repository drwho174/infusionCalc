package com.drwho174.infusioncalc.ui.screens

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import com.drwho174.infusioncalc.domain.WeightStore
import com.drwho174.infusioncalc.domain.model.Drug
import com.drwho174.infusioncalc.domain.model.toUserEdition
import com.drwho174.infusioncalc.testutil.FakeDrugRepository
import com.drwho174.infusioncalc.testutil.FakeFolderRepository
import com.drwho174.infusioncalc.ui.theme.InfusionCalcTheme
import com.drwho174.infusioncalc.ui.viewmodel.CatalogViewModel
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class CatalogEditionBadgeTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `user edition is marked in the catalog`() {
        val original = drug("norepinephrine", "Норадреналин", builtIn = true)
        val copy = original.toUserEdition()
        val viewModel =
            CatalogViewModel(
                FakeDrugRepository(listOf(original, copy)),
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
                )
            }
        }
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Норадреналин").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithText("My edition").assertExists()
        composeRule.onAllNodesWithText("My edition").assertCountEquals(1)
    }

    private fun drug(
        id: String,
        name: String,
        builtIn: Boolean,
    ): Drug =
        Drug(
            id = id,
            nameRu = name,
            isBuiltIn = builtIn,
            defaultSchemeId = null,
            schemes = emptyList(),
            presets = emptyList(),
        )
}
