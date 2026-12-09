package com.drwho174.infusioncalc.data.seed

import android.util.Log
import com.drwho174.infusioncalc.domain.model.Drug
import com.drwho174.infusioncalc.domain.repository.CatalogSeedWriter
import com.drwho174.infusioncalc.domain.repository.DrugRepository
import kotlinx.coroutines.CancellationException

/**
 * Досевает недостающие встроенные препараты и обновляет устаревшие (по [CatalogSeed.CATALOG_VERSION]),
 * не трогая отредактированные пользователем ([Drug.revision] > 1). Правка встроенного
 * сохраняется на месте, поэтому отдельной копии в списке не появляется.
 */
class CatalogSeeder(
    private val repository: DrugRepository,
    private val seedWriter: CatalogSeedWriter,
) {
    @Suppress("TooGenericExceptionCaught", "NestedBlockDepth")
    suspend fun seedMissing(): Boolean {
        var success = true
        try {
            val existingBuiltIns =
                repository
                    .getAllDrugsIncludingArchived()
                    .filter { it.isBuiltIn }
                    .associateBy { it.id }
            CatalogSeed.drugs().forEach { seed ->
                val current = existingBuiltIns[seed.id]
                if (shouldSeed(current, seed.catalogVersion)) {
                    try {
                        seedWriter.seedBuiltIn(seed)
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

    private fun shouldSeed(
        current: Drug?,
        catalogVersion: Int,
    ): Boolean =
        when {
            current?.archived == true -> false
            current == null -> true
            current.revision > 1 -> false
            else -> current.catalogVersion < catalogVersion
        }

    private companion object {
        const val TAG = "CatalogSeeder"
    }
}
