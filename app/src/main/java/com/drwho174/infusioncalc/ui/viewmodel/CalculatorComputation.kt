package com.drwho174.infusioncalc.ui.viewmodel

import com.drwho174.infusioncalc.domain.model.ConcentrationPreset
import com.drwho174.infusioncalc.domain.model.DoseScheme
import com.drwho174.infusioncalc.domain.model.convertAmountUnit
import com.drwho174.infusioncalc.domain.repository.ArchiveResult
import com.drwho174.infusioncalc.engine.AmountUnit
import com.drwho174.infusioncalc.engine.CalcResult
import com.drwho174.infusioncalc.engine.HardLimitCheck
import com.drwho174.infusioncalc.engine.HardLimitChecker
import com.drwho174.infusioncalc.engine.InfusionEngine
import com.drwho174.infusioncalc.ui.display
import java.math.BigDecimal
import com.drwho174.infusioncalc.engine.DoseScheme as EngineDoseScheme

internal data class CalculatorForm(
    val doseText: String = "",
    val rateText: String = "",
    val source: InputSource = InputSource.DOSE,
    val presetId: String? = null,
    val saveError: Boolean = false,
    val presetConflict: Boolean = false,
    val deleteResult: ArchiveResult? = null,
    val deleteFailed: Boolean = false,
)

internal data class ComputedValues(
    val displayDose: String,
    val displayRate: String,
    val displayResult: String?,
    val resultValue: BigDecimal?,
    val resultIsRate: Boolean,
    val doseValue: BigDecimal?,
    val rateValue: BigDecimal?,
    val hardLimits: HardLimitCheck,
)

internal data class RangeFlags(
    val above: Boolean,
    val below: Boolean,
)

internal fun isUnitMismatch(
    preset: ConcentrationPreset?,
    schemeUnit: AmountUnit?,
): Boolean =
    preset?.amountUnit?.let { presetUnit ->
        schemeUnit?.let { convertAmountUnit(BigDecimal.ONE, presetUnit, it) == null }
    } ?: false

internal fun computeValues(
    formState: CalculatorForm,
    scheme: DoseScheme?,
    concentration: BigDecimal?,
    weight: BigDecimal?,
): ComputedValues {
    val raw = computeRawValues(formState, scheme?.toEngine(), concentration, weight)
    val fromDose = formState.source == InputSource.DOSE
    val doseValue = raw.dose
    val rateValue = raw.rate
    val displayDose =
        if (fromDose) {
            formState.doseText
        } else {
            doseValue?.let { formatDoseValue(it, scheme?.doseDecimals) } ?: ""
        }
    val displayRate =
        if (!fromDose) {
            formState.rateText
        } else {
            rateValue?.let { formatRateValue(it, scheme?.rateDecimals) } ?: ""
        }
    val resultRaw = if (fromDose) rateValue else doseValue
    val resultValue =
        resultRaw?.let {
            if (fromDose) {
                InfusionEngine.formatRate(it, scheme?.rateDecimals)
            } else {
                InfusionEngine.formatDoseDisplay(it, scheme?.doseDecimals)
            }
        }
    val displayResult =
        resultRaw?.let {
            if (fromDose) {
                formatRateValue(it, scheme?.rateDecimals)
            } else {
                formatDoseValue(it, scheme?.doseDecimals)
            }
        }
    val hardLimits =
        HardLimitChecker.check(
            actualDose = doseValue?.takeIf { it.signum() > 0 },
            maxDose = scheme?.maxDose,
            actualRate = rateValue?.takeIf { it.signum() > 0 },
            maxRate = scheme?.maxRate,
        )
    return ComputedValues(
        displayDose = displayDose,
        displayRate = displayRate,
        displayResult = displayResult,
        resultValue = resultValue,
        resultIsRate = fromDose && resultRaw != null,
        doseValue = doseValue,
        rateValue = rateValue,
        hardLimits = hardLimits,
    )
}

internal data class RawCalculation(
    val dose: BigDecimal?,
    val rate: BigDecimal?,
)

/**
 * Возвращает оба raw-значения независимо от выбранного направления.
 * Отсутствующее значение остаётся null; формулы InfusionEngine не дублируются.
 */
internal fun computeRawValues(
    formState: CalculatorForm,
    engineScheme: EngineDoseScheme?,
    concentration: BigDecimal?,
    weight: BigDecimal?,
): RawCalculation {
    val fromDose = formState.source == InputSource.DOSE
    val doseInput = if (fromDose) formState.doseText.toBigDecimalOrNull() else null
    val rateInput = if (!fromDose) formState.rateText.toBigDecimalOrNull() else null
    if (engineScheme == null || concentration == null) {
        return RawCalculation(dose = doseInput, rate = rateInput)
    }
    return if (fromDose) {
        val calculatedRate =
            doseInput?.let {
                (InfusionEngine.rate(it, engineScheme, weight, concentration) as? CalcResult.Success)?.value
            }
        RawCalculation(dose = doseInput, rate = calculatedRate)
    } else {
        val calculatedDose =
            rateInput?.let {
                (InfusionEngine.dose(it, engineScheme, weight, concentration) as? CalcResult.Success)?.value
            }
        RawCalculation(dose = calculatedDose, rate = rateInput)
    }
}

/**
 * Отображает вычисленное значение с учётом максимальной точности.
 * Если ненулевое значение после округления стало нулём, возвращает
 * нижнюю границу точности, например `<0.005` при precision = 2.
 */
private fun formatDoseValue(
    value: BigDecimal,
    decimals: Int?,
): String =
    formatComputedValue(value, decimals, fallbackDecimals = 3) { number, maxDecimals ->
        InfusionEngine.formatDoseDisplay(number, maxDecimals)
    }

private fun formatRateValue(
    value: BigDecimal,
    decimals: Int?,
): String =
    formatComputedValue(value, decimals, fallbackDecimals = rateFallbackDecimals(value)) { number, maxDecimals ->
        InfusionEngine.formatRate(number, maxDecimals)
    }

private fun formatComputedValue(
    value: BigDecimal,
    decimals: Int?,
    fallbackDecimals: Int,
    formatter: (BigDecimal, Int?) -> BigDecimal,
): String {
    val effectiveDecimals = decimals ?: fallbackDecimals
    if (value.signum() != 0 && value.abs() < halfStep(effectiveDecimals)) {
        return "<" + halfStep(effectiveDecimals).stripTrailingZeros().toPlainString()
    }
    return formatter(value, decimals).display()
}

private fun halfStep(decimals: Int): BigDecimal = BigDecimal("0.5").movePointLeft(decimals)

private fun rateFallbackDecimals(value: BigDecimal): Int = if (value.abs() < BigDecimal.ONE) 2 else 1

internal fun computeRaw(
    formState: CalculatorForm,
    engineScheme: EngineDoseScheme?,
    concentration: BigDecimal?,
    weight: BigDecimal?,
): Pair<Boolean, BigDecimal>? {
    if (concentration == null || engineScheme == null) return null
    val raw = computeRawValues(formState, engineScheme, concentration, weight)
    return if (formState.source == InputSource.DOSE) {
        raw.rate?.let { true to it }
    } else {
        raw.dose?.let { false to it }
    }
}

internal fun computeRange(
    scheme: DoseScheme?,
    doseValue: BigDecimal?,
): RangeFlags {
    val doseMin = scheme?.doseMin
    val doseMax = scheme?.doseMax
    return RangeFlags(
        above = doseValue != null && doseMax != null && doseValue > doseMax,
        below = doseValue != null && doseMin != null && doseValue < doseMin,
    )
}
