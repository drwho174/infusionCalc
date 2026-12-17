package com.drwho174.infusioncalc.ui.screens

import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.drwho174.infusioncalc.domain.WeightStore
import com.drwho174.infusioncalc.domain.model.ConcentrationMode
import com.drwho174.infusioncalc.domain.model.ConcentrationPreset
import com.drwho174.infusioncalc.domain.model.DoseScheme
import com.drwho174.infusioncalc.domain.model.Drug
import com.drwho174.infusioncalc.engine.AmountUnit
import com.drwho174.infusioncalc.engine.TimeBase
import com.drwho174.infusioncalc.testutil.FakeDrugRepository
import com.drwho174.infusioncalc.testutil.FakeFolderRepository
import com.drwho174.infusioncalc.ui.theme.InfusionCalcTheme
import com.drwho174.infusioncalc.ui.viewmodel.CalculatorViewModel
import com.drwho174.infusioncalc.ui.viewmodel.InputSource
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.math.BigDecimal

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class CalculatorDosePickerUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `rate picker changes dose and keeps RATE source`() {
        val viewModel = show(rate = "15")

        // Дробные колёса растут вверх: индекс 9 соответствует значению 1.
        selectWheel(place = 1, index = 9)

        assertEquals(InputSource.RATE, viewModel.state.value.source)
        assertEquals(0, BigDecimal("1.1").compareTo(viewModel.state.value.doseValue))
        composeRule.onNodeWithTag("dose_digit_1_value", useUnmergedTree = true).assertTextEquals("1")
    }

    @Test
    fun `initial picker shows zero point zero zero zero`() {
        show()

        (0..3).forEach { place ->
            composeRule
                .onNodeWithTag("dose_digit_${place}_value", useUnmergedTree = true)
                .assertTextEquals("0")
        }
    }

    @Test
    fun `dot keeps subsequent input in fractional part`() {
        val viewModel = show()

        composeRule.onNodeWithTag("dose_input").performTextReplacement("0")
        composeRule.onNodeWithTag("dose_input").performTextInput(".")
        composeRule.onNodeWithTag("dose_input").performTextInput("2")
        composeRule.waitForIdle()

        assertEquals("0.2", viewModel.state.value.displayDose)
        composeRule.onNodeWithTag("dose_digit_0_value", useUnmergedTree = true).assertTextEquals("0")
        composeRule.onNodeWithTag("dose_digit_1_value", useUnmergedTree = true).assertTextEquals("2")
    }

    @Test
    fun `manual dose input switches RATE source to DOSE`() {
        val viewModel = show(rate = "15")

        composeRule.onNodeWithTag("dose_input").performTextReplacement("2.5")
        composeRule.waitForIdle()

        assertEquals(InputSource.DOSE, viewModel.state.value.source)
        assertEquals("2.5", viewModel.state.value.displayDose)
        composeRule.onNodeWithTag("dose_digit_0_value", useUnmergedTree = true).assertTextEquals("2")
        composeRule.onNodeWithTag("dose_digit_1_value", useUnmergedTree = true).assertTextEquals("5")
    }

    @Test
    fun `manual dose input accepts comma as decimal separator`() {
        val viewModel = show(dose = "2.345")

        composeRule.onNodeWithTag("dose_input").performTextReplacement("2,5")
        composeRule.waitForIdle()

        assertEquals("2.5", viewModel.state.value.displayDose)
        assertEquals(0, BigDecimal("2.5").compareTo(viewModel.state.value.doseValue))
        composeRule.onNodeWithTag("dose_digit_1_value", useUnmergedTree = true).assertTextEquals("5")
    }

    @Test
    fun `fourth fractional digit is rejected by manual input`() {
        val viewModel = show(dose = "2.345")

        composeRule.onNodeWithTag("dose_input").performTextReplacement("2.3456")
        composeRule.waitForIdle()

        assertEquals("2.345", viewModel.state.value.displayDose)
        assertEquals(0, BigDecimal("2.345").compareTo(viewModel.state.value.doseValue))
    }

    @Test
    fun `whole wheel selection preserves fractional digits`() {
        val viewModel = show(dose = "12.345")

        composeRule.onNodeWithTag("dose_wheel_0_item_13").performClick()
        composeRule.waitForIdle()

        assertEquals(0, BigDecimal("13.345").compareTo(viewModel.state.value.doseValue))
        composeRule.onNodeWithTag("dose_digit_0_value", useUnmergedTree = true).assertTextEquals("13")
        composeRule.onNodeWithTag("dose_digit_1_value", useUnmergedTree = true).assertTextEquals("3")
        composeRule.onNodeWithTag("dose_digit_2_value", useUnmergedTree = true).assertTextEquals("4")
        composeRule.onNodeWithTag("dose_digit_3_value", useUnmergedTree = true).assertTextEquals("5")
    }

    @Test
    fun `picker is unavailable when raw dose is absent`() {
        show(rate = "15", includePreset = false)

        (0..3).forEach { place ->
            composeRule
                .onNodeWithTag("dose_digit_${place}_value", useUnmergedTree = true)
                .assertTextEquals("—")
        }
        composeRule.onNodeWithTag("dose_wheel_0").assertDoesNotExist()
    }

    private fun selectWheel(
        place: Int,
        index: Int,
    ) {
        composeRule
            .onNodeWithTag("dose_wheel_$place")
            .performScrollTo()
            .performScrollToIndex(index)
        composeRule.waitForIdle()
    }

    private fun show(
        dose: String? = null,
        rate: String? = null,
        includePreset: Boolean = true,
    ): CalculatorViewModel {
        val weight = WeightStore()
        weight.set(BigDecimal("70"))
        val viewModel =
            CalculatorViewModel(
                drugId = "d1",
                repository = FakeDrugRepository(listOf(drug(includePreset))),
                weightStore = weight,
                folderRepository = FakeFolderRepository(),
            )
        dose?.let(viewModel::onDoseChange)
        rate?.let(viewModel::onRateChange)
        composeRule.setContent {
            InfusionCalcTheme {
                CalculatorScreen(viewModel = viewModel, onBack = {}, onEditDrug = {})
            }
        }
        composeRule.waitForIdle()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Dose").fetchSemanticsNodes().isNotEmpty()
        }
        return viewModel
    }

    private fun drug(includePreset: Boolean): Drug {
        val scheme =
            DoseScheme(
                id = "s1",
                drugId = "d1",
                amountUnit = AmountUnit.MCG,
                perKg = false,
                perTime = TimeBase.PER_MINUTE,
            )
        val presets =
            if (includePreset) {
                listOf(
                    ConcentrationPreset(
                        id = "p1",
                        drugId = "d1",
                        mode = ConcentrationMode.MASS_VOLUME,
                        amount = BigDecimal("4"),
                        amountUnit = AmountUnit.MG,
                        volumeMl = BigDecimal("1000"),
                        isDefault = true,
                    ),
                )
            } else {
                emptyList()
            }
        return Drug(
            id = "d1",
            nameRu = "Тест",
            defaultSchemeId = "s1",
            schemes = listOf(scheme),
            presets = presets,
        )
    }
}
