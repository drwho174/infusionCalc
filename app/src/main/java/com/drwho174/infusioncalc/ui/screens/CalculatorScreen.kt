package com.drwho174.infusioncalc.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drwho174.infusioncalc.R
import com.drwho174.infusioncalc.domain.model.Drug
import com.drwho174.infusioncalc.domain.model.Folder
import com.drwho174.infusioncalc.domain.repository.ArchiveResult
import com.drwho174.infusioncalc.engine.HardLimitCheck
import com.drwho174.infusioncalc.engine.HardLimitStatus
import com.drwho174.infusioncalc.ui.components.ConcentrationPresetDialog
import com.drwho174.infusioncalc.ui.components.DoseDigitPicker
import com.drwho174.infusioncalc.ui.components.FolderNameField
import com.drwho174.infusioncalc.ui.components.PickerCellGradient
import com.drwho174.infusioncalc.ui.display
import com.drwho174.infusioncalc.ui.displayLabel
import com.drwho174.infusioncalc.ui.isEnglishUi
import com.drwho174.infusioncalc.ui.schemeLabel
import com.drwho174.infusioncalc.ui.viewmodel.CalculatorUiState
import com.drwho174.infusioncalc.ui.viewmodel.CalculatorViewModel
import com.drwho174.infusioncalc.ui.viewmodel.InputSource
import java.math.BigDecimal

