package com.drwho174.infusioncalc.ui

import com.drwho174.infusioncalc.engine.AmountUnit
import com.drwho174.infusioncalc.engine.TimeBase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigDecimal

class FormatTest {
    @Test
    fun `scheme label russian`() {
        assertEquals(
            "мкг/кг/мин",
            schemeLabel(AmountUnit.MCG, perKg = true, perTime = TimeBase.PER_MINUTE, english = false),
        )
        assertEquals(
            "мг/ч",
            schemeLabel(AmountUnit.MG, perKg = false, perTime = TimeBase.PER_HOUR, english = false),
        )
    }

    @Test
    fun `scheme label english`() {
        assertEquals(
            "mcg/kg/min",
            schemeLabel(AmountUnit.MCG, perKg = true, perTime = TimeBase.PER_MINUTE, english = true),
        )
        assertEquals(
            "units/h",
            schemeLabel(AmountUnit.UNIT, perKg = false, perTime = TimeBase.PER_HOUR, english = true),
        )
    }

    @Test
    fun `display strips trailing zeros`() {
        assertEquals("120", BigDecimal("120.00").display())
        assertEquals("2.6", BigDecimal("2.60").display())
        assertEquals("0.005", BigDecimal("0.005").display())
        assertEquals("—", (null as BigDecimal?).display())
    }

    @Test
    fun `normalize decimal input keeps one separator`() {
        assertEquals("0.5", normalizeDecimalInputOrNull("0,5"))
        assertEquals("1.25", normalizeDecimalInputOrNull("1.2.5"))
        assertEquals("70", normalizeDecimalInputOrNull("70"))
        assertEquals("", normalizeDecimalInputOrNull("abc"))
    }

    @Test
    fun `normalize decimal input keeps leading separator`() {
        assertEquals("0.5", normalizeDecimalInputOrNull(".5"))
        assertEquals("0.5", normalizeDecimalInputOrNull(",5"))
        assertEquals("0.", normalizeDecimalInputOrNull("."))
        assertEquals("0.", normalizeDecimalInputOrNull(","))
        assertEquals("0.25", normalizeDecimalInputOrNull(".2.5"))
    }

    @Test
    fun `normalize decimal input rejects negatives`() {
        assertNull(normalizeDecimalInputOrNull("-5"))
        assertNull(normalizeDecimalInputOrNull("-0.5"))
        assertNull(normalizeDecimalInputOrNull("-.5"))
        assertNull(normalizeDecimalInputOrNull("12-5"))
        assertNull(normalizeDecimalInputOrNull("−5"))
        assertNull(normalizeDecimalInputOrNull("−0.5"))
        assertNull(normalizeDecimalInputOrNull("–5"))
    }

    @Test
    fun `normalize decimal input limits fractional digits`() {
        assertEquals("0.1234", normalizeDecimalInputOrNull("0.1234", maxFractionDigits = 4))
        assertEquals("0.1234", normalizeDecimalInputOrNull("0,1234", maxFractionDigits = 4))
        assertEquals("1234.5", normalizeDecimalInputOrNull("1234.5", maxFractionDigits = 4))
        assertEquals("0.", normalizeDecimalInputOrNull(".", maxFractionDigits = 4))
        assertEquals("0.", normalizeDecimalInputOrNull("0,", maxFractionDigits = 4))
        assertEquals("", normalizeDecimalInputOrNull("", maxFractionDigits = 4))
        assertNull(normalizeDecimalInputOrNull("0.12345", maxFractionDigits = 4))
        assertNull(normalizeDecimalInputOrNull("0,12345", maxFractionDigits = 4))
        assertNull(normalizeDecimalInputOrNull("0.12345abc", maxFractionDigits = 4))
    }

    @Test
    fun `normalize decimal input without limit keeps long fraction`() {
        assertEquals("0.123456", normalizeDecimalInputOrNull("0.123456"))
    }
}
