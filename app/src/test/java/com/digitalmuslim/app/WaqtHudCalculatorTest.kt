package com.digitalmuslim.app

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class WaqtHudCalculatorTest {

    private val ist = TimeZone.getTimeZone("Asia/Kolkata")
    private val lat = 22.19
    private val lon = 88.42
    private var previousTz: TimeZone? = null

    @Before
    fun setUp() {
        previousTz = TimeZone.getDefault()
        TimeZone.setDefault(ist)
    }

    @After
    fun tearDown() {
        previousTz?.let { TimeZone.setDefault(it) }
    }

    private fun at(year: Int, month: Int, day: Int, hour: Int, minute: Int, second: Int = 0): Long {
        return Calendar.getInstance(ist).apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, second)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun formatRemaining_neverUsesPercentageAndFormatsCorrectly() {
        assertEquals("02h 35m", WaqtHudPrayerCalculator.formatRemaining((2 * 60 + 35) * 60_000L))
        assertEquals("01h 12m", WaqtHudPrayerCalculator.formatRemaining((1 * 60 + 12) * 60_000L))
        assertEquals("45m", WaqtHudPrayerCalculator.formatRemaining(45 * 60_000L))
        assertEquals("08m", WaqtHudPrayerCalculator.formatRemaining(8 * 60_000L))
        assertEquals("01m", WaqtHudPrayerCalculator.formatRemaining(40_000L))
        assertEquals("00m", WaqtHudPrayerCalculator.formatRemaining(0L))
        assertFalse(WaqtHudPrayerCalculator.formatRemaining(120_000L).contains("%"))
    }

    @Test
    fun resolveSizeMode_returnsCorrectAdaptiveTier() {
        assertEquals(WaqtHudSizeMode.LARGE, WaqtHudPrayerCalculator.resolveSizeMode(320, 210))
        assertEquals(WaqtHudSizeMode.LARGE, WaqtHudPrayerCalculator.resolveSizeMode(280, 160))
        assertEquals(WaqtHudSizeMode.MEDIUM, WaqtHudPrayerCalculator.resolveSizeMode(240, 120))
        assertEquals(WaqtHudSizeMode.MEDIUM, WaqtHudPrayerCalculator.resolveSizeMode(320, 100))
        assertEquals(WaqtHudSizeMode.COMPACT, WaqtHudPrayerCalculator.resolveSizeMode(160, 100))
    }

    @Test
    fun compute_dhuhrIntervalHasCorrectProgressAndFiveSlots() {
        val state = WaqtHudPrayerCalculator.compute(
            nowMs = at(2026, 12, 23, 13, 0),
            latitude = lat,
            longitude = lon,
            timeZone = ist
        )
        assertNotNull(state)
        state!!
        assertEquals("dhuhr", state.activeId)
        assertEquals("DHUHR", state.activeEnglishName)
        assertEquals(5, state.slots.size)
        assertEquals(1, state.slots.count { it.isActive })
        assertTrue(state.progress in 0.05f..0.95f)
        assertFalse(state.isEmergency)
    }

    @Test
    fun compute_overnightAfterIshaPointsToNextDayFajr() {
        val state = WaqtHudPrayerCalculator.compute(
            nowMs = at(2026, 12, 23, 23, 30),
            latitude = lat,
            longitude = lon,
            timeZone = ist
        )
        assertNotNull(state)
        state!!
        assertEquals("isha", state.activeId)
        assertEquals("ISHA", state.activeEnglishName)
        assertTrue(state.intervalEndMs > state.intervalStartMs)
        assertTrue(state.progress in 0.1f..0.9f)
    }

    @Test
    fun compute_beforeFajrContinuesYesterdayIshaInterval() {
        val state = WaqtHudPrayerCalculator.compute(
            nowMs = at(2026, 12, 23, 3, 0),
            latitude = lat,
            longitude = lon,
            timeZone = ist
        )
        assertNotNull(state)
        state!!
        assertEquals("isha", state.activeId)
        assertEquals("ISHA", state.activeEnglishName)
        assertTrue(state.intervalStartMs < at(2026, 12, 23, 0, 0))
        assertTrue(state.intervalEndMs > at(2026, 12, 23, 3, 0))
        assertTrue(state.progress in 0.5f..0.99f)
    }

    @Test
    fun compute_emergencyModeTriggersOnlyInFinalFiveMinutes() {
        val base = WaqtHudPrayerCalculator.compute(
            nowMs = at(2026, 12, 23, 12, 0),
            latitude = lat,
            longitude = lon,
            timeZone = ist
        )!!
        val boundary = base.intervalEndMs

        val sixMinsBefore = WaqtHudPrayerCalculator.compute(
            nowMs = boundary - 6 * 60_000L,
            latitude = lat,
            longitude = lon,
            timeZone = ist
        )!!
        assertFalse(sixMinsBefore.isEmergency)

        val fiveMinsBefore = WaqtHudPrayerCalculator.compute(
            nowMs = boundary - 5 * 60_000L,
            latitude = lat,
            longitude = lon,
            timeZone = ist
        )!!
        assertTrue(fiveMinsBefore.isEmergency)
        assertEquals("05m", fiveMinsBefore.remainingText)

        val oneMinBefore = WaqtHudPrayerCalculator.compute(
            nowMs = boundary - 60_000L,
            latitude = lat,
            longitude = lon,
            timeZone = ist
        )!!
        assertTrue(oneMinBefore.isEmergency)
        assertEquals("01m", oneMinBefore.remainingText)

        val atNextBoundary = WaqtHudPrayerCalculator.compute(
            nowMs = boundary,
            latitude = lat,
            longitude = lon,
            timeZone = ist
        )!!
        assertFalse(atNextBoundary.isEmergency)
        assertTrue(atNextBoundary.activeId != fiveMinsBefore.activeId)
    }

    @Test
    fun compute_bengaliModeKeepsEnglishPrayerNameInsideRing() {
        val state = WaqtHudPrayerCalculator.compute(
            nowMs = at(2026, 12, 23, 13, 0),
            latitude = lat,
            longitude = lon,
            bangla = true,
            timeZone = ist
        )!!
        assertEquals("DHUHR", state.activeEnglishName)
        assertEquals("যোহর", state.activeDisplayName)
        assertEquals("যোহর", state.slots.first { it.isActive }.displayName)
    }
}
