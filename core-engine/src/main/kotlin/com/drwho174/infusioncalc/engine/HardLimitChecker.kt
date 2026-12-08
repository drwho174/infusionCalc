package com.drwho174.infusioncalc.engine

import java.math.BigDecimal

/**
 * Состояние одной жёсткой границы.
 *
 * Проверка работает только с raw-[BigDecimal]. Единицы не преобразуются:
 * вызывающий код обязан передать dose в единицах схемы (с учётом perKg/perTime),
 * а rate — в мл/ч.
 */
sealed interface HardLimitStatus {
    /** Ограничение не задано. */
    data object NotSet : HardLimitStatus

    /** Значение не превышает ограничение; равенство допустимо. */
    data class Within(
        val actual: BigDecimal,
        val limit: BigDecimal,
    ) : HardLimitStatus

    /** Значение строго больше ограничения. */
    data class Exceeded(
        val actual: BigDecimal,
        val limit: BigDecimal,
    ) : HardLimitStatus

    /** Ограничение задано, но рассчитанное значение отсутствует. */
    data object Unavailable : HardLimitStatus

    /** Ограничение задано, но оно не положительное. */
    data class InvalidLimit(
        val limit: BigDecimal,
    ) : HardLimitStatus
}

/** Независимые результаты проверки maxDose и maxRate. */
data class HardLimitCheck(
    val maxDose: HardLimitStatus,
    val maxRate: HardLimitStatus,
) {
    val hasViolation: Boolean
        get() = maxDose is HardLimitStatus.Exceeded || maxRate is HardLimitStatus.Exceeded

    val hasInvalidLimit: Boolean
        get() = maxDose is HardLimitStatus.InvalidLimit || maxRate is HardLimitStatus.InvalidLimit
}

/**
 * Чистая проверка жёстких ограничений без Android/Room/UI.
 * Значения не округляются и не изменяются.
 */
object HardLimitChecker {
    fun check(
        actualDose: BigDecimal?,
        maxDose: BigDecimal?,
        actualRate: BigDecimal?,
        maxRate: BigDecimal?,
    ): HardLimitCheck =
        HardLimitCheck(
            maxDose = checkOne(actualDose, maxDose),
            maxRate = checkOne(actualRate, maxRate),
        )

    fun checkDose(
        actual: BigDecimal?,
        limit: BigDecimal?,
    ): HardLimitStatus = checkOne(actual, limit)

    fun checkRate(
        actual: BigDecimal?,
        limit: BigDecimal?,
    ): HardLimitStatus = checkOne(actual, limit)

    private fun checkOne(
        actual: BigDecimal?,
        limit: BigDecimal?,
    ): HardLimitStatus {
        if (limit == null) return HardLimitStatus.NotSet
        if (limit.signum() <= 0) return HardLimitStatus.InvalidLimit(limit)
        if (actual == null) return HardLimitStatus.Unavailable
        return if (actual > limit) {
            HardLimitStatus.Exceeded(actual, limit)
        } else {
            HardLimitStatus.Within(actual, limit)
        }
    }
}
