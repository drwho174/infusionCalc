package com.drwho174.infusioncalc.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drwho174.infusioncalc.domain.model.ConcentrationMode
import com.drwho174.infusioncalc.domain.model.ConcentrationPreset
import com.drwho174.infusioncalc.domain.model.DoseScheme
import com.drwho174.infusioncalc.domain.model.Drug
import com.drwho174.infusioncalc.domain.model.DrugClass
import com.drwho174.infusioncalc.domain.model.Verification
import com.drwho174.infusioncalc.domain.repository.DrugRepository
import com.drwho174.infusioncalc.domain.repository.EditionSaveResult
import com.drwho174.infusioncalc.domain.repository.LegacyBuiltInWriter
import com.drwho174.infusioncalc.engine.AmountUnit
import com.drwho174.infusioncalc.engine.TimeBase
import com.drwho174.infusioncalc.ui.normalizeDecimalInputOrNull
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.util.UUID

/** Совместимость сохранённого пресета с единицами текущей схемы. */
enum class PresetCompatibility { COMPATIBLE, INCOMPATIBLE, UNKNOWN }

/** Снимок состояния, для которого пользователь подтвердил сохранение пресетов. */
data class PresetSaveConfirmation(
    val amountUnit: AmountUnit,
    val perKg: Boolean,
    val perTime: TimeBase,
    val selectedPresetId: String?,
    val presets: List<ConcentrationPreset>,
    val compatibility: Map<String, PresetCompatibility>,
    val valid: Boolean,
)

sealed interface SaveRequestResult {
    data object Started : SaveRequestResult

    data object Invalid : SaveRequestResult

    data object AlreadySaving : SaveRequestResult

    data class ConfirmationRequired(
        val confirmation: PresetSaveConfirmation,
    ) : SaveRequestResult
}

data class EditorUiState(
    val isLoaded: Boolean = false,
    val isEditing: Boolean = false,
    val isSaving: Boolean = false,
    val editionConflict: Boolean = false,
    val revisionConflict: Boolean = false,
    val archivedConflict: Boolean = false,
    val name: String = "",
    val unit: AmountUnit = AmountUnit.MCG,
    val perKg: Boolean = false,
    val timeBase: TimeBase = TimeBase.PER_MINUTE,
    val doseMin: String = "",
    val doseMax: String = "",
    val maxDose: String = "",
    val maxRate: String = "",
    val doseMinError: Boolean = false,
    val doseMaxError: Boolean = false,
    val doseOrderError: Boolean = false,
    val maxDoseError: Boolean = false,
    val maxRateError: Boolean = false,
    val maxDoseClearedNotice: Boolean = false,
    val saveError: Boolean = false,
    val notes: String = "",
    val presets: List<ConcentrationPreset> = emptyList(),
    val selectedPresetId: String? = null,
    val presetCompatibility: Map<String, PresetCompatibility> = emptyMap(),
    val duplicateName: Boolean = false,
    val valid: Boolean = false,
)

private data class DoseRangeValidation(
    val minError: Boolean,
    val maxError: Boolean,
    val orderError: Boolean,
) {
    val hasError: Boolean get() = minError || maxError || orderError
}

private data class EditableDrug(
    val drug: Drug?,
    val editionConflict: Boolean,
)

/**
 * Единый редактор препарата: дозирование, концентрации и заметки.
 * Нетронутый встроенный препарат при первом сохранении превращается в
 * пользовательскую редакцию (`derivedFromId`); legacy-редакция (`revision > 1`)
 * сохраняется на месте. От перезаписи сидом правку защищает `revision`.
 */
