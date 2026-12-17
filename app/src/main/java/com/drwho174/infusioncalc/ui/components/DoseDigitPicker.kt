@file:Suppress("TooManyFunctions")

package com.drwho174.infusioncalc.ui.components

import android.content.Context
import android.graphics.ComposeShader
import android.graphics.LinearGradient
import android.graphics.PorterDuff
import android.graphics.Shader
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.TargetedFlingBehavior
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.drwho174.infusioncalc.R
import com.drwho174.infusioncalc.ui.DOSE_DISPLAY_DECIMALS
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormatSymbols
import kotlin.math.abs
import kotlin.math.roundToInt

private const val WHOLE_WHEEL_RADIUS = 99L
private const val WHOLE_FULL_RANGE_LIMIT = 10_000L
private const val DIGIT_MODULUS = 10
private const val WHEEL_VISIBLE_ITEMS = 5
private const val DOSE_FRACTION_PLACES = 3
private const val WHOLE_WHEEL_WEIGHT = 1.7f
private const val NARROW_CELL_CENTER_ALPHA = 0.50f
private const val MEDIUM_CELL_CENTER_ALPHA = 0.82f
private const val WIDE_CELL_CENTER_ALPHA = 0.95f
private const val CELL_GRADIENT_CENTER_STOP = 0.5f
private const val WHEEL_FLING_SPEED_FACTOR = 0.05f
private const val NEIGHBOR_BASE_ALPHA = 0.58f
private const val NEIGHBOR_MAX_ALPHA_STEP = 0.08f
private const val NEIGHBOR_MIN_ALPHA = 0.28f
private val WHEEL_MAX_FLING_VELOCITY = 500.dp
private const val WHEEL_EDGE_ITEM_COUNT = 2
private const val WHEEL_FADE_START = 0.18f
private const val WHEEL_FADE_END = 0.82f
private const val WHEEL_CLICK_DURATION_MS = 15L

private val rowHeight = 38.dp
private val wheelHeight = rowHeight * WHEEL_VISIBLE_ITEMS

/** Ширина радиального градиента прозрачности на ячейке выбранной цифры. */
enum class PickerCellGradient {
    NARROW,
    MEDIUM,
    WIDE,
}

@Composable
private fun rememberPickerFlingBehavior(listState: LazyListState): FlingBehavior {
    val snapBehavior = rememberSnapFlingBehavior(lazyListState = listState) as TargetedFlingBehavior
    val maxVelocity = with(LocalDensity.current) { WHEEL_MAX_FLING_VELOCITY.toPx() }
    return remember(snapBehavior, maxVelocity) {
        ScaledFlingBehavior(
            delegate = snapBehavior,
            speedFactor = WHEEL_FLING_SPEED_FACTOR,
            maxVelocity = maxVelocity,
        )
    }
}

private class ScaledFlingBehavior(
    private val delegate: TargetedFlingBehavior,
    private val speedFactor: Float,
    private val maxVelocity: Float,
) : TargetedFlingBehavior {
    override suspend fun ScrollScope.performFling(
        initialVelocity: Float,
        snapToItem: (Float) -> Unit,
    ): Float {
        val velocity = initialVelocity.coerceIn(-maxVelocity, maxVelocity) * speedFactor
        return with(delegate) { performFling(velocity, snapToItem) }
    }
}

@Composable
private fun rememberWheelHaptic(): () -> Unit {
    val context = LocalContext.current
    val fallback = LocalHapticFeedback.current
    return remember(context, fallback) {
        val vibrator = clickVibrator(context.applicationContext)
        val click = {
            if (vibrator != null && vibrator.hasVibrator()) {
                vibrateWheelClick(vibrator)
            } else {
                fallback.performHapticFeedback(HapticFeedbackType.KeyboardTap)
            }
        }
        click
    }
}

@Suppress("DEPRECATION")
private fun clickVibrator(context: Context): Vibrator? = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator

private fun vibrateWheelClick(vibrator: Vibrator) {
    when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ->
            vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))

        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O ->
            vibrator.vibrate(
                VibrationEffect.createOneShot(
                    WHEEL_CLICK_DURATION_MS,
                    VibrationEffect.DEFAULT_AMPLITUDE,
                ),
            )

        else -> {
            @Suppress("DEPRECATION")
            vibrator.vibrate(WHEEL_CLICK_DURATION_MS)
        }
    }
}

