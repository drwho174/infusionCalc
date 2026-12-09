package com.drwho174.infusioncalc.data

import com.drwho174.infusioncalc.data.local.DrugDao
import com.drwho174.infusioncalc.data.local.toDomain
import com.drwho174.infusioncalc.data.local.toEntity
import com.drwho174.infusioncalc.domain.model.Drug
import com.drwho174.infusioncalc.domain.model.createUserEdition
import com.drwho174.infusioncalc.domain.model.toUpdatedUserEdition
import com.drwho174.infusioncalc.domain.repository.DrugRepository
import com.drwho174.infusioncalc.domain.repository.EditionSaveResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private data class EditionItemMap(
    val schemeIds: Map<String, String>,
    val presetIds: Map<String, String>,
)

class RoomDrugRepository(
    private val dao: DrugDao,
) : DrugRepository {
    private val editionItemIds = mutableMapOf<String, EditionItemMap>()

    override fun observeDrugs(): Flow<List<Drug>> = dao.observeDrugs().map { list -> list.map { it.toDomain() } }

    override fun observeDrug(id: String): Flow<Drug?> = dao.observeDrug(id).map { it?.toDomain() }

    override suspend fun getDrug(id: String): Drug? =
        withContext(Dispatchers.IO) {
            dao.getDrug(id)?.toDomain()
        }

    override suspend fun save(drug: Drug) =
        withContext(Dispatchers.IO) {
            EditionLock.mutex.withLock { saveLocked(drug) }
        }

    override suspend fun saveUserEdition(
        sourceId: String,
        draft: Drug,
    ): EditionSaveResult =
        withContext(Dispatchers.IO) {
            EditionLock.mutex.withLock {
                val copies =
                    dao
                        .getAllDrugs()
                        .map { it.toDomain() }
                        .filter { it.derivedFromId == sourceId }
                when {
                    copies.size > 1 -> EditionSaveResult.Conflict
                    copies.isEmpty() -> {
                        val edition = draft.createUserEdition()
                        saveLocked(edition.drug)
                        editionItemIds[edition.drug.id] =
                            EditionItemMap(
                                schemeIds = edition.schemeIds,
                                presetIds = edition.presetIds,
                            )
                        EditionSaveResult.Saved(edition.drug)
                    }
                    else -> {
                        val target = copies.single()
                        val itemIds = editionItemIds[target.id]
                        if (itemIds == null) {
                            // Копия создана вне текущего экземпляра Repository:
                            // безопасно сопоставить элементы нельзя.
                            EditionSaveResult.Conflict
                        } else {
                            val edition =
                                draft.toUpdatedUserEdition(
                                    target = target,
                                    schemeIds = itemIds.schemeIds,
                                    presetIds = itemIds.presetIds,
                                )
                            saveLocked(edition)
                            EditionSaveResult.Saved(edition)
                        }
                    }
                }
            }
        }

    override suspend fun saveExistingUserEdition(
        draft: Drug,
        expectedRevision: Int,
    ): EditionSaveResult =
        withContext(Dispatchers.IO) {
            EditionLock.mutex.withLock {
                val current = dao.getDrug(draft.id)?.toDomain()
                if (current == null || current.isBuiltIn || current.revision != expectedRevision) {
                    EditionSaveResult.Conflict
                } else {
                    val updated = draft.copy(revision = expectedRevision + 1)
                    saveLocked(updated)
                    EditionSaveResult.Saved(updated)
                }
            }
        }

    private suspend fun saveLocked(drug: Drug) {
        validateForSave(drug)
        dao.saveWithDetails(
            drug = drug.toEntity(),
            schemes = drug.schemes.map { it.toEntity() },
            presets = drug.presets.map { it.toEntity() },
        )
    }

    /**
     * Защищает целостность связи препарата и его схем.
     * Пустой список схем допустим только с null defaultSchemeId.
     */
    private fun validateForSave(drug: Drug) {
        val schemeIds = drug.schemes.map { it.id }
        require(schemeIds.size == schemeIds.toSet().size) {
            "Duplicate scheme id for drug ${drug.id}"
        }
        require(drug.schemes.all { it.drugId == drug.id }) {
            "Scheme drugId does not match drug ${drug.id}"
        }
        require(drug.schemes.all { it.doseDecimals == null || it.doseDecimals in MIN_DECIMALS..MAX_DECIMALS }) {
            "doseDecimals must be null or in $MIN_DECIMALS..$MAX_DECIMALS for drug ${drug.id}"
        }
        require(drug.schemes.all { it.rateDecimals == null || it.rateDecimals in MIN_DECIMALS..MAX_DECIMALS }) {
            "rateDecimals must be null or in $MIN_DECIMALS..$MAX_DECIMALS for drug ${drug.id}"
        }
        if (drug.schemes.isEmpty()) {
            require(drug.defaultSchemeId == null) {
                "Empty schemes require null defaultSchemeId for drug ${drug.id}"
            }
        } else {
            require(drug.defaultSchemeId in schemeIds) {
                "defaultSchemeId does not reference a scheme of drug ${drug.id}"
            }
        }
    }

    override suspend fun delete(id: String) =
        withContext(Dispatchers.IO) {
            EditionLock.mutex.withLock {
                dao.deleteDrug(id)
                editionItemIds.remove(id)
                Unit
            }
        }

    private companion object {
        const val MIN_DECIMALS = 0
        const val MAX_DECIMALS = 6
    }
}
