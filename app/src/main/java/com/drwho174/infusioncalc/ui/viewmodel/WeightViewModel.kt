package com.drwho174.infusioncalc.ui.viewmodel

import androidx.lifecycle.ViewModel
import com.drwho174.infusioncalc.domain.WeightStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.math.BigDecimal

data class WeightUiState(
    val text: String = "",
    val valid: Boolean = false,
    /** В памяти сессии уже есть применённый вес. */
    val hasWeight: Boolean = false,
)

/** Ввод веса пациента; значение сохраняется в [WeightStore] только по кнопке «Продолжить». */
class WeightViewModel(
    private val weightStore: WeightStore,
) : ViewModel() {
    private val _state = MutableStateFlow(WeightUiState())
    val state: StateFlow<WeightUiState> = _state.asStateFlow()

    init {
        weightStore.weight.value?.let { weight ->
            _state.value =
                WeightUiState(
                    text = weight.toPlainString(),
                    valid = weight in MIN_WEIGHT..MAX_WEIGHT,
                    hasWeight = true,
                )
        }
    }

    fun onTextChange(raw: String) {
        val text = raw.filter { it.isDigit() || it == '.' || it == ',' }.replace(',', '.')
        val parsed = text.toBigDecimalOrNull()
        val valid = parsed != null && parsed >= MIN_WEIGHT && parsed <= MAX_WEIGHT
        _state.update { it.copy(text = text, valid = valid) }
    }

    fun commit() {
        val current = _state.value
        if (!current.valid) return
        val weight = current.text.toBigDecimalOrNull() ?: return
        weightStore.set(weight)
        _state.update { it.copy(hasWeight = true) }
    }

    /** Удаляет текущий вес; поле возвращается в пустое состояние. */
    fun clear() {
        weightStore.clear()
        _state.value = WeightUiState()
    }

    private companion object {
        val MIN_WEIGHT: BigDecimal = BigDecimal("0.3")
        val MAX_WEIGHT: BigDecimal = BigDecimal("300")
    }
}
