package com.drwho174.infusioncalc.ui.screens

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import com.drwho174.infusioncalc.data.seed.CatalogSeed
import com.drwho174.infusioncalc.domain.WeightStore
import com.drwho174.infusioncalc.testutil.FakeDrugRepository
import com.drwho174.infusioncalc.testutil.FakeFolderRepository
import com.drwho174.infusioncalc.ui.components.PickerCellGradient
import com.drwho174.infusioncalc.ui.theme.InfusionCalcTheme
import com.drwho174.infusioncalc.ui.viewmodel.CalculatorViewModel
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.math.BigDecimal

/** Варианты радиального градиента прозрачности на ячейках выбранных цифр пикера. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h740dp-xhdpi", application = android.app.Application::class)
class PickerCellGradientRoborazziTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun selectedCellsHaveAlphaGradient() {
        val drug = CatalogSeed.drugs().first()
        val weight = WeightStore().apply { set(BigDecimal("70")) }
        val viewModel =
            CalculatorViewModel(
                drugId = drug.id,
                repository = FakeDrugRepository(listOf(drug)),
                weightStore = weight,
                folderRepository = FakeFolderRepository(),
            )
        viewModel.onDoseChange("2.5")

        var variant by mutableStateOf(PickerCellGradient.NARROW)
        composeRule.setContent {
            InfusionCalcTheme(darkTheme = true) {
                CalculatorScreen(
                    viewModel = viewModel,
                    onBack = {},
                    onEditDrug = {},
                    cellGradient = variant,
                )
            }
        }
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText(drug.nameEn ?: drug.nameRu).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()
        capture("picker_cell_gradient_narrow.png")

        composeRule.runOnIdle { variant = PickerCellGradient.MEDIUM }
        composeRule.waitForIdle()
        capture("picker_cell_gradient_medium.png")

        composeRule.runOnIdle { variant = PickerCellGradient.WIDE }
        composeRule.waitForIdle()
        capture("picker_cell_gradient_wide.png")
    }

    private fun capture(name: String) {
        composeRule.onRoot().captureRoboImage("src/test/screenshots/$name")
    }
}
