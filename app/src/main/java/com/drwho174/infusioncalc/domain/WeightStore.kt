package com.drwho174.infusioncalc.domain

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.math.BigDecimal

/**
 * Вес пациента задаётся один раз при запуске и действует для всех расчётов в сессии.
 * Хранится только в памяти (FR-WEIGHT-01, v1.1) и не сохраняется на устройстве.
 */
class WeightStore {
    private val _weight = MutableStateFlow<BigDecimal?>(null)
    val weight: StateFlow<BigDecimal?> = _weight.asStateFlow()
    private var activeDrugId: String? = null

    fun set(value: BigDecimal?) {
        _weight.value = value?.takeIf { it.signum() > 0 }
    }

    fun clear() {
        _weight.value = null
    }

    /**
     * Вес относится к текущему препарату: при переходе к другому препарату
     * он сбрасывается, чтобы не использовать вес предыдущего расчёта.
     * Повторное открытие того же препарата вес сохраняет.
     */
    fun onDrugOpened(drugId: String) {
        if (activeDrugId != null && activeDrugId != drugId) {
            _weight.value = null
        }
        activeDrugId = drugId
    }
}