private data class DoseDigits(
    val whole: String,
    val fractions: List<String>,
)

/**
 * Редактор дозы в виде четырёх вертикальных колёс.
 *
 * Значение всегда отображается с [DOSE_DISPLAY_DECIMALS] знаками после
 * разделителя. Компонент не выполняет арифметику дозы: выбранное целое число
 * или цифра разряда передаются во ViewModel.
 */
@OptIn(ExperimentalFoundationApi::class)
@Suppress("LongMethod")
@Composable
fun DoseDigitPicker(
    value: BigDecimal?,
    onSelect: (place: Int, value: Long) -> Unit,
    modifier: Modifier = Modifier,
    cellGradient: PickerCellGradient = PickerCellGradient.MEDIUM,
) {
    val safeValue = value?.takeIf { it.signum() >= 0 }
    val digits = doseDigits(safeValue)
    val decimalSeparator = remember { DecimalFormatSymbols.getInstance().decimalSeparator.toString() }
    Column(modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.dose),
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(bottom = 4.dp),
        )
        if (safeValue == null) {
            Box(modifier = Modifier.fillMaxWidth()) {
                UnavailableDoseWheels(decimalSeparator)
                WheelSelectionLines(Modifier.matchParentSize())
            }
        } else {
            val wholeValue = digits.whole.toLongOrNull()
            val wholeWindow = wholeValue?.let { remember(it) { wholeWindow(it) } }
            Box(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    if (wholeValue == null || wholeWindow == null) {
                        StaticWholeWheel(
                            whole = digits.whole,
                            label = stringResource(R.string.dose_whole),
                            modifier = Modifier.weight(WHOLE_WHEEL_WEIGHT),
                        )
                    } else {
                        Wheel(
                            values = wholeWindow,
                            selected = wholeValue,
                            onSelect = { onSelect(0, it) },
                            label = stringResource(R.string.dose_whole),
                            place = 0,
                            descending = true,
                            cellGradient = cellGradient,
                            modifier = Modifier.weight(WHOLE_WHEEL_WEIGHT),
                        )
                    }

                    Text(
                        text = decimalSeparator,
                        style = MaterialTheme.typography.headlineMedium,
                        modifier =
                            Modifier
                                .padding(horizontal = 1.dp)
                                .testTag("dose_decimal_separator"),
                    )
                    digits.fractions.forEachIndexed { index, digit ->
                        val place = index + 1
                        CyclicFractionWheel(
                            selected = digit.toLong(),
                            onSelect = { onSelect(place, it) },
                            cellGradient = cellGradient,
                            label =
                                stringResource(
                                    when (place) {
                                        1 -> R.string.dose_tenths
                                        2 -> R.string.dose_hundredths
                                        else -> R.string.dose_thousandths
                                    },
                                ),
                            place = place,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                WheelSelectionLines(Modifier.matchParentSize())
            }
        }
    }
}

/** Две линии вокруг выбранной строки, как у NumberPicker, на всю ширину ряда барабанов. */
@Composable
private fun WheelSelectionLines(modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.outlineVariant
    Canvas(modifier = modifier) {
        val topY = rowHeight.toPx() * WHEEL_EDGE_ITEM_COUNT
        val bottomY = topY + rowHeight.toPx()
        drawLine(
            color = color,
            start = Offset(0f, topY),
            end = Offset(size.width, topY),
            strokeWidth = 1.dp.toPx(),
        )
        drawLine(
            color = color,
            start = Offset(0f, bottomY),
            end = Offset(size.width, bottomY),
            strokeWidth = 1.dp.toPx(),
        )
    }
}

