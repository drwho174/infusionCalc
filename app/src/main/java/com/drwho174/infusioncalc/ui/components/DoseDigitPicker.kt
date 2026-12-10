package com.drwho174.infusioncalc.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.drwho174.infusioncalc.R
import com.drwho174.infusioncalc.ui.DOSE_DISPLAY_DECIMALS
import com.drwho174.infusioncalc.ui.viewmodel.DoseDigitDirection
import java.math.BigDecimal
import java.math.RoundingMode

private data class DoseDigits(
    val whole: String,
    val fractions: List<String>,
)

/**
 * Разрядный редактор дозы: целая часть, десятые, сотые и тысячные.
 *
 * Компонент только отображает округлённое значение и передаёт номер разряда
 * во ViewModel; арифметика и переносы выполняются в [changeDoseAtPlace].
 */
@Composable
fun DoseDigitPicker(
    value: BigDecimal?,
    onChange: (place: Int, direction: DoseDigitDirection) -> Unit,
    modifier: Modifier = Modifier,
) {
    val safeValue = value?.takeIf { it.signum() >= 0 }
    val digits = doseDigits(safeValue)
    Column(modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.dose),
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(bottom = 4.dp),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            DigitColumn(
                place = 0,
                digit = digits.whole,
                labelRes = R.string.dose_whole,
                enabled = safeValue != null,
                canDecrease = canDecrease(safeValue, place = 0),
                onChange = onChange,
                modifier = Modifier.weight(1f),
            )
            digits.fractions.forEachIndexed { index, digit ->
                val place = index + 1
                DigitColumn(
                    place = place,
                    digit = digit,
                    labelRes = fractionLabel(place),
                    enabled = safeValue != null,
                    canDecrease = canDecrease(safeValue, place),
                    onChange = onChange,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
@Suppress("LongParameterList")
private fun DigitColumn(
    place: Int,
    digit: String,
    labelRes: Int,
    enabled: Boolean,
    canDecrease: Boolean,
    onChange: (Int, DoseDigitDirection) -> Unit,
    modifier: Modifier = Modifier,
) {
    val label = stringResource(labelRes)
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = label, style = MaterialTheme.typography.labelSmall)
        IconButton(
            onClick = { onChange(place, DoseDigitDirection.INCREASE) },
            enabled = enabled,
            modifier = Modifier.testTag("dose_digit_${place}_increase"),
        ) {
            Icon(
                imageVector = Icons.Filled.KeyboardArrowUp,
                contentDescription = stringResource(R.string.dose_increase_digit, label),
            )
        }
        Text(
            text = digit,
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.testTag("dose_digit_${place}_value"),
        )
        IconButton(
            onClick = { onChange(place, DoseDigitDirection.DECREASE) },
            enabled = canDecrease,
            modifier = Modifier.testTag("dose_digit_${place}_decrease"),
        ) {
            Icon(
                imageVector = Icons.Filled.KeyboardArrowDown,
                contentDescription = stringResource(R.string.dose_decrease_digit, label),
            )
        }
    }
}

private fun fractionLabel(place: Int): Int =
    when (place) {
        1 -> R.string.dose_tenths
        2 -> R.string.dose_hundredths
        else -> R.string.dose_thousandths
    }

private fun canDecrease(
    value: BigDecimal?,
    place: Int,
): Boolean {
    if (value == null) return false
    return value >= BigDecimal.ONE.movePointLeft(place)
}

private fun doseDigits(value: BigDecimal?): DoseDigits {
    if (value == null) {
        return DoseDigits(whole = "—", fractions = listOf("—", "—", "—"))
    }
    val scaled = value.setScale(DOSE_DISPLAY_DECIMALS, RoundingMode.HALF_UP).toPlainString()
    val parts = scaled.split('.', limit = 2)
    val fraction = parts.getOrNull(1).orEmpty().padEnd(DOSE_DISPLAY_DECIMALS, '0')
    return DoseDigits(
        whole = parts.first(),
        fractions = fraction.take(DOSE_DISPLAY_DECIMALS).map { it.toString() },
    )
}
