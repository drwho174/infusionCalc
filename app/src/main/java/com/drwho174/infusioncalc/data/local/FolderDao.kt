package com.drwho174.infusioncalc.data.local

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
@Suppress("TooManyFunctions")
abstract class FolderDao {
    @Query("SELECT * FROM folders ORDER BY sortOrder, name COLLATE NOCASE")
    abstract fun observeFolders(): Flow<List<FolderEntity>>

    @Query("SELECT * FROM drug_folders")
    abstract fun observeMemberships(): Flow<List<DrugFolderEntity>>

    @Query("SELECT * FROM folders ORDER BY sortOrder, name COLLATE NOCASE")
    abstract suspend fun folders(): List<FolderEntity>

    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM folders")
    abstract suspend fun maxSortOrder(): Int

    @Query("UPDATE folders SET sortOrder = :sortOrder WHERE id = :id")
    abstract suspend fun updateSortOrder(
        id: String,
        sortOrder: Int,
    )

    @Query("SELECT COUNT(*) FROM folders WHERE nameLower = :nameLower")
    abstract suspend fun countByName(nameLower: String): Int

    @Query("SELECT COUNT(*) FROM folders WHERE nameLower = :nameLower AND id != :id")
    abstract suspend fun countByNameExcept(
        nameLower: String,
        id: String,
    ): Int

    @Query("UPDATE folders SET name = :name, nameLower = :nameLower WHERE id = :id")
    abstract suspend fun renameFolder(
        id: String,
        name: String,
        nameLower: String,
    )

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertFolder(folder: FolderEntity)

    @Query("DELETE FROM folders WHERE id = :id")
    abstract suspend fun deleteFolder(id: String)

    @Query("SELECT * FROM folder_special_items")
    abstract fun observeSpecialItems(): Flow<List<FolderSpecialItemEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertSpecialItem(item: FolderSpecialItemEntity)

    @Query("SELECT folderId FROM drug_folders WHERE drugId = :drugId")
    abstract suspend fun folderIds(drugId: String): List<String>

    @Query("DELETE FROM drug_folders WHERE drugId = :drugId AND folderId = :folderId")
    abstract suspend fun removeDrugFromFolder(
        drugId: String,
        folderId: String,
    )

    @Query("DELETE FROM folder_special_items WHERE folderId = :folderId AND itemId = :itemId")
    abstract suspend fun removeSpecialItem(
        folderId: String,
        itemId: String,
    )

    @Query("DELETE FROM drug_folders WHERE drugId = :drugId")
    abstract suspend fun clearDrugFolders(drugId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertMemberships(rows: List<DrugFolderEntity>)

    @Transaction
    open suspend fun setDrugFolders(
        drugId: String,
        folderIds: Set<String>,
    ) {
        clearDrugFolders(drugId)
        if (folderIds.isNotEmpty()) {
            insertMemberships(folderIds.map { DrugFolderEntity(drugId = drugId, folderId = it) })
        }
    }

    /** Меняет местами соседние папки; перед этим нормализует сортировку. */
    @Suppress("ReturnCount")
    @Transaction
    open suspend fun moveFolder(
        id: String,
        delta: Int,
    ) {
        if (delta == 0) return
        folders().forEachIndexed { index, folder ->
            if (folder.sortOrder != index) updateSortOrder(folder.id, index)
        }
        val ordered = folders()
        val from = ordered.indexOfFirst { it.id == id }
        if (from < 0) return
        val to = (from + delta).coerceIn(0, ordered.lastIndex)
        if (from == to) return
        updateSortOrder(ordered[from].id, to)
        updateSortOrder(ordered[to].id, from)
    }
}
