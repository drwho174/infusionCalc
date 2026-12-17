package com.drwho174.infusioncalc.ui.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import com.drwho174.infusioncalc.ui.theme.InfusionCalcTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.math.BigDecimal

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
@Suppress("LargeClass")
class DoseDigitPickerTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `shows four wheels with the current whole and fractional values`() {
        composeRule.setContent {
            InfusionCalcTheme {
                DoseDigitPicker(value = BigDecimal("12.345"), onSelect = { _, _ -> })
            }
        }

        assertDigits("12", "3", "4", "5")
        composeRule.onNodeWithText("tenths").assertDoesNotExist()
        composeRule.onNodeWithText("hundredths").assertDoesNotExist()
        composeRule.onNodeWithText("thousandths").assertDoesNotExist()
        composeRule.onNodeWithText("whole").assertDoesNotExist()
    }

    @Test
    fun `whole wheel selects an absolute whole number`() {
        var selectedPlace = -1
        var selectedValue = -1L
        composeRule.setContent {
            InfusionCalcTheme {
                DoseDigitPicker(
                    value = BigDecimal("12.345"),
                    onSelect = { place, value ->
                        selectedPlace = place
                        selectedValue = value
                    },
                )
            }
        }

        composeRule.onNodeWithTag("dose_wheel_0_item_13").performClick()
        composeRule.waitUntil(5_000) { selectedValue == 13L }

        assertEquals(0, selectedPlace)
        assertEquals(13L, selectedValue)
    }

    @Test
    fun `each fractional wheel reports its own place`() {
        val calls = mutableListOf<Pair<Int, Long>>()
        composeRule.setContent {
            InfusionCalcTheme {
                DoseDigitPicker(
                    value = BigDecimal("12.345"),
                    onSelect = { place, value -> calls += place to value },
                )
            }
        }

        // Индекс 1 соответствует значению 9: дробные колёса растут вверх, как целая часть.
        composeRule.onNodeWithTag("dose_wheel_1").performScrollToIndex(1)
        composeRule.waitUntil(5_000) { calls.any { it == 1 to 9L } }
        composeRule.onNodeWithTag("dose_wheel_2").performScrollToIndex(2)
        composeRule.waitUntil(5_000) { calls.any { it == 2 to 8L } }
        composeRule.onNodeWithTag("dose_wheel_3").performScrollToIndex(3)
        composeRule.waitUntil(5_000) { calls.any { it == 3 to 7L } }

        assertEquals(1 to 9L, calls.first { it.first == 1 })
        assertEquals(2 to 8L, calls.first { it.first == 2 })
        assertEquals(3 to 7L, calls.first { it.first == 3 })
    }

    @Test
    fun `external value update moves all four wheels`() {
        var value by mutableStateOf(BigDecimal("12.345"))
        composeRule.setContent {
            InfusionCalcTheme {
                DoseDigitPicker(value = value, onSelect = { _, _ -> })
            }
        }

        composeRule.runOnIdle { value = BigDecimal("13.050") }
        composeRule.waitForIdle()

        assertDigits("13", "0", "5", "0")
    }

    @Test
    fun `zero digits and multiple whole digits are rendered`() {
        var value by mutableStateOf(BigDecimal("2.000"))
        composeRule.setContent {
            InfusionCalcTheme {
                DoseDigitPicker(value = value, onSelect = { _, _ -> })
            }
        }
        assertDigits("2", "0", "0", "0")

        composeRule.runOnIdle { value = BigDecimal("123.456") }
        composeRule.waitForIdle()
        assertDigits("123", "4", "5", "6")
    }

    @Test
    fun `huge whole value is still visible and selectable`() {
        composeRule.setContent {
            InfusionCalcTheme {
                DoseDigitPicker(value = BigDecimal("999999999999.123"), onSelect = { _, _ -> })
            }
        }

        assertDigits("999999999999", "1", "2", "3")
    }

    @Test
    fun `value unavailable renders four dashes without wheels`() {
        composeRule.setContent {
            InfusionCalcTheme {
                DoseDigitPicker(value = null, onSelect = { _, _ -> })
            }
        }

        composeRule.onAllNodesWithText("—").assertCountEquals(4)
        composeRule.onNodeWithTag("dose_wheel_0").assertDoesNotExist()
        composeRule.onNodeWithTag("dose_wheel_1").assertDoesNotExist()
        composeRule.onNodeWithTag("dose_wheel_2").assertDoesNotExist()
        composeRule.onNodeWithTag("dose_wheel_3").assertDoesNotExist()
    }

    @Test
    fun `negative raw value is not rendered as a negative dose`() {
        composeRule.setContent {
            InfusionCalcTheme {
                DoseDigitPicker(value = BigDecimal("-1"), onSelect = { _, _ -> })
            }
        }

        composeRule.onAllNodesWithText("—").assertCountEquals(4)
        composeRule.onNodeWithTag("dose_wheel_0").assertDoesNotExist()
    }

    @Test
    fun `wheels expose accessible purposes and selected values`() {
        composeRule.setContent {
            InfusionCalcTheme {
                DoseDigitPicker(value = BigDecimal("12.345"), onSelect = { _, _ -> })
            }
        }

        listOf("whole", "tenths", "hundredths", "thousandths").forEach { label ->
            composeRule.onNodeWithContentDescription(label).assertExists()
        }
    }

    @Test
    fun `old increment and decrement controls are absent`() {
        composeRule.setContent {
            InfusionCalcTheme {
                DoseDigitPicker(value = BigDecimal("12.345"), onSelect = { _, _ -> })
            }
        }

        (0..3).forEach { place ->
            composeRule.onNodeWithTag("dose_digit_${place}_increase").assertDoesNotExist()
            composeRule.onNodeWithTag("dose_digit_${place}_decrease").assertDoesNotExist()
        }
    }

    @Test
    fun `swipe chooses the centered fractional value`() {
        var value by mutableStateOf(BigDecimal("12.345"))
        var selectedPlace = -1
        var selectedValue = -1L
        composeRule.setContent {
            InfusionCalcTheme {
                DoseDigitPicker(
                    value = value,
                    onSelect = { place, selected ->
                        selectedPlace = place
                        selectedValue = selected
                        value = valueAtPlace(value, place, selected)
                    },
                )
            }
        }

        composeRule.onNodeWithTag("dose_wheel_1").performTouchInput { swipeUp() }
        composeRule.waitUntil(5_000) { selectedPlace == 1 }
        composeRule.waitForIdle()
        assertDigits(value.toPlainString().split('.')[0], selectedValue.toString(), "4", "5")
    }

    @Test
    fun `swipe chooses the centered whole value`() {
        var value by mutableStateOf(BigDecimal("12.345"))
        var selectedPlace = -1
        var selectedValue = -1L
        composeRule.setContent {
            InfusionCalcTheme {
                DoseDigitPicker(
                    value = value,
                    onSelect = { place, selected ->
                        selectedPlace = place
                        selectedValue = selected
                        value = valueAtPlace(value, place, selected)
                    },
                )
            }
        }

        composeRule.onNodeWithTag("dose_wheel_0").performTouchInput { swipeUp() }
        composeRule.waitUntil(5_000) { selectedPlace == 0 }
        composeRule
            .onNodeWithTag("dose_digit_0_value", useUnmergedTree = true)
            .assertTextEquals(selectedValue.toString())
    }

    @Test
    fun `clicking a neighbor centers it without duplicate callback`() {
        var value by mutableStateOf(BigDecimal("12.345"))
        var calls = 0
        composeRule.setContent {
            InfusionCalcTheme {
                DoseDigitPicker(
                    value = value,
                    onSelect = { place, selected ->
                        calls++
                        value = valueAtPlace(value, place, selected)
                    },
                )
            }
        }

        composeRule.onNodeWithTag("dose_wheel_1_item_4").performClick()
        composeRule.waitForIdle()

        assertEquals(1, calls)
        composeRule.onNodeWithTag("dose_digit_1_value", useUnmergedTree = true).assertTextEquals("4")
    }

    @Test
    fun `external update does not emit a callback`() {
        var value by mutableStateOf(BigDecimal("12.345"))
        var calls = 0
        composeRule.setContent {
            InfusionCalcTheme {
                DoseDigitPicker(
                    value = value,
                    onSelect = { _, _ -> calls++ },
                )
            }
        }

        composeRule.runOnIdle { value = BigDecimal("13.050") }
        composeRule.waitForIdle()

        assertEquals(0, calls)
        assertDigits("13", "0", "5", "0")
    }

    @Test
    fun `moving the whole window keeps the selected value`() {
        var value by mutableStateOf(BigDecimal("9999.123"))
        var calls = 0
        composeRule.setContent {
            InfusionCalcTheme {
                DoseDigitPicker(
                    value = value,
                    onSelect = { place, selected ->
                        calls++
                        value = valueAtPlace(value, place, selected)
                    },
                )
            }
        }

        composeRule.runOnIdle { value = BigDecimal("10001.123") }
        composeRule.waitForIdle()
        assertEquals(0, calls)
        composeRule.onNodeWithTag("dose_digit_0_value", useUnmergedTree = true).assertTextEquals("10001")
    }

    @Test
    fun `whole value outside Long range is not coerced to zero`() {
        composeRule.setContent {
            InfusionCalcTheme {
                DoseDigitPicker(
                    value = BigDecimal("999999999999999999999999.123"),
                    onSelect = { _, _ -> },
                )
            }
        }

        composeRule
            .onNodeWithTag("dose_digit_0_value", useUnmergedTree = true)
            .assertTextEquals("999999999999999999999999")
        composeRule.onNodeWithTag("dose_wheel_0").assertDoesNotExist()
    }

    @Test
    fun `moving the whole window back below ten thousand keeps the centered value`() {
        var value by mutableStateOf(BigDecimal("10001.123"))
        var calls = 0
        var lastSelected = -1L
        composeRule.setContent {
            InfusionCalcTheme {
                DoseDigitPicker(
                    value = value,
                    onSelect = { place, selected ->
                        calls++
                        lastSelected = selected
                        value = valueAtPlace(value, place, selected)
                    },
                )
            }
        }

        composeRule.onNodeWithTag("dose_wheel_0").performTouchInput { swipeUp() }
        composeRule.waitUntil(5_000) { calls > 0 }
        composeRule.waitForIdle()

        assertTrue(lastSelected < 10001L)
        composeRule
            .onNodeWithTag("dose_digit_0_value", useUnmergedTree = true)
            .assertTextEquals(lastSelected.toString())
    }

    @Test
    fun `two quick swipes keep the last centered value`() {
        var value by mutableStateOf(BigDecimal("12.345"))
        var calls = 0
        var lastSelected = -1L
        composeRule.setContent {
            InfusionCalcTheme {
                DoseDigitPicker(
                    value = value,
                    onSelect = { place, selected ->
                        calls++
                        lastSelected = selected
                        value = valueAtPlace(value, place, selected)
                    },
                )
            }
        }

        composeRule.onNodeWithTag("dose_wheel_2").performTouchInput { swipeUp() }
        composeRule.onNodeWithTag("dose_wheel_2").performTouchInput { swipeUp() }
        composeRule.waitForIdle()
        composeRule.waitUntil(5_000) { calls > 0 }

        assertTrue(lastSelected >= 0L)
        composeRule
            .onNodeWithTag("dose_digit_2_value", useUnmergedTree = true)
            .assertTextEquals(lastSelected.toString())
    }

    @Test
    fun `selected after swipe is geometrically centered`() {
        var value by mutableStateOf(BigDecimal("12.345"))
        var selectedValue = -1L
        composeRule.setContent {
            InfusionCalcTheme {
                DoseDigitPicker(
                    value = value,
                    onSelect = { place, selected ->
                        selectedValue = selected
                        value = valueAtPlace(value, place, selected)
                    },
                )
            }
        }

        composeRule.onNodeWithTag("dose_wheel_1").performTouchInput { swipeUp() }
        composeRule.waitUntil(5_000) { selectedValue >= 0L }
        composeRule.waitForIdle()

        val viewport = composeRule.onNodeWithTag("dose_wheel_1").fetchSemanticsNode().boundsInRoot
        val selected =
            composeRule
                .onNodeWithTag("dose_wheel_1_selected")
                .fetchSemanticsNode()
                .boundsInRoot
        val viewportCenter = (viewport.top + viewport.bottom) / 2
        val selectedCenter = (selected.top + selected.bottom) / 2
        assertEquals(viewportCenter, selectedCenter, 1f)
        composeRule
            .onNodeWithTag("dose_digit_1_value", useUnmergedTree = true)
            .assertTextEquals(selectedValue.toString())
    }

    @Test
    fun `long boundary values remain displayable`() {
        var value by mutableStateOf(BigDecimal.ZERO)
        composeRule.setContent {
            InfusionCalcTheme {
                DoseDigitPicker(value = value, onSelect = { _, _ -> })
            }
        }

        listOf(
            Long.MAX_VALUE,
            Long.MAX_VALUE - 1,
            Long.MAX_VALUE - 99,
            Long.MAX_VALUE - 100,
            10_000L,
        ).forEach { whole ->
            composeRule.runOnIdle { value = BigDecimal("$whole.123") }
            composeRule.waitForIdle()
            assertDigits(whole.toString(), "1", "2", "3")
        }
    }

    @Test
    fun `upward swipe across ten thousand keeps the window synchronized`() {
        var value by mutableStateOf(BigDecimal("10000.123"))
        var selectedValue = -1L
        composeRule.setContent {
            InfusionCalcTheme {
                DoseDigitPicker(
                    value = value,
                    onSelect = { place, selected ->
                        selectedValue = selected
                        value = valueAtPlace(value, place, selected)
                    },
                )
            }
        }

        composeRule.onNodeWithTag("dose_wheel_0").performTouchInput { swipeDown() }
        composeRule.waitUntil(5_000) { selectedValue > 10000L }
        composeRule.waitForIdle()

        composeRule
            .onNodeWithTag("dose_digit_0_value", useUnmergedTree = true)
            .assertTextEquals(selectedValue.toString())
    }

    @Test
    fun `initial selected value is geometrically centered`() {
        composeRule.setContent {
            InfusionCalcTheme {
                DoseDigitPicker(value = BigDecimal("12.345"), onSelect = { _, _ -> })
            }
        }
        composeRule.waitForIdle()

        (0..3).forEach { place -> assertCentered(place) }
    }

    @Test
    fun `whole wheel displays larger values above smaller values`() {
        composeRule.setContent {
            InfusionCalcTheme {
                DoseDigitPicker(value = BigDecimal("12.345"), onSelect = { _, _ -> })
            }
        }

        val selected =
            composeRule
                .onNodeWithTag("dose_wheel_0_selected")
                .fetchSemanticsNode()
                .boundsInRoot
        val larger =
            composeRule
                .onNodeWithTag("dose_wheel_0_item_13")
                .fetchSemanticsNode()
                .boundsInRoot
        val smaller =
            composeRule
                .onNodeWithTag("dose_wheel_0_item_11")
                .fetchSemanticsNode()
                .boundsInRoot

        assertTrue(larger.top < selected.top)
        assertTrue(smaller.top > selected.top)
    }

    @Test
    fun `fractional wheel displays larger values above smaller values`() {
        composeRule.setContent {
            InfusionCalcTheme {
                DoseDigitPicker(value = BigDecimal("12.345"), onSelect = { _, _ -> })
            }
        }

        val selected =
            composeRule
                .onNodeWithTag("dose_wheel_1_selected")
                .fetchSemanticsNode()
                .boundsInRoot
        val larger =
            composeRule
                .onNodeWithTag("dose_wheel_1_item_4")
                .fetchSemanticsNode()
                .boundsInRoot
        val smaller =
            composeRule
                .onNodeWithTag("dose_wheel_1_item_2")
                .fetchSemanticsNode()
                .boundsInRoot

        assertTrue(larger.top < selected.top)
        assertTrue(smaller.top > selected.top)
    }

    @Test
    fun `short swipe selects a controlled neighboring value`() {
        var value by mutableStateOf(BigDecimal("50.000"))
        var selectedValue = -1L
        composeRule.setContent {
            InfusionCalcTheme {
                DoseDigitPicker(
                    value = value,
                    onSelect = { place, selected ->
                        selectedValue = selected
                        value = valueAtPlace(value, place, selected)
                    },
                )
            }
        }

        composeRule.onNodeWithTag("dose_wheel_0").performTouchInput {
            swipe(
                start = Offset(center.x, center.y - height / 5f),
                end = Offset(center.x, center.y + height / 5f),
                durationMillis = 200,
            )
        }
        composeRule.waitForIdle()

        assertTrue(
            "Expected a controlled neighboring value, got $selectedValue",
            selectedValue in 51L..54L,
        )
    }

    @Test
    fun `fast swipe does not move whole wheel uncontrollably`() {
        var value by mutableStateOf(BigDecimal("50.000"))
        var selectedValue = -1L
        composeRule.setContent {
            InfusionCalcTheme {
                DoseDigitPicker(
                    value = value,
                    onSelect = { place, selected ->
                        selectedValue = selected
                        value = valueAtPlace(value, place, selected)
                    },
                )
            }
        }

        composeRule.onNodeWithTag("dose_wheel_0").performTouchInput { swipeDown(durationMillis = 50) }
        composeRule.waitForIdle()

        assertTrue(
            "Fast swipe moved too far: $selectedValue",
            selectedValue in 50L..58L,
        )
    }

    @Test
    fun `fractional wheel wraps from nine to zero`() {
        var value by mutableStateOf(BigDecimal("12.349"))
        var selectedValue = -1L
        composeRule.setContent {
            InfusionCalcTheme {
                DoseDigitPicker(
                    value = value,
                    onSelect = { place, selected ->
                        selectedValue = selected
                        value = valueAtPlace(value, place, selected)
                    },
                )
            }
        }

        composeRule.onNodeWithTag("dose_wheel_3_item_0").performClick()
        composeRule.waitUntil(5_000) { selectedValue == 0L }

        composeRule.onNodeWithTag("dose_digit_3_value", useUnmergedTree = true).assertTextEquals("0")
    }

    @Test
    fun `external whole and fraction updates stay centered without callback`() {
        var value by mutableStateOf(BigDecimal("12.345"))
        var calls = 0
        composeRule.setContent {
            InfusionCalcTheme {
                DoseDigitPicker(
                    value = value,
                    onSelect = { _, _ -> calls++ },
                )
            }
        }

        composeRule.runOnIdle { value = BigDecimal("13.345") }
        composeRule.waitForIdle()
        assertEquals(0, calls)
        assertCentered(0)

        composeRule.runOnIdle { value = BigDecimal("13.650") }
        composeRule.waitForIdle()
        assertEquals(0, calls)
        assertCentered(2)
    }

    @Test
    fun `clicked neighbor is centered with exactly one callback`() {
        var value by mutableStateOf(BigDecimal("12.345"))
        var calls = 0
        composeRule.setContent {
            InfusionCalcTheme {
                DoseDigitPicker(
                    value = value,
                    onSelect = { place, selected ->
                        calls++
                        value = valueAtPlace(value, place, selected)
                    },
                )
            }
        }

        composeRule.onNodeWithTag("dose_wheel_1_item_4").performClick()
        composeRule.waitForIdle()

        assertEquals(1, calls)
        assertCentered(1)
    }

    @Test
    fun `sliding range transitions remain centered in both directions`() {
        var value by mutableStateOf(BigDecimal("9999.123"))
        var calls = 0
        composeRule.setContent {
            InfusionCalcTheme {
                DoseDigitPicker(
                    value = value,
                    onSelect = { _, _ -> calls++ },
                )
            }
        }

        composeRule.runOnIdle { value = BigDecimal("10001.123") }
        composeRule.waitForIdle()
        assertEquals(0, calls)
        assertCentered(0)

        composeRule.runOnIdle { value = BigDecimal("10000.123") }
        composeRule.waitForIdle()
        assertEquals(0, calls)
        assertCentered(0)
    }

    private fun assertCentered(place: Int) {
        val viewport =
            composeRule
                .onNodeWithTag("dose_wheel_$place")
                .fetchSemanticsNode()
                .boundsInRoot
        val selected =
            composeRule
                .onNodeWithTag("dose_wheel_${place}_selected")
                .fetchSemanticsNode()
                .boundsInRoot
        val viewportCenter = (viewport.top + viewport.bottom) / 2
        val selectedCenter = (selected.top + selected.bottom) / 2
        assertEquals(viewportCenter, selectedCenter, 2f)
    }

    @Test
    fun `swipe reports intermediate selections before settling`() {
        var value by mutableStateOf(BigDecimal("12.345"))
        val selectedValues = mutableListOf<Long>()
        composeRule.setContent {
            InfusionCalcTheme {
                DoseDigitPicker(
                    value = value,
                    onSelect = { place, selected ->
                        selectedValues += selected
                        value = valueAtPlace(value, place, selected)
                    },
                )
            }
        }

        composeRule.onNodeWithTag("dose_wheel_1").performTouchInput { swipeUp() }
        composeRule.waitForIdle()

        assertTrue("Expected intermediate selections, got $selectedValues", selectedValues.distinct().size >= 2)
    }

    private fun valueAtPlace(
        source: BigDecimal,
        place: Int,
        selected: Long,
    ): BigDecimal {
        val parts = source.setScale(3, java.math.RoundingMode.HALF_UP).toPlainString().split('.', limit = 2)
        val fraction = parts[1].padEnd(3, '0').toCharArray()
        return if (place == 0) {
            BigDecimal("$selected.${fraction.concatToString()}")
        } else {
            fraction[place - 1] = ('0'.code + selected.toInt()).toChar()
            BigDecimal("${parts[0]}.${fraction.concatToString()}")
        }
    }

    private fun assertDigits(vararg expected: String) {
        expected.forEachIndexed { place, digit ->
            composeRule
                .onNodeWithTag("dose_digit_${place}_value", useUnmergedTree = true)
                .assertTextEquals(digit)
        }
    }
}
