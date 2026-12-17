package com.drwho174.infusioncalc.ui.components

import android.content.Context
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import com.drwho174.infusioncalc.ui.theme.InfusionCalcTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.math.BigDecimal

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class DoseDigitPickerHapticTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `rotating whole wheel clicks on every changed value`() {
        assertRotationHaptic("dose_wheel_0")
    }

    @Test
    fun `rotating fractional wheel clicks on every changed value`() {
        assertRotationHaptic("dose_wheel_1")
    }

    @Test
    fun `rotating wheel triggers hardware click vibration`() {
        var value by mutableStateOf(BigDecimal("12.345"))
        val selectedValues = mutableListOf<Long>()
        var localContext: Context? = null
        composeRule.setContent {
            localContext = LocalContext.current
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

        val shadow = Shadows.shadowOf(localContext!!.applicationContext.vibrator())
        shadow.setHasVibrator(true)
        composeRule.onNodeWithTag("dose_wheel_0").performTouchInput { swipeDown() }
        composeRule.waitForIdle()

        assertTrue("Expected selection changes", selectedValues.isNotEmpty())
        assertNotNull(shadow.vibrationAttributesFromLastVibration)
        assertEquals(VibrationEffect.EFFECT_CLICK, shadow.effectId)
    }

    @Test
    fun `external value update does not click`() {
        val shadow = Shadows.shadowOf(vibrator())
        shadow.setHasVibrator(true)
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
        composeRule.waitForIdle()

        composeRule.runOnIdle { value = BigDecimal("12.445") }
        composeRule.waitForIdle()

        assertEquals(0, calls)
        assertNull(shadow.vibrationAttributesFromLastVibration)
    }

    private fun assertRotationHaptic(tag: String) {
        val haptic = RecordingHapticFeedback()
        var value by mutableStateOf(BigDecimal("12.345"))
        val selectedValues = mutableListOf<Long>()
        val vibrator = vibrator()
        Shadows.shadowOf(vibrator).setHasVibrator(false)
        composeRule.setContent {
            CompositionLocalProvider(LocalHapticFeedback provides haptic) {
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
        }

        composeRule.onNodeWithTag(tag).performTouchInput { swipeDown() }
        composeRule.waitForIdle()

        assertTrue("Expected selection changes", selectedValues.isNotEmpty())
        assertEquals(selectedValues.size, haptic.types.size)
        assertTrue(haptic.types.all { it == HapticFeedbackType.KeyboardTap })
    }

    private fun vibrator(): Vibrator = RuntimeEnvironment.getApplication().getSystemService(Vibrator::class.java)

    private fun Context.vibrator(): Vibrator = getSystemService(Vibrator::class.java)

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

    private class RecordingHapticFeedback : HapticFeedback {
        val types = mutableListOf<HapticFeedbackType>()

        override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
            types += hapticFeedbackType
        }
    }
}
