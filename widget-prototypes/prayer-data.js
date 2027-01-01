/**
 * ISOLATED PROTOTYPE DATA MODULE — NOT CONNECTED TO PRODUCTION APP
 *
 * Read-only JavaScript replica of the astronomical equations in:
 *   app/src/main/java/com/digitalmuslim/app/PrayerTimeEngine.kt
 *
 * Sample preset: January 1, 2027 · Jaynagar Mazilpur (22.19°N, 88.42°E) · IST (+05:30)
 * All weather readings, Hijri matrix metadata, and playback clock states are SIMULATED.
 *
 * Islamic Accuracy Notes:
 * - Strictly separates the 5 OBLIGATORY prayers (Fajr, Dhuhr, Asr, Maghrib, Isha)
 *   from Sunrise, Ishraq, Duha, and Awqat al-Karahah (Zawal).
 * - Never counts Ishraq or Duha as one of the 5 obligatory prayers.
 * - Never implies a prayer was performed simply because its window has passed.
 */
(function (global) {
  'use strict';

  const LOCATIONS = {
    jaynagar: {
      id: 'jaynagar',
      name: 'Jaynagar Mazilpur, West Bengal',
      shortName: 'Jaynagar, WB',
      longName: 'Jaynagar Mazilpur Municipality, South 24 Parganas, Presidency Division, West Bengal, India',
      lat: 22.19,
      lon: 88.42,
      tzHours: 5.5,
      tzLabel: 'IST (UTC+5:30)',
      // Clearly labeled SIMULATED sample weather
      tempC: 16,
      humidityPct: 92,
      condition: 'Mist · Calm'
    },
    delhi: {
      id: 'delhi',
      name: 'New Delhi, India',
      shortName: 'New Delhi',
      longName: 'Connaught Place, New Delhi, National Capital Territory of Delhi, India',
      lat: 28.6139,
      lon: 77.2090,
      tzHours: 5.5,
      tzLabel: 'IST (UTC+5:30)',
      tempC: 13,
      humidityPct: 78,
      condition: 'Cool · Clear'
    },
    makkah: {
      id: 'makkah',
      name: 'Makkah al-Mukarramah',
      shortName: 'Makkah',
      longName: 'Makkah al-Mukarramah, Makkah Province, Kingdom of Saudi Arabia',
      lat: 21.4225,
      lon: 39.8262,
      tzHours: 3.0,
      tzLabel: 'AST (UTC+3:00)',
      tempC: 24,
      humidityPct: 48,
      condition: 'Clear · Breeze'
    }
  };

  // Sample Gregorian / Hijri metadata (SIMULATED reference for Jan 1, 2027)
  const SAMPLE_DATE = {
    gregorian: 'January 1, 2027',
    gregorianShort: 'Jan 1, 2027',
    weekday: 'Friday',
    dayOfYear: 1,
    hijriMonthName: 'Rajab',
    hijriYear: 1448,
    hijriDay: 22,
    hijriDaysInMonth: 30,
    hijriStartWeekday: 5 // Friday=5 (Sun=0..Sat=6) for compact sample grid
  };

  function toMin(hours) {
    return ((Math.round(hours * 60) % 1440) + 1440) % 1440;
  }

  function calculateDaySchedule(locationKey) {
    const loc = LOCATIONS[locationKey] || LOCATIONS.jaynagar;
    const day = SAMPLE_DATE.dayOfYear;
    const gamma = (2 * Math.PI / 365) * (day - 1);

    const eqTime = 229.18 * (
      0.000075 +
      0.001868 * Math.cos(gamma) -
      0.032077 * Math.sin(gamma) -
      0.014615 * Math.cos(2 * gamma) -
      0.040849 * Math.sin(2 * gamma)
    );
    const decl =
      0.006918 -
      0.399912 * Math.cos(gamma) +
      0.070257 * Math.sin(gamma) -
      0.006758 * Math.cos(2 * gamma) +
      0.000907 * Math.sin(2 * gamma) -
      0.002697 * Math.cos(3 * gamma) +
      0.00148 * Math.sin(3 * gamma);

    const latRad = loc.lat * Math.PI / 180;
    const transitH = 12 + loc.tzHours - loc.lon / 15 - eqTime / 60;

    function hourAngle(altDeg) {
      const a = altDeg * Math.PI / 180;
      const c = (Math.sin(a) - Math.sin(latRad) * Math.sin(decl)) / (Math.cos(latRad) * Math.cos(decl));
      if (c < -1 || c > 1) return NaN;
      return (Math.acos(c) * 180 / Math.PI) / 15;
    }

    const sunrise = toMin(transitH - hourAngle(-0.833));
    const sunset = toMin(transitH + hourAngle(-0.833));
    const fajr = toMin(transitH - hourAngle(-18));
    const isha = toMin(transitH + hourAngle(-18));
    const shadowAlt = Math.atan(1 / (2 + Math.tan(Math.abs(latRad - decl)))) * 180 / Math.PI; // Hanafi (2x)
    const asr = toMin(transitH + hourAngle(shadowAlt));
    const transit = toMin(transitH);
    const dhuhr = toMin(transitH + 2 / 60); // 2-min Dhuhr safety offset
    const spear = hourAngle(4.5); // Hanafi +4.5° spear height
    const ishraqStart = toMin(transitH - spear);
    const zawalStart = transit - 5;
    const zawalEnd = transit + 2;
    const sunsetZawalStart = toMin(transitH + spear);
    const duhaStart = ishraqStart + Math.floor((zawalStart - ishraqStart) / 3);

    const daylightMin = Math.max(1, sunset - sunrise);
    const nightMin = 1440 - daylightMin;

    const obligatory = [
      { key: 'fajr', label: 'Fajr', short: 'F', arabic: 'فجر', start: fajr, end: sunrise, color: '#22F3E4' },
      { key: 'dhuhr', label: 'Dhuhr', short: 'D', arabic: 'ظہر', start: dhuhr, end: asr, color: '#3B82F6' },
      { key: 'asr', label: 'Asr', short: 'A', arabic: 'عصر', start: asr, end: sunset, color: '#8B5CF6' },
      { key: 'maghrib', label: 'Maghrib', short: 'M', arabic: 'مغرب', start: sunset, end: isha, color: '#EC4899' },
      { key: 'isha', label: 'Isha', short: 'I', arabic: 'عشاء', start: isha, end: fajr + 1440, color: '#38BDF8' }
    ];

    const nonObligatory = {
      sunrise: { key: 'sunrise', label: 'Sunrise', start: sunrise, end: ishraqStart, kind: 'prohibited' },
      ishraq: { key: 'ishraq', label: 'Ishraq (Voluntary)', start: ishraqStart, end: duhaStart, kind: 'voluntary' },
      duha: { key: 'duha', label: 'Duha (Voluntary)', start: duhaStart, end: zawalStart, kind: 'voluntary' },
      solarNoonZawal: { key: 'zawal_noon', label: 'Solar Noon Zawal', start: zawalStart, end: zawalEnd, kind: 'prohibited' },
      sunsetZawal: { key: 'zawal_sunset', label: 'Sunset Zawal', start: sunsetZawalStart, end: sunset, kind: 'prohibited' }
    };

    return {
      location: loc,
      date: SAMPLE_DATE,
      fajr,
      sunrise,
      ishraqStart,
      duhaStart,
      zawalStart,
      transit,
      zawalEnd,
      dhuhr,
      asr,
      sunsetZawalStart,
      sunset,
      maghrib: sunset,
      isha,
      daylightMin,
      nightMin,
      obligatory,
      nonObligatory
    };
  }

  function evaluateState(schedule, nowMin) {
    const m = ((nowMin % 1440) + 1440) % 1440;
    const s = schedule;
    const EMERGENCY_MIN = 5;

    let activeId, ringName, statusLabel, subLabel, start, end;
    let isEmergency = false, isProhibited = false, isVoluntary = false, activeObligatoryKey = null;
    let accent = '#22F3E4';

    if (m >= s.sunrise && m < s.ishraqStart) {
      activeId = 'zawal_sunrise'; ringName = 'ZAWAL'; statusLabel = 'ISHRAQ STARTS IN'; subLabel = 'ISHRAQ IN';
      start = s.sunrise; end = s.ishraqStart; isEmergency = true; isProhibited = true; accent = '#FF3D68';
    } else if (m >= s.zawalStart && m < s.zawalEnd) {
      activeId = 'zawal_noon'; ringName = 'ZAWAL'; statusLabel = 'DHUHR STARTS IN'; subLabel = 'DHUHR IN';
      start = s.zawalStart; end = s.zawalEnd; isEmergency = true; isProhibited = true; activeObligatoryKey = 'dhuhr'; accent = '#FF3D68';
    } else if (m >= s.sunsetZawalStart && m < s.sunset) {
      activeId = 'zawal_sunset'; ringName = 'ZAWAL'; statusLabel = 'MAGHRIB STARTS IN'; subLabel = 'MAGHRIB IN';
      start = s.sunsetZawalStart; end = s.sunset; isEmergency = true; isProhibited = true; activeObligatoryKey = 'asr'; accent = '#FF3D68';
    } else if (m >= s.fajr && m < s.sunrise) {
      activeId = 'fajr'; ringName = 'FAJR'; statusLabel = 'FAJR TIME'; subLabel = 'TIME LEFT';
      start = s.fajr; end = s.sunrise; activeObligatoryKey = 'fajr'; accent = '#22F3E4';
    } else if (m >= s.ishraqStart && m < s.duhaStart) {
      activeId = 'ishraq'; ringName = 'ISHRAQ'; statusLabel = 'ISHRAQ TIME (VOL.)'; subLabel = 'VOLUNTARY';
      start = s.ishraqStart; end = s.duhaStart; isVoluntary = true; accent = '#38BDF8';
    } else if (m >= s.duhaStart && m < s.zawalStart) {
      activeId = 'duha'; ringName = 'DUHA'; statusLabel = 'DUHA TIME (VOL.)'; subLabel = 'VOLUNTARY';
      start = s.duhaStart; end = s.zawalStart; isVoluntary = true; accent = '#8B5CF6';
    } else if (m >= s.dhuhr && m < s.asr) {
      activeId = 'dhuhr'; ringName = 'DHUHR'; statusLabel = 'DHUHR TIME'; subLabel = 'TIME LEFT';
      start = s.dhuhr; end = s.asr; activeObligatoryKey = 'dhuhr'; accent = '#3B82F6';
    } else if (m >= s.asr && m < s.sunsetZawalStart) {
      activeId = 'asr'; ringName = 'ASR'; statusLabel = 'ASR TIME'; subLabel = 'TIME LEFT';
      start = s.asr; end = s.sunsetZawalStart; activeObligatoryKey = 'asr'; accent = '#8B5CF6';
    } else if (m >= s.sunset && m < s.isha) {
      activeId = 'maghrib'; ringName = 'MAGHRIB'; statusLabel = 'MAGHRIB TIME'; subLabel = 'TIME LEFT';
      start = s.sunset; end = s.isha; activeObligatoryKey = 'maghrib'; accent = '#EC4899';
    } else if (m >= s.isha) {
      activeId = 'isha'; ringName = 'ISHA'; statusLabel = 'ISHA TIME'; subLabel = 'TIME LEFT';
      start = s.isha; end = s.fajr + 1440; activeObligatoryKey = 'isha'; accent = '#38BDF8';
    } else {
      activeId = 'isha'; ringName = 'ISHA'; statusLabel = 'ISHA TIME'; subLabel = 'TIME LEFT';
      start = s.isha - 1440; end = s.fajr; activeObligatoryKey = 'isha'; accent = '#38BDF8';
    }

    // Next OBLIGATORY prayer (strictly one of the 5 daily prayers, never Ishraq/Sunrise)
    let nextPrayer;
    if (m < s.fajr) nextPrayer = { label: 'Fajr', time: s.fajr, remaining: s.fajr - m };
    else if (m < s.dhuhr) nextPrayer = { label: 'Dhuhr', time: s.dhuhr, remaining: s.dhuhr - m };
    else if (m < s.asr) nextPrayer = { label: 'Asr', time: s.asr, remaining: s.asr - m };
    else if (m < s.maghrib) nextPrayer = { label: 'Maghrib', time: s.maghrib, remaining: s.maghrib - m };
    else if (m < s.isha) nextPrayer = { label: 'Isha', time: s.isha, remaining: s.isha - m };
    else nextPrayer = { label: 'Fajr', time: s.fajr, remaining: (s.fajr + 1440) - m };

    const dur = Math.max(1, end - start);
    const rem = Math.max(0, end - m);
    const progress = Math.min(1, Math.max(0, (m - start) / dur));
    if (!isEmergency && rem > 0 && rem <= EMERGENCY_MIN) {
      isEmergency = true;
      accent = '#FF3D68';
    }

    // Daylight progression
    const isDaytime = m >= s.sunrise && m < s.sunset;
    const daylightProgress = isDaytime
      ? (m - s.sunrise) / Math.max(1, s.sunset - s.sunrise)
      : (m >= s.sunset ? (m - s.sunset) / s.nightMin : (m + 1440 - s.sunset) / s.nightMin);

    // Temporal status for each of the 5 obligatory prayers (time only — NEVER implies prayed!)
    const prayerStates = s.obligatory.map((p) => {
      let temporalState = 'upcoming'; // 'passed' | 'current' | 'upcoming'
      let pct = 0;
      if (p.key === 'isha') {
        if (m >= s.isha) {
          temporalState = 'current';
          pct = Math.min(1, (m - s.isha) / Math.max(1, (s.fajr + 1440) - s.isha));
        } else if (m < s.fajr) {
          temporalState = 'current';
          pct = Math.min(1, (m + 1440 - s.isha) / Math.max(1, (s.fajr + 1440) - s.isha));
        } else {
          temporalState = 'upcoming';
          pct = 0;
        }
      } else {
        if (m >= p.end) { temporalState = 'passed'; pct = 1; }
        else if (m >= p.start && m < p.end) {
          temporalState = 'current';
          pct = Math.min(1, (m - p.start) / Math.max(1, p.end - p.start));
        } else { temporalState = 'upcoming'; pct = 0; }
      }
      return {
        ...p,
        temporalState,
        isNext: nextPrayer.label.toLowerCase() === p.key,
        progress: pct,
        durationMin: p.end - p.start
      };
    });

    return {
      nowMin: m,
      activeId,
      ringName,
      statusLabel,
      subLabel,
      start,
      end,
      rem,
      progress,
      isEmergency,
      isProhibited,
      isVoluntary,
      activeObligatoryKey,
      accent,
      nextPrayer,
      isDaytime,
      daylightProgress: Math.min(1, Math.max(0, daylightProgress)),
      prayerStates
    };
  }

  function fmt12(min, withAmPm = true) {
    const mm = ((Math.round(min) % 1440) + 1440) % 1440;
    const h = Math.floor(mm / 60);
    const m = mm % 60;
    const h12 = h % 12 === 0 ? 12 : h % 12;
    const str = String(h12).padStart(2, '0') + ':' + String(m).padStart(2, '0');
    return withAmPm ? `${str} ${h < 12 ? 'AM' : 'PM'}` : str;
  }

  function fmtClock(min) {
    const mm = ((Math.round(min) % 1440) + 1440) % 1440;
    const h = Math.floor(mm / 60);
    const m = mm % 60;
    const h12 = h % 12 === 0 ? 12 : h % 12;
    return `${h12}:${String(m).padStart(2, '0')} ${h < 12 ? 'pm' : 'am'}`.replace(
      /(am|pm)$/,
      h < 12 ? 'AM' : 'PM'
    );
  }

  function fmtDur(min) {
    const safe = Math.max(0, Math.round(min));
    if (safe === 0) return '00m';
    const h = Math.floor(safe / 60);
    const m = safe % 60;
    return h > 0 ? `${String(h).padStart(2, '0')}h ${String(m).padStart(2, '0')}m` : `${String(m).padStart(2, '0')}m`;
  }

  function fmt24(min) {
    const mm = ((Math.round(min) % 1440) + 1440) % 1440;
    return `${String(Math.floor(mm / 60)).padStart(2, '0')}:${String(mm % 60).padStart(2, '0')}`;
  }

  global.WidgetPrototypeData = {
    LOCATIONS,
    SAMPLE_DATE,
    calculateDaySchedule,
    evaluateState,
    fmt12,
    fmtClock,
    fmtDur,
    fmt24
  };
})(window);
