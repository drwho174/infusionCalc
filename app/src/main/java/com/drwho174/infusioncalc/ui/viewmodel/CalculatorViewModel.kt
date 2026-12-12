package com.drwho174.infusioncalc.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drwho174.infusioncalc.domain.WeightStore
import com.drwho174.infusioncalc.domain.model.ConcentrationMode
import com.drwho174.infusioncalc.domain.model.ConcentrationPreset
import com.drwho174.infusioncalc.domain.model.DoseScheme
import com.drwho174.infusioncalc.domain.model.Drug
import com.drwho174.infusioncalc.domain.model.Folder
import com.drwho174.infusioncalc.domain.repository.ArchiveResult
import com.drwho174.infusioncalc.domain.repository.DrugRepository
import com.drwho174.infusioncalc.domain.repository.EditionSaveResult
import com.drwho174.infusioncalc.domain.repository.FolderRepository
import com.drwho174.infusioncalc.engine.AmountUnit
import com.drwho174.infusioncalc.engine.CalcResult
import com.drwho174.infusioncalc.engine.HardLimitCheck
import com.drwho174.infusioncalc.engine.HardLimitStatus
import com.drwho174.infusioncalc.engine.InfusionEngine
import com.drwho174.infusioncalc.ui.DOSE_DISPLAY_DECIMALS
import com.drwho174.infusioncalc.ui.normalizeDecimalInputOrNull
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.UUID

enum class InputSource { DOSE, RATE }

/** Направление изменения выбранного десятичного разряда дозы. */
enum class DoseDigitDirection { INCREASE, DECREASE }

private const val MAX_DOSE_INPUT_DECIMALS = 3
private const val MAX_RATE_INPUT_DECIMALS = 4
private const val MIN_DOSE_PLACE = 0
private const val MAX_DOSE_PLACE = 3
private const val MAX_DOSE_FRACTION_DIGIT = 9L

data class CalculatorUiState(
    val isLoaded: Boolean = false,
    val drug: Drug? = null,
    val scheme: DoseScheme? = null,
    val preset: ConcentrationPreset? = null,
    val weight: BigDecimal? = null,
    val source: InputSource = InputSource.DOSE,
    val concentration: BigDecimal? = null,
    val unitMismatch: Boolean = false,
    val displayDose: String = "",
    val displayRate: String = "",
    val displayResult: String? = null,
    val resultValue: BigDecimal? = null,
    val doseValue: BigDecimal? = null,
    val rateValue: BigDecimal? = null,
    val resultIsRate: Boolean = false,
    val aboveRange: Boolean = false,
    val belowRange: Boolean = false,
    val folders: List<Folder> = emptyList(),
    val drugFolderIds: Set<String> = emptySet(),
    val saveError: Boolean = false,
    val presetConflict: Boolean = false,
    val deleteResult: ArchiveResult? = null,
    val deleteFailed: Boolean = false,
    val hardLimits: HardLimitCheck =
        HardLimitCheck(
            maxDose = HardLimitStatus.NotSet,
            maxRate = HardLimitStatus.NotSet,
        ),
)

