package com.drwho174.infusioncalc.domain.repository

import com.drwho174.infusioncalc.domain.model.Folder
import kotlinx.coroutines.flow.Flow

@Suppress("TooManyFunctions")
interface FolderRepository {
    fun observeFolders(): Flow<List<Folder>>

    /** drugId → идентификаторы папок, в которых состоит препарат. */
    fun observeMemberships(): Flow<Map<String, Set<String>>>

    suspend fun folderIdsForDrug(drugId: String): Set<String>

    /** itemId → папки для специальных элементов (TCI). */
    fun observeSpecialItems(): Flow<Map<String, Set<String>>>

    suspend fun addSpecialItem(
        folderId: String,
        itemId: String,
    )

    /** Создаёт папку; null — пустое/слишком длинное/повторяющееся имя. */
    suspend fun create(name: String): Folder?

    suspend fun rename(
        id: String,
        name: String,
    ): Boolean

    /** Сдвигает папку на [delta] позиций в отсортированном списке. */
    suspend fun move(
        id: String,
        delta: Int,
    )

    suspend fun delete(id: String)

    suspend fun removeDrugFromFolder(
        folderId: String,
        drugId: String,
    )

    suspend fun removeSpecialItem(
        folderId: String,
        itemId: String,
    )

    suspend fun setDrugFolders(
        drugId: String,
        folderIds: Set<String>,
    )

    /** Добавляет препараты в папку; уже существующие связи сохраняются. */
    suspend fun addDrugsToFolder(
        folderId: String,
        drugIds: Set<String>,
    )
}
