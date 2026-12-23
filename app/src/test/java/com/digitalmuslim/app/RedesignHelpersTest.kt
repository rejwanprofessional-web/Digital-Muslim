package com.digitalmuslim.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class RedesignHelpersTest {
    // ── Qibla bearing & heading math ─────────────────────────────────────────

    @Test
    fun qiblaBearingFromWestBengalPointsWestNorthwest() {
        val bearing = calculateQiblaBearing(22.19, 88.42)
        assertTrue("Expected bearing around 278° from West Bengal, got $bearing", bearing in 274f..282f)
    }

    @Test
    fun qiblaBearingFromLondonPointsEastSoutheast() {
        val bearing = calculateQiblaBearing(51.5074, -0.1278)
        assertTrue("Expected bearing around 119° from London, got $bearing", bearing in 115f..123f)
    }

    @Test
    fun normalizeAndDeclinationWrapCleanly() {
        assertEquals(350f, normalizeAngleDeg(-10f), 0.01f)
        assertEquals(10f, normalizeAngleDeg(370f), 0.01f)
        assertEquals(355f, applyMagneticDeclination(350f, 5f), 0.01f)
        assertEquals(2f, applyMagneticDeclination(358f, 4f), 0.01f)
        assertEquals(358f, applyMagneticDeclination(2f, -4f), 0.01f)
    }

    @Test
    fun relativeQiblaAndSignedTurnAnglesHandleWrapAround() {
        // Bearing 278° while facing North (0°) -> turn left 82°
        val relNorth = computeRelativeQiblaAngle(278f, 0f)
        assertEquals(278f, relNorth, 0.01f)
        assertEquals(-82f, computeSignedTurnAngle(relNorth), 0.01f)

        // Bearing 278° while facing 278° -> aligned (0°)
        assertEquals(0f, computeSignedTurnAngle(computeRelativeQiblaAngle(278f, 278f)), 0.01f)

        // Bearing 10° while facing 350° -> turn right 20°
        val relWrap = computeRelativeQiblaAngle(10f, 350f)
        assertEquals(20f, relWrap, 0.01f)
        assertEquals(20f, computeSignedTurnAngle(relWrap), 0.01f)

        // Bearing 350° while facing 10° -> turn left 20°
        assertEquals(-20f, computeSignedTurnAngle(computeRelativeQiblaAngle(350f, 10f)), 0.01f)
    }

    @Test
    fun cardinalDirectionMapsDegreesCorrectly() {
        assertEquals("N", cardinalDirection(0f, false))
        assertEquals("E", cardinalDirection(90f, false))
        assertEquals("S", cardinalDirection(180f, false))
        assertEquals("W", cardinalDirection(270f, false))
        assertEquals("W", cardinalDirection(278f, false))
        assertEquals("পশ্চিম", cardinalDirection(278f, true))
    }

    // ── True Solar sunrise / sunset & latitude ───────────────────────────────

    @Test
    fun solarCalculationProducesValidSunriseSunsetAndDuration() {
        val tz = TimeZone.getTimeZone("Asia/Kolkata")
        val cal = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 22, 12, 0, 0)
        }
        val solar = SolarCalculationHelper.calculate(cal.timeInMillis, 22.19, 88.42, tz)
        assertTrue(solar.isValid)
        assertTrue(solar.sunriseMs != null && solar.sunsetMs != null)
        assertTrue(solar.sunsetMs!! > solar.sunriseMs!!)
        val hours = (solar.daylightDurationMs ?: 0L) / 3_600_000.0
        assertTrue("Expected ~10.7h winter daylight at 22.19°N, got $hours", hours in 10.0..11.5)
    }

    @Test
    fun solarCalculationReturnsInvalidForBadCoordsAndPolarWinter() {
        val tz = TimeZone.getTimeZone("UTC")
        val dec = Calendar.getInstance(tz).apply { set(2026, Calendar.DECEMBER, 21, 12, 0, 0) }
        assertFalse(SolarCalculationHelper.calculate(dec.timeInMillis, 99.0, 0.0, tz).isValid)
        assertFalse(SolarCalculationHelper.calculate(dec.timeInMillis, 80.0, 10.0, tz).isValid)
    }

    @Test
    fun latitudeFormattingShowsHemisphere() {
        assertEquals("22.19° N", SolarCalculationHelper.formatLatitude(22.19))
        assertEquals("33.87° S", SolarCalculationHelper.formatLatitude(-33.87))
        assertEquals("—", SolarCalculationHelper.formatLatitude(Double.NaN))
    }

    // ── Daily Hadith & Hijri verification ────────────────────────────────────

    @Test
    fun dailyHadithIndexIsWithinValidRangeAndCyclesDaily() {
        val cal1 = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 22, 10, 0, 0) }
        val cal2 = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 23, 10, 0, 0) }
        val n1 = DailyHadithRepository.hadithNumberForDate(cal1.timeInMillis)
        val n2 = DailyHadithRepository.hadithNumberForDate(cal2.timeInMillis)
        assertTrue(n1 in 1..42)
        assertTrue(n2 in 1..42)
        assertTrue("Expected consecutive days to select different Hadith", n1 != n2)
    }

    @Test
    fun civilHijriHandlesYearBoundaryCleanly() {
        val dec31 = civilHijri(2026, 12, 31)
        val jan1 = civilHijri(2027, 1, 1)
        assertTrue(dec31.second in 1..12 && dec31.third in 1..30)
        assertTrue(jan1.second in 1..12 && jan1.third in 1..30)
        assertTrue(
            "Expected Jan 1 to advance 1 day from Dec 31",
            jan1 != dec31
        )
    }

    @Test
    fun countdownFormattingHandlesHoursAndMinutes() {
        assertEquals("1h 05m", PrayerScheduleHelper.formatCountdown((65 * 60) * 1000L))
        assertEquals("04m 30s", PrayerScheduleHelper.formatCountdown((4 * 60 + 30) * 1000L))
        assertEquals("00m 00s", PrayerScheduleHelper.formatCountdown(-5000L))
    }
}