@Composable
private fun UnavailableDoseWheels(decimalSeparator: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        UnavailableWheel("dose_digit_0_value", Modifier.weight(WHOLE_WHEEL_WEIGHT))
        Text(
            text = decimalSeparator,
            style = MaterialTheme.typography.headlineMedium,
            modifier =
                Modifier
                    .padding(horizontal = 1.dp)
                    .testTag("dose_decimal_separator"),
        )
        for (place in 1..DOSE_FRACTION_PLACES) {
            UnavailableWheel(
                tag = "dose_digit_${place}_value",
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun UnavailableWheel(
    tag: String,
    modifier: Modifier,
) {
    Box(
        modifier =
            modifier
                .height(wheelHeight),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "—",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag(tag),
        )
    }
}

@Composable
private fun StaticWholeWheel(
    whole: String,
    label: String,
    modifier: Modifier,
) {
    Box(
        modifier =
            modifier
                .height(wheelHeight)
                .semantics {
                    contentDescription = label
                    stateDescription = whole
                },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = whole,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("dose_digit_0_value"),
        )
    }
}

@Composable
private fun selectedCellBrush(variant: PickerCellGradient): Brush {
    val colors = MaterialTheme.colorScheme
    val centerAlpha =
        when (variant) {
            PickerCellGradient.NARROW -> NARROW_CELL_CENTER_ALPHA
            PickerCellGradient.MEDIUM -> MEDIUM_CELL_CENTER_ALPHA
            PickerCellGradient.WIDE -> WIDE_CELL_CENTER_ALPHA
        }
    return RectFadeBrush(colors.secondaryContainer, centerAlpha)
}

/**
 * Прямоугольный градиент прозрачности: альфа убывает от центра к каждой
 * стороне ячейки. Два линейных градиента перемножаются через DST_IN.
 */
private class RectFadeBrush(
    private val color: Color,
    private val centerAlpha: Float,
) : ShaderBrush() {
    override fun createShader(size: Size): Shader {
        val center = color.copy(alpha = centerAlpha).toArgb()
        val edge = Color.Transparent.toArgb()
        val horizontal =
            LinearGradient(
                0f,
                0f,
                size.width,
                0f,
                intArrayOf(edge, center, edge),
                floatArrayOf(0f, CELL_GRADIENT_CENTER_STOP, 1f),
                Shader.TileMode.CLAMP,
            )
        val vertical =
            LinearGradient(
                0f,
                0f,
                0f,
                size.height,
                intArrayOf(edge, center, edge),
                floatArrayOf(0f, CELL_GRADIENT_CENTER_STOP, 1f),
                Shader.TileMode.CLAMP,
            )
        return ComposeShader(horizontal, vertical, PorterDuff.Mode.DST_IN)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Suppress("LongMethod", "LongParameterList", "CyclomaticComplexMethod")
@Composable
private fun Wheel(
    values: LongRange,
    selected: Long,
    onSelect: (Long) -> Unit,
    label: String,
    place: Int,
    cellGradient: PickerCellGradient,
    descending: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val count = values.count()
    if (count <= 0) return
    val start = values.first
    val selectedIndex =
        if (descending) {
            (values.last - selected).coerceIn(0L, (count - 1).toLong()).toInt()
        } else {
            (selected - start).coerceIn(0L, (count - 1).toLong()).toInt()
        }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = selectedIndex)
    val flingBehavior = rememberPickerFlingBehavior(listState)
    val wheelHaptic = rememberWheelHaptic()
    val density = LocalDensity.current
    val centeredOffset =
        with(density) {
            ((wheelHeight.toPx() - rowHeight.toPx()) / 2 - rowHeight.toPx() * WHEEL_EDGE_ITEM_COUNT)
                .roundToInt()
        }
    var programmaticSync by remember { mutableStateOf(false) }
    var lastNotified by remember { mutableStateOf(selected) }

    LaunchedEffect(selected, start, values.last, descending) {
        // Внешнее значение всегда авторитетно. Программная прокрутка не
        // должна попадать в onSelect; после неё ждём остановки списка.
        lastNotified = selected
        if (!listState.isScrollInProgress) {
            programmaticSync = true
            try {
                if (
                    listState.firstVisibleItemIndex != selectedIndex ||
                    listState.firstVisibleItemScrollOffset != centeredOffset
                ) {
                    listState.scrollToItem(selectedIndex, centeredOffset)
                }
            } finally {
                programmaticSync = false
            }
        }
    }

    LaunchedEffect(listState, start, values.last, descending) {
        snapshotFlow {
            listState.layoutInfo.centerItemIndex()
        }.collect { centerIndex ->
            if (!programmaticSync && centerIndex != null) {
                val value =
                    if (descending) {
                        values.last - centerIndex
                    } else {
                        start + centerIndex
                    }
                if (value != lastNotified) {
                    lastNotified = value
                    wheelHaptic()
                    onSelect(value)
                }
            }
        }
    }

    fun selectValue(value: Long) {
        if (value == lastNotified) return
        lastNotified = value
        onSelect(value)
    }

    Box(
        modifier =
            modifier
                .height(wheelHeight)
                .semantics {
                    contentDescription = label
                    stateDescription = selected.toString()
                },
    ) {
        LazyColumn(
            state = listState,
            flingBehavior = flingBehavior,
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(vertical = rowHeight * WHEEL_EDGE_ITEM_COUNT),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(wheelHeight)
                    .testTag("dose_wheel_$place")
                    .fadingWheelEdges(),
        ) {
            items(count = count) { index ->
                val itemValue = if (descending) values.last - index else start + index
                val isSelected = itemValue == selected
                val selectedBackground =
                    if (isSelected) {
                        selectedCellBrush(cellGradient)
                    } else {
                        SolidColor(Color.Transparent)
                    }
                val itemModifier =
                    Modifier
                        .fillMaxWidth()
                        .height(rowHeight)
                        .clickable { selectValue(itemValue) }
                        .background(selectedBackground)
                        .testTag(
                            if (isSelected) {
                                "dose_wheel_${place}_selected"
                            } else {
                                "dose_wheel_${place}_item_$itemValue"
                            },
                        )
                Box(
                    modifier = itemModifier,
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = itemValue.toString(),
                        style =
                            if (isSelected) {
                                MaterialTheme.typography.headlineSmall
                            } else {
                                MaterialTheme.typography.titleMedium
                            },
                        color =
                            if (isSelected) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                    alpha =
                                        (NEIGHBOR_BASE_ALPHA - abs(index - selectedIndex) * NEIGHBOR_MAX_ALPHA_STEP)
                                            .coerceAtLeast(NEIGHBOR_MIN_ALPHA),
                                )
                            },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier =
                            Modifier.testTag(
                                if (isSelected) {
                                    "dose_digit_${place}_value"
                                } else {
                                    "dose_wheel_${place}_item_$itemValue"
                                },
                            ),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Suppress("LongMethod", "CyclomaticComplexMethod", "LongParameterList")
@Composable
private fun CyclicFractionWheel(
    selected: Long,
    onSelect: (Long) -> Unit,
    label: String,
    place: Int,
    cellGradient: PickerCellGradient,
    modifier: Modifier = Modifier,
) {
    val middle = Int.MAX_VALUE / 2
    val selectedOffset = Math.floorMod(-selected.toInt(), DIGIT_MODULUS)
    val initialIndex = middle - Math.floorMod(middle, DIGIT_MODULUS) + selectedOffset
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialIndex)
    val flingBehavior = rememberPickerFlingBehavior(listState)
    val wheelHaptic = rememberWheelHaptic()
    val density = LocalDensity.current
    val centeredOffset =
        with(density) {
            ((wheelHeight.toPx() - rowHeight.toPx()) / 2 - rowHeight.toPx() * WHEEL_EDGE_ITEM_COUNT)
                .roundToInt()
        }
    var programmaticSync by remember { mutableStateOf(false) }
    var lastNotified by remember { mutableStateOf(selected) }

    LaunchedEffect(selected) {
        lastNotified = selected
        if (!listState.isScrollInProgress) {
            programmaticSync = true
            try {
                val currentIndex = listState.firstVisibleItemIndex
                val currentDigit = Math.floorMod(-currentIndex, DIGIT_MODULUS)
                val forward = Math.floorMod(selected.toInt() - currentDigit, DIGIT_MODULUS)
                val delta = if (forward <= DIGIT_MODULUS / 2) forward else forward - DIGIT_MODULUS
                val targetIndex = (currentIndex - delta).coerceIn(0, Int.MAX_VALUE - 1)
                if (
                    listState.firstVisibleItemIndex != targetIndex ||
                    listState.firstVisibleItemScrollOffset != centeredOffset
                ) {
                    listState.scrollToItem(targetIndex, centeredOffset)
                }
            } finally {
                programmaticSync = false
            }
        }
    }

    LaunchedEffect(listState) {
        snapshotFlow {
            listState.layoutInfo.centerItemIndex()
        }.collect { centerIndex ->
            if (!programmaticSync && centerIndex != null) {
                val value = Math.floorMod(-centerIndex, DIGIT_MODULUS).toLong()
                if (value != lastNotified) {
                    lastNotified = value
                    wheelHaptic()
                    onSelect(value)
                }
            }
        }
    }

    fun selectValue(value: Long) {
        if (value == lastNotified) return
        lastNotified = value
        onSelect(value)
    }

    Box(
        modifier =
            modifier
                .height(wheelHeight)
                .semantics {
                    contentDescription = label
                    stateDescription = selected.toString()
                },
    ) {
        LazyColumn(
            state = listState,
            flingBehavior = flingBehavior,
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(vertical = rowHeight * WHEEL_EDGE_ITEM_COUNT),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(wheelHeight)
                    .testTag("dose_wheel_$place")
                    .fadingWheelEdges(),
        ) {
            items(count = Int.MAX_VALUE) { index ->
                val itemValue = Math.floorMod(-index, DIGIT_MODULUS).toLong()
                val isSelected = itemValue == selected
                val selectedBackground =
                    if (isSelected) {
                        selectedCellBrush(cellGradient)
                    } else {
                        SolidColor(Color.Transparent)
                    }
                val itemModifier =
                    Modifier
                        .fillMaxWidth()
                        .height(rowHeight)
                        .clickable { selectValue(itemValue) }
                        .background(selectedBackground)
                        .testTag(
                            if (isSelected) {
                                "dose_wheel_${place}_selected"
                            } else {
                                "dose_wheel_${place}_item_$itemValue"
                            },
                        )
                Box(
                    modifier = itemModifier,
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = itemValue.toString(),
                        style =
                            if (isSelected) {
                                MaterialTheme.typography.headlineSmall
                            } else {
                                MaterialTheme.typography.titleMedium
                            },
                        color =
                            if (isSelected) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                    alpha =
                                        (
                                            NEIGHBOR_BASE_ALPHA -
                                                minOf(
                                                    abs(itemValue - selected).toInt(),
                                                    DIGIT_MODULUS - abs(itemValue - selected).toInt(),
                                                ) * NEIGHBOR_MAX_ALPHA_STEP
                                        ).coerceAtLeast(NEIGHBOR_MIN_ALPHA),
                                )
                            },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier =
                            if (isSelected) {
                                Modifier.testTag("dose_digit_${place}_value")
                            } else {
                                Modifier
                            },
                    )
                }
            }
        }
    }
}

private fun LazyListLayoutInfo.centerItemIndex(): Int? {
    if (visibleItemsInfo.isEmpty()) return null
    val viewportCenter = (viewportStartOffset + viewportEndOffset) / 2
    return visibleItemsInfo
        .minByOrNull { item ->
            val itemCenter = item.offset + item.size / 2
            abs(itemCenter - viewportCenter)
        }?.index
}

private fun Modifier.fadingWheelEdges(): Modifier =
    graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
        .drawWithContent {
            drawContent()
            val brush =
                Brush.verticalGradient(
                    0f to Color.Transparent,
                    WHEEL_FADE_START to Color.Black,
                    WHEEL_FADE_END to Color.Black,
                    1f to Color.Transparent,
                )
            drawRect(brush = brush, blendMode = BlendMode.DstIn)
        }

private fun wholeWindow(selected: Long): LongRange {
    val start =
        if (selected <= WHOLE_FULL_RANGE_LIMIT) {
            0L
        } else {
            (selected - WHOLE_WHEEL_RADIUS).coerceAtLeast(0L)
        }
    val end =
        if (selected <= WHOLE_FULL_RANGE_LIMIT) {
            WHOLE_FULL_RANGE_LIMIT + WHOLE_WHEEL_RADIUS
        } else if (selected > Long.MAX_VALUE - WHOLE_WHEEL_RADIUS) {
            Long.MAX_VALUE
        } else {
            selected + WHOLE_WHEEL_RADIUS
        }
    return start..end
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
