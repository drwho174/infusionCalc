package com.drwho174.infusioncalc.domain.repository

import com.drwho174.infusioncalc.domain.model.ConcentrationPreset
import com.drwho174.infusioncalc.domain.model.Drug
import kotlinx.coroutines.flow.Flow

sealed interface EditionSaveResult {
    data class Saved(
        val drug: Drug,
    ) : EditionSaveResult

    data object Conflict : EditionSaveResult

    data object ArchivedConflict : EditionSaveResult
}

sealed interface ArchiveResult {
    data object Archived : ArchiveResult

    data object Restored : ArchiveResult

    data object AlreadyArchived : ArchiveResult

    data object AlreadyActive : ArchiveResult

    data object BuiltIn : ArchiveResult

    data object NotFound : ArchiveResult
}

sealed interface PermanentDeleteResult {
    data object Deleted : PermanentDeleteResult

    data object NotArchived : PermanentDeleteResult

    data object BuiltIn : PermanentDeleteResult

    data object NotFound : PermanentDeleteResult
}

@Suppress("TooManyFunctions")
interface DrugRepository {
    fun observeDrugs(): Flow<List<Drug>>

    fun observeArchivedDrugs(): Flow<List<Drug>>

    fun observeDrug(id: String): Flow<Drug?>

    suspend fun getDrug(id: String): Drug?

    suspend fun getArchivedDrugs(): List<Drug>

    suspend fun getAllDrugsIncludingArchived(): List<Drug>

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

    /** Добавляет пресет в существующую редакцию, не перезаписывая её поля. */
    suspend fun addPresetToUserEdition(
        source: Drug,
        preset: ConcentrationPreset,
    ): EditionSaveResult

    suspend fun archive(id: String): ArchiveResult

    suspend fun restore(id: String): ArchiveResult

    /**
     * Окончательно удаляет только архивный пользовательский препарат.
     * Связанные схемы, пресеты и папки удаляются каскадно.
     */
    suspend fun deletePermanently(id: String): PermanentDeleteResult

    /** Пользовательское удаление: мягкое архивирование. */
    suspend fun delete(id: String): ArchiveResult
}
