package com.drwho174.infusioncalc.data

import com.drwho174.infusioncalc.data.local.DrugFolderEntity
import com.drwho174.infusioncalc.data.local.FolderDao
import com.drwho174.infusioncalc.data.local.FolderEntity
import com.drwho174.infusioncalc.data.local.FolderSpecialItemEntity
import com.drwho174.infusioncalc.data.local.toDomain
import com.drwho174.infusioncalc.data.local.toMembershipMap
import com.drwho174.infusioncalc.data.local.toSpecialMembershipMap
import com.drwho174.infusioncalc.domain.model.Folder
import com.drwho174.infusioncalc.domain.repository.FolderRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.UUID

private typealias MembershipMap = Map<String, Set<String>>

@Suppress("TooManyFunctions")
class RoomFolderRepository(
    private val dao: FolderDao,
) : FolderRepository {
    override fun observeFolders(): Flow<List<Folder>> = dao.observeFolders().map { it.toDomain() }

    override fun observeMemberships(): Flow<MembershipMap> = dao.observeMemberships().map { it.toMembershipMap() }

    override fun observeSpecialItems(): Flow<MembershipMap> =
        dao
            .observeSpecialItems()
            .map { it.toSpecialMembershipMap() }

    override suspend fun addSpecialItem(
        folderId: String,
        itemId: String,
    ) = withContext(Dispatchers.IO) {
        dao.insertSpecialItem(FolderSpecialItemEntity(folderId = folderId, itemId = itemId))
    }

    override suspend fun folderIdsForDrug(drugId: String): Set<String> =
        withContext(Dispatchers.IO) {
            dao.folderIds(drugId).toSet()
        }

    override suspend fun create(name: String): Folder? =
        withContext(Dispatchers.IO) {
            val trimmed = name.trim()
            if (trimmed.isEmpty() || trimmed.length > Folder.MAX_NAME_LENGTH) return@withContext null
            val normalized = trimmed.lowercase()
            if (normalized in Folder.RESERVED_NAMES) return@withContext null
            if (dao.countByName(normalized) > 0) return@withContext null
            val folder = Folder(id = UUID.randomUUID().toString(), name = trimmed)
            dao.insertFolder(
                FolderEntity(
                    id = folder.id,
                    name = folder.name,
                    nameLower = normalized,
                    createdAt = System.currentTimeMillis(),
                    sortOrder = dao.maxSortOrder() + 1,
                ),
            )
            folder
        }

    override suspend fun rename(
        id: String,
        name: String,
    ): Boolean =
        withContext(Dispatchers.IO) {
            val trimmed = name.trim()
            if (trimmed.isEmpty() || trimmed.length > Folder.MAX_NAME_LENGTH) return@withContext false
            val normalized = trimmed.lowercase()
            if (normalized in Folder.RESERVED_NAMES) return@withContext false
            if (dao.countByNameExcept(normalized, id) > 0) return@withContext false
            dao.renameFolder(id, trimmed, normalized)
            true
        }

    override suspend fun move(
        id: String,
        delta: Int,
    ) = withContext(Dispatchers.IO) {
        dao.moveFolder(id, delta)
    }

    override suspend fun delete(id: String) =
        withContext(Dispatchers.IO) {
            dao.deleteFolder(id)
        }

    override suspend fun removeDrugFromFolder(
        folderId: String,
        drugId: String,
    ) = withContext(Dispatchers.IO) {
        dao.removeDrugFromFolder(drugId, folderId)
    }

    override suspend fun removeSpecialItem(
        folderId: String,
        itemId: String,
    ) = withContext(Dispatchers.IO) {
        dao.removeSpecialItem(folderId, itemId)
    }

    override suspend fun setDrugFolders(
        drugId: String,
        folderIds: Set<String>,
    ) = withContext(Dispatchers.IO) {
        dao.setDrugFolders(drugId, folderIds)
    }

    override suspend fun addDrugsToFolder(
        folderId: String,
        drugIds: Set<String>,
    ) = withContext(Dispatchers.IO) {
        if (drugIds.isEmpty()) return@withContext
        dao.insertMemberships(
            drugIds.map { drugId -> DrugFolderEntity(drugId = drugId, folderId = folderId) },
        )
    }
}
