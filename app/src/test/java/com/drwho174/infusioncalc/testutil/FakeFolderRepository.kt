package com.drwho174.infusioncalc.testutil

import com.drwho174.infusioncalc.domain.model.Folder
import com.drwho174.infusioncalc.domain.repository.FolderRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.UUID

/** Простой in-memory репозиторий папок для тестов ViewModel. */
class FakeFolderRepository(
    initial: List<Folder> = emptyList(),
) : FolderRepository {
    private val folders = MutableStateFlow(initial)
    private val memberships = MutableStateFlow<Map<String, Set<String>>>(emptyMap())
    private val specialItems = MutableStateFlow<Map<String, Set<String>>>(emptyMap())

    override fun observeFolders(): Flow<List<Folder>> = folders

    override fun observeMemberships(): Flow<Map<String, Set<String>>> = memberships

    override suspend fun folderIdsForDrug(drugId: String): Set<String> = memberships.value[drugId].orEmpty()

    override fun observeSpecialItems(): Flow<Map<String, Set<String>>> = specialItems

    override suspend fun addSpecialItem(
        folderId: String,
        itemId: String,
    ) {
        specialItems.value =
            specialItems.value + (itemId to (specialItems.value[itemId].orEmpty() + folderId))
    }

    override suspend fun create(name: String): Folder? {
        val trimmed = name.trim()
        val valid =
            trimmed.isNotEmpty() &&
                trimmed.lowercase() !in Folder.RESERVED_NAMES &&
                trimmed.length <= Folder.MAX_NAME_LENGTH &&
                folders.value.none { it.name.equals(trimmed, ignoreCase = true) }
        if (!valid) return null
        val folder = Folder(id = UUID.randomUUID().toString(), name = trimmed)
        folders.value = folders.value + folder
        return folder
    }

    override suspend fun rename(
        id: String,
        name: String,
    ): Boolean {
        val trimmed = name.trim()
        val valid =
            trimmed.isNotEmpty() &&
                trimmed.lowercase() !in Folder.RESERVED_NAMES &&
                trimmed.length <= Folder.MAX_NAME_LENGTH &&
                folders.value.none { it.id != id && it.name.equals(trimmed, ignoreCase = true) }
        if (!valid) return false
        folders.value = folders.value.map { if (it.id == id) it.copy(name = trimmed) else it }
        return true
    }

    override suspend fun move(
        id: String,
        delta: Int,
    ) {
        val ordered = folders.value
        val from = ordered.indexOfFirst { it.id == id }
        if (from < 0) return
        val to = (from + delta).coerceIn(0, ordered.lastIndex)
        if (from == to) return
        folders.value =
            ordered.toMutableList().apply {
                add(to, removeAt(from))
            }
    }

    override suspend fun delete(id: String) {
        folders.value = folders.value.filterNot { it.id == id }
        memberships.value = memberships.value.mapValues { (_, ids) -> ids - id }
    }

    override suspend fun removeDrugFromFolder(
        folderId: String,
        drugId: String,
    ) {
        memberships.value =
            memberships.value.mapValues { (id, ids) ->
                if (id == drugId) ids - folderId else ids
            }
    }

    override suspend fun removeSpecialItem(
        folderId: String,
        itemId: String,
    ) {
        specialItems.value =
            specialItems.value.mapValues { (id, ids) ->
                if (id == itemId) ids - folderId else ids
            }
    }

    override suspend fun setDrugFolders(
        drugId: String,
        folderIds: Set<String>,
    ) {
        memberships.value = memberships.value + (drugId to folderIds)
    }

    override suspend fun addDrugsToFolder(
        folderId: String,
        drugIds: Set<String>,
    ) {
        if (drugIds.isEmpty()) return
        memberships.value =
            memberships.value.toMutableMap().apply {
                drugIds.forEach { drugId -> this[drugId] = this[drugId].orEmpty() + folderId }
            }
    }
}
