package com.drwho174.infusioncalc.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drwho174.infusioncalc.R
import com.drwho174.infusioncalc.domain.model.Drug
import com.drwho174.infusioncalc.ui.isEnglishUi
import com.drwho174.infusioncalc.ui.viewmodel.ArchiveRestoreFeedback
import com.drwho174.infusioncalc.ui.viewmodel.ArchiveUiState
import com.drwho174.infusioncalc.ui.viewmodel.ArchiveViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArchiveScreen(
    viewModel: ArchiveViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val restoringIds by viewModel.restoringIds.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val restoredMessage = stringResource(R.string.archive_restored)
    val alreadyActiveMessage = stringResource(R.string.archive_already_active)
    val notFoundMessage = stringResource(R.string.archive_not_found)
    val builtInMessage = stringResource(R.string.archive_builtin)
    val failedMessage = stringResource(R.string.archive_restore_failed)

    LaunchedEffect(viewModel) {
        viewModel.feedback.collect { feedback ->
            val message =
                when (feedback) {
                    ArchiveRestoreFeedback.Restored -> restoredMessage
                    ArchiveRestoreFeedback.AlreadyActive -> alreadyActiveMessage
                    ArchiveRestoreFeedback.NotFound -> notFoundMessage
                    ArchiveRestoreFeedback.BuiltIn -> builtInMessage
                    ArchiveRestoreFeedback.Failed -> failedMessage
                }
            snackbarHostState.showSnackbar(message)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.archive_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back),
                        )
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        when (val current = state) {
            ArchiveUiState.Loading -> ArchiveLoading(Modifier.padding(innerPadding))
            ArchiveUiState.Empty -> ArchiveEmpty(Modifier.padding(innerPadding))
            ArchiveUiState.Error ->
                ArchiveError(
                    onRetry = viewModel::retry,
                    modifier = Modifier.padding(innerPadding),
                )
            is ArchiveUiState.Success ->
                ArchiveList(
                    drugs = current.drugs,
                    restoringIds = restoringIds,
                    onRestore = viewModel::restore,
                    modifier = Modifier.padding(innerPadding),
                )
        }
    }
}

@Composable
private fun ArchiveLoading(modifier: Modifier = Modifier) {
    val description = stringResource(R.string.archive_loading)
    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator(modifier = Modifier.semantics { contentDescription = description })
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 12.dp),
        )
    }
}

@Composable
private fun ArchiveEmpty(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = stringResource(R.string.archive_empty_title),
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            text = stringResource(R.string.archive_empty_body),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

@Composable
private fun ArchiveError(
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = stringResource(R.string.archive_error_title),
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            text = stringResource(R.string.archive_error_body),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 8.dp),
        )
        Button(
            onClick = onRetry,
            modifier = Modifier.padding(top = 16.dp),
        ) {
            Text(stringResource(R.string.archive_retry))
        }
    }
}

@Composable
private fun ArchiveList(
    drugs: List<Drug>,
    restoringIds: Set<String>,
    onRestore: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(modifier = modifier.fillMaxSize()) {
        items(drugs, key = { it.id }) { drug ->
            ArchivedDrugRow(
                drug = drug,
                restoring = drug.id in restoringIds,
                onRestore = { onRestore(drug.id) },
            )
        }
    }
}

@Composable
private fun ArchivedDrugRow(
    drug: Drug,
    restoring: Boolean,
    onRestore: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier =
                Modifier
                    .weight(1f)
                    .padding(vertical = 6.dp)
                    .semantics(mergeDescendants = true) {},
        ) {
            Text(
                text = drug.localizedName(isEnglishUi()),
                style = MaterialTheme.typography.titleMedium,
            )
            if (drug.derivedFromId != null) {
                Text(
                    text = stringResource(R.string.user_edition_badge),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        if (restoring) {
            val restoringDescription = stringResource(R.string.archive_restoring)
            CircularProgressIndicator(
                modifier =
                    Modifier
                        .size(20.dp)
                        .semantics { contentDescription = restoringDescription },
                strokeWidth = 2.dp,
            )
        } else {
            TextButton(onClick = onRestore) {
                Text(stringResource(R.string.archive_restore))
            }
        }
    }
}
