package com.drwho174.infusioncalc.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drwho174.infusioncalc.R
import com.drwho174.infusioncalc.domain.model.ConcentrationMode
import com.drwho174.infusioncalc.domain.model.ConcentrationPreset
import com.drwho174.infusioncalc.engine.AmountUnit
import com.drwho174.infusioncalc.engine.TimeBase
import com.drwho174.infusioncalc.ui.amountUnitLabel
import com.drwho174.infusioncalc.ui.components.ConcentrationPresetDialog
import com.drwho174.infusioncalc.ui.displayLabel
import com.drwho174.infusioncalc.ui.schemeLabel
import com.drwho174.infusioncalc.ui.viewmodel.EditorViewModel
import com.drwho174.infusioncalc.ui.viewmodel.PresetCompatibility
import com.drwho174.infusioncalc.ui.viewmodel.PresetSaveConfirmation
import com.drwho174.infusioncalc.ui.viewmodel.SaveRequestResult

@OptIn(ExperimentalMaterial3Api::class)
@Composable
@Suppress("LongMethod", "CyclomaticComplexMethod")
fun EditorScreen(
    viewModel: EditorViewModel,
    onBack: () -> Unit,
    onSaved: (String) -> Unit,
    onCalculate: (String) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var unitMenu by remember { mutableStateOf(false) }
    var timeMenu by remember { mutableStateOf(false) }
    var dialogOpen by remember { mutableStateOf(false) }
    var editTarget by remember { mutableStateOf<ConcentrationPreset?>(null) }
    var pendingSave by remember { mutableStateOf<PendingPresetSave?>(null) }
    val defaultPreset =
        state.presets.firstOrNull { it.id == state.selectedPresetId } ?: state.presets.firstOrNull()
    val defaultCompatibility = defaultPreset?.let { state.presetCompatibility[it.id] }

    fun requestSave(perform: (PresetSaveConfirmation?) -> SaveRequestResult) {
        val snapshot = viewModel.saveConfirmationSnapshot()
        if (snapshot == null) {
            val result = perform(null)
            if (result is SaveRequestResult.ConfirmationRequired) {
                pendingSave = PendingPresetSave(result.confirmation, perform)
            }
        } else {
            pendingSave = PendingPresetSave(snapshot, perform)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(stringResource(if (state.isEditing) R.string.editor_edit else R.string.editor_new))
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.cancel),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        if (!state.isLoaded) {
            Text(
                stringResource(R.string.loading),
                modifier = Modifier.padding(innerPadding).padding(16.dp),
            )
            return@Scaffold
        }
        Column(
            modifier =
                Modifier
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
                    .fillMaxSize()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
        ) {
            OutlinedTextField(
                value = state.name,
                onValueChange = viewModel::onNameChange,
                label = { Text(stringResource(R.string.name)) },
                isError = state.duplicateName,
                supportingText =
                    if (state.duplicateName) {
                        ({ Text(stringResource(R.string.duplicate_name)) })
                    } else {
                        null
                    },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.units), style = MaterialTheme.typography.labelLarge)
            OutlinedButton(onClick = { unitMenu = true }, modifier = Modifier.fillMaxWidth()) {
                Text(amountUnitLabel(state.unit))
            }
            DropdownMenu(expanded = unitMenu, onDismissRequest = { unitMenu = false }) {
                AmountUnit.entries.forEach { unit ->
                    DropdownMenuItem(
                        text = { Text(amountUnitLabel(unit)) },
                        onClick = {
                            viewModel.onUnitChange(unit)
                            unitMenu = false
                        },
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(checked = state.perKg, onCheckedChange = viewModel::onPerKgChange)
                Text(
                    stringResource(R.string.per_kg),
                    modifier = Modifier.padding(start = 8.dp),
                )
            }

            Text(stringResource(R.string.time_base), style = MaterialTheme.typography.labelLarge)
            OutlinedButton(onClick = { timeMenu = true }, modifier = Modifier.fillMaxWidth()) {
                Text(
                    stringResource(
                        if (state.timeBase == TimeBase.PER_MINUTE) R.string.per_minute else R.string.per_hour,
                    ),
                )
            }
            DropdownMenu(expanded = timeMenu, onDismissRequest = { timeMenu = false }) {
                TimeBase.entries.forEach { base ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                stringResource(
                                    if (base == TimeBase.PER_MINUTE) R.string.per_minute else R.string.per_hour,
                                ),
                            )
                        },
                        onClick = {
                            viewModel.onTimeBaseChange(base)
                            timeMenu = false
                        },
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = state.doseMin,
                    onValueChange = viewModel::onDoseMinChange,
                    label = { Text(stringResource(R.string.range_from)) },
                    isError = state.doseMinError,
                    supportingText =
                        if (state.doseMinError) {
                            { Text(stringResource(R.string.dose_range_positive_error)) }
                        } else {
                            null
                        },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = state.doseMax,
                    onValueChange = viewModel::onDoseMaxChange,
                    label = { Text(stringResource(R.string.range_to)) },
                    isError = state.doseMaxError,
                    supportingText =
                        if (state.doseMaxError) {
                            { Text(stringResource(R.string.dose_range_positive_error)) }
                        } else {
                            null
                        },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f),
                )
            }
            if (state.doseOrderError) {
                Text(
                    text = stringResource(R.string.dose_range_order_error),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }

            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = state.maxDose,
                onValueChange = viewModel::onMaxDoseChange,
                label = { Text(stringResource(R.string.max_dose)) },
                suffix = { Text(schemeLabel(state.unit, state.perKg, state.timeBase)) },
                isError = state.maxDoseError,
                supportingText =
                    when {
                        state.maxDoseError -> {
                            { Text(stringResource(R.string.max_dose_error)) }
                        }

                        state.maxDoseClearedNotice -> {
                            {
                                Text(
                                    text = stringResource(R.string.max_dose_cleared_notice),
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        }

                        else -> null
                    },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = state.maxRate,
                onValueChange = viewModel::onMaxRateChange,
                label = { Text(stringResource(R.string.max_rate)) },
                suffix = { Text(stringResource(R.string.rate_unit)) },
                isError = state.maxRateError,
                supportingText =
                    if (state.maxRateError) {
                        { Text(stringResource(R.string.max_rate_error)) }
                    } else {
                        null
                    },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.section_concentrations), style = MaterialTheme.typography.labelLarge)
            if (state.presets.isEmpty()) {
                Text(
                    text = stringResource(R.string.no_presets),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            state.presets.forEach { preset ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = preset.displayLabel(),
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        when (state.presetCompatibility[preset.id]) {
                            PresetCompatibility.INCOMPATIBLE -> {
                                Text(
                                    text = stringResource(R.string.preset_incompatible),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }

                            PresetCompatibility.UNKNOWN -> {
                                Text(
                                    text = stringResource(R.string.preset_unknown),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }

                            PresetCompatibility.COMPATIBLE,
                            null,
                            -> Unit
                        }
                    }
                    if (preset.mode == ConcentrationMode.MASS_VOLUME) {
                        IconButton(
                            onClick = {
                                editTarget = preset
                                dialogOpen = true
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Edit,
                                contentDescription = stringResource(R.string.edit_concentration),
                            )
                        }
                    }
                    if (state.presets.size > 1) {
                        IconButton(onClick = { viewModel.deletePreset(preset.id) }) {
                            Icon(
                                imageVector = Icons.Filled.Delete,
                                contentDescription = stringResource(R.string.delete),
                            )
                        }
                    }
                }
            }
            if (defaultCompatibility != null && defaultCompatibility != PresetCompatibility.COMPATIBLE) {
                Text(
                    text = stringResource(R.string.preset_default_incompatible_warning),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            TextButton(
                onClick = {
                    editTarget = null
                    dialogOpen = true
                },
            ) {
                Text(stringResource(R.string.add_concentration))
            }

            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = state.notes,
                onValueChange = viewModel::onNotesChange,
                label = { Text(stringResource(R.string.section_notes)) },
                minLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )

            if (state.saveError) {
                Text(
                    text = stringResource(R.string.drug_save_error),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (state.editionConflict) {
                Text(
                    text = stringResource(R.string.edition_conflict),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (state.revisionConflict) {
                Text(
                    text = stringResource(R.string.revision_conflict),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (state.archivedConflict) {
                Text(
                    text = stringResource(R.string.archived_conflict),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            Spacer(Modifier.height(24.dp))
            Button(
                onClick = { requestSave { confirmation -> viewModel.save(confirmation, onSaved) } },
                enabled = state.valid && !state.isSaving,
                modifier = Modifier.fillMaxWidth().height(56.dp),
            ) {
                Text(stringResource(R.string.save))
            }
            if (state.isEditing) {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { requestSave { confirmation -> viewModel.save(confirmation, onCalculate) } },
                    enabled = state.valid && !state.isSaving,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.to_calc))
                }
            }
        }
    }

    if (dialogOpen) {
        val current = editTarget
        ConcentrationPresetDialog(
            initial = current,
            onDismiss = { dialogOpen = false },
            onSave = { amount, unit, volume ->
                if (current == null) {
                    viewModel.addPreset(amount, unit, volume)
                } else {
                    viewModel.updatePreset(current.id, amount, unit, volume)
                }
                dialogOpen = false
            },
        )
    }

    pendingSave?.let { pending ->
        AlertDialog(
            onDismissRequest = { pendingSave = null },
            title = { Text(stringResource(R.string.preset_save_confirm_title)) },
            text = { Text(stringResource(R.string.preset_save_confirm_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        when (val result = pending.perform(pending.confirmation)) {
                            is SaveRequestResult.ConfirmationRequired ->
                                pendingSave = pending.copy(confirmation = result.confirmation)

                            SaveRequestResult.Started,
                            SaveRequestResult.Invalid,
                            SaveRequestResult.AlreadySaving,
                            -> pendingSave = null
                        }
                    },
                    modifier = Modifier.testTag("preset_save_confirm_action"),
                ) {
                    Text(stringResource(R.string.preset_save_confirm_action))
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { pendingSave = null }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

private data class PendingPresetSave(
    val confirmation: PresetSaveConfirmation,
    val perform: (PresetSaveConfirmation?) -> SaveRequestResult,
)
