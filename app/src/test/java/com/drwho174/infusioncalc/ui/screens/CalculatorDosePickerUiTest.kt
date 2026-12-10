package com.drwho174.infusioncalc.ui.screens

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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

        clickPicker(place = 1, increase = true)

        assertEquals(InputSource.RATE, viewModel.state.value.source)
        assertEquals(0, BigDecimal("1.1").compareTo(viewModel.state.value.doseValue))
        composeRule.onNodeWithTag("dose_digit_1_value", useUnmergedTree = true).assertTextEquals("1")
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
    fun `carry updates all displayed digits`() {
        val viewModel = show(dose = "12.999")

        clickPicker(place = 3, increase = true)

        assertEquals(0, BigDecimal("13.000").compareTo(viewModel.state.value.doseValue))
        composeRule.onNodeWithTag("dose_digit_0_value", useUnmergedTree = true).assertTextEquals("13")
        composeRule.onNodeWithTag("dose_digit_1_value", useUnmergedTree = true).assertTextEquals("0")
        composeRule.onNodeWithTag("dose_digit_2_value", useUnmergedTree = true).assertTextEquals("0")
        composeRule.onNodeWithTag("dose_digit_3_value", useUnmergedTree = true).assertTextEquals("0")
    }

    @Test
    fun `zero dose decrement is disabled and stays zero`() {
        val viewModel = show(dose = "0")

        (0..3).forEach { place ->
            composeRule.onNodeWithTag("dose_digit_${place}_decrease").assertIsNotEnabled()
        }
        assertEquals(0, BigDecimal.ZERO.compareTo(viewModel.state.value.doseValue))
    }

    @Test
    fun `picker is disabled when raw dose is unavailable`() {
        show(rate = "15", includePreset = false)

        (0..3).forEach { place ->
            composeRule.onNodeWithTag("dose_digit_${place}_increase").assertIsNotEnabled()
            composeRule.onNodeWithTag("dose_digit_${place}_decrease").assertIsNotEnabled()
        }
    }

    private fun clickPicker(
        place: Int,
        increase: Boolean,
    ) {
        val suffix = if (increase) "increase" else "decrease"
        composeRule
            .onNodeWithTag("dose_digit_${place}_$suffix")
            .performScrollTo()
            .performClick()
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
