package com.drwho174.infusioncalc.data.seed

import android.util.Log
import com.drwho174.infusioncalc.domain.repository.DrugRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first

/**
 * Досевает недостающие встроенные препараты и обновляет устаревшие (по [CatalogSeed.CATALOG_VERSION]),
 * не трогая отредактированные пользователем ([Drug.revision] > 1). Правка встроенного
 * сохраняется на месте, поэтому отдельной копии в списке не появляется.
 */
class CatalogSeeder(
    private val repository: DrugRepository,
) {
    @Suppress("TooGenericExceptionCaught", "NestedBlockDepth")
    suspend fun seedMissing(): Boolean {
        var success = true
        try {
            val existingBuiltIns =
                repository
                    .observeDrugs()
                    .first()
                    .filter { it.isBuiltIn }
                    .associateBy { it.id }
            CatalogSeed.drugs().forEach { seed ->
                val current = existingBuiltIns[seed.id]
                val editedByUser = current != null && current.revision > 1
                if (current == null || (!editedByUser && current.catalogVersion < seed.catalogVersion)) {
                    try {
                        repository.save(seed)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.e(TAG, "Failed to seed drug ${seed.id}", e)
                        success = false
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to read built-in drugs", e)
            success = false
        }
        return success
    }

    private companion object {
        const val TAG = "CatalogSeeder"
    }
}
