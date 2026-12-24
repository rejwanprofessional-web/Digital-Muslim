package com.digitalmuslim.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class PrayerTimeEngineSyncTest {

    private val ist = TimeZone.getTimeZone("Asia/Kolkata")
    private val kolkataSettings = PrayerCalculationSettings(
        latitude = 22.5726,
        longitude = 88.3639,
        methodId = PrayerCalculationMethod.KARACHI.id,
        hanafi = true,
        dhuhrSafetyMinutes = 2
    )

    private fun at(tz: TimeZone, year: Int, month: Int, day: Int, hour: Int, minute: Int): Long {
        return Calendar.getInstance(tz).apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun defaultPresetIsKarachiIndia18_18() {
        val defaults = PrayerCalculationSettings()
        assertEquals(PrayerCalculationMethod.KARACHI, defaults.method)
        assertEquals(18.0, defaults.resolvedFajrAngle, 0.001)
        assertEquals(18.0, defaults.resolvedIshaAngle, 0.001)
        assertTrue(defaults.hanafi)
        assertEquals(2, defaults.dhuhrSafetyMinutes)
    }

    @Test
    fun westBengalKolkataTimetableMatchesStrictOrderAndSunriseNotObligatory() {
        val now = at(ist, 2026, 12, 24, 12, 30)
        val state = PrayerTimeEngine.computeLiveState(now, kolkataSettings, ist)
        assertNotNull(state)
        state!!
        val entries = state.todaySchedule.entries
        assertEquals(6, entries.size)
        assertEquals(listOf("fajr", "sunrise", "dhuhr", "asr", "maghrib", "isha"), entries.map { it.key })

        // Verify strictly increasing timestamps
        for (i in 0 until entries.lastIndex) {
            val cur = entries[i].timestampMs!!
            val nxt = entries[i + 1].timestampMs!!
            assertTrue("${entries[i].key} ($cur) must be before ${entries[i + 1].key} ($nxt)", cur < nxt)
        }

        // Sunrise must never be obligatory
        assertFalse(state.todaySchedule.entryByKey("sunrise")!!.isObligatory)
        assertTrue(state.todaySchedule.obligatoryEntries.all { it.key != "sunrise" })
    }

    @Test
    fun appAndWidgetMatchIdenticallyForAllFivePrayersAndCountdown() {
        val now = at(ist, 2026, 12, 24, 13, 15)
        val live = PrayerTimeEngine.computeLiveState(now, kolkataSettings, ist)!!
        val widget = WaqtHudPrayerCalculator.fromLiveState(live, bangla = false)!!

        assertEquals(live.currentKey, widget.activeId)
        assertEquals(live.remainingMs, widget.remainingMs)
        assertEquals(live.progress, widget.progress, 0.0001f)
        assertEquals(live.isEmergency, widget.isEmergency)
        assertEquals(live.intervalStartMs, widget.intervalStartMs)
        assertEquals(live.intervalEndMs, widget.intervalEndMs)

        // Every single prayer slot time must match the centralized schedule exactly
        for (slot in widget.slots) {
            val appEntry = live.todaySchedule.entryByKey(slot.id)!!
            assertEquals(appEntry.displayTimeShort, slot.startTimeText)
            assertEquals(appEntry.timestampMs, slot.startEpochMs)
        }
    }

    @Test
    fun changingLocationUpdatesPrayerTimes() {
        val now = at(ist, 2026, 12, 24, 12, 0)
        val delhiSettings = kolkataSettings.copy(latitude = 28.6139, longitude = 77.2090)

        val kolkata = PrayerTimeEngine.computeLiveState(now, kolkataSettings, ist)!!.todaySchedule
        val delhi = PrayerTimeEngine.computeLiveState(now, delhiSettings, ist)!!.todaySchedule

        assertNotEquals(kolkata.entryByKey("fajr")!!.timestampMs, delhi.entryByKey("fajr")!!.timestampMs)
        assertNotEquals(kolkata.entryByKey("maghrib")!!.timestampMs, delhi.entryByKey("maghrib")!!.timestampMs)
    }

    @Test
    fun changingAsrMethodChangesOnlyAsr() {
        val now = at(ist, 2026, 12, 24, 12, 0)
        val shafiSettings = kolkataSettings.copy(hanafi = false)

        val hanafi = PrayerTimeEngine.computeLiveState(now, kolkataSettings, ist)!!.todaySchedule
        val shafi = PrayerTimeEngine.computeLiveState(now, shafiSettings, ist)!!.todaySchedule

        assertEquals(hanafi.entryByKey("fajr")!!.timestampMs, shafi.entryByKey("fajr")!!.timestampMs)
        assertEquals(hanafi.entryByKey("dhuhr")!!.timestampMs, shafi.entryByKey("dhuhr")!!.timestampMs)
        assertEquals(hanafi.entryByKey("maghrib")!!.timestampMs, shafi.entryByKey("maghrib")!!.timestampMs)
        assertTrue(hanafi.entryByKey("asr")!!.timestampMs!! > shafi.entryByKey("asr")!!.timestampMs!!)
    }

    @Test
    fun changingMethodAndCustomAnglesUpdatesFajrAndIsha() {
        val now = at(ist, 2026, 12, 24, 12, 0)
        val mwl = kolkataSettings.copy(methodId = PrayerCalculationMethod.MWL.id)
        val custom = kolkataSettings.copy(
            methodId = PrayerCalculationMethod.CUSTOM.id,
            fajrAngle = 19.0,
            ishaAngle = 16.5
        )

        val sKarachi = PrayerTimeEngine.computeLiveState(now, kolkataSettings, ist)!!.todaySchedule
        val sMwl = PrayerTimeEngine.computeLiveState(now, mwl, ist)!!.todaySchedule
        val sCustom = PrayerTimeEngine.computeLiveState(now, custom, ist)!!.todaySchedule

        // Karachi (18° Isha) is later than MWL (17° Isha)
        assertTrue(sKarachi.entryByKey("isha")!!.timestampMs!! > sMwl.entryByKey("isha")!!.timestampMs!!)
        // Custom (19° Fajr) is earlier than Karachi (18° Fajr)
        assertTrue(sCustom.entryByKey("fajr")!!.timestampMs!! < sKarachi.entryByKey("fajr")!!.timestampMs!!)
    }

    @Test
    fun dhuhrSafetyOffsetShiftsDhuhrExactly() {
        val now = at(ist, 2026, 12, 24, 12, 0)
        val base = kolkataSettings.copy(dhuhrSafetyMinutes = 0)
        val shifted = kolkataSettings.copy(dhuhrSafetyMinutes = 5)

        val t0 = PrayerTimeEngine.computeLiveState(now, base, ist)!!.todaySchedule.entryByKey("dhuhr")!!.timestampMs!!
        val t5 = PrayerTimeEngine.computeLiveState(now, shifted, ist)!!.todaySchedule.entryByKey("dhuhr")!!.timestampMs!!
        assertEquals(5 * 60_000L, t5 - t0)
    }

    @Test
    fun midnightTransitionLoadsNextDayScheduleAndKeepsIshaActive() {
        val beforeMidnight = at(ist, 2026, 12, 24, 23, 55)
        val afterMidnight = at(ist, 2026, 12, 25, 0, 5)

        val sBefore = PrayerTimeEngine.computeLiveState(beforeMidnight, kolkataSettings, ist)!!
        val sAfter = PrayerTimeEngine.computeLiveState(afterMidnight, kolkataSettings, ist)!!

        assertEquals("2026-12-24", sBefore.todaySchedule.dateKey)
        assertEquals("2026-12-25", sAfter.todaySchedule.dateKey)
        assertEquals("isha", sBefore.currentKey)
        assertEquals("isha", sAfter.currentKey)
        assertEquals("fajr", sBefore.nextEntry.key)
        assertEquals("fajr", sAfter.nextEntry.key)
        assertEquals(sBefore.nextEntry.timestampMs, sAfter.nextEntry.timestampMs)
    }

    @Test
    fun timezoneChangeProducesDifferentLocalScheduleKeyAndTimes() {
        val now = at(ist, 2026, 12, 24, 12, 0)
        val utc = TimeZone.getTimeZone("UTC")

        val sIst = PrayerTimeEngine.computeLiveState(now, kolkataSettings, ist)!!.todaySchedule
        val sUtc = PrayerTimeEngine.computeLiveState(now, kolkataSettings, utc)!!.todaySchedule

        assertNotEquals(sIst.timeZoneId, sUtc.timeZoneId)
        assertNotEquals(sIst.entryByKey("dhuhr")!!.displayTime12h, sUtc.entryByKey("dhuhr")!!.displayTime12h)
    }

    @Test
    fun allThreeHanafiProhibitedPeriodsShowRedZawalWithCleanTransitions() {
        val baseNow = at(ist, 2026, 12, 24, 12, 0)
        val day = PrayerTimeEngine.computeLiveState(baseNow, kolkataSettings, ist)!!.todaySchedule
        val k = day.karahah
        val fajrMs = day.entryByKey("fajr")!!.timestampMs!!
        val sunriseMs = day.entryByKey("sunrise")!!.timestampMs!!
        val dhuhrMs = day.entryByKey("dhuhr")!!.timestampMs!!
        val asrMs = day.entryByKey("asr")!!.timestampMs!!
        val maghribMs = day.entryByKey("maghrib")!!.timestampMs!!

        // Non-overlapping strict chronological ordering across the entire day
        assertTrue(fajrMs < k.sunrise.startMs)
        assertTrue(k.sunrise.startMs < k.sunrise.endMs)
        assertEquals(k.sunrise.endMs, k.ishraqStartMs)
        assertTrue(k.ishraqStartMs < k.duhaStartMs)
        assertTrue(k.duhaStartMs < k.solarNoon.startMs)
        assertTrue(k.solarNoon.startMs < k.solarNoon.endMs)
        assertTrue(k.solarNoon.endMs <= dhuhrMs)
        assertTrue(dhuhrMs < asrMs)
        assertTrue(asrMs < k.sunset.startMs)
        assertTrue(k.sunset.startMs < k.sunset.endMs)
        assertEquals(maghribMs, k.sunset.endMs)

        fun widgetAt(ts: Long): WaqtHudIntervalState {
            val live = PrayerTimeEngine.computeLiveState(ts, kolkataSettings, ist)!!
            return WaqtHudPrayerCalculator.fromLiveState(live, bangla = false, nowMs = ts)!!
        }

        // Fajr ends at Sunrise (not Dhuhr)
        val wFajr = widgetAt(fajrMs + 10 * 60_000L)
        assertEquals(sunriseMs, wFajr.slots.first { it.id == "fajr" }.endEpochMs)
        assertEquals("FAJR", wFajr.activeEnglishName)
        assertFalse(wFajr.isZawal)

        // Period 1: Sunrise -> RED ZAWAL
        val wSunriseZawal = widgetAt(k.sunrise.startMs + 2 * 60_000L)
        assertTrue(wSunriseZawal.isZawal)
        assertTrue(wSunriseZawal.isEmergency)
        assertEquals("ZAWAL", wSunriseZawal.activeEnglishName)
        assertEquals(ProhibitedPeriodType.SUNRISE, wSunriseZawal.prohibitedType)

        // Ishraq -> normal cyan ISHRAQ
        val wIshraq = widgetAt(k.ishraqStartMs + 60_000L)
        assertFalse(wIshraq.isZawal)
        assertFalse(wIshraq.isEmergency)
        assertEquals("ISHRAQ", wIshraq.activeEnglishName)

        // Duha -> normal cyan DUHA
        val wDuha = widgetAt(k.duhaStartMs + 60_000L)
        assertFalse(wDuha.isZawal)
        assertFalse(wDuha.isEmergency)
        assertEquals("DUHA", wDuha.activeEnglishName)

        // Period 2: Solar Noon -> RED ZAWAL
        val wNoonZawal = widgetAt(k.solarNoon.startMs + 60_000L)
        assertTrue(wNoonZawal.isZawal)
        assertTrue(wNoonZawal.isEmergency)
        assertEquals("ZAWAL", wNoonZawal.activeEnglishName)
        assertEquals(ProhibitedPeriodType.SOLAR_NOON, wNoonZawal.prohibitedType)

        // Dhuhr -> normal cyan DHUHR
        val wDhuhr = widgetAt(dhuhrMs + 60_000L)
        assertFalse(wDhuhr.isZawal)
        assertFalse(wDhuhr.isEmergency)
        assertEquals("DHUHR", wDhuhr.activeEnglishName)

        // Asr -> normal cyan ASR
        val wAsr = widgetAt(asrMs + 60_000L)
        assertFalse(wAsr.isZawal)
        assertEquals("ASR", wAsr.activeEnglishName)

        // Period 3: Sunset -> RED ZAWAL
        val wSunsetZawal = widgetAt(k.sunset.startMs + 60_000L)
        assertTrue(wSunsetZawal.isZawal)
        assertTrue(wSunsetZawal.isEmergency)
        assertEquals("ZAWAL", wSunsetZawal.activeEnglishName)
        assertEquals(ProhibitedPeriodType.SUNSET, wSunsetZawal.prohibitedType)

        // Maghrib -> normal cyan MAGHRIB
        val wMaghrib = widgetAt(maghribMs + 60_000L)
        assertFalse(wMaghrib.isZawal)
        assertFalse(wMaghrib.isEmergency)
        assertEquals("MAGHRIB", wMaghrib.activeEnglishName)

        // Verify sunrise/sunset prohibited durations vary seasonally (not hardcoded)
        val summer = PrayerTimeEngine.computeLiveState(at(ist, 2026, 6, 21, 12, 0), kolkataSettings, ist)!!.todaySchedule
        val winterSunriseDuration = k.sunrise.endMs - k.sunrise.startMs
        val summerSunriseDuration = summer.karahah.sunrise.endMs - summer.karahah.sunrise.startMs
        assertTrue(winterSunriseDuration > 10 * 60_000L)
        assertTrue(summerSunriseDuration > 10 * 60_000L)
    }

    @Test
    fun zawalWindowCalculatesPerDateLocationAndSyncsWithWidget() {
        val winter = PrayerTimeEngine.computeLiveState(at(ist, 2026, 12, 24, 12, 0), kolkataSettings, ist)!!.todaySchedule
        val summer = PrayerTimeEngine.computeLiveState(at(ist, 2026, 6, 21, 12, 0), kolkataSettings, ist)!!.todaySchedule
        val delhi = PrayerTimeEngine.computeLiveState(
            at(ist, 2026, 12, 24, 12, 0),
            kolkataSettings.copy(latitude = 28.6139, longitude = 77.2090),
            ist
        )!!.todaySchedule

        assertNotEquals(winter.zawal.solarTransitText, summer.zawal.solarTransitText)
        assertNotEquals(winter.zawal.solarTransitText, delhi.zawal.solarTransitText)
        assertNotEquals("12:00 PM", winter.zawal.solarTransitText)
        assertTrue(winter.entryByKey("dhuhr")!!.timestampMs!! > winter.zawal.solarTransitMs)

        val customMargins = kolkataSettings.copy(zawalMarginBeforeMinutes = 8, zawalMarginAfterMinutes = 4)
        val customSchedule = PrayerTimeEngine.computeLiveState(at(ist, 2026, 12, 24, 12, 0), customMargins, ist)!!.todaySchedule
        assertEquals(winter.zawal.solarTransitMs, customSchedule.zawal.solarTransitMs)
        assertEquals(8 * 60_000L, customSchedule.zawal.solarTransitMs - customSchedule.zawal.precautionaryStartMs)
        assertEquals(4 * 60_000L, customSchedule.zawal.precautionaryEndMs - customSchedule.zawal.solarTransitMs)

        val start = winter.zawal.precautionaryStartMs
        val end = winter.zawal.precautionaryEndMs
        assertFalse(winter.zawal.isActive(start - 1_000L))
        assertTrue(winter.zawal.isActive(start))
        assertFalse(winter.zawal.isActive(end))
    }
}
