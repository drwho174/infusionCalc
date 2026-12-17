package com.drwho174.infusioncalc.ui.screens

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.drwho174.infusioncalc.data.seed.CatalogSeed
import com.drwho174.infusioncalc.domain.WeightStore
import com.drwho174.infusioncalc.domain.model.Drug
import com.drwho174.infusioncalc.testutil.FakeDrugRepository
import com.drwho174.infusioncalc.testutil.FakeFolderRepository
import com.drwho174.infusioncalc.ui.theme.InfusionCalcTheme
import com.drwho174.infusioncalc.ui.viewmodel.CalculatorViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.math.BigDecimal

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h740dp-xhdpi", application = android.app.Application::class)
class CalculatorRangeWarningUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `above range badge is in the right third at the top of the result card`() {
        val drug = CatalogSeed.drugs().first()
        val viewModel = viewModel(drug, dose = "10")
        show(viewModel, drug)

        composeRule.onNodeWithText("above range").assertExists()
        composeRule.onAllNodesWithText("above range").assertCountEquals(1)

        val card = composeRule.onNodeWithTag("result_card").fetchSemanticsNode().boundsInRoot
        val badge = composeRule.onNodeWithTag("result_range_badge").fetchSemanticsNode().boundsInRoot
        assertTrue(badge.left >= card.left + card.width * 2f / 3f)
        assertTrue(badge.top < card.top + card.height / 3f)
        assertTrue(badge.right <= card.right && badge.bottom <= card.bottom)
    }

    @Test
    fun `above range badge does not shift content below the result card`() {
        val drug = CatalogSeed.drugs().first()
        val viewModel = viewModel(drug, dose = "2")
        show(viewModel, drug)

        val cardBefore = composeRule.onNodeWithTag("result_card").fetchSemanticsNode().boundsInRoot
        val concentrationBefore = composeRule.onNodeWithText("Concentration").fetchSemanticsNode().boundsInRoot
        val doseInputBefore = composeRule.onNodeWithTag("dose_input").fetchSemanticsNode().boundsInRoot

        composeRule.runOnIdle { viewModel.onDoseChange("10") }
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("above range").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()

        val cardAfter = composeRule.onNodeWithTag("result_card").fetchSemanticsNode().boundsInRoot
        val concentrationAfter = composeRule.onNodeWithText("Concentration").fetchSemanticsNode().boundsInRoot
        val doseInputAfter = composeRule.onNodeWithTag("dose_input").fetchSemanticsNode().boundsInRoot

        assertEquals(cardBefore.top, cardAfter.top, 0.5f)
        assertEquals(cardBefore.height, cardAfter.height, 0.5f)
        assertEquals(concentrationBefore.top, concentrationAfter.top, 0.5f)
        assertEquals(doseInputBefore.top, doseInputAfter.top, 0.5f)
    }

    private fun viewModel(
        drug: Drug,
        dose: String,
    ): CalculatorViewModel {
        val weight = WeightStore().apply { set(BigDecimal("70")) }
        return CalculatorViewModel(
            drugId = drug.id,
            repository = FakeDrugRepository(listOf(drug)),
            weightStore = weight,
            folderRepository = FakeFolderRepository(),
        ).also { it.onDoseChange(dose) }
    }

    private fun show(
        viewModel: CalculatorViewModel,
        drug: Drug,
    ) {
        composeRule.setContent {
            InfusionCalcTheme {
                CalculatorScreen(viewModel = viewModel, onBack = {}, onEditDrug = {})
            }
        }
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText(drug.nameEn ?: drug.nameRu).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()
    }
}
