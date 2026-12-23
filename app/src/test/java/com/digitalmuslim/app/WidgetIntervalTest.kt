package com.digitalmuslim.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class WidgetIntervalTest {
    private fun timeMs(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long {
        return Calendar.getInstance(TimeZone.getTimeZone("Asia/Kolkata")).apply {
            set(year, month, day, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun sampleEvents(): List<WidgetPrayerEvent> = listOf(
        WidgetPrayerEvent("Fajr", timeMs(2026, Calendar.DECEMBER, 23, 4, 52)),
        WidgetPrayerEvent("Dhuhr", timeMs(2026, Calendar.DECEMBER, 23, 11, 35)),
        WidgetPrayerEvent("Asr", timeMs(2026, Calendar.DECEMBER, 23, 15, 21)),
        WidgetPrayerEvent("Maghrib", timeMs(2026, Calendar.DECEMBER, 23, 16, 58)),
        WidgetPrayerEvent("Isha", timeMs(2026, Calendar.DECEMBER, 23, 18, 17)),
        WidgetPrayerEvent("Fajr", timeMs(2026, Calendar.DECEMBER, 24, 4, 52))
    )

    @Test
    fun fajrToDhuhrProgressTracksAccurately() {
        val events = sampleEvents()
        val start = events[0].startMs
        val end = events[1].startMs
        val mid = start + (end - start) / 2L

        val atStart = WidgetPrayerIntervalHelper.computeIntervalState(events, start)
        assertNotNull(atStart)
        assertEquals("Fajr", atStart!!.current.name)
        assertEquals("Dhuhr", atStart.next.name)
        assertEquals(0, atStart.progressPercent)
        assertFalse(atStart.isEmergency)

        val atMid = WidgetPrayerIntervalHelper.computeIntervalState(events, mid)
        assertNotNull(atMid)
        assertEquals(50, atMid!!.progressPercent)
        assertFalse(atMid.isEmergency)
    }

    @Test
    fun overnightIshaToNextFajrCalculatesAcrossMidnight() {
        val events = sampleEvents()
        val midnight = timeMs(2026, Calendar.DECEMBER, 24, 0, 0)
        val state = WidgetPrayerIntervalHelper.computeIntervalState(events, midnight)
        assertNotNull(state)
        assertEquals("Isha", state!!.current.name)
        assertEquals("Fajr", state.next.name)
        assertTrue("Expected progress between 50% and 60% at midnight, got ${state.progressPercent}%",
            state.progressPercent in 50..60)
        assertFalse(state.isEmergency)
    }

    @Test
    fun emergencyIndicatorActivatesOnlyDuringFinalTenMinutes() {
        val events = sampleEvents()
        val dhuhrStart = events[1].startMs

        // 10m 01s before Dhuhr -> NOT emergency
        val beforeWindow = WidgetPrayerIntervalHelper.computeIntervalState(events, dhuhrStart - 10 * 60_000L - 1_000L)
        assertNotNull(beforeWindow)
        assertFalse(beforeWindow!!.isEmergency)

        // Exactly 10m 00s before Dhuhr -> EMERGENCY
        val atWindowStart = WidgetPrayerIntervalHelper.computeIntervalState(events, dhuhrStart - 10 * 60_000L)
        assertNotNull(atWindowStart)
        assertTrue(atWindowStart!!.isEmergency)

        // 1m before Dhuhr -> EMERGENCY
        val oneMinLeft = WidgetPrayerIntervalHelper.computeIntervalState(events, dhuhrStart - 60_000L)
        assertNotNull(oneMinLeft)
        assertTrue(oneMinLeft!!.isEmergency)

        // Exactly at Dhuhr start -> resets to 0% and clears emergency!
        val atNextStart = WidgetPrayerIntervalHelper.computeIntervalState(events, dhuhrStart)
        assertNotNull(atNextStart)
        assertEquals("Dhuhr", atNextStart!!.current.name)
        assertEquals("Asr", atNextStart.next.name)
        assertEquals(0, atNextStart.progressPercent)
        assertFalse(atNextStart.isEmergency)
    }

    @Test
    fun buildDailySlotsCreatesFiveIntervalsIncludingOvernightIsha() {
        val all = sampleEvents()
        val today = all.take(5)
        val tomorrowFajr = all[5]
        val slots = WidgetPrayerIntervalHelper.buildDailySlots(today, tomorrowFajr, "Asr")
        assertEquals(5, slots.size)
        assertEquals(listOf("Fajr", "Dhuhr", "Asr", "Maghrib", "Isha"), slots.map { it.name })
        assertEquals(today[1].startMs, slots[0].endMs)
        assertEquals(tomorrowFajr.startMs, slots[4].endMs)
        assertTrue(slots[2].isActive)
        assertFalse(slots[0].isActive)
    }

    @Test
    fun localizationAndRemainingTimeFormattingWorkForEnglishAndBengali() {
        assertEquals("Fajr", WidgetPrayerIntervalHelper.localizedPrayerName("Fajr", false))
        assertEquals("ফজর", WidgetPrayerIntervalHelper.localizedPrayerName("Fajr", true))
        assertEquals("Maghrib", WidgetPrayerIntervalHelper.localizedPrayerName("Maghrib", false))
        assertEquals("মাগরিব", WidgetPrayerIntervalHelper.localizedPrayerName("Maghrib", true))
        assertEquals("الفجر", WidgetPrayerIntervalHelper.arabicPrayerName("Fajr"))
        assertEquals("الظهر", WidgetPrayerIntervalHelper.arabicPrayerName("Dhuhr"))
        assertEquals("العصر", WidgetPrayerIntervalHelper.arabicPrayerName("Asr"))
        assertEquals("المغرب", WidgetPrayerIntervalHelper.arabicPrayerName("Maghrib"))
        assertEquals("العشاء", WidgetPrayerIntervalHelper.arabicPrayerName("Isha"))
        assertEquals("1h 12m left", WidgetPrayerIntervalHelper.formatRemainingCompact((72 * 60) * 1000L, false))
        assertEquals("1ঘ 12মি বাকি", WidgetPrayerIntervalHelper.formatRemainingCompact((72 * 60) * 1000L, true))
        assertEquals("8m left", WidgetPrayerIntervalHelper.formatRemainingCompact((8 * 60) * 1000L, false))
        assertEquals("8মি বাকি", WidgetPrayerIntervalHelper.formatRemainingCompact((8 * 60) * 1000L, true))
    }

    @Test
    fun widgetScaleAndRingSizeAdaptProportionallyToDimensions() {
        // Baseline 4x2 reference size (300dp x 180dp)
        assertEquals(1.0f, WidgetPrayerIntervalHelper.computeWidgetScale(300, 180), 0.001f)
        assertEquals(100.8f, WidgetPrayerIntervalHelper.computeRingSizeDp(300, 180), 0.1f)

        // Smaller widget shrinks proportionally within lower bounds
        val smallScale = WidgetPrayerIntervalHelper.computeWidgetScale(220, 106)
        val smallRing = WidgetPrayerIntervalHelper.computeRingSizeDp(220, 106)
        assertEquals(0.76f, smallScale, 0.001f)
        assertEquals(88f, smallRing, 0.1f)

        // Larger widget expands proportionally within upper bounds
        val largeScale = WidgetPrayerIntervalHelper.computeWidgetScale(420, 260)
        val largeRing = WidgetPrayerIntervalHelper.computeRingSizeDp(420, 260)
        assertTrue("Expected largeScale > 1.3f, got $largeScale", largeScale > 1.3f && largeScale <= 1.48f)
        assertTrue("Expected largeRing > 140dp, got $largeRing", largeRing > 140f && largeRing <= 198f)

        // Invalid dimensions fall back safely
        assertEquals(1.0f, WidgetPrayerIntervalHelper.computeWidgetScale(0, -10), 0.001f)
        assertEquals(132f, WidgetPrayerIntervalHelper.computeRingSizeDp(-5, 0), 0.001f)

        // Ring bitmap resolution stays Binder-safe (<= 320px ~ 400KB raw)
        assertEquals(220, WidgetPrayerIntervalHelper.computeRingBitmapSizePx(88f))
        assertEquals(290, WidgetPrayerIntervalHelper.computeRingBitmapSizePx(132f))
        assertEquals(320, WidgetPrayerIntervalHelper.computeRingBitmapSizePx(198f))
        assertEquals(288, WidgetPrayerIntervalHelper.computeRingBitmapSizePx(Float.NaN))
    }
}
