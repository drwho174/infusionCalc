package com.drwho174.infusioncalc.data

import com.drwho174.infusioncalc.data.local.DrugDao
import com.drwho174.infusioncalc.data.local.toDomain
import com.drwho174.infusioncalc.data.local.toEntity
import com.drwho174.infusioncalc.domain.model.Drug
import com.drwho174.infusioncalc.domain.repository.DrugRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class RoomDrugRepository(
    private val dao: DrugDao,
) : DrugRepository {
    override fun observeDrugs(): Flow<List<Drug>> = dao.observeDrugs().map { list -> list.map { it.toDomain() } }

    override fun observeDrug(id: String): Flow<Drug?> = dao.observeDrug(id).map { it?.toDomain() }

    override suspend fun getDrug(id: String): Drug? =
        withContext(Dispatchers.IO) {
            dao.getDrug(id)?.toDomain()
        }

    override suspend fun save(drug: Drug) =
        withContext(Dispatchers.IO) {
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
            dao.deleteDrug(id)
        }

    private companion object {
        const val MIN_DECIMALS = 0
        const val MAX_DECIMALS = 6
    }
}
