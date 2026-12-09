package com.drwho174.infusioncalc.ui.screens

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.drwho174.infusioncalc.domain.WeightStore
import com.drwho174.infusioncalc.ui.theme.InfusionCalcTheme
import com.drwho174.infusioncalc.ui.viewmodel.WeightViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.math.BigDecimal

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class WeightScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `clear weight is confirmed and removes stored weight`() {
        val store = WeightStore().apply { set(BigDecimal("70")) }
        val viewModel = WeightViewModel(store)
        var continued = 0
        show(viewModel) { continued++ }

        composeRule.onNodeWithText("Clear weight").performClick()
        composeRule.onNodeWithText("Clear weight?").assertExists()
        composeRule.onNodeWithText("Clear").performClick()
        composeRule.waitForIdle()

        assertNull(store.weight.value)
        assertEquals("", viewModel.state.value.text)
        assertEquals(1, continued)
    }

    @Test
    fun `cancel keeps stored weight`() {
        val store = WeightStore().apply { set(BigDecimal("70")) }
        val viewModel = WeightViewModel(store)
        var continued = 0
        show(viewModel) { continued++ }

        composeRule.onNodeWithText("Clear weight").performClick()
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.waitForIdle()

        assertEquals(0, BigDecimal("70").compareTo(store.weight.value))
        assertEquals("70", viewModel.state.value.text)
        assertEquals(0, continued)
    }

    private fun show(
        viewModel: WeightViewModel,
        onContinue: () -> Unit,
    ) {
        composeRule.setContent {
            InfusionCalcTheme {
                WeightScreen(viewModel = viewModel, onContinue = onContinue)
            }
        }
        composeRule.waitForIdle()
    }
}
