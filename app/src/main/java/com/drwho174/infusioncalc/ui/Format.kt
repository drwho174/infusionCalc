package com.drwho174.infusioncalc.ui

import com.drwho174.infusioncalc.engine.AmountUnit
import com.drwho174.infusioncalc.engine.TimeBase
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/** Единая точность отображения вычисляемой дозы. */
const val DOSE_DISPLAY_DECIMALS = 3

/** Язык интерфейса следует системной локали: русский — только для ru. */
fun isEnglishUi(): Boolean = Locale.getDefault().language != "ru"

fun BigDecimal?.display(): String {
    if (this == null) return "—"
    val stripped = this.stripTrailingZeros()
    return if (stripped.scale() < 0) stripped.setScale(0).toPlainString() else stripped.toPlainString()
}

/**
 * Форматирует вычисляемую дозу ровно с [DOSE_DISPLAY_DECIMALS] знаками
 * после разделителя текущей локали. Исходный BigDecimal не изменяется.
 */
fun formatDoseDisplay(
    value: BigDecimal,
    locale: Locale = Locale.getDefault(),
): String {
    val pattern = "0." + "0".repeat(DOSE_DISPLAY_DECIMALS)
    val format =
        DecimalFormat(pattern, DecimalFormatSymbols.getInstance(locale)).apply {
            roundingMode = RoundingMode.HALF_UP
            isGroupingUsed = false
            minimumFractionDigits = DOSE_DISPLAY_DECIMALS
            maximumFractionDigits = DOSE_DISPLAY_DECIMALS
        }
    return format.format(value)
}

/** Оставляет цифры и один десятичный разделитель (запятая → точка). */
fun normalizeDecimalInputOrNull(
    raw: String,
    maxFractionDigits: Int? = null,
): String? {
    if (raw.any { it == '-' || it == '−' || it == '–' }) return null
    return buildNormalizedInput(raw, maxFractionDigits)
}

private fun buildNormalizedInput(
    raw: String,
    maxFractionDigits: Int?,
): String? {
    val sb = StringBuilder()
    var separator = false
    var fractionDigits = 0
    for (ch in raw) {
        when {
            ch.isDigit() -> {
                fractionDigits =
                    appendDigit(sb, ch, separator, fractionDigits, maxFractionDigits) ?: return null
            }
            (ch == '.' || ch == ',') && !separator -> {
                separator = true
                // Разделитель в начале строки (например, ".5") не должен терять
                // десятичную часть: добавляем ведущий ноль.
                if (sb.isEmpty()) sb.append('0')
                sb.append('.')
            }
        }
    }
    return sb.toString()
}

private fun appendDigit(
    sb: StringBuilder,
    digit: Char,
    separator: Boolean,
    fractionDigits: Int,
    maxFractionDigits: Int?,
): Int? {
    if (separator && maxFractionDigits != null && fractionDigits >= maxFractionDigits) return null
    sb.append(digit)
    return if (separator) fractionDigits + 1 else fractionDigits
}

fun amountUnitLabel(
    unit: AmountUnit,
    english: Boolean = isEnglishUi(),
): String =
    if (english) {
        when (unit) {
            AmountUnit.MCG -> "mcg"
            AmountUnit.MG -> "mg"
            AmountUnit.G -> "g"
            AmountUnit.UNIT -> "units"
            AmountUnit.IU -> "IU"
            AmountUnit.MEQ -> "mEq"
        }
    } else {
        when (unit) {
            AmountUnit.MCG -> "мкг"
            AmountUnit.MG -> "мг"
            AmountUnit.G -> "г"
            AmountUnit.UNIT -> "ЕД"
            AmountUnit.IU -> "МЕ"
            AmountUnit.MEQ -> "мэкв"
        }
    }

fun schemeLabel(
    unit: AmountUnit,
    perKg: Boolean,
    perTime: TimeBase,
    english: Boolean = isEnglishUi(),
): String {
    val base = amountUnitLabel(unit, english)
    val perKgPart = if (perKg) (if (english) "/kg" else "/кг") else ""
    val timePart =
        when (perTime) {
            TimeBase.PER_MINUTE -> if (english) "/min" else "/мин"
            TimeBase.PER_HOUR -> if (english) "/h" else "/ч"
        }
    return base + perKgPart + timePart
}

fun com.drwho174.infusioncalc.domain.model.ConcentrationPreset.displayLabel(english: Boolean = isEnglishUi()): String {
    val unit = amountUnit?.let { amountUnitLabel(it, english) } ?: ""
    val ml = if (english) "mL" else "мл"
    return when (mode) {
        com.drwho174.infusioncalc.domain.model.ConcentrationMode.READY ->
            "${amount.display()} $unit/$ml"
        com.drwho174.infusioncalc.domain.model.ConcentrationMode.MASS_VOLUME ->
            "${amount.display()} $unit / ${volumeMl.display()} $ml = ${concentrationIn().display()} $unit/$ml"
        com.drwho174.infusioncalc.domain.model.ConcentrationMode.AMPOULE ->
            "${concentrationIn().display()} $unit/$ml"
    }
}
