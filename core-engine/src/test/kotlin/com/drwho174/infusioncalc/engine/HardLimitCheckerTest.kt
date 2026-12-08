package com.drwho174.infusioncalc.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class HardLimitCheckerTest {
    @Test
    fun `not set is distinct from within and unavailable`() {
        assertEquals(
            HardLimitStatus.NotSet,
            HardLimitChecker.checkDose(BigDecimal("1"), null),
        )
        assertEquals(
            HardLimitStatus.NotSet,
            HardLimitChecker.checkRate(BigDecimal("1"), null),
        )
        assertEquals(
            HardLimitStatus.NotSet,
            HardLimitChecker.checkDose(null, null),
        )
    }

    @Test
    fun `dose below limit is within`() {
        assertWithin(
            HardLimitChecker.checkDose(BigDecimal("0.4"), BigDecimal("0.5")),
            "0.4",
            "0.5",
        )
    }

    @Test
    fun `dose equal to limit is allowed`() {
        assertWithin(
            HardLimitChecker.checkDose(BigDecimal("0.5"), BigDecimal("0.5")),
            "0.5",
            "0.5",
        )
        assertWithin(
            HardLimitChecker.checkDose(BigDecimal("0.50"), BigDecimal("0.5")),
            "0.50",
            "0.5",
        )
    }

    @Test
    fun `dose above limit is exceeded`() {
        val status = HardLimitChecker.checkDose(BigDecimal("0.5001"), BigDecimal("0.5"))
        assertTrue(status is HardLimitStatus.Exceeded)
        assertEquals(0, BigDecimal("0.5001").compareTo((status as HardLimitStatus.Exceeded).actual))
        assertEquals(0, BigDecimal("0.5").compareTo(status.limit))
    }

    @Test
    fun `per kg and absolute doses use the same passed dimension`() {
        assertWithin(
            HardLimitChecker.checkDose(BigDecimal("0.1"), BigDecimal("0.1")),
            "0.1",
            "0.1",
        )
        assertWithin(
            HardLimitChecker.checkDose(BigDecimal("2"), BigDecimal("2")),
            "2",
            "2",
        )
    }

    @Test
    fun `different time bases and amount units are not converted by checker`() {
        assertWithin(
            HardLimitChecker.checkDose(BigDecimal("10"), BigDecimal("10")),
            "10",
            "10",
        )
        assertWithin(
            HardLimitChecker.checkDose(BigDecimal("0.005"), BigDecimal("0.005")),
            "0.005",
            "0.005",
        )
    }

    @Test
    fun `very small values keep BigDecimal precision`() {
        val actual = BigDecimal("0.0000000001001")
        val limit = BigDecimal("0.0000000001")
        val status = HardLimitChecker.checkDose(actual, limit)

        assertTrue(status is HardLimitStatus.Exceeded)
        assertEquals(0, actual.compareTo((status as HardLimitStatus.Exceeded).actual))
    }

    @Test
    fun `invalid dose limit is reported separately`() {
        assertEquals(
            HardLimitStatus.InvalidLimit(BigDecimal.ZERO),
            HardLimitChecker.checkDose(BigDecimal("1"), BigDecimal.ZERO),
        )
        assertEquals(
            HardLimitStatus.InvalidLimit(BigDecimal("-1")),
            HardLimitChecker.checkDose(BigDecimal("1"), BigDecimal("-1")),
        )
    }

    @Test
    fun `missing calculated dose with a set limit is unavailable`() {
        assertEquals(
            HardLimitStatus.Unavailable,
            HardLimitChecker.checkDose(null, BigDecimal("1")),
        )
    }

    @Test
    fun `rate below equal and above limit`() {
        assertWithin(
            HardLimitChecker.checkRate(BigDecimal("99.9"), BigDecimal("100")),
            "99.9",
            "100",
        )
        assertWithin(
            HardLimitChecker.checkRate(BigDecimal("100"), BigDecimal("100")),
            "100",
            "100",
        )
        assertTrue(
            HardLimitChecker.checkRate(BigDecimal("100.01"), BigDecimal("100")) is HardLimitStatus.Exceeded,
        )
    }

    @Test
    fun `invalid rate limit is reported separately`() {
        assertEquals(
            HardLimitStatus.InvalidLimit(BigDecimal.ZERO),
            HardLimitChecker.checkRate(BigDecimal("1"), BigDecimal.ZERO),
        )
        assertEquals(
            HardLimitStatus.InvalidLimit(BigDecimal("-0.1")),
            HardLimitChecker.checkRate(BigDecimal("1"), BigDecimal("-0.1")),
        )
    }

    @Test
    fun `missing calculated rate with a set limit is unavailable`() {
        assertEquals(
            HardLimitStatus.Unavailable,
            HardLimitChecker.checkRate(null, BigDecimal("100")),
        )
    }

    @Test
    fun `both limits not set`() {
        val result = HardLimitChecker.check(null, null, null, null)

        assertEquals(HardLimitStatus.NotSet, result.maxDose)
        assertEquals(HardLimitStatus.NotSet, result.maxRate)
        assertFalse(result.hasViolation)
    }

    @Test
    fun `only max dose exceeded`() {
        val result =
            HardLimitChecker.check(
                actualDose = BigDecimal("0.6"),
                maxDose = BigDecimal("0.5"),
                actualRate = BigDecimal("100"),
                maxRate = BigDecimal("100"),
            )

        assertTrue(result.maxDose is HardLimitStatus.Exceeded)
        assertWithin(result.maxRate, "100", "100")
        assertTrue(result.hasViolation)
    }

    @Test
    fun `only max rate exceeded`() {
        val result =
            HardLimitChecker.check(
                actualDose = BigDecimal("0.5"),
                maxDose = BigDecimal("0.5"),
                actualRate = BigDecimal("100.1"),
                maxRate = BigDecimal("100"),
            )

        assertWithin(result.maxDose, "0.5", "0.5")
        assertTrue(result.maxRate is HardLimitStatus.Exceeded)
        assertTrue(result.hasViolation)
    }

    @Test
    fun `both max dose and max rate exceeded`() {
        val result =
            HardLimitChecker.check(
                actualDose = BigDecimal("0.6"),
                maxDose = BigDecimal("0.5"),
                actualRate = BigDecimal("100.1"),
                maxRate = BigDecimal("100"),
            )

        assertTrue(result.maxDose is HardLimitStatus.Exceeded)
        assertTrue(result.maxRate is HardLimitStatus.Exceeded)
        assertTrue(result.hasViolation)
    }

    @Test
    fun `neither limit exceeded`() {
        val result =
            HardLimitChecker.check(
                actualDose = BigDecimal("0.5"),
                maxDose = BigDecimal("0.5"),
                actualRate = BigDecimal("100"),
                maxRate = BigDecimal("100"),
            )

        assertWithin(result.maxDose, "0.5", "0.5")
        assertWithin(result.maxRate, "100", "100")
        assertFalse(result.hasViolation)
    }

    @Test
    fun `checker does not modify raw values or rely on display precision`() {
        val actualDose = BigDecimal("0.0050000001")
        val maxDose = BigDecimal("0.005")
        val actualRate = BigDecimal("100.0000001")
        val maxRate = BigDecimal("100")

        val result = HardLimitChecker.check(actualDose, maxDose, actualRate, maxRate)

        assertEquals(0, actualDose.compareTo(BigDecimal("0.0050000001")))
        assertEquals(0, maxDose.compareTo(BigDecimal("0.005")))
        assertTrue(result.maxDose is HardLimitStatus.Exceeded)
        assertTrue(result.maxRate is HardLimitStatus.Exceeded)
    }

    private fun assertWithin(
        status: HardLimitStatus,
        actual: String,
        limit: String,
    ) {
        assertTrue("expected Within but was $status", status is HardLimitStatus.Within)
        val within = status as HardLimitStatus.Within
        assertEquals(0, BigDecimal(actual).compareTo(within.actual))
        assertEquals(0, BigDecimal(limit).compareTo(within.limit))
    }
}
