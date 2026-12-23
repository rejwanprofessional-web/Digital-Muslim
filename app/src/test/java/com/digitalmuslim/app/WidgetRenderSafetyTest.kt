package com.digitalmuslim.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class WidgetRenderSafetyTest {
    private fun timeMs(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long {
        return Calendar.getInstance(TimeZone.getTimeZone("Asia/Kolkata")).apply {
            set(year, month, day, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun sampleEvents(): List<Pair<String, Long>> = listOf(
        "Fajr" to timeMs(2026, Calendar.DECEMBER, 23, 4, 52),
        "Dhuhr" to timeMs(2026, Calendar.DECEMBER, 23, 11, 35),
        "Asr" to timeMs(2026, Calendar.DECEMBER, 23, 15, 21),
        "Maghrib" to timeMs(2026, Calendar.DECEMBER, 23, 16, 58),
        "Isha" to timeMs(2026, Calendar.DECEMBER, 23, 18, 17),
        "Fajr" to timeMs(2026, Calendar.DECEMBER, 24, 4, 52)
    )

    @Test
    fun sanitizeCoordinateRejectsCorruptAndOutOfRangeValues() {
        assertEquals(22.19, WidgetRenderHelper.sanitizeCoordinate(null, 22.19, -90.0, 90.0), 0.0001)
        assertEquals(22.19, WidgetRenderHelper.sanitizeCoordinate("", 22.19, -90.0, 90.0), 0.0001)
        assertEquals(22.19, WidgetRenderHelper.sanitizeCoordinate("NaN", 22.19, -90.0, 90.0), 0.0001)
        assertEquals(22.19, WidgetRenderHelper.sanitizeCoordinate("Infinity", 22.19, -90.0, 90.0), 0.0001)
        assertEquals(22.19, WidgetRenderHelper.sanitizeCoordinate("-Infinity", 22.19, -90.0, 90.0), 0.0001)
        assertEquals(22.19, WidgetRenderHelper.sanitizeCoordinate("91.5", 22.19, -90.0, 90.0), 0.0001)
        assertEquals(88.42, WidgetRenderHelper.sanitizeCoordinate("181.0", 88.42, -180.0, 180.0), 0.0001)
        assertEquals(22.5726, WidgetRenderHelper.sanitizeCoordinate("22.5726", 22.19, -90.0, 90.0), 0.0001)
    }

    @Test
    fun formatTemperatureFallsBackGracefullyWhenWeatherUnavailable() {
        assertEquals("--°", WidgetRenderHelper.formatTemperature(null))
        assertEquals("--°", WidgetRenderHelper.formatTemperature(""))
        assertEquals("--°", WidgetRenderHelper.formatTemperature("NaN"))
        assertEquals("--°", WidgetRenderHelper.formatTemperature("invalid"))
        assertEquals("26°", WidgetRenderHelper.formatTemperature("26"))
        assertEquals("26°", WidgetRenderHelper.formatTemperature(" 26 "))
    }

    @Test
    fun computeSummaryHandlesValidIntervalAndEmergencyWindow() {
        val events = sampleEvents()
        val dhuhr = events[1].second
        val mid = events[0].second + (dhuhr - events[0].second) / 2L

        val summary = WidgetRenderHelper.computeSummary(events, mid)
        assertNotNull(summary)
        assertEquals("Fajr", summary!!.currentName)
        assertEquals("Dhuhr", summary.nextName)
        assertEquals(50, summary.progressPercent)
        assertEquals(6, summary.activeSegments)
        assertFalse(summary.isEmergency)

        val emergency = WidgetRenderHelper.computeSummary(events, dhuhr - 4 * 60_000L)
        assertNotNull(emergency)
        assertTrue(emergency!!.isEmergency)
        assertEquals("00:04:00", emergency.countdown)
    }

    @Test
    fun computeSummaryReturnsNullWhenEventsEmptyOrOutOfRange() {
        assertNull(WidgetRenderHelper.computeSummary(emptyList(), 1_000L))
        val events = sampleEvents()
        assertNull(WidgetRenderHelper.computeSummary(events, events.first().second - 60_000L))
        assertNull(WidgetRenderHelper.computeSummary(events, events.last().second + 60_000L))
    }

    @Test
    fun parseEventsSafelyProducesOfflinePrayerSchedule() {
        val now = timeMs(2026, Calendar.DECEMBER, 23, 12, 0)
        val events = WidgetRenderHelper.parseEventsSafely(
            nowMs = now,
            lat = 22.19,
            lon = 88.42,
            fajrAngle = 18.0,
            ishaAngle = 17.0,
            asrFactor = 2.0,
            highLatitudeRule = "ANGLE_BASED",
            offsetForKey = { 0 }
        )
        assertTrue("Expected offline prayer events, got ${events.size}", events.size >= 15)
        val summary = WidgetRenderHelper.computeSummary(events, now)
        assertNotNull(summary)
        assertTrue(summary!!.progressPercent in 0..100)
        assertTrue(summary.activeSegments in 0..12)
    }

    @Test
    fun prayerLabelsSupportEnglishAndBengali() {
        assertEquals("FAJR", WidgetRenderHelper.prayerLabel("Fajr", false))
        assertEquals("ফজর", WidgetRenderHelper.prayerLabel("Fajr", true))
        assertEquals("ISHA", WidgetRenderHelper.prayerLabel("Isha", false))
        assertEquals("ইশা", WidgetRenderHelper.prayerLabel("Isha", true))
    }
}
