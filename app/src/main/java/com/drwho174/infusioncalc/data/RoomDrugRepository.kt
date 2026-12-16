package com.drwho174.infusioncalc.data

import com.drwho174.infusioncalc.data.local.DrugDao
import com.drwho174.infusioncalc.data.local.DrugWithDetails
import com.drwho174.infusioncalc.data.local.toDomain
import com.drwho174.infusioncalc.data.local.toEntity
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private data class EditionItemMap(
    val schemeIds: Map<String, String>,
    val presetIds: Map<String, String>,
)

private fun List<DrugWithDetails>.toDomainList(): List<Drug> = map { it.toDomain() }

@Suppress("TooManyFunctions")
class RoomDrugRepository(
    private val dao: DrugDao,
) : DrugRepository,
    CatalogSeedWriter,
    LegacyBuiltInWriter {
    private val editionItemIds = mutableMapOf<String, EditionItemMap>()

    override fun observeDrugs(): Flow<List<Drug>> = dao.observeDrugs().map { list -> list.map { it.toDomain() } }

    override fun observeArchivedDrugs(): Flow<List<Drug>> = dao.observeArchivedDrugs().map { it.toDomainList() }

    override fun observeDrug(id: String): Flow<Drug?> = dao.observeDrug(id).map { it?.toDomain() }

    override suspend fun getDrug(id: String): Drug? =
        withContext(Dispatchers.IO) {
            dao.getDrug(id)?.toDomain()
        }

    override suspend fun getArchivedDrugs(): List<Drug> =
        withContext(Dispatchers.IO) {
            dao.getArchivedDrugs().map { it.toDomain() }
        }

    override suspend fun getAllDrugsIncludingArchived(): List<Drug> =
        withContext(Dispatchers.IO) {
            dao.getAllDrugsIncludingArchived().toDomainList()
        }

    override suspend fun save(drug: Drug) =
        withContext(Dispatchers.IO) {
            EditionLock.mutex.withLock {
                val current = dao.getDrug(drug.id)?.toDomain()
                check(current?.isBuiltIn != true) {
                    "Built-in drugs must be saved via seedBuiltIn/saveLegacyBuiltIn"
                }
                check(current?.archived != true) {
                    "Archived drugs must be restored before saving"
                }
                saveLocked(drug)
            }
        }

    override suspend fun seedBuiltIn(drug: Drug) =
        withContext(Dispatchers.IO) {
            EditionLock.mutex.withLock {
                require(drug.isBuiltIn) { "seedBuiltIn requires a built-in drug" }
                val current = dao.getDrug(drug.id)?.toDomain()
                val seeded = if (current?.archived == true) drug.copy(archived = true) else drug
                saveLocked(seeded)
            }
        }

    override suspend fun saveLegacyBuiltIn(drug: Drug) =
        withContext(Dispatchers.IO) {
            EditionLock.mutex.withLock {
                val current = dao.getDrug(drug.id)?.toDomain()
                require(current?.isBuiltIn == true && drug.isBuiltIn) {
                    "saveLegacyBuiltIn requires an existing built-in drug"
                }
                require(drug.revision > current.revision) {
                    "Legacy built-in save must increment revision"
                }
                saveLocked(drug)
            }
        }

    override suspend fun saveUserEdition(
        sourceId: String,
        draft: Drug,
    ): EditionSaveResult =
        withContext(Dispatchers.IO) {
            EditionLock.mutex.withLock {
                val copies =
                    dao
                        .getAllDrugsIncludingArchived()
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
                        if (target.archived) {
                            EditionSaveResult.ArchivedConflict
                        } else {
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
        }

    override suspend fun addPresetToUserEdition(
        source: Drug,
        preset: ConcentrationPreset,
    ): EditionSaveResult =
        withContext(Dispatchers.IO) {
            EditionLock.mutex.withLock {
                val copies =
                    dao
                        .getAllDrugsIncludingArchived()
                        .map { it.toDomain() }
                        .filter { it.derivedFromId == source.id }
                when {
                    copies.size > 1 -> EditionSaveResult.Conflict
                    copies.isEmpty() -> {
                        val edition = source.copy(presets = source.presets + preset).createUserEdition()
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
                        if (target.archived) {
                            EditionSaveResult.ArchivedConflict
                        } else {
                            val itemIds = editionItemIds[target.id]
                            if (itemIds == null) {
                                EditionSaveResult.Conflict
                            } else {
                                val edition =
                                    source
                                        .copy(presets = source.presets + preset)
                                        .addPresetsToUserEdition(target, itemIds.presetIds)
                                if (edition != target) {
                                    saveLocked(edition)
                                }
                                EditionSaveResult.Saved(edition)
                            }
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
                when {
                    current == null || current.isBuiltIn || current.revision != expectedRevision ->
                        EditionSaveResult.Conflict
                    current.archived -> EditionSaveResult.ArchivedConflict
                    else -> {
                        val updated = draft.copy(revision = expectedRevision + 1)
                        saveLocked(updated)
                        EditionSaveResult.Saved(updated)
                    }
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

    override suspend fun archive(id: String): ArchiveResult =
        withContext(Dispatchers.IO) {
            EditionLock.mutex.withLock {
                val drug = dao.getDrug(id)?.toDomain() ?: return@withLock ArchiveResult.NotFound
                when {
                    drug.isBuiltIn -> ArchiveResult.BuiltIn
                    drug.archived -> ArchiveResult.AlreadyArchived
                    dao.archiveDrug(id) == 0 -> ArchiveResult.AlreadyArchived
                    else -> ArchiveResult.Archived
                }
            }
        }

    override suspend fun restore(id: String): ArchiveResult =
        withContext(Dispatchers.IO) {
            EditionLock.mutex.withLock {
                val drug = dao.getDrug(id)?.toDomain() ?: return@withLock ArchiveResult.NotFound
                when {
                    drug.isBuiltIn -> ArchiveResult.BuiltIn
                    !drug.archived -> ArchiveResult.AlreadyActive
                    dao.restoreDrug(id) == 0 -> ArchiveResult.AlreadyActive
                    else -> ArchiveResult.Restored
                }
            }
        }

    override suspend fun delete(id: String): ArchiveResult = archive(id)

    override suspend fun deletePermanently(id: String): PermanentDeleteResult =
        withContext(Dispatchers.IO) {
            EditionLock.mutex.withLock {
                val drug =
                    dao.getDrug(id)?.toDomain()
                        ?: return@withLock PermanentDeleteResult.NotFound
                when {
                    drug.isBuiltIn -> PermanentDeleteResult.BuiltIn
                    !drug.archived -> PermanentDeleteResult.NotArchived
                    dao.deleteArchivedDrug(id) == 0 -> PermanentDeleteResult.NotArchived
                    else -> PermanentDeleteResult.Deleted
                }
            }
        }

    private companion object {
        const val MIN_DECIMALS = 0
        const val MAX_DECIMALS = 6
    }
}
