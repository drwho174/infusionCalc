package com.drwho174.infusioncalc.ui.screens

import android.content.res.Configuration
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.drwho174.infusioncalc.R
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.math.BigDecimal
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class CalculatorArchiveUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `archive dialog contains drug name and archive action`() {
        show(drug())

        composeRule.onNodeWithContentDescription("Move to archive").performClick()
        composeRule.onNodeWithText("Move drug to archive?").assertIsDisplayed()
        assertTrue(
            composeRule
                .onAllNodesWithText("Test drug", substring = true)
                .fetchSemanticsNodes()
                .isNotEmpty(),
        )
        composeRule.onNodeWithText("Move to archive").assertIsDisplayed()
    }

    @Test
    fun `cancel does not archive the drug`() {
        val viewModel = show(drug())

        composeRule.onNodeWithContentDescription("Move to archive").performClick()
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.waitForIdle()

        assertFalse(
            viewModel.state.value.drug!!
                .archived,
        )
    }

    @Test
    fun `confirm archives the drug and invokes callback`() {
        var archived = false
        val viewModel = show(drug(), onArchived = { archived = true })

        composeRule.onNodeWithContentDescription("Move to archive").performClick()
        composeRule.onNodeWithText("Move to archive").performClick()
        composeRule.waitUntil(5_000) { archived }

        assertTrue(archived)
        assertTrue(
            viewModel.state.value.drug!!
                .archived,
        )
    }

    @Test
    fun `built-in drug cannot be archived`() {
        val viewModel = show(drug(builtIn = true))

        composeRule.onNodeWithContentDescription("Move to archive").performClick()
        composeRule.waitUntil(5_000) {
            composeRule
                .onAllNodesWithText("Archiving unavailable")
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        composeRule.onNodeWithText("Built-in drugs cannot be archived.").assertIsDisplayed()
        assertFalse(
            viewModel.state.value.drug!!
                .archived,
        )
    }

    @Test
    fun `archive failure is reported as error`() {
        var archived = false
        val repository =
            FakeDrugRepository(listOf(drug())).apply {
                deleteFailure = IllegalStateException("db failure")
            }
        val viewModel =
            CalculatorViewModel(
                drugId = "d1",
                repository = repository,
                weightStore = WeightStore().apply { set(BigDecimal("70")) },
                folderRepository = FakeFolderRepository(),
            )
        setContent(viewModel, onArchived = { archived = true })

        composeRule.onNodeWithContentDescription("Move to archive").performClick()
        composeRule.onNodeWithText("Move to archive").performClick()
        composeRule.waitUntil(5_000) {
            composeRule
                .onAllNodesWithText("Could not move the drug to the archive")
                .fetchSemanticsNodes()
                .isNotEmpty()
        }

        assertFalse(archived)
        assertTrue(viewModel.state.value.deleteFailed)
    }

    @Test
    fun `already archived result is not reported as success`() {
        var archived = false
        val viewModel = show(drug(archived = true), onArchived = { archived = true })

        composeRule.onNodeWithContentDescription("Move to archive").performClick()
        composeRule.onNodeWithText("Move to archive").performClick()
        composeRule.waitUntil(5_000) {
            composeRule
                .onAllNodesWithText("The drug is already archived")
                .fetchSemanticsNodes()
                .isNotEmpty()
        }

        assertFalse(archived)
    }

    @Test
    fun `russian and english archive resources are consistent`() {
        val app = RuntimeEnvironment.getApplication()
        val english =
            app.createConfigurationContext(
                Configuration(app.resources.configuration).apply { setLocale(Locale.ENGLISH) },
            )
        val russian =
            app.createConfigurationContext(
                Configuration(app.resources.configuration).apply {
                    setLocale(Locale.forLanguageTag("ru"))
                },
            )

        assertTrue(english.getString(R.string.delete_drug_title).contains("archive"))
        assertTrue(russian.getString(R.string.delete_drug_title).contains("архив"))
        assertTrue(english.getString(R.string.delete_drug_body, "Test").contains("Test"))
        assertTrue(russian.getString(R.string.delete_drug_body, "Тест").contains("Тест"))
        assertTrue(english.getString(R.string.archive_move).isNotBlank())
        assertEquals("В архив", russian.getString(R.string.archive_move))
        assertTrue(english.getString(R.string.delete_builtin_body).contains("archived"))
        assertTrue(russian.getString(R.string.delete_builtin_body).contains("архив"))
    }

    private fun show(
        drug: Drug,
        onArchived: () -> Unit = {},
    ): CalculatorViewModel {
        val viewModel =
            CalculatorViewModel(
                drugId = drug.id,
                repository = FakeDrugRepository(listOf(drug)),
                weightStore = WeightStore().apply { set(BigDecimal("70")) },
                folderRepository = FakeFolderRepository(),
            )
        setContent(viewModel, onArchived)
        return viewModel
    }

    private fun setContent(
        viewModel: CalculatorViewModel,
        onArchived: () -> Unit,
    ) {
        composeRule.setContent {
            InfusionCalcTheme {
                CalculatorScreen(
                    viewModel = viewModel,
                    onBack = {},
                    onEditDrug = {},
                    onArchived = { onArchived() },
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.waitUntil(5_000) {
            composeRule
                .onAllNodesWithText("Dose")
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
    }

    private fun drug(
        builtIn: Boolean = false,
        archived: Boolean = false,
    ): Drug {
        val scheme =
            DoseScheme(
                id = "s1",
                drugId = "d1",
                amountUnit = AmountUnit.MCG,
                perKg = false,
                perTime = TimeBase.PER_MINUTE,
            )
        return Drug(
            id = "d1",
            nameRu = "Test drug",
            nameEn = "Test drug",
            isBuiltIn = builtIn,
            defaultSchemeId = "s1",
            archived = archived,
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
