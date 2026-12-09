package com.drwho174.infusioncalc.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drwho174.infusioncalc.domain.WeightStore
import com.drwho174.infusioncalc.domain.model.Drug
import com.drwho174.infusioncalc.domain.model.Folder
import com.drwho174.infusioncalc.domain.repository.DrugRepository
import com.drwho174.infusioncalc.domain.repository.FolderRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.math.BigDecimal

data class CatalogUiState(
    val filtered: List<Drug> = emptyList(),
    /** Препараты, которых ещё нет в выбранной папке (для диалога добавления). */
    val availableForFolder: List<Drug> = emptyList(),
    val folders: List<Folder> = emptyList(),
    val selectedFolderId: String? = null,
    val query: String = "",
    val weight: BigDecimal? = null,
    /** TCI-карточка входит в выбранную папку. */
    val tciInSelectedFolder: Boolean = false,
)

/** Список препаратов с поиском и папками (null — «Все»). */
@Suppress("TooManyFunctions")
class CatalogViewModel(
    private val repository: DrugRepository,
    private val folderRepository: FolderRepository,
    private val weightStore: WeightStore = WeightStore(),
) : ViewModel() {
    private val query = MutableStateFlow("")
    private val selectedFolderId = MutableStateFlow<String?>(null)

    private val _restoringIds = MutableStateFlow<Set<String>>(emptySet())
    val restoringIds: StateFlow<Set<String>> = _restoringIds.asStateFlow()

    private val restoreFeedbackChannel = Channel<ArchiveRestoreFeedback>(Channel.CONFLATED)
    val restoreFeedback: Flow<ArchiveRestoreFeedback> = restoreFeedbackChannel.receiveAsFlow()

    private val baseState: Flow<CatalogUiState> =
        combine(
            repository.observeDrugs(),
            folderRepository.observeFolders(),
            folderRepository.observeMemberships(),
            query,
            selectedFolderId,
        ) { drugs, folders, memberships, currentQuery, currentFolder ->
            val filtered =
                drugs.filter { drug ->
                    val matchesQuery =
                        currentQuery.isBlank() ||
                            drug.nameRu.contains(currentQuery, ignoreCase = true) ||
                            (drug.nameEn?.contains(currentQuery, ignoreCase = true) == true)
                    val matchesFolder =
                        currentFolder == null || memberships[drug.id]?.contains(currentFolder) == true
                    matchesQuery && matchesFolder
                }
            val availableForFolder =
                if (currentFolder == null) {
                    emptyList()
                } else {
                    drugs.filter { memberships[it.id]?.contains(currentFolder) != true }
                }
            CatalogUiState(
                filtered = filtered,
                availableForFolder = availableForFolder,
                folders = folders,
                selectedFolderId = currentFolder,
                query = currentQuery,
            )
        }

    private val stateWithSpecialItems: Flow<CatalogUiState> =
        combine(baseState, folderRepository.observeSpecialItems()) { current, special ->
            current.copy(
                tciInSelectedFolder =
                    current.selectedFolderId?.let { special[Folder.TCI_ITEM_ID]?.contains(it) } == true,
            )
        }

    val state: StateFlow<CatalogUiState> =
        combine(stateWithSpecialItems, weightStore.weight) { current, weight ->
            current.copy(weight = weight)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIPTION_TIMEOUT_MS), CatalogUiState())

    fun onQueryChange(value: String) {
        query.value = value
    }

    fun onFolderSelected(folderId: String?) {
        selectedFolderId.value = folderId
    }

    fun onAddDrugsToFolder(
        folderId: String,
        drugIds: Set<String>,
    ) {
        if (drugIds.isEmpty()) return
        viewModelScope.launch { folderRepository.addDrugsToFolder(folderId, drugIds) }
    }

    fun onRemoveDrugFromFolder(
        folderId: String,
        drugId: String,
    ) {
        viewModelScope.launch { folderRepository.removeDrugFromFolder(folderId, drugId) }
    }

    fun onRemoveTciFromFolder(folderId: String) {
        viewModelScope.launch {
            folderRepository.removeSpecialItem(folderId, Folder.TCI_ITEM_ID)
        }
    }

    fun onAddTciToFolder(folderId: String) {
        viewModelScope.launch {
            folderRepository.addSpecialItem(folderId, Folder.TCI_ITEM_ID)
        }
    }

    fun onCreateFolder(name: String) {
        viewModelScope.launch {
            folderRepository.create(name)?.let { selectedFolderId.value = it.id }
        }
    }

    fun onRenameFolder(
        folderId: String,
        name: String,
    ) {
        viewModelScope.launch { folderRepository.rename(folderId, name) }
    }

    @Suppress("TooGenericExceptionCaught", "SwallowedException")
    fun restoreArchived(id: String) {
        if (!beginRestore(id)) return
        viewModelScope.launch {
            try {
                val result = repository.restore(id)
                restoreFeedbackChannel.trySend(result.toArchiveRestoreFeedback())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                restoreFeedbackChannel.trySend(ArchiveRestoreFeedback.Failed)
            } finally {
                _restoringIds.update { it - id }
            }
        }
    }

    private fun beginRestore(id: String): Boolean {
        while (true) {
            val current = _restoringIds.value
            if (id in current) return false
            if (_restoringIds.compareAndSet(current, current + id)) return true
        }
    }

    fun onDeleteFolder(folderId: String) {
        viewModelScope.launch {
            folderRepository.delete(folderId)
            if (selectedFolderId.value == folderId) selectedFolderId.value = null
        }
    }

    private companion object {
        const val SUBSCRIPTION_TIMEOUT_MS = 5_000L
    }
}
