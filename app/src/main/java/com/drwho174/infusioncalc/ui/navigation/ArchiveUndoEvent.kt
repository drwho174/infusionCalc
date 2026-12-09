package com.drwho174.infusioncalc.ui.navigation

/** Одноразовое событие для Snackbar Undo; token отсекает устаревшие действия. */
data class ArchiveUndoEvent(
    val drugId: String,
    val drugName: String,
    val token: Long,
)

/** Очищает событие только при совпадении token; устаревший token не трогает новое событие. */
internal fun consumeArchiveUndo(
    current: ArchiveUndoEvent?,
    token: Long,
): ArchiveUndoEvent? = if (current?.token == token) null else current
