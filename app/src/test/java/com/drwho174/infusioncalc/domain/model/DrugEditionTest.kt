package com.drwho174.infusioncalc.domain.model

import com.drwho174.infusioncalc.engine.AmountUnit
import com.drwho174.infusioncalc.engine.TimeBase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class DrugEditionTest {
    @Test
    fun `user edition remaps ids and preserves all fields`() {
        val source = sourceDrug()

        val copy = source.toUserEdition(newId = "copy-id")

        assertEquals("copy-id", copy.id)
        assertFalse(copy.isBuiltIn)
        assertEquals(source.id, copy.derivedFromId)
        assertEquals(1, copy.revision)
        assertEquals(Verification.USER, copy.verification)
        assertEquals(source.nameRu, copy.nameRu)
        assertEquals(source.nameEn, copy.nameEn)
        assertEquals(source.drugClass, copy.drugClass)
        assertEquals(source.highAlert, copy.highAlert)
        assertEquals(source.route, copy.route)
        assertEquals(source.notes, copy.notes)
        assertEquals(source.incompatibilities, copy.incompatibilities)
        assertEquals(source.catalogVersion, copy.catalogVersion)
        assertEquals(source.archived, copy.archived)

        assertSchemes(source, copy)
        assertPresets(source, copy)
    }

    private fun assertSchemes(
        source: Drug,
        copy: Drug,
    ) {
        assertEquals(2, copy.schemes.size)
        assertTrue(copy.schemes.none { it.id in source.schemes.map { original -> original.id } })
        assertTrue(copy.schemes.all { it.drugId == "copy-id" })
        val first = copy.schemes.single { it.doseMin?.compareTo(BigDecimal("0.1")) == 0 }
        val second = copy.schemes.single { it.doseMin?.compareTo(BigDecimal("1")) == 0 }
        assertEquals(AmountUnit.MCG, first.amountUnit)
        assertTrue(first.perKg)
        assertEquals(TimeBase.PER_MINUTE, first.perTime)
        assertEquals(BigDecimal("0.1"), first.doseMin)
        assertEquals(BigDecimal("2"), first.doseMax)
        assertEquals(BigDecimal("0.005"), first.titrationStep)
        assertEquals(BigDecimal("0.02"), first.maxDose)
        assertEquals(BigDecimal("120"), first.maxRate)
        assertEquals(0, first.schemeOrder)
        assertEquals(3, first.roundingOverride)
        assertEquals(0, first.doseDecimals)
        assertEquals(6, first.rateDecimals)
        assertTrue(first.editedByUser)
        assertEquals("Поддержание", first.indication)
        assertEquals(AmountUnit.MG, second.amountUnit)
        assertFalse(second.perKg)
        assertEquals(TimeBase.PER_HOUR, second.perTime)
        assertEquals(BigDecimal("1"), second.doseMin)
        assertEquals(null, second.doseMax)
        assertEquals(BigDecimal("0.5"), second.titrationStep)
        assertEquals(BigDecimal("2"), second.maxDose)
        assertEquals(BigDecimal("40"), second.maxRate)
        assertEquals(1, second.schemeOrder)
        assertEquals(2, second.roundingOverride)
        assertFalse(second.editedByUser)
        assertEquals(second.id, copy.defaultSchemeId)
    }

    private fun assertPresets(
        source: Drug,
        copy: Drug,
    ) {
        assertEquals(3, copy.presets.size)
        assertTrue(copy.presets.none { it.id in source.presets.map { original -> original.id } })
        assertTrue(copy.presets.all { it.drugId == "copy-id" })
        val defaultPreset = copy.presets.single { it.isDefault }
        assertNotEquals(source.presets.single { it.isDefault }.id, defaultPreset.id)
        assertEquals(ConcentrationMode.MASS_VOLUME, defaultPreset.mode)
        assertEquals(BigDecimal("160"), defaultPreset.amount)
        assertEquals(AmountUnit.MG, defaultPreset.amountUnit)
        assertEquals(BigDecimal("1000"), defaultPreset.volumeMl)
        assertEquals("default", defaultPreset.label)
        val readyPreset = copy.presets.single { it.mode == ConcentrationMode.READY }
        assertEquals(BigDecimal("2"), readyPreset.amount)
        assertFalse(readyPreset.isDefault)
        assertEquals("ready", readyPreset.label)
        val ampoulePreset = copy.presets.single { it.mode == ConcentrationMode.AMPOULE }
        assertEquals(BigDecimal("5"), ampoulePreset.ampouleConcentration)
        assertEquals(BigDecimal("10"), ampoulePreset.ampouleVolumeMl)
        assertEquals(BigDecimal("50"), ampoulePreset.volumeMl)
        assertFalse(ampoulePreset.isDefault)
        assertEquals("ampoule", ampoulePreset.label)
    }

    @Test
    fun `updated edition keeps target ids and does not restore deleted items`() {
        val source = sourceDrug()
        val created = source.createUserEdition(newId = "copy-id")
        val target =
            created.drug.copy(
                schemes = created.drug.schemes.filterNot { it.doseMin?.compareTo(BigDecimal("0.1")) == 0 },
                presets = created.drug.presets.filterNot { it.label == "ready" },
            )

        val updated =
            source.toUpdatedUserEdition(
                target = target,
                schemeIds = created.schemeIds,
                presetIds = created.presetIds,
            )

        assertEquals("copy-id", updated.id)
        assertEquals("source-id", updated.derivedFromId)
        assertEquals(2, updated.revision)
        assertEquals(1, updated.schemes.size)
        assertEquals(created.schemeIds["s2"], updated.schemes.single().id)
        assertEquals(created.schemeIds["s2"], updated.defaultSchemeId)
        assertEquals(2, updated.presets.size)
        assertTrue(updated.presets.none { it.label == "ready" })
        assertEquals(
            created.presetIds["p1"],
            updated.presets.single { it.label == "default" }.id,
        )
    }

    @Test
    fun `null default scheme id falls back to minimal scheme order`() {
        val source = sourceDrug().copy(defaultSchemeId = null)

        val copy = source.toUserEdition(newId = "copy-id")

        assertEquals(copy.schemes.minByOrNull { it.schemeOrder }?.id, copy.defaultSchemeId)
    }

    @Test
    fun `missing default scheme id falls back to minimal scheme order`() {
        val source = sourceDrug().copy(defaultSchemeId = "missing")

        val copy = source.toUserEdition(newId = "copy-id")

        assertEquals(copy.schemes.minByOrNull { it.schemeOrder }?.id, copy.defaultSchemeId)
    }

    @Test
    fun `empty schemes produce null default scheme id`() {
        val source =
            sourceDrug().copy(
                defaultSchemeId = null,
                schemes = emptyList(),
                presets = emptyList(),
            )

        val copy = source.toUserEdition(newId = "copy-id")

        assertEquals(emptyList<DoseScheme>(), copy.schemes)
        assertEquals(null, copy.defaultSchemeId)
    }

    private fun sourceDrug(): Drug =
        Drug(
            id = "source-id",
            nameRu = "Норадреналин",
            nameEn = "Norepinephrine",
            drugClass = DrugClass.VASOPRESSOR,
            highAlert = true,
            route = "в/в",
            defaultSchemeId = "s2",
            isBuiltIn = true,
            verification = Verification.VERIFIED,
            notes = "Заметка",
            incompatibilities = "Несовместим",
            catalogVersion = 2,
            schemes = listOf(firstScheme(), secondScheme()),
            presets = listOf(defaultPreset(), readyPreset(), ampoulePreset()),
        )

    private fun firstScheme(): DoseScheme =
        DoseScheme(
            id = "s1",
            drugId = "source-id",
            amountUnit = AmountUnit.MCG,
            perKg = true,
            perTime = TimeBase.PER_MINUTE,
            indication = "Поддержание",
            doseMin = BigDecimal("0.1"),
            doseMax = BigDecimal("2"),
            titrationStep = BigDecimal("0.005"),
            maxDose = BigDecimal("0.02"),
            maxRate = BigDecimal("120"),
            editedByUser = true,
            schemeOrder = 0,
            roundingOverride = 3,
            doseDecimals = 0,
            rateDecimals = 6,
        )

    private fun secondScheme(): DoseScheme =
        DoseScheme(
            id = "s2",
            drugId = "source-id",
            amountUnit = AmountUnit.MG,
            perKg = false,
            perTime = TimeBase.PER_HOUR,
            doseMin = BigDecimal("1"),
            titrationStep = BigDecimal("0.5"),
            maxDose = BigDecimal("2"),
            maxRate = BigDecimal("40"),
            schemeOrder = 1,
            roundingOverride = 2,
        )

    private fun defaultPreset(): ConcentrationPreset =
        ConcentrationPreset(
            id = "p1",
            drugId = "source-id",
            mode = ConcentrationMode.MASS_VOLUME,
            amount = BigDecimal("160"),
            amountUnit = AmountUnit.MG,
            volumeMl = BigDecimal("1000"),
            isDefault = true,
            label = "default",
        )

    private fun readyPreset(): ConcentrationPreset =
        ConcentrationPreset(
            id = "p2",
            drugId = "source-id",
            mode = ConcentrationMode.READY,
            amount = BigDecimal("2"),
            amountUnit = AmountUnit.MG,
            isDefault = false,
            label = "ready",
        )

    private fun ampoulePreset(): ConcentrationPreset =
        ConcentrationPreset(
            id = "p3",
            drugId = "source-id",
            mode = ConcentrationMode.AMPOULE,
            amountUnit = AmountUnit.MG,
            volumeMl = BigDecimal("50"),
            ampouleConcentration = BigDecimal("5"),
            ampouleVolumeMl = BigDecimal("10"),
            isDefault = false,
            label = "ampoule",
        )
}
