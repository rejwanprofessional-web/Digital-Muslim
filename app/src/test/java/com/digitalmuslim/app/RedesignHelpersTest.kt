package com.digitalmuslim.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class RedesignHelpersTest {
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
    fun cardinalDirectionMapsDegreesCorrectly() {
        assertEquals("N", cardinalDirection(0f, false))
        assertEquals("E", cardinalDirection(90f, false))
        assertEquals("S", cardinalDirection(180f, false))
        assertEquals("W", cardinalDirection(270f, false))
        assertEquals("W", cardinalDirection(278f, false))
        assertEquals("পশ্চিম", cardinalDirection(278f, true))
    }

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
    fun countdownFormattingHandlesHoursAndMinutes() {
        assertEquals("1h 05m", PrayerScheduleHelper.formatCountdown((65 * 60) * 1000L))
        assertEquals("04m 30s", PrayerScheduleHelper.formatCountdown((4 * 60 + 30) * 1000L))
        assertEquals("00m 00s", PrayerScheduleHelper.formatCountdown(-5000L))
    }
}
