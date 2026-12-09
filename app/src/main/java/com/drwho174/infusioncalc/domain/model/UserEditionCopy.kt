package com.drwho174.infusioncalc.domain.model

import java.util.UUID

/** Результат создания копии с картой соответствия исходных и новых ID. */
internal data class UserEditionCopy(
    val drug: Drug,
    val schemeIds: Map<String, String>,
    val presetIds: Map<String, String>,
)

/**
 * Создаёт пользовательскую редакцию препарата.
 *
 * ID схем и пресетов обязательно пересоздаются: в Room это первичные ключи,
 * и повторное использование ID перезаписало бы строки исходного препарата.
 */
internal fun Drug.createUserEdition(newId: String = UUID.randomUUID().toString()): UserEditionCopy {
    val schemeIds = schemes.associate { it.id to UUID.randomUUID().toString() }
    val presetIds = presets.associate { it.id to UUID.randomUUID().toString() }
    val newSchemes = schemes.map { it.copy(id = schemeIds.getValue(it.id), drugId = newId) }
    val newPresets = presets.map { it.copy(id = presetIds.getValue(it.id), drugId = newId) }
    val newDefaultSchemeId =
        defaultScheme?.let { schemeIds[it.id] }
            ?: newSchemes.minByOrNull { it.schemeOrder }?.id
    return UserEditionCopy(
        drug =
            copy(
                id = newId,
                isBuiltIn = false,
                derivedFromId = id,
                revision = 1,
                verification = Verification.USER,
                schemes = newSchemes,
                presets = newPresets,
                defaultSchemeId = newDefaultSchemeId,
                updatedAt = System.currentTimeMillis(),
            ),
        schemeIds = schemeIds,
        presetIds = presetIds,
    )
}

internal fun Drug.toUserEdition(newId: String = UUID.randomUUID().toString()): Drug = createUserEdition(newId).drug

/**
 * Добавляет в существующую редакцию только новые пресеты из [this] (черновика built-in).
 * Поля редакции, её схемы и существующие пресеты не перезаписываются.
 */
internal fun Drug.addPresetsToUserEdition(
    target: Drug,
    presetIds: Map<String, String>,
): Drug {
    val knownSourcePresetIds = presetIds.keys
    val existingValues = target.presets.toSet()
    val additions =
        presets
            .filter { it.id !in knownSourcePresetIds }
            .map { it.copy(id = UUID.randomUUID().toString(), drugId = target.id) }
            .filterNot { candidate -> existingValues.any { it.sameConcentration(candidate) } }
    if (additions.isEmpty()) return target
    return target.copy(
        presets = target.presets + additions,
        revision = target.revision + 1,
        updatedAt = System.currentTimeMillis(),
    )
}

private fun ConcentrationPreset.sameConcentration(other: ConcentrationPreset): Boolean =
    mode == other.mode &&
        amount == other.amount &&
        amountUnit == other.amountUnit &&
        volumeMl == other.volumeMl &&
        ampouleConcentration == other.ampouleConcentration &&
        ampouleVolumeMl == other.ampouleVolumeMl

/**
 * Обновляет существующую пользовательскую копию текущим состоянием формы.
 *
 * [schemeIds]/[presetIds] — карта «исходный ID built-in → ID копии»,
 * сохранённая при создании копии в текущем процессе. Благодаря ей ID
 * существующих элементов копии сохраняются, новые элементы получают свои ID,
 * а элементы, отсутствующие в форме, удаляются и не восстанавливаются.
 */
internal fun Drug.toUpdatedUserEdition(
    target: Drug,
    schemeIds: Map<String, String>,
    presetIds: Map<String, String>,
): Drug {
    val targetSchemeIds = target.schemes.map { it.id }.toSet()
    val targetPresetIds = target.presets.map { it.id }.toSet()
    val newSchemes =
        schemes.mapNotNull { draft ->
            val existingId = schemeIds[draft.id]
            when {
                existingId == null -> draft.copy(drugId = target.id)
                existingId in targetSchemeIds -> draft.copy(id = existingId, drugId = target.id)
                else -> null
            }
        }
    val newPresets =
        presets.mapNotNull { draft ->
            val existingId = presetIds[draft.id]
            when {
                existingId == null -> draft.copy(drugId = target.id)
                existingId in targetPresetIds -> draft.copy(id = existingId, drugId = target.id)
                else -> null
            }
        }
    val newDefaultSchemeId =
        defaultSchemeId
            ?.let { schemeIds[it] ?: it }
            ?.takeIf { id -> newSchemes.any { it.id == id } }
            ?: newSchemes.minByOrNull { it.schemeOrder }?.id
    return copy(
        id = target.id,
        isBuiltIn = false,
        derivedFromId = target.derivedFromId ?: id,
        revision = target.revision + 1,
        verification = Verification.USER,
        catalogVersion = target.catalogVersion,
        archived = target.archived,
        schemes = newSchemes,
        presets = newPresets,
        defaultSchemeId = newDefaultSchemeId,
        updatedAt = System.currentTimeMillis(),
    )
}
