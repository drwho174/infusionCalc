package com.drwho174.infusioncalc.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drwho174.infusioncalc.R
import com.drwho174.infusioncalc.ui.viewmodel.WeightUiState
import com.drwho174.infusioncalc.ui.viewmodel.WeightViewModel

@Composable
fun WeightScreen(
    viewModel: WeightViewModel,
    onContinue: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var showClearConfirm by remember { mutableStateOf(false) }

    WeightForm(
        state = state,
        onTextChange = viewModel::onTextChange,
        onCommit = {
            viewModel.commit()
            onContinue()
        },
        onClear = { showClearConfirm = true },
    )

    if (showClearConfirm) {
        WeightClearDialog(
            onConfirm = {
                showClearConfirm = false
                viewModel.clear()
                onContinue()
            },
            onDismiss = { showClearConfirm = false },
        )
    }
}

@Composable
private fun WeightForm(
    state: WeightUiState,
    onTextChange: (String) -> Unit,
    onCommit: () -> Unit,
    onClear: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().imePadding().padding(24.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(stringResource(R.string.weight_title), style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.weight_subtitle),
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(24.dp))
        OutlinedTextField(
            value = state.text,
            onValueChange = onTextChange,
            label = { Text(stringResource(R.string.weight_label)) },
            supportingText = {
                Text(
                    if (state.text.isNotEmpty() && !state.valid) {
                        stringResource(R.string.weight_invalid)
                    } else {
                        stringResource(R.string.weight_hint)
                    },
                )
            },
            isError = state.text.isNotEmpty() && !state.valid,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(32.dp))
        Button(
            onClick = onCommit,
            enabled = state.valid,
            modifier = Modifier.fillMaxWidth().height(56.dp),
        ) {
            Text(stringResource(R.string.weight_continue))
        }
        if (state.text.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            TextButton(
                onClick = onClear,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.weight_clear))
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            stringResource(R.string.weight_note),
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun WeightClearDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.weight_clear_title)) },
        text = { Text(stringResource(R.string.weight_clear_body)) },
        confirmButton = {
            Button(onClick = onConfirm) {
                Text(stringResource(R.string.weight_clear_confirm))
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}
