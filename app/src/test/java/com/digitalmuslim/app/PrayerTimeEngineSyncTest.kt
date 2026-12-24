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
    fun fajrEndsAtSunriseAndZawalWaqtTurnsRedWithLabel() {
        val baseNow = at(ist, 2026, 12, 24, 12, 0)
        val day = PrayerTimeEngine.computeLiveState(baseNow, kolkataSettings, ist)!!.todaySchedule
        val fajrMs = day.entryByKey("fajr")!!.timestampMs!!
        val sunriseMs = day.entryByKey("sunrise")!!.timestampMs!!
        val dhuhrMs = day.entryByKey("dhuhr")!!.timestampMs!!

        // During Fajr: slot end time MUST be Sunrise (not Dhuhr)
        val duringFajrLive = PrayerTimeEngine.computeLiveState(fajrMs + 10 * 60_000L, kolkataSettings, ist)!!
        val duringFajrWidget = WaqtHudPrayerCalculator.fromLiveState(duringFajrLive, bangla = false, nowMs = fajrMs + 10 * 60_000L)!!
        val fajrSlot = duringFajrWidget.slots.first { it.id == "fajr" }
        assertEquals(sunriseMs, fajrSlot.endEpochMs)
        assertEquals(day.entryByKey("sunrise")!!.displayTimeShort, fajrSlot.nextTimeText)
        assertEquals("FAJR", duringFajrWidget.activeEnglishName)
        assertFalse(duringFajrWidget.isZawal)

        // Post-Sunrise forbidden window (5 minutes after sunrise -> red SUNRISE ring)
        val postSunrise = sunriseMs + 5 * 60_000L
        val postSunriseLive = PrayerTimeEngine.computeLiveState(postSunrise, kolkataSettings, ist)!!
        val postSunriseWidget = WaqtHudPrayerCalculator.fromLiveState(postSunriseLive, bangla = false, nowMs = postSunrise)!!
        assertTrue(postSunriseWidget.isEmergency)
        assertEquals("SUNRISE", postSunriseWidget.activeEnglishName)
        assertEquals("10m", postSunriseWidget.remainingText)

        // After 15 minutes post-Sunrise: transitions to cyan DUHA
        val duhaTime = sunriseMs + 20 * 60_000L
        val duhaLive = PrayerTimeEngine.computeLiveState(duhaTime, kolkataSettings, ist)!!
        val duhaWidget = WaqtHudPrayerCalculator.fromLiveState(duhaLive, bangla = false, nowMs = duhaTime)!!
        assertFalse(duhaWidget.isEmergency)
        assertEquals("DUHA", duhaWidget.activeEnglishName)

        // During Zawal Waqt (3 minutes before Dhuhr)
        val zawalTime = dhuhrMs - 3 * 60_000L
        val zawalLive = PrayerTimeEngine.computeLiveState(zawalTime, kolkataSettings, ist)!!
        val zawalWidget = WaqtHudPrayerCalculator.fromLiveState(zawalLive, bangla = false, nowMs = zawalTime)!!
        assertTrue(zawalWidget.isZawal)
        assertTrue(zawalWidget.isEmergency)
        assertEquals("ZAWAL WAQT", zawalWidget.activeEnglishName)
        assertEquals("03m", zawalWidget.remainingText)

        // Right when Dhuhr begins: back to normal cyan DHUHR
        val dhuhrLive = PrayerTimeEngine.computeLiveState(dhuhrMs, kolkataSettings, ist)!!
        val dhuhrWidget = WaqtHudPrayerCalculator.fromLiveState(dhuhrLive, bangla = false, nowMs = dhuhrMs)!!
        assertFalse(dhuhrWidget.isZawal)
        assertFalse(dhuhrWidget.isEmergency)
        assertEquals("DHUHR", dhuhrWidget.activeEnglishName)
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

        // 1. Solar transit differs by date (equation of time) and by longitude
        assertNotEquals(winter.zawal.solarTransitText, summer.zawal.solarTransitText)
        assertNotEquals(winter.zawal.solarTransitText, delhi.zawal.solarTransitText)
        assertNotEquals("12:00 PM", winter.zawal.solarTransitText)

        // 2. Zuhr strictly starts after astronomical solar transit
        assertTrue(winter.entryByKey("dhuhr")!!.timestampMs!! > winter.zawal.solarTransitMs)

        // 3. Configurable precautionary margins shift window without changing solar transit
        val customMargins = kolkataSettings.copy(zawalMarginBeforeMinutes = 8, zawalMarginAfterMinutes = 4)
        val customSchedule = PrayerTimeEngine.computeLiveState(at(ist, 2026, 12, 24, 12, 0), customMargins, ist)!!.todaySchedule
        assertEquals(winter.zawal.solarTransitMs, customSchedule.zawal.solarTransitMs)
        assertEquals(8 * 60_000L, customSchedule.zawal.solarTransitMs - customSchedule.zawal.precautionaryStartMs)
        assertEquals(4 * 60_000L, customSchedule.zawal.precautionaryEndMs - customSchedule.zawal.solarTransitMs)

        // 4. App & Widget share identical active/inactive boundary
        val start = winter.zawal.precautionaryStartMs
        val end = winter.zawal.precautionaryEndMs
        assertFalse(winter.zawal.isActive(start - 1_000L))
        assertTrue(winter.zawal.isActive(start))
        assertFalse(winter.zawal.isActive(end))
    }
}
