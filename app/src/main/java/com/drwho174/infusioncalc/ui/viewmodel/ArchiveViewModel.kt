package com.drwho174.infusioncalc.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drwho174.infusioncalc.domain.model.Drug
import com.drwho174.infusioncalc.domain.repository.ArchiveResult
import com.drwho174.infusioncalc.domain.repository.DrugRepository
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

    private val feedbackChannel = Channel<ArchiveRestoreFeedback>(Channel.CONFLATED)
    val feedback: Flow<ArchiveRestoreFeedback> = feedbackChannel.receiveAsFlow()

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
