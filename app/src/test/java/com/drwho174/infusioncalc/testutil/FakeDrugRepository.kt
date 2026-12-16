package com.drwho174.infusioncalc.testutil

import com.drwho174.infusioncalc.data.EditionLock
import com.drwho174.infusioncalc.domain.model.ConcentrationPreset
import com.drwho174.infusioncalc.domain.model.Drug
import com.drwho174.infusioncalc.domain.model.addPresetsToUserEdition
import com.drwho174.infusioncalc.domain.model.createUserEdition
import com.drwho174.infusioncalc.domain.model.toUpdatedUserEdition
import com.drwho174.infusioncalc.domain.repository.ArchiveResult
import com.drwho174.infusioncalc.domain.repository.CatalogSeedWriter
import com.drwho174.infusioncalc.domain.repository.DrugRepository
import com.drwho174.infusioncalc.domain.repository.EditionSaveResult
import com.drwho174.infusioncalc.domain.repository.LegacyBuiltInWriter
import com.drwho174.infusioncalc.domain.repository.PermanentDeleteResult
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
) : DrugRepository,
    CatalogSeedWriter,
    LegacyBuiltInWriter {
    private val drugs = MutableStateFlow(initial)
    private val editionItemIds = mutableMapOf<String, EditionItemMap>()

    var failSave: Boolean = false
    var saveFailure: Throwable? = null
    var deleteFailure: Throwable? = null
    var restoreFailure: Throwable? = null
    var permanentDeleteFailure: Throwable? = null
    var permanentDeleteOverride: (suspend (String) -> PermanentDeleteResult)? = null
    var restoreOverride: (suspend (String) -> ArchiveResult)? = null
    var observeArchivedOverride: (() -> Flow<List<Drug>>)? = null

    override fun observeDrugs(): Flow<List<Drug>> = drugs.map { list -> list.filterNot { it.archived } }

    override fun observeArchivedDrugs(): Flow<List<Drug>> =
        observeArchivedOverride?.invoke() ?: drugs.map { list -> list.filter { it.archived } }

    override fun observeDrug(id: String): Flow<Drug?> = drugs.map { list -> list.firstOrNull { it.id == id } }

    override suspend fun getDrug(id: String): Drug? = drugs.value.firstOrNull { it.id == id }

    override suspend fun getArchivedDrugs(): List<Drug> = drugs.value.filter { it.archived }

    override suspend fun getAllDrugsIncludingArchived(): List<Drug> = drugs.value

    override suspend fun save(drug: Drug) {
        saveFailure?.let { throw it }
        if (failSave) error("test save failure")
        val current = drugs.value.firstOrNull { it.id == drug.id }
        check(current?.isBuiltIn != true) { "Built-in drugs must be saved via trusted path" }
        check(current?.archived != true) { "Archived drugs must be restored before saving" }
        drugs.value = drugs.value.filterNot { it.id == drug.id } + drug
    }

    override suspend fun seedBuiltIn(drug: Drug) {
        require(drug.isBuiltIn)
        saveFailure?.let { throw it }
        if (failSave) error("test save failure")
        drugs.value = drugs.value.filterNot { it.id == drug.id } + drug
    }

    override suspend fun saveLegacyBuiltIn(drug: Drug) {
        val current = drugs.value.firstOrNull { it.id == drug.id }
        require(current?.isBuiltIn == true && drug.isBuiltIn)
        require(drug.revision > current.revision)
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
                    if (target.archived) return@withLock EditionSaveResult.ArchivedConflict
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

    override suspend fun addPresetToUserEdition(
        source: Drug,
        preset: ConcentrationPreset,
    ): EditionSaveResult =
        EditionLock.mutex.withLock {
            saveFailure?.let { throw it }
            if (failSave) error("test save failure")
            val copies = drugs.value.filter { it.derivedFromId == source.id }
            when {
                copies.size > 1 -> EditionSaveResult.Conflict
                copies.isEmpty() -> {
                    val edition = source.copy(presets = source.presets + preset).createUserEdition()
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
                    if (target.archived) {
                        EditionSaveResult.ArchivedConflict
                    } else {
                        val itemIds = editionItemIds[target.id] ?: return@withLock EditionSaveResult.Conflict
                        val edition =
                            source
                                .copy(presets = source.presets + preset)
                                .addPresetsToUserEdition(target, itemIds.presetIds)
                        if (edition != target) {
                            drugs.value = drugs.value.filterNot { it.id == edition.id } + edition
                        }
                        EditionSaveResult.Saved(edition)
                    }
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
            when {
                current == null || current.isBuiltIn || current.revision != expectedRevision ->
                    EditionSaveResult.Conflict
                current.archived -> EditionSaveResult.ArchivedConflict
                else -> {
                    val updated = draft.copy(revision = expectedRevision + 1)
                    drugs.value = drugs.value.filterNot { it.id == updated.id } + updated
                    EditionSaveResult.Saved(updated)
                }
            }
        }

    override suspend fun archive(id: String): ArchiveResult =
        EditionLock.mutex.withLock {
            deleteFailure?.let { throw it }
            val drug = drugs.value.firstOrNull { it.id == id } ?: return@withLock ArchiveResult.NotFound
            when {
                drug.isBuiltIn -> ArchiveResult.BuiltIn
                drug.archived -> ArchiveResult.AlreadyArchived
                else -> {
                    drugs.value = drugs.value.map { if (it.id == id) it.copy(archived = true) else it }
                    ArchiveResult.Archived
                }
            }
        }

    override suspend fun restore(id: String): ArchiveResult =
        EditionLock.mutex.withLock {
            restoreFailure?.let { throw it }
            restoreOverride?.let { return@withLock it(id) }
            val drug = drugs.value.firstOrNull { it.id == id } ?: return@withLock ArchiveResult.NotFound
            when {
                drug.isBuiltIn -> ArchiveResult.BuiltIn
                !drug.archived -> ArchiveResult.AlreadyActive
                else -> {
                    drugs.value = drugs.value.map { if (it.id == id) it.copy(archived = false) else it }
                    ArchiveResult.Restored
                }
            }
        }

    override suspend fun delete(id: String): ArchiveResult = archive(id)

    override suspend fun deletePermanently(id: String): PermanentDeleteResult =
        EditionLock.mutex.withLock {
            permanentDeleteFailure?.let { throw it }
            permanentDeleteOverride?.let { return@withLock it(id) }
            val drug =
                drugs.value.firstOrNull { it.id == id }
                    ?: return@withLock PermanentDeleteResult.NotFound
            when {
                drug.isBuiltIn -> PermanentDeleteResult.BuiltIn
                !drug.archived -> PermanentDeleteResult.NotArchived
                else -> {
                    drugs.value = drugs.value.filterNot { it.id == id }
                    PermanentDeleteResult.Deleted
                }
            }
        }
}
