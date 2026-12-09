package com.drwho174.infusioncalc.testutil

import com.drwho174.infusioncalc.data.EditionLock
import com.drwho174.infusioncalc.domain.model.Drug
import com.drwho174.infusioncalc.domain.model.createUserEdition
import com.drwho174.infusioncalc.domain.model.toUpdatedUserEdition
import com.drwho174.infusioncalc.domain.repository.DrugRepository
import com.drwho174.infusioncalc.domain.repository.EditionSaveResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.withLock

private data class EditionItemMap(
    val schemeIds: Map<String, String>,
    val presetIds: Map<String, String>,
)

/** Простой in-memory репозиторий для тестов ViewModel. */
class FakeDrugRepository(
    initial: List<Drug> = emptyList(),
) : DrugRepository {
    private val drugs = MutableStateFlow(initial)
    private val editionItemIds = mutableMapOf<String, EditionItemMap>()

    var failSave: Boolean = false
    var saveFailure: Throwable? = null

    override fun observeDrugs(): Flow<List<Drug>> = drugs

    override fun observeDrug(id: String): Flow<Drug?> = drugs.map { list -> list.firstOrNull { it.id == id } }

    override suspend fun getDrug(id: String): Drug? = drugs.value.firstOrNull { it.id == id }

    override suspend fun save(drug: Drug) {
        saveFailure?.let { throw it }
        if (failSave) error("test save failure")
        drugs.value = drugs.value.filterNot { it.id == drug.id } + drug
    }

    override suspend fun saveUserEdition(
        sourceId: String,
        draft: Drug,
    ): EditionSaveResult =
        EditionLock.mutex.withLock {
            saveFailure?.let { throw it }
            if (failSave) error("test save failure")
            val copies = drugs.value.filter { it.derivedFromId == sourceId }
            when {
                copies.size > 1 -> EditionSaveResult.Conflict
                copies.isEmpty() -> {
                    val edition = draft.createUserEdition()
                    drugs.value = drugs.value + edition.drug
                    editionItemIds[edition.drug.id] =
                        EditionItemMap(
                            schemeIds = edition.schemeIds,
                            presetIds = edition.presetIds,
                        )
                    EditionSaveResult.Saved(edition.drug)
                }
                else -> {
                    val target = copies.single()
                    val itemIds = editionItemIds[target.id] ?: return@withLock EditionSaveResult.Conflict
                    val edition =
                        draft.toUpdatedUserEdition(
                            target = target,
                            schemeIds = itemIds.schemeIds,
                            presetIds = itemIds.presetIds,
                        )
                    drugs.value = drugs.value.filterNot { it.id == edition.id } + edition
                    EditionSaveResult.Saved(edition)
                }
            }
        }

    override suspend fun saveExistingUserEdition(
        draft: Drug,
        expectedRevision: Int,
    ): EditionSaveResult =
        EditionLock.mutex.withLock {
            saveFailure?.let { throw it }
            if (failSave) error("test save failure")
            val current = drugs.value.firstOrNull { it.id == draft.id }
            if (current == null || current.isBuiltIn || current.revision != expectedRevision) {
                EditionSaveResult.Conflict
            } else {
                val updated = draft.copy(revision = expectedRevision + 1)
                drugs.value = drugs.value.filterNot { it.id == updated.id } + updated
                EditionSaveResult.Saved(updated)
            }
        }

    override suspend fun delete(id: String) {
        EditionLock.mutex.withLock {
            drugs.value = drugs.value.filterNot { it.id == id }
            editionItemIds.remove(id)
        }
    }
}
