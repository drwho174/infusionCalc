package com.drwho174.infusioncalc.domain.repository

import com.drwho174.infusioncalc.domain.model.Drug

/** Доверенный путь обновления встроенного каталога. */
interface CatalogSeedWriter {
    suspend fun seedBuiltIn(drug: Drug)
}

/** Legacy-совместимый путь для уже отредактированных встроенных препаратов. */
interface LegacyBuiltInWriter {
    suspend fun saveLegacyBuiltIn(drug: Drug)
}
