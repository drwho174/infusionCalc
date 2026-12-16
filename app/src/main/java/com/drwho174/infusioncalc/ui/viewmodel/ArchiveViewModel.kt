package com.drwho174.infusioncalc.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drwho174.infusioncalc.domain.model.Drug
import com.drwho174.infusioncalc.domain.repository.ArchiveResult
import com.drwho174.infusioncalc.domain.repository.DrugRepository
import com.drwho174.infusioncalc.domain.repository.PermanentDeleteResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface ArchiveRestoreFeedback {
    data object Restored : ArchiveRestoreFeedback

    data object AlreadyActive : ArchiveRestoreFeedback

    data object NotFound : ArchiveRestoreFeedback

    data object BuiltIn : ArchiveRestoreFeedback

    data object Failed : ArchiveRestoreFeedback
}

internal fun ArchiveResult.toArchiveRestoreFeedback(): ArchiveRestoreFeedback =
    when (this) {
        ArchiveResult.Restored -> ArchiveRestoreFeedback.Restored
        ArchiveResult.AlreadyActive -> ArchiveRestoreFeedback.AlreadyActive
        ArchiveResult.NotFound -> ArchiveRestoreFeedback.NotFound
        ArchiveResult.BuiltIn -> ArchiveRestoreFeedback.BuiltIn
        ArchiveResult.Archived,
        ArchiveResult.AlreadyArchived,
        -> ArchiveRestoreFeedback.Failed
    }

sealed interface ArchiveDeleteFeedback {
    data object Deleted : ArchiveDeleteFeedback

    data object NotFound : ArchiveDeleteFeedback

    data object BuiltIn : ArchiveDeleteFeedback

    data object NotArchived : ArchiveDeleteFeedback

    data object Failed : ArchiveDeleteFeedback
}

internal fun PermanentDeleteResult.toArchiveDeleteFeedback(): ArchiveDeleteFeedback =
    when (this) {
        PermanentDeleteResult.Deleted -> ArchiveDeleteFeedback.Deleted
        PermanentDeleteResult.NotFound -> ArchiveDeleteFeedback.NotFound
        PermanentDeleteResult.BuiltIn -> ArchiveDeleteFeedback.BuiltIn
        PermanentDeleteResult.NotArchived -> ArchiveDeleteFeedback.NotArchived
    }

sealed interface ArchiveUiState {
    data object Loading : ArchiveUiState

    data class Success(
        val drugs: List<Drug>,
    ) : ArchiveUiState

    data object Empty : ArchiveUiState

    data object Error : ArchiveUiState
}

/** Реактивный список архивных препаратов с повторной подпиской после ошибки. */
class ArchiveViewModel(
    private val repository: DrugRepository,
) : ViewModel() {
    private val _state = MutableStateFlow<ArchiveUiState>(ArchiveUiState.Loading)
    val state: StateFlow<ArchiveUiState> = _state.asStateFlow()

    private val _restoringIds = MutableStateFlow<Set<String>>(emptySet())
    val restoringIds: StateFlow<Set<String>> = _restoringIds.asStateFlow()

    private val _deletingIds = MutableStateFlow<Set<String>>(emptySet())
    val deletingIds: StateFlow<Set<String>> = _deletingIds.asStateFlow()

    private val feedbackChannel = Channel<ArchiveRestoreFeedback>(Channel.CONFLATED)
    val feedback: Flow<ArchiveRestoreFeedback> = feedbackChannel.receiveAsFlow()

    private val deleteFeedbackChannel = Channel<ArchiveDeleteFeedback>(Channel.CONFLATED)
    val deleteFeedback: Flow<ArchiveDeleteFeedback> = deleteFeedbackChannel.receiveAsFlow()

    private val retryTrigger = MutableStateFlow(0)

    init {
        viewModelScope.launch {
            retryTrigger.collectLatest {
                loadArchive()
            }
        }
    }

    fun retry() {
        retryTrigger.update { it + 1 }
    }

    @Suppress("TooGenericExceptionCaught", "SwallowedException")
    fun restore(id: String) {
        if (!beginRestore(id)) return
        viewModelScope.launch {
            try {
                val result = repository.restore(id)
                feedbackChannel.trySend(result.toArchiveRestoreFeedback())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                feedbackChannel.trySend(ArchiveRestoreFeedback.Failed)
            } finally {
                _restoringIds.update { it - id }
            }
        }
    }

    @Suppress("TooGenericExceptionCaught", "SwallowedException")
    fun deletePermanently(id: String) {
        if (!beginDelete(id)) return
        viewModelScope.launch {
            try {
                val result = repository.deletePermanently(id)
                deleteFeedbackChannel.trySend(result.toArchiveDeleteFeedback())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                deleteFeedbackChannel.trySend(ArchiveDeleteFeedback.Failed)
            } finally {
                _deletingIds.update { it - id }
            }
        }
    }

    private fun beginDelete(id: String): Boolean {
        while (true) {
            val current = _deletingIds.value
            if (id in current) return false
            if (_deletingIds.compareAndSet(current, current + id)) return true
        }
    }

    private fun beginRestore(id: String): Boolean {
        while (true) {
            val current = _restoringIds.value
            if (id in current) return false
            if (_restoringIds.compareAndSet(current, current + id)) return true
        }
    }

    @Suppress("TooGenericExceptionCaught", "SwallowedException")
    private suspend fun loadArchive() {
        _state.value = ArchiveUiState.Loading
        try {
            repository.observeArchivedDrugs().collect { drugs ->
                _state.value =
                    if (drugs.isEmpty()) {
                        ArchiveUiState.Empty
                    } else {
                        ArchiveUiState.Success(drugs)
                    }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.value = ArchiveUiState.Error
        }
    }
}
