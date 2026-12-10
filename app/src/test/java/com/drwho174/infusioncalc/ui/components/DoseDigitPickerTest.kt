package com.drwho174.infusioncalc.ui.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.drwho174.infusioncalc.ui.theme.InfusionCalcTheme
import com.drwho174.infusioncalc.ui.viewmodel.DoseDigitDirection
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.math.BigDecimal

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class DoseDigitPickerTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `shows four pickers with whole and fractional digits`() {
        composeRule.setContent {
            InfusionCalcTheme {
                DoseDigitPicker(value = BigDecimal("12.345"), onChange = { _, _ -> })
            }
        }

        composeRule.onNodeWithTag("dose_digit_0_value", useUnmergedTree = true).assertTextEquals("12")
        composeRule.onNodeWithTag("dose_digit_1_value", useUnmergedTree = true).assertTextEquals("3")
        composeRule.onNodeWithTag("dose_digit_2_value", useUnmergedTree = true).assertTextEquals("4")
        composeRule.onNodeWithTag("dose_digit_3_value", useUnmergedTree = true).assertTextEquals("5")
    }

    @Test
    fun `increase buttons call the matching place`() {
        val calls = mutableListOf<Pair<Int, DoseDigitDirection>>()
        composeRule.setContent {
            InfusionCalcTheme {
                DoseDigitPicker(
                    value = BigDecimal("12.345"),
                    onChange = { place, direction -> calls += place to direction },
                )
            }
        }

        (0..3).forEach { place ->
            composeRule.onNodeWithTag("dose_digit_${place}_increase").performClick()
        }

        assertEquals(
            listOf(
                0 to DoseDigitDirection.INCREASE,
                1 to DoseDigitDirection.INCREASE,
                2 to DoseDigitDirection.INCREASE,
                3 to DoseDigitDirection.INCREASE,
            ),
            calls,
        )
    }

    @Test
    fun `decrease buttons call the matching place`() {
        val calls = mutableListOf<Pair<Int, DoseDigitDirection>>()
        composeRule.setContent {
            InfusionCalcTheme {
                DoseDigitPicker(
                    value = BigDecimal("12.345"),
                    onChange = { place, direction -> calls += place to direction },
                )
            }
        }

        (0..3).forEach { place ->
            composeRule.onNodeWithTag("dose_digit_${place}_decrease").performClick()
        }

        assertEquals(
            listOf(
                0 to DoseDigitDirection.DECREASE,
                1 to DoseDigitDirection.DECREASE,
                2 to DoseDigitDirection.DECREASE,
                3 to DoseDigitDirection.DECREASE,
            ),
            calls,
        )
    }

    @Test
    fun `all buttons are disabled when raw dose is unavailable`() {
        composeRule.setContent {
            InfusionCalcTheme {
                DoseDigitPicker(value = null, onChange = { _, _ -> })
            }
        }

        (0..3).forEach { place ->
            composeRule.onNodeWithTag("dose_digit_${place}_increase").assertIsNotEnabled()
            composeRule.onNodeWithTag("dose_digit_${place}_decrease").assertIsNotEnabled()
            composeRule.onNodeWithTag("dose_digit_${place}_value", useUnmergedTree = true).assertTextEquals("—")
        }
    }

    @Test
    fun `zero dose cannot be decreased below zero`() {
        composeRule.setContent {
            InfusionCalcTheme {
                DoseDigitPicker(value = BigDecimal.ZERO, onChange = { _, _ -> })
            }
        }

        (0..3).forEach { place ->
            composeRule.onNodeWithTag("dose_digit_${place}_increase").assertIsEnabled()
            composeRule.onNodeWithTag("dose_digit_${place}_decrease").assertIsNotEnabled()
        }
    }

    @Test
    fun `picker recomposes after the value changes`() {
        var value by mutableStateOf(BigDecimal("12.999"))
        composeRule.setContent {
            InfusionCalcTheme {
                DoseDigitPicker(value = value, onChange = { _, _ -> })
            }
        }

        composeRule.runOnIdle { value = BigDecimal("13.000") }

        composeRule.onNodeWithTag("dose_digit_0_value", useUnmergedTree = true).assertTextEquals("13")
        composeRule.onNodeWithTag("dose_digit_1_value", useUnmergedTree = true).assertTextEquals("0")
        composeRule.onNodeWithTag("dose_digit_2_value", useUnmergedTree = true).assertTextEquals("0")
        composeRule.onNodeWithTag("dose_digit_3_value", useUnmergedTree = true).assertTextEquals("0")
    }

    @Test
    fun `displays fixed three-decimal digits for boundary values`() {
        var value by mutableStateOf(BigDecimal.ZERO)
        composeRule.setContent {
            InfusionCalcTheme {
                DoseDigitPicker(value = value, onChange = { _, _ -> })
            }
        }

        listOf(
            "0" to listOf("0", "0", "0", "0"),
            "2.5" to listOf("2", "5", "0", "0"),
            "12.345" to listOf("12", "3", "4", "5"),
            "12.999" to listOf("12", "9", "9", "9"),
            "12.9996" to listOf("13", "0", "0", "0"),
            "0.0006" to listOf("0", "0", "0", "1"),
            "999999999999.123" to listOf("999999999999", "1", "2", "3"),
        ).forEach { (input, expected) ->
            composeRule.runOnIdle { value = BigDecimal(input) }
            assertDigits(expected)
        }
    }

    @Test
    fun `decrease is enabled only when raw value covers the place step`() {
        var value by mutableStateOf(BigDecimal.ZERO)
        composeRule.setContent {
            InfusionCalcTheme {
                DoseDigitPicker(value = value, onChange = { _, _ -> })
            }
        }

        listOf(
            "0" to listOf(false, false, false, false),
            "0.0006" to listOf(false, false, false, false),
            "0.001" to listOf(false, false, false, true),
            "0.009" to listOf(false, false, false, true),
            "0.010" to listOf(false, false, true, true),
            "1.0" to listOf(true, true, true, true),
            "0.5" to listOf(false, true, true, true),
        ).forEach { (input, expected) ->
            composeRule.runOnIdle { value = BigDecimal(input) }
            composeRule.waitForIdle()
            expected.forEachIndexed { place, enabled ->
                val node = composeRule.onNodeWithTag("dose_digit_${place}_decrease")
                if (enabled) node.assertIsEnabled() else node.assertIsNotEnabled()
            }
        }
    }

    @Test
    fun `negative raw value is not rendered as a negative dose`() {
        composeRule.setContent {
            InfusionCalcTheme {
                DoseDigitPicker(value = BigDecimal("-1"), onChange = { _, _ -> })
            }
        }

        assertDigits(listOf("—", "—", "—", "—"))
        (0..3).forEach { place ->
            composeRule.onNodeWithTag("dose_digit_${place}_increase").assertIsNotEnabled()
            composeRule.onNodeWithTag("dose_digit_${place}_decrease").assertIsNotEnabled()
        }
    }

    @Test
    fun `all eight buttons have distinct accessible descriptions`() {
        composeRule.setContent {
            InfusionCalcTheme {
                DoseDigitPicker(value = BigDecimal("12.345"), onChange = { _, _ -> })
            }
        }

        listOf("whole", "tenths", "hundredths", "thousandths").forEach { label ->
            composeRule.onNodeWithContentDescription("Increase: $label").assertExists()
            composeRule.onNodeWithContentDescription("Decrease: $label").assertExists()
        }
    }

    private fun assertDigits(expected: List<String>) {
        expected.forEachIndexed { place, digit ->
            composeRule
                .onNodeWithTag("dose_digit_${place}_value", useUnmergedTree = true)
                .assertTextEquals(digit)
        }
    }
}
