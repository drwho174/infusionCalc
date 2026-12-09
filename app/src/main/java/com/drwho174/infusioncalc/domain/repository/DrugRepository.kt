package com.drwho174.infusioncalc.domain.repository

import com.drwho174.infusioncalc.domain.model.Drug
import kotlinx.coroutines.flow.Flow

sealed interface EditionSaveResult {
    data class Saved(
        val drug: Drug,
    ) : EditionSaveResult

    data object Conflict : EditionSaveResult
}

interface DrugRepository {
    fun observeDrugs(): Flow<List<Drug>>

    fun observeDrug(id: String): Flow<Drug?>

    suspend fun getDrug(id: String): Drug?

    suspend fun save(drug: Drug)

    /**
     * Атомарно создаёт или обновляет пользовательскую редакцию built-in препарата.
     * При нескольких копиях возвращает [EditionSaveResult.Conflict] без записи.
     */
    suspend fun saveUserEdition(
        sourceId: String,
        draft: Drug,
    ): EditionSaveResult

    /**
     * Сохраняет существующую пользовательскую копию с проверкой revision.
     * Если копия уже изменена другим редактором — возвращает Conflict.
     */
    suspend fun saveExistingUserEdition(
        draft: Drug,
        expectedRevision: Int,
    ): EditionSaveResult

    suspend fun delete(id: String)
}
