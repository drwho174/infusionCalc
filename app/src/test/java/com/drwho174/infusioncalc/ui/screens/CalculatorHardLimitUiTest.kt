package com.drwho174.infusioncalc.ui.screens

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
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
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.math.BigDecimal

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class CalculatorHardLimitUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `max dose exceeded is shown`() {
        show(drug(maxDose = "5"), dose = "10")

        composeRule
            .onNodeWithText("Not allowed: dose limit exceeded", substring = true)
            .performScrollTo()
            .assertExists()
    }

    @Test
    fun `max rate exceeded is shown`() {
        show(drug(maxRate = "10"), dose = "1")

        composeRule
            .onNodeWithText("Not allowed: infusion rate limit exceeded", substring = true)
            .performScrollTo()
            .assertExists()
    }

    @Test
    fun `both exceeded are shown`() {
        show(drug(maxDose = "5", maxRate = "100"), dose = "10")

        composeRule
            .onNodeWithText("Not allowed: dose limit exceeded", substring = true)
            .performScrollTo()
            .assertExists()
        composeRule
            .onNodeWithText("Not allowed: infusion rate limit exceeded", substring = true)
            .performScrollTo()
            .assertExists()
    }

    @Test
    fun `unavailable dose is shown`() {
        show(drug(maxDose = "0.5", perKg = true), rate = "2.625")

        composeRule
            .onNodeWithText("Cannot verify dose limit", substring = true)
            .performScrollTo()
            .assertExists()
    }

    @Test
    fun `invalid dose limit is shown`() {
        show(drug(maxDose = "0"), dose = "1")

        composeRule
            .onNodeWithText("Dose limit is set incorrectly", substring = true)
            .performScrollTo()
            .assertExists()
    }

    @Test
    fun `not set and within do not show hard limit messages`() {
        show(drug(maxDose = null, maxRate = null), dose = "1")

        composeRule.onAllNodesWithText("Not allowed", substring = true).assertCountEquals(0)
        composeRule.onAllNodesWithText("Cannot verify", substring = true).assertCountEquals(0)
        composeRule.onAllNodesWithText("set incorrectly", substring = true).assertCountEquals(0)
    }

    @Test
    fun `calculated result remains visible when limit is exceeded`() {
        show(drug(maxDose = "5"), dose = "10")

        composeRule.onAllNodesWithText("150", substring = true).assertCountEquals(2)
    }

    @Test
    fun `dose field rejects fifth fractional digit`() {
        show(drug(), dose = "1.2345")

        composeRule.onNodeWithText("1.2345").performTextReplacement("1.23456")
        composeRule.waitForIdle()

        composeRule.onNodeWithText("1.2345").assertExists()
        composeRule.onNodeWithText("1.23456").assertDoesNotExist()
    }

    private fun show(
        drug: Drug,
        dose: String? = null,
        rate: String? = null,
    ) {
        val weight = WeightStore()
        if (!drug.schemes.first().perKg) {
            weight.set(BigDecimal("70"))
        }
        val viewModel =
            CalculatorViewModel(
                drugId = drug.id,
                repository = FakeDrugRepository(listOf(drug)),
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
    }

    private fun drug(
        maxDose: String? = null,
        maxRate: String? = null,
        perKg: Boolean = false,
    ): Drug {
        val scheme =
            DoseScheme(
                id = "s1",
                drugId = "d1",
                amountUnit = AmountUnit.MCG,
                perKg = perKg,
                perTime = TimeBase.PER_MINUTE,
                maxDose = maxDose?.let(::BigDecimal),
                maxRate = maxRate?.let(::BigDecimal),
            )
        return Drug(
            id = "d1",
            nameRu = "Тест",
            defaultSchemeId = "s1",
            schemes = listOf(scheme),
            presets =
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
                ),
        )
    }
}