/** Состояние и расчёт экрана скорости инфузии. */
@Suppress("TooManyFunctions")
class CalculatorViewModel(
    private val drugId: String,
    private val repository: DrugRepository,
    private val weightStore: WeightStore,
    private val folderRepository: FolderRepository,
) : ViewModel() {
    private val form = MutableStateFlow(CalculatorForm())
    private var deleteInFlight = false

    init {
        weightStore.onDrugOpened(drugId)
    }

    val state: StateFlow<CalculatorUiState> =
        combine(
            repository.observeDrug(drugId),
            weightStore.weight,
            form,
            folderRepository.observeFolders(),
            folderRepository.observeMemberships(),
        ) { drug, weight, formState, folders, memberships ->
            buildState(drug, weight, formState, folders, memberships[drugId].orEmpty())
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CalculatorUiState())

    fun onDoseChange(raw: String): Boolean {
        val text = normalizeDecimalInputOrNull(raw, MAX_DOSE_INPUT_DECIMALS) ?: return false
        form.update { it.copy(source = InputSource.DOSE, doseText = text) }
        return true
    }

    fun onRateChange(raw: String) {
        normalizeDecimalInputOrNull(raw, MAX_RATE_INPUT_DECIMALS)?.let { text ->
            form.update { it.copy(source = InputSource.RATE, rateText = text) }
        }
    }

    fun titrateUp() = titrate(direction = 1)

    fun titrateDown() = titrate(direction = -1)

    @Suppress("CyclomaticComplexMethod", "ReturnCount")
    private fun titrate(direction: Int) {
        val formState = form.value
        val current = state.value
        val scheme = current.scheme ?: return
        val step = scheme.titrationStep?.takeIf { it.signum() > 0 } ?: return
        val delta = step.multiply(BigDecimal(direction))
        when (formState.source) {
            InputSource.DOSE -> {
                val dose = formState.doseText.toBigDecimalOrNull() ?: return
                val nextDose = dose.add(delta)
                if (nextDose.signum() <= 0) return
                form.update {
                    it.copy(
                        source = InputSource.DOSE,
                        doseText = nextDose.stripTrailingZeros().toPlainString(),
                    )
                }
            }

            InputSource.RATE -> {
                val rate = formState.rateText.toBigDecimalOrNull() ?: return
                val concentration = current.concentration ?: return
                val engineScheme = scheme.toEngine()
                val dose =
                    (InfusionEngine.dose(rate, engineScheme, current.weight, concentration) as? CalcResult.Success)
                        ?.value ?: return
                val nextDose = dose.add(delta)
                if (nextDose.signum() <= 0) return
                val nextRate =
                    (InfusionEngine.rate(nextDose, engineScheme, current.weight, concentration) as? CalcResult.Success)
                        ?.value ?: return
                form.update {
                    it.copy(
                        source = InputSource.RATE,
                        rateText = nextRate.stripTrailingZeros().toPlainString(),
                    )
                }
            }
        }
    }

    /**
     * Изменяет raw-дозу на шаг выбранного десятичного разряда.
     *
     * place: 0 — целая часть (1), 1 — десятые (0,1), 2 — сотые (0,01), 3 — тысячные (0,001).
     * В DOSE меняется doseText; в RATE доза восстанавливается из rate через engine,
     * изменяется и пересчитывается обратно в rate. Отрицательный результат — no-op.
     */
    @Suppress("ReturnCount", "CyclomaticComplexMethod")
    fun changeDoseAtPlace(
        place: Int,
        direction: DoseDigitDirection,
    ) {
        if (place !in MIN_DOSE_PLACE..MAX_DOSE_PLACE) return
        val formState = form.value
        val current = state.value
        val step = BigDecimal.ONE.movePointLeft(place)
        val delta = if (direction == DoseDigitDirection.INCREASE) step else step.negate()
        when (formState.source) {
            InputSource.DOSE -> {
                val dose = formState.doseText.toBigDecimalOrNull() ?: return
                val nextDose = dose.add(delta)
                if (nextDose.signum() < 0) return
                form.update {
                    it.copy(
                        source = InputSource.DOSE,
                        doseText = nextDose.toPlainString(),
                    )
                }
            }

            InputSource.RATE -> {
                val rate = formState.rateText.toBigDecimalOrNull() ?: return
                // form обновляется синхронно, а state — асинхронно. Пресет и вес
                // берём из актуальных источников, иначе быстрый клик после их
                // изменения может использовать предыдущую концентрацию/вес.
                val drug = current.drug ?: return
                val scheme = drug.defaultScheme ?: return
                // Явно выбранный пресет не подменяем default-пресетом:
                // иначе изменение дозы незаметно применилось бы к другой концентрации.
                val preset =
                    if (formState.presetId == null) {
                        drug.defaultPreset
                    } else {
                        drug.presets.firstOrNull { it.id == formState.presetId }
                    } ?: return
                val concentration = preset.concentrationIn(scheme.amountUnit) ?: return
                val weight = weightStore.weight.value
                val engineScheme = scheme.toEngine()
                val dose =
                    (InfusionEngine.dose(rate, engineScheme, weight, concentration) as? CalcResult.Success)
                        ?.value ?: return
                val nextDose = dose.add(delta)
                if (nextDose.signum() < 0) return
                val nextRate =
                    (InfusionEngine.rate(nextDose, engineScheme, weight, concentration) as? CalcResult.Success)
                        ?.value ?: return
                form.update {
                    it.copy(
                        source = InputSource.RATE,
                        rateText = nextRate.stripTrailingZeros().toPlainString(),
                    )
                }
            }
        }
    }

    /**
     * Устанавливает выбранный разряд дозы из колеса.
     *
     * В отличие от [changeDoseAtPlace] это абсолютное значение разряда, а не
     * инкремент: остальные разряды сохраняются. В RATE-режиме доза
     * восстанавливается из raw-скорости, меняется и пересчитывается обратно.
     */
    @Suppress("ReturnCount", "CyclomaticComplexMethod")
    fun selectDoseAtPlace(
        place: Int,
        selected: Long,
    ) {
        if (place !in MIN_DOSE_PLACE..MAX_DOSE_PLACE) return
        if (place > 0 && selected !in 0L..MAX_DOSE_FRACTION_DIGIT) return
        if (selected < 0) return
        val formState = form.value
        val current = state.value
        when (formState.source) {
            InputSource.DOSE -> {
                // Пустое поле стартует с нулевого значения, чтобы начальное
                // положение колёс 0.000 сразу было рабочим.
                val dose = formState.doseText.toBigDecimalOrNull() ?: BigDecimal.ZERO
                val nextDose = replaceDosePlace(dose, place, selected)
                form.update {
                    it.copy(
                        source = InputSource.DOSE,
                        doseText = nextDose.toPlainString(),
                    )
                }
            }

            InputSource.RATE -> {
                val rate = formState.rateText.toBigDecimalOrNull() ?: return
                val drug = current.drug ?: return
                val scheme = drug.defaultScheme ?: return
                val preset =
                    if (formState.presetId == null) {
                        drug.defaultPreset
                    } else {
                        drug.presets.firstOrNull { it.id == formState.presetId }
                    } ?: return
                val concentration = preset.concentrationIn(scheme.amountUnit) ?: return
                val weight = weightStore.weight.value
                val engineScheme = scheme.toEngine()
                val dose =
                    (InfusionEngine.dose(rate, engineScheme, weight, concentration) as? CalcResult.Success)
                        ?.value ?: return
                val nextDose = replaceDosePlace(dose, place, selected)
                val nextRate =
                    (InfusionEngine.rate(nextDose, engineScheme, weight, concentration) as? CalcResult.Success)
                        ?.value ?: return
                form.update {
                    it.copy(
                        source = InputSource.RATE,
                        rateText = nextRate.stripTrailingZeros().toPlainString(),
                    )
                }
            }
        }
    }

    private fun replaceDosePlace(
        dose: BigDecimal,
        place: Int,
        selected: Long,
    ): BigDecimal {
        if (place == 0) {
            // Ориентируемся на целую часть уже округлённого отображения:
            // при переносе (12.9996 -> 13.000) выбор 13 не должен менять
            // внутреннее значение, а выбор 14 — добавить ровно единицу.
            val displayedWhole =
                dose
                    .setScale(DOSE_DISPLAY_DECIMALS, RoundingMode.HALF_UP)
                    .setScale(0, RoundingMode.FLOOR)
            val delta = BigDecimal(selected.toString()).subtract(displayedWhole)
            return dose.add(delta)
        }

        val displayed = dose.setScale(DOSE_DISPLAY_DECIMALS, RoundingMode.HALF_UP)
        val hiddenRemainder = dose.subtract(displayed)
        val parts = displayed.toPlainString().split('.', limit = 2)
        val fraction = parts.getOrNull(1).orEmpty().padEnd(DOSE_DISPLAY_DECIMALS, '0')
        val digits = fraction.take(DOSE_DISPLAY_DECIMALS).toCharArray()
        digits[place - 1] = ('0'.code + selected.toInt()).toChar()
        return BigDecimal("${parts.first()}.${digits.concatToString()}").add(hiddenRemainder)
    }

    fun onPresetSelected(preset: ConcentrationPreset) {
        form.update { it.copy(presetId = preset.id, saveError = false, presetConflict = false) }
    }

    fun clearPresetError() {
        form.update { it.copy(saveError = false, presetConflict = false) }
    }

    /** Новая концентрация из блока выбора на экране расчёта. */
    @Suppress("TooGenericExceptionCaught", "SwallowedException")
    fun addPreset(
        amount: BigDecimal,
        amountUnit: AmountUnit,
        volumeMl: BigDecimal,
        onSaved: () -> Unit = {},
        onEditionCreated: (String) -> Unit = {},
    ) {
        val drug = state.value.drug ?: return
        val existing =
            drug.presets.firstOrNull {
                it.mode == ConcentrationMode.MASS_VOLUME &&
                    it.amount?.compareTo(amount) == 0 &&
                    it.amountUnit == amountUnit &&
                    it.volumeMl?.compareTo(volumeMl) == 0
            }
        if (existing != null) {
            form.update { it.copy(presetId = existing.id, saveError = false, presetConflict = false) }
            onSaved()
            return
        }
        form.update { it.copy(saveError = false, presetConflict = false) }
        val preset =
            ConcentrationPreset(
                id = UUID.randomUUID().toString(),
                drugId = drug.id,
                mode = ConcentrationMode.MASS_VOLUME,
                amount = amount,
                amountUnit = amountUnit,
                volumeMl = volumeMl,
            )
        val updated =
            drug.copy(
                presets = drug.presets + preset,
                revision = drug.revision + 1,
                updatedAt = System.currentTimeMillis(),
            )
        viewModelScope.launch {
            try {
                if (drug.isBuiltIn) {
                    when (val result = repository.addPresetToUserEdition(drug, preset)) {
                        is EditionSaveResult.Saved -> {
                            form.update { it.copy(presetId = null, saveError = false, presetConflict = false) }
                            notifyPresetSaved(onEditionCreated, result.drug.id)
                            onSavedSafely(onSaved)
                        }

                        EditionSaveResult.Conflict,
                        EditionSaveResult.ArchivedConflict,
                        -> form.update { it.copy(presetConflict = true) }
                    }
                } else {
                    repository.save(updated)
                    form.update { it.copy(presetId = preset.id, saveError = false, presetConflict = false) }
                    onSavedSafely(onSaved)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                form.update { it.copy(saveError = true) }
            }
        }
    }

    fun onFoldersChanged(folderIds: Set<String>) {
        viewModelScope.launch {
            folderRepository.setDrugFolders(drugId, folderIds)
        }
    }

    fun onCreateFolder(name: String) {
        viewModelScope.launch {
            val created = folderRepository.create(name) ?: return@launch
            folderRepository.setDrugFolders(drugId, state.value.drugFolderIds + created.id)
        }
    }

    @Suppress("TooGenericExceptionCaught", "SwallowedException")
    private fun notifyPresetSaved(
        onEditionCreated: (String) -> Unit,
        copyId: String,
    ) {
        try {
            onEditionCreated(copyId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Ошибка навигации не является ошибкой сохранения.
        }
    }

    @Suppress("TooGenericExceptionCaught", "SwallowedException")
    private fun onSavedSafely(onSaved: () -> Unit) {
        try {
            onSaved()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Ошибка закрытия диалога не является ошибкой сохранения.
        }
    }

    @Suppress("TooGenericExceptionCaught", "SwallowedException")
    private fun onArchivedSafely(
        onArchived: (Drug) -> Unit,
        drug: Drug,
    ) {
        try {
            onArchived(drug)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Ошибка навигации не является ошибкой архивирования.
        }
    }

    /** Архивирует пользовательский препарат; встроенные удалять/архивировать нельзя. */
    @Suppress("ReturnCount", "TooGenericExceptionCaught", "SwallowedException")
    fun delete(onArchived: (Drug) -> Unit) {
        val drug = state.value.drug ?: return
        if (deleteInFlight) return
        if (drug.isBuiltIn) {
            form.update { it.copy(deleteResult = ArchiveResult.BuiltIn, deleteFailed = false) }
            return
        }
        form.update { it.copy(deleteResult = null, deleteFailed = false) }
        deleteInFlight = true
        viewModelScope.launch {
            var archived = false
            try {
                val result = repository.delete(drug.id)
                form.update { it.copy(deleteResult = result, deleteFailed = false) }
                archived = result == ArchiveResult.Archived
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                form.update { it.copy(deleteResult = null, deleteFailed = true) }
            } finally {
                deleteInFlight = false
            }
            if (archived) {
                onArchivedSafely(onArchived, drug)
            }
        }
    }

    private fun buildState(
        drug: Drug?,
        weight: BigDecimal?,
        formState: CalculatorForm,
        folders: List<Folder>,
        drugFolderIds: Set<String>,
    ): CalculatorUiState {
        if (drug == null) return CalculatorUiState(isLoaded = true)

        val scheme = drug.defaultScheme
        val preset = drug.presets.firstOrNull { it.id == formState.presetId } ?: drug.defaultPreset
        val schemeUnit = scheme?.amountUnit
        val concentration = preset?.concentrationIn(schemeUnit)
        val values = computeValues(formState, scheme, concentration, weight)
        val range = computeRange(scheme, values.doseValue)

        return CalculatorUiState(
            isLoaded = true,
            drug = drug,
            scheme = scheme,
            preset = preset,
            weight = weight,
            source = formState.source,
            concentration = concentration,
            unitMismatch = isUnitMismatch(preset, schemeUnit),
            displayDose = values.displayDose,
            displayRate = values.displayRate,
            displayResult = values.displayResult,
            resultValue = values.resultValue,
            doseValue = values.doseValue,
            rateValue = values.rateValue,
            resultIsRate = values.resultIsRate,
            aboveRange = range.above,
            belowRange = range.below,
            folders = folders,
            drugFolderIds = drugFolderIds,
            saveError = formState.saveError,
            presetConflict = formState.presetConflict,
            deleteResult = formState.deleteResult,
            deleteFailed = formState.deleteFailed,
            hardLimits = values.hardLimits,
        )
    }
}