@OptIn(ExperimentalMaterial3Api::class)
@Suppress("LongParameterList")
@Composable
fun CalculatorScreen(
    viewModel: CalculatorViewModel,
    onBack: () -> Unit,
    onEditDrug: () -> Unit,
    onEditionCreated: (String) -> Unit = {},
    onArchived: (Drug) -> Unit = { onBack() },
    cellGradient: PickerCellGradient = PickerCellGradient.MEDIUM,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    if (!state.isLoaded || state.drug == null) {
        LoadingScaffold(onBack)
        return
    }

    CalculatorContent(
        state = state,
        viewModel = viewModel,
        onBack = onBack,
        onEditDrug = onEditDrug,
        onEditionCreated = onEditionCreated,
        onArchived = onArchived,
        cellGradient = cellGradient,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
@Suppress("LongMethod", "CyclomaticComplexMethod", "LongParameterList")
private fun CalculatorContent(
    state: CalculatorUiState,
    viewModel: CalculatorViewModel,
    onBack: () -> Unit,
    onEditDrug: () -> Unit,
    onEditionCreated: (String) -> Unit,
    onArchived: (Drug) -> Unit,
    cellGradient: PickerCellGradient,
) {
    val drug = state.drug ?: return
    var showFolders by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showBuiltInDeleteError by remember { mutableStateOf(false) }
    var showArchiveError by remember { mutableStateOf(false) }
    var presetDialogOpen by remember { mutableStateOf(false) }
    var doseInput by remember { mutableStateOf(TextFieldValue(state.displayDose)) }
    LaunchedEffect(state.displayDose) {
        if (doseInput.text != state.displayDose) {
            doseInput =
                TextFieldValue(
                    text = state.displayDose,
                    selection = TextRange(state.displayDose.length),
                )
        }
    }
    val scheme = state.scheme
    val preset = state.preset
    val unitLabel = scheme?.let { schemeLabel(it.amountUnit, it.perKg, it.perTime) } ?: ""
    val resultUnit =
        when {
            state.resultValue == null -> ""
            state.resultIsRate -> stringResource(R.string.rate_unit)
            else -> unitLabel
        }
    val doseMin = scheme?.doseMin
    val doseMax = scheme?.doseMax
    val rangeText =
        if (doseMin != null || doseMax != null) {
            stringResource(R.string.range_format, doseMin.display(), doseMax.display(), unitLabel)
        } else {
            stringResource(R.string.no_range)
        }

    val archiveErrorText =
        when {
            state.deleteFailed -> stringResource(R.string.archive_failed)
            state.deleteResult == ArchiveResult.AlreadyArchived ->
                stringResource(R.string.archive_already_archived)
            state.deleteResult == ArchiveResult.NotFound -> stringResource(R.string.archive_not_found)
            state.deleteResult == ArchiveResult.BuiltIn -> stringResource(R.string.delete_builtin_body)
            else -> null
        }
    LaunchedEffect(state.deleteFailed, state.deleteResult) {
        showArchiveError = archiveErrorText != null
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    val name = drug.localizedName(isEnglishUi())
                    Text(
                        text =
                            if (drug.derivedFromId != null) {
                                "$name · ${stringResource(R.string.user_edition_badge)}"
                            } else {
                                name
                            },
                        maxLines = 1,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back),
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { showFolders = true }) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = stringResource(R.string.folders),
                        )
                    }
                    IconButton(
                        onClick = {
                            if (drug.isBuiltIn) showBuiltInDeleteError = true else showDeleteConfirm = true
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Delete,
                            contentDescription = stringResource(R.string.archive_move),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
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
            Card(
                colors =
                    CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                    ),
                modifier = Modifier.fillMaxWidth().testTag("result_card"),
            ) {
                Row(
                    modifier = Modifier.padding(16.dp).fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(modifier = Modifier.weight(2f)) {
                        Text(stringResource(R.string.result_label), style = MaterialTheme.typography.labelMedium)
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = state.displayResult ?: "—",
                                style = MaterialTheme.typography.displaySmall,
                            )
                            Text(
                                text = " $resultUnit",
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.padding(bottom = 6.dp),
                            )
                        }
                        if (state.aboveRange) {
                            Spacer(Modifier.height(20.dp))
                        } else {
                            Text(
                                text =
                                    when {
                                        state.unitMismatch -> stringResource(R.string.status_unit_mismatch)
                                        state.concentration == null -> stringResource(R.string.status_no_concentration)
                                        state.resultValue == null -> stringResource(R.string.status_enter)
                                        state.belowRange -> stringResource(R.string.status_below)
                                        doseMin == null && doseMax == null -> stringResource(R.string.status_no_range)
                                        else -> stringResource(R.string.status_in_range)
                                    },
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                        preset?.let {
                            Text(it.displayLabel(), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.TopEnd,
                    ) {
                        if (state.aboveRange) {
                            ResultRangeBadge()
                        }
                    }
                }
            }

            HardLimitWarnings(state.hardLimits, unitLabel)

            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.concentration), style = MaterialTheme.typography.labelLarge)
            if (drug.presets.isEmpty()) {
                Text(
                    stringResource(R.string.no_presets),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AssistChip(
                    onClick = {
                        viewModel.clearPresetError()
                        presetDialogOpen = true
                    },
                    label = { Text(stringResource(R.string.add_short)) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = null,
                        )
                    },
                )
                drug.presets.forEach { item ->
                    FilterChip(
                        selected = preset?.id == item.id,
                        onClick = { viewModel.onPresetSelected(item) },
                        label = { Text(item.displayLabel()) },
                    )
                }
            }

            if (state.saveError) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.preset_save_error),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (state.presetConflict) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.preset_edition_conflict),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            Spacer(Modifier.height(16.dp))
            DoseDigitPicker(
                value =
                    state.doseValue
                        ?: BigDecimal.ZERO.takeIf {
                            state.concentration != null &&
                                !state.unitMismatch &&
                                state.source == InputSource.DOSE
                        },
                onSelect = viewModel::selectDoseAtPlace,
                cellGradient = cellGradient,
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = doseInput,
                onValueChange = {
                    if (viewModel.onDoseChange(it.text)) {
                        doseInput = it
                    } else {
                        doseInput =
                            TextFieldValue(
                                text = state.displayDose,
                                selection = TextRange(state.displayDose.length),
                            )
                    }
                },
                label = { Text(stringResource(R.string.dose)) },
                suffix = { Text(unitLabel) },
                supportingText = { Text(rangeText) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth().testTag("dose_input"),
            )

            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = state.displayRate,
                onValueChange = viewModel::onRateChange,
                label = { Text(stringResource(R.string.rate)) },
                suffix = { Text(stringResource(R.string.rate_unit)) },
                supportingText = {
                    val hint =
                        when {
                            state.resultValue == null -> ""
                            state.resultIsRate -> stringResource(R.string.computed_from_dose)
                            else -> stringResource(R.string.computed_from_rate)
                        }
                    Text(hint)
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(16.dp))
            Text(
                text =
                    stringResource(
                        R.string.weight_info,
                        state.weight?.display() ?: stringResource(R.string.weight_not_set),
                    ),
                style = MaterialTheme.typography.bodySmall,
            )
            if (scheme?.perKg == true && state.weight == null) {
                Text(
                    text = stringResource(R.string.weight_required),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.disclaimer_short),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
            )
            TextButton(onClick = onEditDrug) { Text(stringResource(R.string.edit_drug)) }
        }
    }

    if (showFolders) {
        FolderPickerDialog(
            folders = state.folders,
            selected = state.drugFolderIds,
            onCreate = viewModel::onCreateFolder,
            onDone = { selected ->
                viewModel.onFoldersChanged(selected)
                showFolders = false
            },
            onDismiss = { showFolders = false },
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(stringResource(R.string.delete_drug_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.delete_drug_body,
                        drug.localizedName(isEnglishUi()),
                    ),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        viewModel.delete(onArchived = onArchived)
                    },
                    colors =
                        ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                ) {
                    Text(stringResource(R.string.archive_move))
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showDeleteConfirm = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    if (showBuiltInDeleteError) {
        AlertDialog(
            onDismissRequest = { showBuiltInDeleteError = false },
            title = { Text(stringResource(R.string.delete_builtin_title)) },
            text = { Text(stringResource(R.string.delete_builtin_body)) },
            confirmButton = {
                Button(onClick = { showBuiltInDeleteError = false }) {
                    Text(stringResource(R.string.ok))
                }
            },
        )
    }

    if (showArchiveError && archiveErrorText != null) {
        AlertDialog(
            onDismissRequest = { showArchiveError = false },
            title = { Text(stringResource(R.string.archive_move_error_title)) },
            text = { Text(archiveErrorText) },
            confirmButton = {
                Button(onClick = { showArchiveError = false }) {
                    Text(stringResource(R.string.ok))
                }
            },
        )
    }

    if (presetDialogOpen) {
        ConcentrationPresetDialog(
            initial = null,
            onDismiss = {
                presetDialogOpen = false
                viewModel.clearPresetError()
            },
            errorText =
                when {
                    state.presetConflict -> stringResource(R.string.preset_edition_conflict)
                    state.saveError -> stringResource(R.string.preset_save_error)
                    else -> null
                },
            onSave = { amount, unit, volume ->
                viewModel.addPreset(
                    amount = amount,
                    amountUnit = unit,
                    volumeMl = volume,
                    onSaved = { presetDialogOpen = false },
                    onEditionCreated = onEditionCreated,
                )
            },
        )
    }
}

@Composable
private fun ResultRangeBadge() {
    Surface(
        modifier = Modifier.testTag("result_range_badge"),
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        shape = MaterialTheme.shapes.small,
    ) {
        Text(
            text = stringResource(R.string.status_above),
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun HardLimitWarnings(
    hardLimits: HardLimitCheck,
    doseUnit: String,
) {
    val doseMessage = hardLimitMessage(hardLimits.maxDose, doseUnit, isDose = true)
    val rateMessage = hardLimitMessage(hardLimits.maxRate, stringResource(R.string.rate_unit), isDose = false)
    if (doseMessage != null || rateMessage != null) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Spacer(Modifier.height(12.dp))
            doseMessage?.let {
                Text(
                    text = it,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            rateMessage?.let {
                Text(
                    text = it,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
private fun hardLimitMessage(
    status: HardLimitStatus,
    unit: String,
    isDose: Boolean,
): String? =
    when (status) {
        HardLimitStatus.NotSet -> null
        is HardLimitStatus.Within -> null

        is HardLimitStatus.Exceeded -> {
            val prefix = stringResource(R.string.hard_limit_not_allowed)
            if (isDose) {
                stringResource(
                    R.string.hard_limit_dose_exceeded,
                    prefix,
                    status.actual.display(),
                    status.limit.display(),
                    unit,
                )
            } else {
                stringResource(
                    R.string.hard_limit_rate_exceeded,
                    prefix,
                    status.actual.display(),
                    status.limit.display(),
                    unit,
                )
            }
        }

        HardLimitStatus.Unavailable ->
            stringResource(
                if (isDose) R.string.hard_limit_dose_unavailable else R.string.hard_limit_rate_unavailable,
            )

        is HardLimitStatus.InvalidLimit ->
            stringResource(
                if (isDose) R.string.hard_limit_dose_invalid else R.string.hard_limit_rate_invalid,
            )
    }

@Composable
private fun FolderPickerDialog(
    folders: List<Folder>,
    selected: Set<String>,
    onCreate: (String) -> Unit,
    onDone: (Set<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    var local by remember(selected) { mutableStateOf(selected) }
    var name by rememberSaveable { mutableStateOf("") }
    val trimmed = name.trim()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.folders_dialog_title)) },
        text = {
            Column {
                if (folders.isEmpty()) {
                    Text(
                        stringResource(R.string.folders_empty_hint),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                FolderCheckboxList(
                    folders = folders,
                    selected = local,
                    onToggle = { id, checked ->
                        local = if (checked) local + id else local - id
                    },
                )
                Spacer(Modifier.height(8.dp))
                FolderNameField(
                    name = name,
                    onNameChange = { name = it },
                    existingNames = folders.map { it.name },
                    onCreate = {
                        onCreate(trimmed)
                        name = ""
                    },
                )
            }
        },
        confirmButton = {
            Button(onClick = { onDone(local) }) { Text(stringResource(R.string.done)) }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}

@Composable
private fun FolderCheckboxList(
    folders: List<Folder>,
    selected: Set<String>,
    onToggle: (String, Boolean) -> Unit,
) {
    folders.forEach { folder ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(
                checked = folder.id in selected,
                onCheckedChange = { checked -> onToggle(folder.id, checked) },
            )
            Text(folder.name)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LoadingScaffold(onBack: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.dose)) },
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
    ) { innerPadding ->
        Box(
            modifier = Modifier.padding(innerPadding).fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            Text(stringResource(R.string.loading))
        }
    }
}
