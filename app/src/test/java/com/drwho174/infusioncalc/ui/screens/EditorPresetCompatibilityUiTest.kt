package com.drwho174.infusioncalc.ui.screens

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.drwho174.infusioncalc.domain.model.ConcentrationMode
import com.drwho174.infusioncalc.domain.model.ConcentrationPreset
import com.drwho174.infusioncalc.domain.model.DoseScheme
import com.drwho174.infusioncalc.domain.model.Drug
import com.drwho174.infusioncalc.engine.AmountUnit
import com.drwho174.infusioncalc.engine.TimeBase
import com.drwho174.infusioncalc.testutil.FakeDrugRepository
import com.drwho174.infusioncalc.ui.theme.InfusionCalcTheme
import com.drwho174.infusioncalc.ui.viewmodel.EditorViewModel
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.math.BigDecimal

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class EditorPresetCompatibilityUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `incompatible preset is marked and save requires confirmation`() {
        var savedId: String? = null
        val viewModel = show { savedId = it }

        viewModel.onUnitChange(AmountUnit.UNIT)
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Incompatible with the scheme units").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule
            .onNodeWithText("The selected preset is not compatible with the scheme units", substring = true)
            .assertExists()

        composeRule.onNodeWithText("Save").performScrollTo().performClick()
        composeRule
            .onNodeWithText("Save incompatible presets?")
            .assertExists()
        composeRule.onNodeWithTag("preset_save_confirm_action").performClick()

        composeRule.waitUntil(5_000) { savedId != null }
        assertNotNull(savedId)
    }

    @Test
    fun `cancel confirmation does not save`() {
        var savedId: String? = null
        val viewModel = show { savedId = it }

        viewModel.onUnitChange(AmountUnit.UNIT)
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Incompatible with the scheme units").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithText("Save").performScrollTo().performClick()
        composeRule.onNodeWithText("Cancel").performClick()

        assertNull(savedId)
    }

    private fun show(onSaved: (String) -> Unit): EditorViewModel {
        val drug = drug()
        val viewModel = EditorViewModel(drug.id, FakeDrugRepository(listOf(drug)))
        composeRule.setContent {
            InfusionCalcTheme {
                EditorScreen(
                    viewModel = viewModel,
                    onBack = {},
                    onSaved = onSaved,
                    onCalculate = {},
                )
            }
        }
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Concentrations").fetchSemanticsNodes().isNotEmpty()
        }
        return viewModel
    }

    private fun drug(): Drug {
        val scheme =
            DoseScheme(
                id = "s1",
                drugId = "d1",
                amountUnit = AmountUnit.MCG,
                perKg = false,
                perTime = TimeBase.PER_MINUTE,
            )
        val preset =
            ConcentrationPreset(
                id = "p1",
                drugId = "d1",
                mode = ConcentrationMode.MASS_VOLUME,
                amount = BigDecimal("4"),
                amountUnit = AmountUnit.MG,
                volumeMl = BigDecimal("1000"),
                isDefault = true,
            )
        return Drug(
            id = "d1",
            nameRu = "Тест",
            defaultSchemeId = "s1",
            schemes = listOf(scheme),
            presets = listOf(preset),
        )
    }
}