@Suppress("TooManyFunctions")
class EditorViewModel(
    private val initialDrugId: String?,
    private val repository: DrugRepository,
    private val legacyWriter: LegacyBuiltInWriter =
        repository as? LegacyBuiltInWriter
            ?: error("DrugRepository must implement LegacyBuiltInWriter"),
) : ViewModel() {
    private var existing: Drug? = null
    private var existingDrugs: List<Drug> = emptyList()

    private val _state = MutableStateFlow(EditorUiState())
    val state: StateFlow<EditorUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val loaded = initialDrugId?.let { repository.getDrug(it) }
            existingDrugs = repository.observeDrugs().first()
            val editable = resolveEditable(loaded)
            existing = editable.drug
            _state.value =
                if (editable.drug != null) {
                    prefilled(editable.drug, editable.editionConflict)
                } else {
                    derive(EditorUiState(isLoaded = true))
                }
        }
    }

    /**
     * Нетронутый встроенный препарат при первом редактировании превращается
     * в пользовательскую копию. Если копия уже есть, открывается она.
     * Несколько копий — неоднозначность: ничего не выбираем и блокируем сохранение.
     * Legacy-редакция (revision > 1) продолжает редактироваться на месте.
     */
    private fun resolveEditable(loaded: Drug?): EditableDrug =
        when {
            loaded == null -> EditableDrug(null, editionConflict = false)
            !loaded.isBuiltIn || loaded.revision > 1 -> EditableDrug(loaded, editionConflict = false)
            else -> resolveCopies(loaded)
        }

    private fun resolveCopies(loaded: Drug): EditableDrug {
        val copies = existingDrugs.filter { it.derivedFromId == loaded.id }
        return when (copies.size) {
            0 -> EditableDrug(loaded, editionConflict = false)
            1 -> EditableDrug(copies.single(), editionConflict = false)
            else -> EditableDrug(loaded, editionConflict = true)
        }
    }

    fun onNameChange(value: String) = update { it.copy(name = value) }

    fun onUnitChange(value: AmountUnit) {
        if (_state.value.unit == value) return
        update { clearMaxDoseForDimension(it.copy(unit = value)) }
    }

    fun onPerKgChange(value: Boolean) {
        if (_state.value.perKg == value) return
        update { clearMaxDoseForDimension(it.copy(perKg = value)) }
    }

    fun onTimeBaseChange(value: TimeBase) {
        if (_state.value.timeBase == value) return
        update { clearMaxDoseForDimension(it.copy(timeBase = value)) }
    }

    private fun clearMaxDoseForDimension(state: EditorUiState): EditorUiState =
        if (state.maxDose.isBlank()) {
            state
        } else {
            state.copy(
                maxDose = "",
                maxDoseError = false,
                maxDoseClearedNotice = true,
            )
        }

    fun onDoseMinChange(value: String) {
        normalizeDecimalInputOrNull(value)?.let { text -> update { it.copy(doseMin = text) } }
    }

    fun onDoseMaxChange(value: String) {
        normalizeDecimalInputOrNull(value)?.let { text -> update { it.copy(doseMax = text) } }
    }

    @Suppress("ReturnCount")
    fun onMaxDoseChange(value: String) {
        val text = normalizeDecimalInputOrNull(value)
        if (text == null || (text.isEmpty() && value.isNotBlank())) {
            update { it.copy(maxDoseError = true, maxDoseClearedNotice = false) }
            return
        }
        if (text.isEmpty()) {
            update { it.copy(maxDose = "", maxDoseError = false, maxDoseClearedNotice = false) }
            return
        }
        val decimal = text.toBigDecimalOrNull()
        if (decimal == null || decimal.signum() <= 0) {
            update { it.copy(maxDoseError = true, maxDoseClearedNotice = false) }
            return
        }
        update { it.copy(maxDose = text, maxDoseError = false, maxDoseClearedNotice = false) }
    }

    @Suppress("ReturnCount")
    fun onMaxRateChange(value: String) {
        val text = normalizeDecimalInputOrNull(value)
        if (text == null || (text.isEmpty() && value.isNotBlank())) {
            update { it.copy(maxRateError = true) }
            return
        }
        if (text.isEmpty()) {
            update { it.copy(maxRate = "", maxRateError = false) }
            return
        }
        val decimal = text.toBigDecimalOrNull()
        if (decimal == null || decimal.signum() <= 0) {
            update { it.copy(maxRateError = true) }
            return
        }
        update { it.copy(maxRate = text, maxRateError = false) }
    }

    fun onNotesChange(value: String) = update { it.copy(notes = value) }

    fun onPresetSelected(id: String) = update { it.copy(selectedPresetId = id) }

    /** Новая концентрация из диалога: чипсы в блоке «Концентрации». */
    fun addPreset(
        amount: BigDecimal,
        amountUnit: AmountUnit,
        volumeMl: BigDecimal,
    ) {
        val preset =
            ConcentrationPreset(
                id = UUID.randomUUID().toString(),
                drugId = existing?.id.orEmpty(),
                mode = ConcentrationMode.MASS_VOLUME,
                amount = amount,
                amountUnit = amountUnit,
                volumeMl = volumeMl,
            )
        update { it.copy(presets = it.presets + preset, selectedPresetId = preset.id) }
    }

    fun updatePreset(
        id: String,
        amount: BigDecimal,
        amountUnit: AmountUnit,
        volumeMl: BigDecimal,
    ) {
        update { state ->
            state.copy(
                presets =
                    state.presets.map {
                        if (it.id == id) {
                            it.copy(
                                mode = ConcentrationMode.MASS_VOLUME,
                                amount = amount,
                                amountUnit = amountUnit,
                                volumeMl = volumeMl,
                            )
                        } else {
                            it
                        }
                    },
            )
        }
    }

    fun deletePreset(id: String) {
        update { state ->
            if (state.presets.size <= 1) {
                state
            } else {
                val remaining = state.presets.filterNot { it.id == id }
                state.copy(
                    presets = remaining,
                    selectedPresetId =
                        if (state.selectedPresetId == id) remaining.firstOrNull()?.id else state.selectedPresetId,
                )
            }
        }
    }

    fun saveConfirmationSnapshot(): PresetSaveConfirmation? = _state.value.presetConfirmationIfNeeded()

    private fun EditorUiState.presetSaveConfirmation(): PresetSaveConfirmation =
        PresetSaveConfirmation(
            amountUnit = unit,
            perKg = perKg,
            perTime = timeBase,
            selectedPresetId = selectedPresetId,
            presets = presets,
            compatibility = presets.associate { it.id to compatibilityOf(it, unit) },
            valid = valid,
        )

    private fun EditorUiState.presetConfirmationIfNeeded(): PresetSaveConfirmation? =
        presetSaveConfirmation().takeIf { snapshot ->
            snapshot.compatibility.values.any { it != PresetCompatibility.COMPATIBLE }
        }

    @Suppress("LongMethod", "CyclomaticComplexMethod", "TooGenericExceptionCaught", "SwallowedException", "ReturnCount")
    fun save(
        confirmation: PresetSaveConfirmation? = null,
        onSaved: (String) -> Unit,
    ): SaveRequestResult {
        val current = _state.value
        // Повторная проверка по актуальным значениям: state.valid недостаточно,
        // save() можно вызвать в обход задизейбленной кнопки.
        val range = validateDoseRange(current.doseMin, current.doseMax)
        if (!current.valid || range.hasError) return SaveRequestResult.Invalid
        if (current.isSaving) return SaveRequestResult.AlreadySaving
        val currentConfirmation = current.presetSaveConfirmation()
        val requiredConfirmation = current.presetConfirmationIfNeeded()
        if (requiredConfirmation != null) {
            if (confirmation != requiredConfirmation) {
                return SaveRequestResult.ConfirmationRequired(requiredConfirmation)
            }
        } else if (confirmation != null && confirmation != currentConfirmation) {
            return SaveRequestResult.ConfirmationRequired(currentConfirmation)
        }
        _state.value = _state.value.copy(isSaving = true, saveError = false)

        val base = existing
        val isUntouchedBuiltIn = base?.isBuiltIn == true && base.revision <= 1
        val existingUserDrug = base?.takeIf { !it.isBuiltIn }
        val keptBuiltIn = base?.isBuiltIn == true
        val id = base?.id ?: UUID.randomUUID().toString()

        // Редактор не выбирает схему отдельно: редактируется defaultScheme.
        // Сопоставляем её с исходной схемой по id, чтобы не заимствовать
        // неподдерживаемые UI поля у другой схемы.
        val sourceScheme =
            base?.let { drug ->
                drug.schemes.firstOrNull { it.id == drug.defaultScheme?.id }
            }
        val schemeId = sourceScheme?.id ?: base?.defaultScheme?.id ?: UUID.randomUUID().toString()
        val enteredMaxDose = current.maxDose.toBigDecimalOrNull()
        val enteredMaxRate = current.maxRate.toBigDecimalOrNull()
        val schemeChanged =
            sourceScheme != null &&
                (
                    sourceScheme.amountUnit != current.unit ||
                        sourceScheme.perKg != current.perKg ||
                        sourceScheme.perTime != current.timeBase ||
                        !sameValue(sourceScheme.doseMin, current.doseMin.toBigDecimalOrNull()) ||
                        !sameValue(sourceScheme.doseMax, current.doseMax.toBigDecimalOrNull()) ||
                        !sameValue(sourceScheme.maxDose, enteredMaxDose) ||
                        !sameValue(sourceScheme.maxRate, enteredMaxRate)
                )
        val editedScheme =
            DoseScheme(
                id = schemeId,
                drugId = id,
                amountUnit = current.unit,
                perKg = current.perKg,
                perTime = current.timeBase,
                indication = sourceScheme?.indication,
                doseMin = current.doseMin.toBigDecimalOrNull(),
                doseMax = current.doseMax.toBigDecimalOrNull(),
                titrationStep = sourceScheme?.titrationStep,
                maxDose = enteredMaxDose,
                maxRate = enteredMaxRate,
                editedByUser = sourceScheme?.editedByUser == true || schemeChanged,
                schemeOrder = sourceScheme?.schemeOrder ?: base?.defaultScheme?.schemeOrder ?: 0,
                roundingOverride = sourceScheme?.roundingOverride,
                doseDecimals = sourceScheme?.doseDecimals,
                rateDecimals = sourceScheme?.rateDecimals,
            )
        val selectedId = current.selectedPresetId ?: current.presets.firstOrNull()?.id
        val presets =
            current.presets.map {
                it.copy(
                    drugId = id,
                    isDefault = it.id == selectedId,
                )
            }
        // Существующий препарат правится на месте: все его схемы сохраняются.
        // Пустой список — согласованное состояние не допускаем: сохраняем новую схему.
        val schemes =
            if (base != null && base.schemes.isNotEmpty()) {
                base.schemes.map { if (it.id == schemeId) editedScheme else it }
            } else {
                listOf(editedScheme)
            }
        val draft =
            Drug(
                id = id,
                nameRu = current.name.trim(),
                nameEn = base?.nameEn,
                drugClass = base?.drugClass ?: DrugClass.OTHER,
                highAlert = base?.highAlert ?: false,
                route = base?.route ?: "",
                isBuiltIn = keptBuiltIn,
                derivedFromId = base?.derivedFromId,
                verification = base?.verification ?: Verification.USER,
                notes = current.notes.trim().ifBlank { null },
                incompatibilities = base?.incompatibilities,
                revision = (base?.revision ?: 0) + 1,
                catalogVersion = base?.catalogVersion ?: 0,
                updatedAt = System.currentTimeMillis(),
                defaultSchemeId = schemeId,
                schemes = schemes,
                presets = presets,
            )
        // Нетронутый встроенный препарат не перезаписываем: repository
        // атомарно решит, создать копию или обновить существующую.
        // Legacy-редакция (revision > 1) сохраняется на месте.
        _state.value = _state.value.copy(saveError = false)
        viewModelScope.launch {
            try {
                if (isUntouchedBuiltIn) {
                    val sourceId = base.id
                    when (val result = repository.saveUserEdition(sourceId, draft)) {
                        is EditionSaveResult.Saved -> notifySaved(onSaved, result.drug.id)
                        EditionSaveResult.Conflict ->
                            _state.value =
                                _state.value.copy(
                                    editionConflict = true,
                                    valid = false,
                                )
                        EditionSaveResult.ArchivedConflict ->
                            _state.value =
                                _state.value.copy(
                                    archivedConflict = true,
                                    valid = false,
                                )
                    }
                } else if (existingUserDrug != null) {
                    when (val result = repository.saveExistingUserEdition(draft, existingUserDrug.revision)) {
                        is EditionSaveResult.Saved -> notifySaved(onSaved, result.drug.id)
                        EditionSaveResult.Conflict ->
                            _state.value =
                                _state.value.copy(
                                    revisionConflict = true,
                                    valid = false,
                                )
                        EditionSaveResult.ArchivedConflict ->
                            _state.value =
                                _state.value.copy(
                                    archivedConflict = true,
                                    valid = false,
                                )
                    }
                } else {
                    if (base?.isBuiltIn == true) {
                        legacyWriter.saveLegacyBuiltIn(draft)
                    } else {
                        repository.save(draft)
                    }
                    notifySaved(onSaved, draft.id)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = _state.value.copy(saveError = true)
            } finally {
                _state.value = _state.value.copy(isSaving = false)
            }
        }
        return SaveRequestResult.Started
    }

    @Suppress("TooGenericExceptionCaught", "SwallowedException")
    private fun notifySaved(
        onSaved: (String) -> Unit,
        savedId: String,
    ) {
        try {
            onSaved(savedId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Ошибка навигации не является ошибкой сохранения.
        }
    }

    private fun update(transform: (EditorUiState) -> EditorUiState) {
        _state.value = derive(transform(_state.value).copy(saveError = false))
    }

    private fun derive(state: EditorUiState): EditorUiState {
        val duplicate = isDuplicateName(state.name)
        val range = validateDoseRange(state.doseMin, state.doseMax)
        val maxDoseInvalid = invalidPositiveOptional(state.maxDose)
        val maxRateInvalid = invalidPositiveOptional(state.maxRate)
        val compatibility = state.presets.associate { it.id to compatibilityOf(it, state.unit) }
        val valid =
            !state.editionConflict &&
                !state.revisionConflict &&
                !state.archivedConflict &&
                state.name.isNotBlank() &&
                !duplicate &&
                state.presets.isNotEmpty() &&
                state.presets.all { it.concentrationIn() != null } &&
                !range.hasError &&
                !state.maxDoseError &&
                !state.maxRateError &&
                !maxDoseInvalid &&
                !maxRateInvalid
        return state.copy(
            duplicateName = duplicate,
            doseMinError = range.minError,
            doseMaxError = range.maxError,
            doseOrderError = range.orderError,
            maxDoseError = state.maxDoseError || maxDoseInvalid,
            maxRateError = state.maxRateError || maxRateInvalid,
            presetCompatibility = compatibility,
            valid = valid,
        )
    }

    private fun compatibilityOf(
        preset: ConcentrationPreset,
        targetUnit: AmountUnit,
    ): PresetCompatibility =
        when {
            preset.amountUnit == null -> PresetCompatibility.UNKNOWN
            preset.concentrationIn() == null -> PresetCompatibility.UNKNOWN
            preset.concentrationIn(targetUnit) != null -> PresetCompatibility.COMPATIBLE
            else -> PresetCompatibility.INCOMPATIBLE
        }

    private fun invalidPositiveOptional(text: String): Boolean {
        if (text.isBlank()) return false
        val value = text.toBigDecimalOrNull()
        return value == null || value.signum() <= 0
    }

    /**
     * Пустая граница необязательна. Заданная граница должна быть положительной;
     * при двух заданных границах минимум не может превышать максимум.
     */
    private fun validateDoseRange(
        minText: String,
        maxText: String,
    ): DoseRangeValidation {
        val min = minText.trim().takeIf { it.isNotEmpty() }?.toBigDecimalOrNull()
        val max = maxText.trim().takeIf { it.isNotEmpty() }?.toBigDecimalOrNull()
        val minError = minText.isNotBlank() && (min == null || min.signum() <= 0)
        val maxError = maxText.isNotBlank() && (max == null || max.signum() <= 0)
        val orderError = !minError && !maxError && min != null && max != null && min > max
        return DoseRangeValidation(minError = minError, maxError = maxError, orderError = orderError)
    }

    /**
     * Новый препарат не должен совпадать по названию ни с одним существующим.
     * Для правки проверяются только пользовательские препараты: копия
     * встроенного намеренно носит имя оригинала.
     */
    private fun isDuplicateName(rawName: String): Boolean {
        val name = rawName.trim()
        if (name.isEmpty()) return false
        val current = existing
        return if (current == null) {
            existingDrugs.any { it.nameRu.trim().equals(name, ignoreCase = true) }
        } else {
            existingDrugs.any {
                it.id != current.id &&
                    !it.isBuiltIn &&
                    it.derivedFromId != current.id &&
                    it.nameRu.trim().equals(name, ignoreCase = true)
            }
        }
    }

    private fun sameValue(
        left: BigDecimal?,
        right: BigDecimal?,
    ): Boolean = if (left == null || right == null) left == right else left.compareTo(right) == 0

    private fun prefilled(
        drug: Drug,
        editionConflict: Boolean = false,
    ): EditorUiState {
        val scheme = drug.defaultScheme
        val defaultPreset = drug.defaultPreset
        return derive(
            EditorUiState(
                isLoaded = true,
                isEditing = true,
                editionConflict = editionConflict,
                name = drug.nameRu,
                unit = scheme?.amountUnit ?: AmountUnit.MCG,
                perKg = scheme?.perKg ?: false,
                timeBase = scheme?.perTime ?: TimeBase.PER_MINUTE,
                doseMin = scheme?.doseMin?.toPlainString() ?: "",
                doseMax = scheme?.doseMax?.toPlainString() ?: "",
                maxDose = scheme?.maxDose?.toPlainString() ?: "",
                maxRate = scheme?.maxRate?.toPlainString() ?: "",
                notes = drug.notes.orEmpty(),
                presets = drug.presets,
                selectedPresetId = defaultPreset?.id,
            ),
        )
    }
}
