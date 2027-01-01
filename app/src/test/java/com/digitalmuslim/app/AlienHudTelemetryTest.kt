package com.digitalmuslim.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

class AlienHudTelemetryTest {

    @Test
    fun qiblaBearingComputesAccuratelyAndHandlesMakkah() {
        val jaynagarQbl = AlienHudTelemetry.qiblaBearingDeg(22.19, 88.42)
        assertNotNull(jaynagarQbl)
        assertTrue("Expected Jaynagar Qibla near 279°, got $jaynagarQbl", jaynagarQbl!! in 275.0..283.0)

        val delhiQbl = AlienHudTelemetry.qiblaBearingDeg(28.6139, 77.2090)
        assertNotNull(delhiQbl)
        assertTrue("Expected Delhi Qibla near 267°, got $delhiQbl", delhiQbl!! in 263.0..271.0)

        // At Makkah Kaaba itself, bearing is undefined -> KAABA label
        assertNull(AlienHudTelemetry.qiblaBearingDeg(21.4225, 39.8262))
        assertEquals("KAABA", AlienHudTelemetry.formatQibla(21.4225, 39.8262, "en"))
    }

    @Test
    fun solarAltitudeReasonableAcrossDayAndNight() {
        val tz = TimeZone.getTimeZone("Asia/Kolkata")
        val cal = java.util.Calendar.getInstance(tz).apply {
            set(2027, java.util.Calendar.JANUARY, 1, 14, 50, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val altAfternoon = AlienHudTelemetry.solarAltitudeDeg(22.19, 88.42, cal.timeInMillis)
        assertTrue("Expected positive afternoon sun altitude near 25°, got $altAfternoon", altAfternoon in 20.0..32.0)

        cal.set(java.util.Calendar.HOUR_OF_DAY, 0)
        val altMidnight = AlienHudTelemetry.solarAltitudeDeg(22.19, 88.42, cal.timeInMillis)
        assertTrue("Expected deeply negative midnight altitude, got $altMidnight", altMidnight < -40.0)
    }

    @Test
    fun clampBitmapSizePreservesAspectAndStaysBinderSafe() {
        val (w, h) = AlienHudTelemetry.clampBitmapSize(widthDp = 420, heightDp = 320, density = 3.0f)
        assertTrue("Total pixels ${w * h} must stay <= ${AlienHudTelemetry.DEFAULT_MAX_PIXELS}", w * h <= AlienHudTelemetry.DEFAULT_MAX_PIXELS)
        assertTrue(w > h)

        val (sw, sh) = AlienHudTelemetry.clampBitmapSize(widthDp = 150, heightDp = 150, density = 2.0f)
        assertTrue(sw * sh <= AlienHudTelemetry.DEFAULT_MAX_PIXELS)
        assertEquals(sw, sh)
    }

    @Test
    fun nextObligatoryPrayerAndTemporalStatesStayAccurate() {
        val base = 1_800_000_000_000L
        val h = 3_600_000L
        val slots = listOf(
            WaqtHudPrayerSlot("fajr", "Fajr", "Fajr", "04:56", "06:15", base, base + h, false),
            WaqtHudPrayerSlot("dhuhr", "Dhuhr", "Dhuhr", "11:41", "15:27", base + 6 * h, base + 10 * h, true),
            WaqtHudPrayerSlot("asr", "Asr", "Asr", "15:27", "17:03", base + 10 * h, base + 12 * h, false),
            WaqtHudPrayerSlot("maghrib", "Maghrib", "Maghrib", "17:03", "18:23", base + 12 * h, base + 13 * h, false),
            WaqtHudPrayerSlot("isha", "Isha", "Isha", "18:23", "04:56", base + 13 * h, base + 24 * h, false)
        )
        val state = WaqtHudIntervalState(
            activeId = "dhuhr", activeEnglishName = "DHUHR", activeDisplayName = "Dhuhr",
            progress = 0.5f, remainingMs = 2 * h, remainingText = "02h 00m",
            isEmergency = false, intervalStartMs = base + 6 * h, intervalEndMs = base + 10 * h,
            slots = slots
        )
        val now = base + 8 * h
        val next = AlienHudTelemetry.nextObligatoryPrayer(state, now)
        assertNotNull(next)
        assertEquals("asr", next!!.first.id)
        assertEquals(2 * h, next.second)

        assertEquals("PAST", AlienHudTelemetry.slotTemporalState(slots[0], now, "asr"))
        assertEquals("NOW", AlienHudTelemetry.slotTemporalState(slots[1], now, "asr"))
        assertEquals("NEXT", AlienHudTelemetry.slotTemporalState(slots[2], now, "asr"))
        assertEquals("LATER", AlienHudTelemetry.slotTemporalState(slots[3], now, "asr"))
    }
}
