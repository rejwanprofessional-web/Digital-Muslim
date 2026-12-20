package com.digitalmuslim.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class PrayerCalculationTest {
    @Test
    fun calculationReturnsTheFivePrayersAndSunrise() {
        val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse("2026-12-21")!!
        val result = calculatePrayerTimes(date, 22.19, 88.42, 18.0, 17.0, 2.0)
        assertEquals(6, result.size)
        assertEquals(listOf("Fajr", "Sunrise", "Dhuhr", "Asr (Hanafi)", "Maghrib", "Isha"), result.map { it.first })
        assertNotEquals("N/A", result.first { it.first == "Fajr" }.second)
        assertNotEquals("N/A", result.first { it.first == "Isha" }.second)
    }

    @Test
    fun manualAdjustmentChangesPrayerTime() {
        assertEquals("05:40 AM", adjustPrayerTime("05:30 AM", 10))
        assertEquals("05:20 AM", adjustPrayerTime("05:30 AM", -10))
    }

    @Test
    fun manualAdjustmentCanCrossMidnight() {
        assertEquals("12:05 AM", adjustPrayerTime("11:55 PM", 10))
    }
}
