package com.drwho174.infusioncalc.data

import kotlinx.coroutines.sync.Mutex

/**
 * Процесс-глобальная блокировка операций редактирования препаратов.
 * Нужна, чтобы несколько экземпляров RoomDrugRepository в одном процессе
 * не выполняли check-then-save одновременно.
 */
internal object EditionLock {
    val mutex = Mutex()
}
