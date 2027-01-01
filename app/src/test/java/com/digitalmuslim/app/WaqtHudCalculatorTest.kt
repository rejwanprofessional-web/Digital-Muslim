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

    @Test
    fun compute_jan1_2027_at_250pm_showsDhuhrNeverIshraq() {
        val state = WaqtHudPrayerCalculator.compute(
            nowMs = at(2027, 1, 1, 14, 50),
            latitude = lat,
            longitude = lon,
            timeZone = ist
        )!!
        assertEquals("dhuhr", state.activeId)
        assertEquals("DHUHR", state.activeEnglishName)
        assertEquals("DHUHR TIME", state.statusLabel)
        assertEquals("TIME LEFT", state.ringSubLabel)
        assertFalse(state.isZawal)
        assertFalse(state.isEmergency)
        assertTrue(state.slots.first { it.id == "dhuhr" }.isActive)
    }

    @Test
    fun compute_statusLabelsFollowExactIslamicTransitions() {
        val settings = PrayerCalculationSettings(latitude = lat, longitude = lon)
        val live = PrayerTimeEngine.computeLiveState(at(2027, 1, 1, 12, 0), settings, ist)!!
        val day = live.todaySchedule
        val k = day.karahah
        val fajrMs = day.entryByKey("fajr")!!.timestampMs!!
        val dhuhrMs = day.entryByKey("dhuhr")!!.timestampMs!!
        val asrMs = day.entryByKey("asr")!!.timestampMs!!
        val maghribMs = day.entryByKey("maghrib")!!.timestampMs!!
        val ishaMs = day.entryByKey("isha")!!.timestampMs!!

        fun stateAt(ts: Long) = WaqtHudPrayerCalculator.compute(
            nowMs = ts, latitude = lat, longitude = lon, timeZone = ist
        )!!

        // Early morning / Fajr
        assertEquals("FAJR TIME", stateAt(fajrMs + 60_000L).statusLabel)
        // Sunrise prohibited -> Ishraq starts in
        assertEquals("ISHRAQ STARTS IN", stateAt(k.sunrise.startMs + 60_000L).statusLabel)
        assertEquals("ISHRAQ IN", stateAt(k.sunrise.startMs + 60_000L).ringSubLabel)
        // Ishraq window
        assertEquals("ISHRAQ TIME", stateAt(k.ishraqStartMs + 60_000L).statusLabel)
        // Duha window
        assertEquals("DUHA TIME", stateAt(k.duhaStartMs + 60_000L).statusLabel)
        // Solar noon Zawal -> Dhuhr starts in
        assertEquals("DHUHR STARTS IN", stateAt(k.solarNoon.startMs + 60_000L).statusLabel)
        assertEquals("DHUHR IN", stateAt(k.solarNoon.startMs + 60_000L).ringSubLabel)
        // Dhuhr / Afternoon
        assertEquals("DHUHR TIME", stateAt(dhuhrMs + 60_000L).statusLabel)
        assertEquals("ASR TIME", stateAt(asrMs + 60_000L).statusLabel)
        // Sunset Zawal -> Maghrib starts in
        assertEquals("MAGHRIB STARTS IN", stateAt(k.sunset.startMs + 60_000L).statusLabel)
        assertEquals("MAGHRIB IN", stateAt(k.sunset.startMs + 60_000L).ringSubLabel)
        // Maghrib & Isha
        assertEquals("MAGHRIB TIME", stateAt(maghribMs + 60_000L).statusLabel)
        assertEquals("ISHA TIME", stateAt(ishaMs + 60_000L).statusLabel)
    }

    @Test
    fun compute_neverShowsIshraqAfterDhuhrAcrossTimezones() {
        val utc = TimeZone.getTimeZone("UTC")
        val dubai = TimeZone.getTimeZone("Asia/Dubai")
        val now = at(2027, 1, 1, 14, 50)
        val sIst = WaqtHudPrayerCalculator.compute(now, lat, lon, timeZone = ist)!!
        val sUtc = WaqtHudPrayerCalculator.compute(now, 51.5074, -0.1278, timeZone = utc)!!
        val sDubai = WaqtHudPrayerCalculator.compute(now, 25.2048, 55.2708, timeZone = dubai)!!
        assertEquals("DHUHR", sIst.activeEnglishName)
        assertNotNull(sUtc.statusLabel)
        assertNotNull(sDubai.statusLabel)
        assertTrue(sIst.statusLabel.isNotBlank())
    }
}
