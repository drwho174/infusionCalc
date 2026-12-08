package com.drwho174.infusioncalc.data.local

import com.drwho174.infusioncalc.domain.model.DoseScheme
import com.drwho174.infusioncalc.engine.AmountUnit
import com.drwho174.infusioncalc.engine.TimeBase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DoseSchemeMapperTest {
    @Test
    fun `domain to entity maps precision`() {
        val entity =
            scheme(
                doseDecimals = 0,
                rateDecimals = 6,
            ).toEntity()

        assertEquals(0, entity.doseDecimals)
        assertEquals(6, entity.rateDecimals)
    }

    @Test
    fun `domain to entity keeps null precision`() {
        val entity = scheme(doseDecimals = null, rateDecimals = null).toEntity()

        assertNull(entity.doseDecimals)
        assertNull(entity.rateDecimals)
    }

    @Test
    fun `entity to domain maps precision`() {
        val domain =
            entity(
                doseDecimals = 0,
                rateDecimals = 6,
            ).toDomain()

        assertEquals(0, domain.doseDecimals)
        assertEquals(6, domain.rateDecimals)
    }

    @Test
    fun `entity to domain keeps null precision`() {
        val domain = entity(doseDecimals = null, rateDecimals = null).toDomain()

        assertNull(domain.doseDecimals)
        assertNull(domain.rateDecimals)
    }

    private fun scheme(
        doseDecimals: Int?,
        rateDecimals: Int?,
    ) = DoseScheme(
        id = "s1",
        drugId = "d1",
        amountUnit = AmountUnit.MCG,
        perKg = false,
        perTime = TimeBase.PER_MINUTE,
        doseDecimals = doseDecimals,
        rateDecimals = rateDecimals,
    )

    private fun entity(
        doseDecimals: Int?,
        rateDecimals: Int?,
    ) = DoseSchemeEntity(
        id = "s1",
        drugId = "d1",
        amountUnit = AmountUnit.MCG.name,
        perKg = false,
        perTime = TimeBase.PER_MINUTE.name,
        indication = null,
        doseMin = null,
        doseMax = null,
        titrationStep = null,
        maxDose = null,
        maxRate = null,
        editedByUser = false,
        schemeOrder = 0,
        roundingOverride = null,
        doseDecimals = doseDecimals,
        rateDecimals = rateDecimals,
    )
}
