/**
 * ISOLATED ALIEN-TECH HUD PROTOTYPE SUITE (#01–#06) — v2 Frosted Glass & Feature-Packed
 *
 * Updates per user feedback:
 *  1) Subtle dark frosted glass (~72% opacity default, backdrop-filter blur + specular rim).
 *  2) Space-aware maximum feature density per widget & size tier (Time, Gregorian Date,
 *     Hijri Date, Location, Temperature, Humidity, Sunrise/Sunset, Ishraq/Duha/Zawal,
 *     real ALT/TRN/QBL telemetry, and 5-Fard timetable/analytics where space permits).
 *     Mandatory on every size (including 2×2 Small): Time + Active/Next Prayer Countdown.
 *  3) Live EN / BN / UR switcher (default EN) with Bengali digit localization.
 *
 * Completely isolated inside /widget-prototypes/. Zero production app files modified.
 * Native Android note: RemoteViews approximates frosted glass with semi-transparent
 * tinted PNG/9-patch drawables (real-time launcher blur is not supported in RemoteViews).
 */
(function (global) {
  'use strict';

  const D = global.WidgetPrototypeData;

  const PALETTES = {
    observatory: {
      id: 'observatory', label: 'Alien Observatory',
      rgb: [5, 10, 22], deepRgb: [3, 6, 14],
      primary: '#1CF7E8', secondary: '#38BDF8', voluntary: '#FBBF24',
      tertiary: '#6366F1', alert: '#FF2E63', text: '#F8FAFC', muted: '#B6C4D8',
      subtle: 'rgba(255, 255, 255, 0.14)',
      ringColors: ['#1CF7E8', '#38BDF8', '#6366F1', '#FBBF24', '#818CF8']
    },
    nebula: {
      id: 'nebula', label: 'Nebula Cyber',
      rgb: [10, 14, 32], deepRgb: [6, 9, 22],
      primary: '#22F3E4', secondary: '#3B82F6', voluntary: '#FBBF24',
      tertiary: '#8B5CF6', alert: '#EC4899', text: '#F8FAFC', muted: '#B8C4DC',
      subtle: 'rgba(255, 255, 255, 0.15)',
      ringColors: ['#22F3E4', '#3B82F6', '#8B5CF6', '#EC4899', '#38BDF8']
    },
    astrolabe: {
      id: 'astrolabe', label: 'Astrolabe Gold',
      rgb: [7, 20, 21], deepRgb: [4, 12, 13],
      primary: '#10B981', secondary: '#34D399', voluntary: '#F59E0B',
      tertiary: '#D97706', alert: '#F43F5E', text: '#ECFDF5', muted: '#B3C6C0',
      subtle: 'rgba(255, 255, 255, 0.14)',
      ringColors: ['#10B981', '#F59E0B', '#34D399', '#FBBF24', '#6EE7B7']
    },
    stealth: {
      id: 'stealth', label: 'Monolith Stealth',
      rgb: [8, 10, 14], deepRgb: [4, 5, 8],
      primary: '#38BDF8', secondary: '#E2E8F0', voluntary: '#CBD5E1',
      tertiary: '#94A3B8', alert: '#FB7185', text: '#F8FAFC', muted: '#B8C2CE',
      subtle: 'rgba(255, 255, 255, 0.15)',
      ringColors: ['#F8FAFC', '#38BDF8', '#CBD5E1', '#94A3B8', '#64748B']
    }
  };

  const I18N = {
    en: {
      prayers: { fajr: 'Fajr', dhuhr: 'Dhuhr', asr: 'Asr', maghrib: 'Maghrib', isha: 'Isha' },
      ring: { FAJR: 'FAJR', DHUHR: 'DHUHR', ASR: 'ASR', MAGHRIB: 'MAGHRIB', ISHA: 'ISHA', ISHRAQ: 'ISHRAQ', DUHA: 'DUHA', ZAWAL: 'ZAWAL' },
      greg: 'Jan 1, 2027', gregShort: 'Jan 1', gregFull: 'January 1, 2027',
      hijri: '22 Rajab 1448 AH', hijriShort: '22 Rajab', hijriMonth: 'RAJAB',
      locShort: { jaynagar: 'Jaynagar, WB', delhi: 'New Delhi', makkah: 'Makkah' },
      locNorm:  { jaynagar: 'Jaynagar Mazilpur, WB', delhi: 'New Delhi, India', makkah: 'Makkah al-Mukarramah' },
      hum: 'Hum', next: 'Next', sr: 'SR', ss: 'SS', ish: 'Ishraq', duh: 'Duha', zawal: 'Zawal',
      passed: 'PAST', current: 'NOW', upcoming: 'NEXT', later: 'LATER',
      winOnly: 'Time window only · not prayer completion',
      volTag: 'VOL', fardBars: '5 FARD BARS', dayLen: 'DAY', kaaba: 'KAABA',
      sub: { 'TIME LEFT': 'TIME LEFT', 'VOLUNTARY': 'VOLUNTARY', 'ISHRAQ IN': 'ISHRAQ IN', 'DHUHR IN': 'DHUHR IN', 'MAGHRIB IN': 'MAGHRIB IN' }
    },
    bn: {
      prayers: { fajr: 'ফজর', dhuhr: 'যোহর', asr: 'আসর', maghrib: 'মাগরিব', isha: 'ইশা' },
      ring: { FAJR: 'ফজর', DHUHR: 'যোহর', ASR: 'আসর', MAGHRIB: 'মাগরিব', ISHA: 'ইশা', ISHRAQ: 'ইশরাক', DUHA: 'দুহা', ZAWAL: 'জাওয়াল' },
      greg: '১ জানু, ২০২৭', gregShort: '১ জানু', gregFull: '১ জানুয়ারি ২০২৭',
      hijri: '২২ রজব ১৪৪৮ হিঃ', hijriShort: '২২ রজব', hijriMonth: 'রজব',
      locShort: { jaynagar: 'জয়নগর', delhi: 'নয়াদিল্লি', makkah: 'মক্কা' },
      locNorm:  { jaynagar: 'জয়নগর মজিলপুর, WB', delhi: 'নয়াদিল্লি, ভারত', makkah: 'মক্কা মুকাররমা' },
      hum: 'আর্দ্রতা', next: 'পরবর্তী', sr: 'উদয়', ss: 'অস্ত', ish: 'ইশরাক', duh: 'দুহা', zawal: 'জাওয়াল',
      passed: 'শেষ', current: 'চলমান', upcoming: 'পরবর্তী', later: 'পরে',
      winOnly: 'শুধু সময়ের অবস্থা · নামাজ আদায় নির্দেশ করে না',
      volTag: 'নফল', fardBars: '৫ ফরজ বার', dayLen: 'দিন', kaaba: 'কাবা',
      sub: { 'TIME LEFT': 'সময় বাকি', 'VOLUNTARY': 'নফল সময়', 'ISHRAQ IN': 'ইশরাক বাকি', 'DHUHR IN': 'যোহর বাকি', 'MAGHRIB IN': 'মাগরিব বাকি' }
    },
    ur: {
      prayers: { fajr: 'فجر', dhuhr: 'ظہر', asr: 'عصر', maghrib: 'مغرب', isha: 'عشاء' },
      ring: { FAJR: 'فجر', DHUHR: 'ظہر', ASR: 'عصر', MAGHRIB: 'مغرب', ISHA: 'عشاء', ISHRAQ: 'اشراق', DUHA: 'چاشت', ZAWAL: 'زوال' },
      greg: '1 جنوری 2027', gregShort: '1 جنوری', gregFull: '1 جنوری 2027',
      hijri: '22 رجب 1448 ہجری', hijriShort: '22 رجب', hijriMonth: 'رجب',
      locShort: { jaynagar: 'جے نگر', delhi: 'نئی دہلی', makkah: 'مکہ' },
      locNorm:  { jaynagar: 'جے نگر مجل پور', delhi: 'نئی دہلی، بھارت', makkah: 'مکہ مکرمہ' },
      hum: 'نمی', next: 'اگلی', sr: 'طلوع', ss: 'غروب', ish: 'اشراق', duh: 'چاشت', zawal: 'زوال',
      passed: 'گزر گیا', current: 'جاری', upcoming: 'اگلی', later: 'بعد میں',
      winOnly: 'صرف وقت کی حالت · نماز کی ادائیگی نہیں',
      volTag: 'نفلی', fardBars: '5 فرض بار', dayLen: 'دن', kaaba: 'کعبہ',
      sub: { 'TIME LEFT': 'باقی وقت', 'VOLUNTARY': 'نفلی وقت', 'ISHRAQ IN': 'اشراق میں', 'DHUHR IN': 'ظہر میں', 'MAGHRIB IN': 'مغرب میں' }
    }
  };

  const BN_DIGITS = ['০', '১', '২', '৩', '৪', '৫', '৬', '৭', '৮', '৯'];
  const lDig = (str, lang) => lang === 'bn' ? String(str).replace(/\d/g, (d) => BN_DIGITS[d]) : String(str);

  const DESIGNS = [
    { num: '01', id: 'd01', name: 'Celestial Astrolabe Core', family: 'Circular Prayer Ring', tagline: 'Frosted astrolabe dial · 60-tick vernier · octagram reticle · full-feature keyhole pill', androidNote: 'Transparent RelativeLayout + semi-transparent 9-patch pill overlapping a ≤360px Canvas dial.' },
    { num: '02', id: 'd02', name: 'Orbital Telemetry Bridge', family: 'Prayer & Location Dashboard', tagline: 'Frosted 45° chamfered deck · protruding radar lens · weather, dates, telemetry & 5-Fard strip', androidNote: 'Stepped FrameLayout + tinted glass drawable + TextClock + Canvas radar Bitmap.' },
    { num: '03', id: 'd03', name: 'Phase-Lock Rail', family: 'Five Prayer Timeline', tagline: 'Frosted laser conduit · dates + weather + location header · hex Fard nodes & monolith + 3 pods', androidNote: 'Horizontal pill LinearLayout (4×2/5×2) or vertical monolith + 3 Canvas mini-rings (4×4).' },
    { num: '04', id: 'd04', name: 'Quantum Ring Array', family: 'Multi-Ring Prayer Tracker', tagline: 'Frosted 5 broken eccentric arcs · dates, weather, location & 5 dot-matrix pods (window only)', androidNote: 'Single Canvas Bitmap for 5 broken arcs + 5 dot-matrix pod Bitmaps.' },
    { num: '05', id: 'd05', name: 'Exo-Solar Observatory', family: 'Advanced Prayer Analytics', tagline: 'Frosted true solar altitude curve (-18°/+4.5°/Zenith) · signal bars · weather · Hijri reticle grid', androidNote: 'Canvas solar-altitude curve & histogram Bitmap + compact Hijri grid rows.' },
    { num: '06', id: 'd06', name: 'Stealth Keyhole Visor', family: 'Minimal 4×1 / 5×1 Visor Bar', tagline: 'Frosted alien visor pill packed cleanly with time, dates, weather, location & floating reticle', androidNote: 'Slim frosted RemoteViews bar + overlapping floating segmented reticle ImageView.' }
  ];

  function rgba(rgb, a) {
    return `rgba(${rgb[0]}, ${rgb[1]}, ${rgb[2]}, ${a.toFixed(2)})`;
  }

  function glassBg(pal, op, deep = false) {
    const a1 = Math.max(0.28, Math.min(0.96, op));
    const a2 = Math.max(0.32, Math.min(0.98, op + 0.08));
    if (deep) return `rgba(${pal.deepRgb[0]}, ${pal.deepRgb[1]}, ${pal.deepRgb[2]}, ${Math.max(0.25, op - 0.14).toFixed(2)})`;
    return `linear-gradient(155deg, ${rgba(pal.rgb, a1)}, ${rgba(pal.deepRgb, a2)})`;
  }

  function solarAltitudeDeg(schedule, nowMin) {
    const loc = schedule.location;
    const g = (2 * Math.PI / 365) * (schedule.date.dayOfYear - 1);
    const eq = 229.18 * (0.000075 + 0.001868 * Math.cos(g) - 0.032077 * Math.sin(g) - 0.014615 * Math.cos(2 * g) - 0.040849 * Math.sin(2 * g));
    const decl = 0.006918 - 0.399912 * Math.cos(g) + 0.070257 * Math.sin(g) - 0.006758 * Math.cos(2 * g) + 0.000907 * Math.sin(2 * g) - 0.002697 * Math.cos(3 * g) + 0.00148 * Math.sin(3 * g);
    const transitH = 12 + loc.tzHours - loc.lon / 15 - eq / 60;
    const ha = ((nowMin / 60) - transitH) * 15 * Math.PI / 180;
    const latR = loc.lat * Math.PI / 180;
    return Math.asin(Math.max(-1, Math.min(1, Math.sin(latR) * Math.sin(decl) + Math.cos(latR) * Math.cos(decl) * Math.cos(ha)))) * 180 / Math.PI;
  }

  function qiblaBearingDeg(latDeg, lonDeg) {
    if (Math.abs(latDeg - 21.4225) < 0.1 && Math.abs(lonDeg - 39.8262) < 0.1) return null;
    const kLat = 21.4225 * Math.PI / 180, kLon = 39.8262 * Math.PI / 180;
    const lat = latDeg * Math.PI / 180, dLon = kLon - lonDeg * Math.PI / 180;
    return ((Math.atan2(Math.sin(dLon), Math.cos(lat) * Math.tan(kLat) - Math.sin(lat) * Math.cos(dLon)) * 180 / Math.PI) + 360) % 360;
  }
  const fmtQbl = (lat, lon, L) => { const b = qiblaBearingDeg(lat, lon); return b === null ? L.kaaba : `${Math.round(b)}°`; };

  const esc = (str) => String(str).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;');

  function locText(loc, mode, lang) {
    const L = I18N[lang] || I18N.en;
    if (mode === 'long') return loc.longName;
    if (mode === 'short') return L.locShort[loc.id] || loc.shortName;
    return L.locNorm[loc.id] || loc.name;
  }

  function stateAccent(st, pal) {
    if (st.isProhibited || st.isEmergency) return pal.alert;
    if (st.isVoluntary) return pal.voluntary;
    if (st.activeObligatoryKey === 'isha') return pal.secondary;
    return pal.primary;
  }

  function arcPath(cx, cy, r, startDeg, endDeg) {
    const sweep = Math.max(0.2, Math.min(359.6, endDeg - startDeg));
    const a = (startDeg - 90) * Math.PI / 180, b = (startDeg + sweep - 90) * Math.PI / 180;
    return `M ${(cx + r * Math.cos(a)).toFixed(2)} ${(cy + r * Math.sin(a)).toFixed(2)} A ${r} ${r} 0 ${sweep > 180 ? 1 : 0} 1 ${(cx + r * Math.cos(b)).toFixed(2)} ${(cy + r * Math.sin(b)).toFixed(2)}`;
  }

  function ticksSvg(cx, cy, rOuter, count, minorCol, majorCol, majorEvery = 5, lenMin = 3, lenMaj = 5.5) {
    let out = '';
    for (let i = 0; i < count; i++) {
      const a = (i * (360 / count) - 90) * Math.PI / 180;
      const maj = i % majorEvery === 0, l = maj ? lenMaj : lenMin;
      out += `<line x1="${(cx + (rOuter - l) * Math.cos(a)).toFixed(1)}" y1="${(cy + (rOuter - l) * Math.sin(a)).toFixed(1)}" x2="${(cx + rOuter * Math.cos(a)).toFixed(1)}" y2="${(cy + rOuter * Math.sin(a)).toFixed(1)}" stroke="${maj ? majorCol : minorCol}" stroke-width="${maj ? 1.45 : 0.8}" stroke-linecap="round"/>`;
    }
    return out;
  }

  function octagramSvg(cx, cy, r, stroke) {
    const mk = (off) => Array.from({ length: 4 }, (_, i) => {
      const a = (i * 90 + off) * Math.PI / 180;
      return `${(cx + r * Math.cos(a)).toFixed(1)},${(cy + r * Math.sin(a)).toFixed(1)}`;
    }).join(' ');
    return `<polygon points="${mk(45)}" fill="none" stroke="${stroke}" stroke-width="0.7"/><polygon points="${mk(0)}" fill="none" stroke="${stroke}" stroke-width="0.7"/>`;
  }

  function cornerBrackets(col) {
    const s = 'position:absolute;width:10px;height:10px;pointer-events:none;z-index:5;';
    return `<span style="${s}top:5px;left:5px;border-top:1.5px solid ${col};border-left:1.5px solid ${col};"></span><span style="${s}top:5px;right:5px;border-top:1.5px solid ${col};border-right:1.5px solid ${col};"></span><span style="${s}bottom:5px;left:5px;border-bottom:1.5px solid ${col};border-left:1.5px solid ${col};"></span><span style="position:absolute;width:10px;height:10px;pointer-events:none;z-index:5;bottom:5px;right:5px;border-bottom:1.5px solid ${col};border-right:1.5px solid ${col};"></span>`;
  }

  // Frosted-glass shell (subtle 72% dark translucent core + blur + crisp specular top highlight)
  function shell(inner, pal, accent, opts, extraStyle = '') {
    const framed = opts.framed;
    const dir = opts.lang === 'ur' ? 'rtl' : 'ltr';
    const op = typeof opts.glassOpacity === 'number' ? opts.glassOpacity : 0.72;
    const clip = framed
      ? 'clip-path:polygon(13px 0, 100% 0, 100% calc(100% - 13px), calc(100% - 13px) 100%, 0 100%, 0 13px);'
      : 'border-radius:24px;';
    const blur = 'backdrop-filter:blur(13px) saturate(135%);-webkit-backdrop-filter:blur(13px) saturate(135%);';
    return `
      <div dir="${dir}" style="position:relative;width:100%;height:100%;${clip}background:${glassBg(pal, op)};${blur}border:1px solid ${framed ? accent + '66' : 'rgba(255,255,255,0.18)'};box-shadow:0 14px 36px rgba(0,0,0,0.42),inset 0 1px 0 rgba(255,255,255,0.16),inset 0 -1px 0 rgba(255,255,255,0.04);overflow:hidden;padding:${opts.pad || '10px 13px'};display:flex;flex-direction:column;${extraStyle}">
        <div style="position:absolute;inset:0;pointer-events:none;background:linear-gradient(135deg,rgba(255,255,255,0.08) 0%,transparent 38%,transparent 100%);"></div>
        ${framed ? cornerBrackets(accent + 'CC') : ''}
        <div style="position:relative;z-index:2;width:100%;height:100%;display:flex;flex-direction:column;justify-content:space-between;gap:4px;">
          ${inner}
        </div>
      </div>`;
  }

  function glassPanel(pal, op, borderCol = '') {
    return `background:${glassBg(pal, op, true)};border:1px solid ${borderCol || pal.subtle};backdrop-filter:blur(6px);-webkit-backdrop-filter:blur(6px);`;
  }

  function dotMatrixRing(size, pct, color, label, stateTxt = '') {
    const cx = size / 2, cy = size / 2, r = size * 0.37, segs = 20;
    const lit = Math.round(Math.max(0, Math.min(1, pct)) * segs);
    let out = '';
    for (let i = 0; i < segs; i++) {
      const a = (i * (360 / segs) - 90) * Math.PI / 180;
      out += `<line x1="${(cx + (r - 3.3) * Math.cos(a)).toFixed(1)}" y1="${(cy + (r - 3.3) * Math.sin(a)).toFixed(1)}" x2="${(cx + (r + 1.5) * Math.cos(a)).toFixed(1)}" y2="${(cy + (r + 1.5) * Math.sin(a)).toFixed(1)}" stroke="${i < lit ? color : 'rgba(255,255,255,0.16)'}" stroke-width="${i < lit ? 2.3 : 1.3}" stroke-linecap="round"/>`;
    }
    return `<svg width="${size}" height="${size}" viewBox="0 0 ${size} ${size}" style="flex-shrink:0;">${out}<text x="${cx}" y="${cy - (stateTxt ? 2 : 0)}" text-anchor="middle" dominant-baseline="central" fill="${lit > 0 ? '#F8FAFC' : '#94A3B8'}" font-size="${size * 0.25}" font-weight="800">${esc(label)}</text>${stateTxt ? `<text x="${cx}" y="${cy + size * 0.20}" text-anchor="middle" dominant-baseline="central" fill="${color}" font-size="${size * 0.13}" font-weight="700">${esc(stateTxt)}</text>` : ''}</svg>`;
  }


  // ═══════════════════════════════════════════════════════════════════════════
  // #01 — CELESTIAL ASTROLABE CORE (Frosted glass dial + full keyhole pill)
  // ═══════════════════════════════════════════════════════════════════════════
  function renderD01(s, st, sz, opts) {
    const pal = opts.pal, lang = opts.lang || 'en', L = I18N[lang], op = opts.glassOpacity ?? 0.72;
    const acc = stateAccent(st, pal), loc = locText(s.location, opts.textMode, lang);
    const alt = solarAltitudeDeg(s, st.nowMin), qbl = fmtQbl(s.location.lat, s.location.lon, L);
    const ds = sz === 'small' ? 128 : (sz === 'large' ? 204 : 154);
    const cx = ds / 2, cy = ds / 2, r = cx - 15;
    const minDeg = (m) => ((m % 1440) / 1440) * 360;
    const nowDeg = minDeg(st.nowMin), nr = (nowDeg - 90) * Math.PI / 180;
    const ringLabel = L.ring[st.ringName] || st.ringName;
    const nextLabel = L.prayers[st.nextPrayer.label.toLowerCase()] || st.nextPrayer.label;

    let markers = '';
    s.obligatory.forEach((p, idx) => {
      const col = pal.ringColors[idx % pal.ringColors.length];
      const a = (minDeg(p.start) - 90) * Math.PI / 180;
      const isAct = st.activeObligatoryKey === p.key;
      markers += `<circle cx="${(cx + r * Math.cos(a)).toFixed(1)}" cy="${(cy + r * Math.sin(a)).toFixed(1)}" r="${isAct ? 4.2 : 2.6}" fill="${col}" stroke="rgba(4,7,15,0.9)" stroke-width="1.2" />`;
      if (sz === 'large') {
        markers += `<text x="${(cx + (r + 10.5) * Math.cos(a)).toFixed(1)}" y="${(cy + (r + 10.5) * Math.sin(a)).toFixed(1)}" text-anchor="middle" dominant-baseline="central" fill="${isAct ? '#fff' : col}" font-size="8.5" font-weight="800">${p.short}</text>`;
      }
    });

    const dial = `
      <svg width="${ds}" height="${ds}" viewBox="0 0 ${ds} ${ds}" style="overflow:visible;flex-shrink:0;">
        <circle cx="${cx}" cy="${cy}" r="${r + 4}" fill="${glassBg(pal, op, true)}" stroke="${acc}55" stroke-width="1" />
        ${octagramSvg(cx, cy, r - 18, `${pal.primary}22`)}
        ${ticksSvg(cx, cy, r - 10, 60, 'rgba(255,255,255,0.20)', `${acc}99`, 5, 2.2, 4.8)}
        <path d="${arcPath(cx, cy, r, 10, 170)}" fill="none" stroke="rgba(255,255,255,0.16)" stroke-width="4.5" />
        <path d="${arcPath(cx, cy, r, 190, 350)}" fill="none" stroke="rgba(255,255,255,0.16)" stroke-width="4.5" />
        <path d="${arcPath(cx, cy, r - 9, minDeg(s.sunrise), minDeg(s.sunset))}" fill="none" stroke="${pal.voluntary}AA" stroke-width="2" stroke-dasharray="4 3" />
        <path d="${arcPath(cx, cy, r, nowDeg - Math.max(8, st.progress * 65), nowDeg)}" fill="none" stroke="${acc}" stroke-width="5" stroke-linecap="round" />
        <circle cx="${(cx + r * Math.cos(nr)).toFixed(1)}" cy="${(cy + r * Math.sin(nr)).toFixed(1)}" r="5" fill="none" stroke="${acc}" stroke-width="1.5" />
        <circle cx="${(cx + r * Math.cos(nr)).toFixed(1)}" cy="${(cy + r * Math.sin(nr)).toFixed(1)}" r="2" fill="#fff" />
        ${markers}
        <text x="${cx}" y="${cy - (sz === 'small' ? 14 : 20)}" text-anchor="middle" fill="${acc}" font-size="${sz === 'large' ? 10.5 : (sz === 'small' ? 8.5 : 9)}" font-weight="800" letter-spacing="0.08em">${esc(ringLabel)}</text>
        <text x="${cx}" y="${cy + 2}" text-anchor="middle" fill="${pal.text}" font-size="${sz === 'large' ? 27 : (sz === 'small' ? 18 : 20)}" font-weight="800" dir="ltr" class="tnum">${lDig(D.fmt12(st.nowMin, false), lang)}</text>
        <text x="${cx}" y="${cy + (sz === 'small' ? 15 : 21)}" text-anchor="middle" fill="${pal.muted}" font-size="${sz === 'large' ? 9.5 : 8}" font-weight="700" class="mono">${esc(nextLabel)} -${lDig(D.fmtDur(st.nextPrayer.remaining), lang)}</text>
      </svg>`;

    if (sz === 'small') {
      return shell(`
        <div class="mono" style="font-size:8.5px;color:${acc};display:flex;justify-content:space-between;font-weight:700;"><span>${L.hijriShort}</span><span style="color:${pal.text};">${lDig(s.location.tempC, lang)}°C</span></div>
        <div style="display:flex;justify-content:center;align-items:center;flex:1;">${dial}</div>
        <div class="mono" style="font-size:8px;color:${pal.muted};display:flex;justify-content:space-between;"><span>${esc(L.gregShort)}</span><span>💧${lDig(s.location.humidityPct, lang)}%</span></div>`, pal, acc, opts, 'padding:8px 10px;');
    }

    if (sz === 'medium' || sz === 'wide') {
      const pw = sz === 'wide' ? 292 : 208;
      const clip = opts.framed ? 'clip-path:polygon(14px 0,100% 0,100% 100%,14px 100%,0 50%);' : 'border-radius:999px 0 0 999px;';
      return `
        <div dir="${lang === 'ur' ? 'rtl' : 'ltr'}" style="width:100%;height:100%;display:flex;align-items:center;justify-content:center;">
          <div dir="ltr" style="display:flex;align-items:center;">
            <div dir="${lang === 'ur' ? 'rtl' : 'ltr'}" style="width:${pw}px;padding:10px 28px 10px 20px;margin-right:-24px;${clip}background:${glassBg(pal, op)};backdrop-filter:blur(13px) saturate(135%);-webkit-backdrop-filter:blur(13px) saturate(135%);border:1px solid ${acc}66;border-right:none;box-shadow:inset 0 1px 0 rgba(255,255,255,0.16),0 12px 30px rgba(0,0,0,0.38);display:flex;flex-direction:column;gap:3px;">
              <div style="display:flex;justify-content:space-between;align-items:center;gap:4px;">
                <span style="font-size:9px;color:${acc};font-weight:800;letter-spacing:0.08em;">${esc(L.hijri)}</span>
                <span class="mono" style="font-size:8.5px;color:${pal.muted};">${esc(L.greg)}</span>
              </div>
              <div style="font-size:11.5px;color:${pal.text};font-weight:700;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;">📍 ${esc(loc)}</div>
              <div class="mono" style="font-size:9px;color:${pal.muted};display:flex;gap:8px;flex-wrap:wrap;">
                <span style="color:${pal.text};font-weight:700;">🌡 ${lDig(s.location.tempC, lang)}°C</span>
                <span>💧 ${lDig(s.location.humidityPct, lang)}%</span>
                <span style="color:${pal.voluntary};">${L.sr} ${lDig(D.fmt12(s.sunrise, false), lang)}</span>
                <span style="color:${pal.alert};">${L.ss} ${lDig(D.fmt12(s.sunset, false), lang)}</span>
              </div>
              <div class="mono" style="font-size:8.5px;color:${pal.secondary};display:flex;gap:8px;flex-wrap:wrap;">
                <span>${L.ish} ${lDig(D.fmt12(s.ishraqStart, false), lang)}</span>
                <span>${L.duh} ${lDig(D.fmt12(s.duhaStart, false), lang)}</span>
                ${opts.telemetry && sz === 'wide' ? `<span>ALT ${alt >= 0 ? '+' : ''}${alt.toFixed(1)}° · QBL ${qbl}</span>` : ''}
              </div>
            </div>
            <div style="border-radius:999px;padding:5px;background:${glassBg(pal, Math.min(0.92, op + 0.08))};backdrop-filter:blur(13px);-webkit-backdrop-filter:blur(13px);border:1.4px solid ${acc}88;box-shadow:0 0 24px ${acc}2A;z-index:2;">
              ${dial}
            </div>
          </div>
        </div>`;
    }

    // Large (4x4): Pack ALL features cleanly!
    return shell(`
      <div style="display:flex;justify-content:space-between;align-items:flex-start;gap:6px;">
        <div style="min-width:0;">
          <div style="font-size:11px;color:${pal.text};font-weight:700;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;">📍 ${esc(loc)}</div>
          <div style="font-size:9.5px;color:${pal.muted};">${esc(L.gregFull)} · <strong style="color:${acc};">${esc(L.hijri)}</strong></div>
        </div>
        <div class="mono" style="text-align:right;font-size:9px;color:${pal.text};flex-shrink:0;">
          🌡 <strong>${lDig(s.location.tempC, lang)}°C</strong> · 💧${lDig(s.location.humidityPct, lang)}%
          ${opts.telemetry ? `<br><span style="color:${pal.secondary};">ALT ${alt >= 0 ? '+' : ''}${alt.toFixed(1)}° · QBL ${qbl}</span>` : ''}
        </div>
      </div>
      <div style="display:flex;justify-content:center;align-items:center;flex:1;">${dial}</div>
      <div class="mono" style="display:flex;justify-content:space-between;font-size:8.5px;padding:4px 8px;${glassPanel(pal, op)};color:${pal.muted};">
        <span style="color:${pal.voluntary};">↑${L.sr} ${lDig(D.fmt12(s.sunrise, false), lang)}</span>
        <span>${L.ish} ${lDig(D.fmt12(s.ishraqStart, false), lang)}</span>
        <span>${L.duh} ${lDig(D.fmt12(s.duhaStart, false), lang)}</span>
        <span style="color:${pal.alert};">↓${L.ss} ${lDig(D.fmt12(s.sunset, false), lang)}</span>
      </div>
      <div style="display:grid;grid-template-columns:repeat(5,1fr);gap:4px;font-size:9.5px;text-align:center;padding-top:4px;border-top:1px solid ${pal.subtle};">
        ${st.prayerStates.map((p, i) => { const act = p.key === st.activeObligatoryKey; return `<div style="padding:2px 1px;border:1px solid ${act ? pal.ringColors[i] : 'transparent'};background:${act ? pal.ringColors[i] + '1E' : 'transparent'};"><div style="color:${act ? pal.ringColors[i] : pal.muted};font-weight:800;">${L.prayers[p.key]}</div><div dir="ltr" class="mono" style="color:${act ? '#fff' : pal.text};">${lDig(D.fmt12(p.start, false), lang)}</div></div>`; }).join('')}
      </div>`, pal, acc, opts);
  }

  // ═══════════════════════════════════════════════════════════════════════════
  // #02 — ORBITAL TELEMETRY BRIDGE (Raised lens + full dashboard)
  // ═══════════════════════════════════════════════════════════════════════════
  function renderD02(s, st, sz, opts) {
    const pal = opts.pal, lang = opts.lang || 'en', L = I18N[lang], op = opts.glassOpacity ?? 0.72;
    const acc = stateAccent(st, pal), loc = locText(s.location, opts.textMode, lang);
    const alt = solarAltitudeDeg(s, st.nowMin), qbl = fmtQbl(s.location.lat, s.location.lon, L);
    const rs = sz === 'small' ? 92 : (sz === 'large' ? 124 : 108);
    const cx = rs / 2, cy = rs / 2, r = cx - 10;
    const sw = Math.max(8, st.progress * 360), rad = (sw - 90) * Math.PI / 180;
    const rName = L.ring[st.ringName] || st.ringName;
    const rSub = L.sub[st.subLabel] || st.subLabel;

    const lens = `
      <svg width="${rs}" height="${rs}" viewBox="0 0 ${rs} ${rs}" style="overflow:visible;flex-shrink:0;">
        <circle cx="${cx}" cy="${cy}" r="${r + 4}" fill="${glassBg(pal, op, true)}" stroke="${acc}77" stroke-width="1.2" />
        ${ticksSvg(cx, cy, r - 6, 36, 'rgba(255,255,255,0.2)', `${acc}77`, 9, 2, 4.2)}
        ${st.activeId === 'duha' ? `<path d="${arcPath(cx, cy, r, 332, 358)}" fill="none" stroke="${pal.alert}" stroke-width="5.5" stroke-linecap="round" />` : ''}
        <circle cx="${cx}" cy="${cy}" r="${r}" fill="none" stroke="rgba(255,255,255,0.16)" stroke-width="5" />
        <path d="${arcPath(cx, cy, r, 0, sw)}" fill="none" stroke="${acc}" stroke-width="5.5" stroke-linecap="round" />
        <circle cx="${(cx + r * Math.cos(rad)).toFixed(1)}" cy="${(cy + r * Math.sin(rad)).toFixed(1)}" r="3.2" fill="#fff" stroke="${acc}" stroke-width="1.8" />
        <text x="${cx}" y="${cy - 13}" text-anchor="middle" fill="${acc}" font-size="${rs * 0.095}" font-weight="800">${esc(rName)}</text>
        <text x="${cx}" y="${cy + 3}" text-anchor="middle" fill="${pal.text}" font-size="${rs * 0.155}" font-weight="800" dir="ltr" class="tnum">${lDig(D.fmtDur(st.rem), lang)}</text>
        <text x="${cx}" y="${cy + 17}" text-anchor="middle" fill="${pal.muted}" font-size="${rs * 0.068}" class="mono">${esc(rSub)}</text>
      </svg>`;

    if (sz === 'small') {
      return shell(`
        <div style="display:flex;justify-content:space-between;font-size:9.5px;"><strong dir="ltr" class="tnum">${lDig(D.fmt12(st.nowMin, true), lang)}</strong><span class="mono" style="color:${acc};">${lDig(s.location.tempC, lang)}°C·${lDig(s.location.humidityPct, lang)}%</span></div>
        <div style="display:flex;justify-content:center;">${lens}</div>
        <div style="font-size:8px;color:${pal.muted};text-align:center;line-height:1.25;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;">
          <strong style="color:${acc};">${esc(L.hijriShort)}</strong> · ${esc(L.gregShort)}<br>📍 ${esc(loc)}
        </div>`, pal, acc, opts, 'padding:8px 9px;');
    }

    const inner = `
      <div style="display:flex;justify-content:space-between;align-items:center;gap:8px;">
        <div style="min-width:0;flex:1;display:flex;flex-direction:column;gap:2.5px;">
          <div style="display:flex;align-items:center;gap:6px;">
            <span style="font-size:${sz === 'wide' ? 30 : 25}px;font-weight:800;line-height:1;" dir="ltr" class="tnum">${lDig(D.fmt12(st.nowMin, true), lang)}</span>
            ${opts.telemetry ? `<span class="mono" style="font-size:8px;padding:1.5px 5px;border:1px solid ${acc}55;color:${acc};">ASR 2×</span>` : ''}
          </div>
          <div style="height:1px;width:92%;background:linear-gradient(90deg,${acc}88,transparent);"></div>
          <div style="font-size:10px;color:${pal.muted};">${esc(L.gregFull)} · <strong style="color:${acc};">${esc(L.hijri)}</strong></div>
          <div style="font-size:10.5px;color:${pal.text};white-space:nowrap;overflow:hidden;text-overflow:ellipsis;">📍 ${esc(loc)}</div>
          <div class="mono" style="font-size:9px;color:${pal.muted};display:flex;flex-wrap:wrap;gap:7px;">
            <span>🌡 <strong style="color:${pal.text};">${lDig(s.location.tempC, lang)}°C</strong></span>
            <span>💧 ${lDig(s.location.humidityPct, lang)}% <span style="opacity:0.65;">(sim)</span></span>
            <span style="color:${pal.voluntary};">↑${lDig(D.fmt12(s.sunrise, false), lang)}</span>
            <span style="color:${pal.alert};">↓${lDig(D.fmt12(s.sunset, false), lang)}</span>
          </div>
          ${opts.telemetry ? `<div class="mono" style="font-size:8.5px;color:${pal.secondary};">ALT ${alt >= 0 ? '+' : ''}${alt.toFixed(1)}° · TRN ${lDig(D.fmt12(s.transit, false), lang)} · QBL ${qbl}</div>` : ''}
        </div>
        <div style="margin-top:-12px;">${lens}</div>
      </div>
      ${sz === 'large' ? `
        <div style="display:grid;grid-template-columns:1fr 1fr 1fr;gap:6px;margin-top:4px;">
          <div style="padding:6px;${glassPanel(pal, op, pal.voluntary + '44')};font-size:8.5px;"><div style="color:${pal.muted};">${L.ish} (${L.volTag})</div><div class="mono" style="color:${pal.voluntary};font-weight:700;">${lDig(D.fmt12(s.ishraqStart, false), lang)}</div></div>
          <div style="padding:6px;${glassPanel(pal, op, pal.tertiary + '44')};font-size:8.5px;"><div style="color:${pal.muted};">${L.duh} (${L.volTag})</div><div class="mono" style="color:${pal.tertiary};font-weight:700;">${lDig(D.fmt12(s.duhaStart, false), lang)}</div></div>
          <div style="padding:6px;${glassPanel(pal, op, pal.alert + '44')};font-size:8.5px;"><div style="color:${pal.muted};">${L.zawal}</div><div class="mono" style="color:${pal.alert};font-weight:700;">${lDig(D.fmt12(s.zawalStart, false), lang)}</div></div>
        </div>` : ''}
      ${sz !== 'small' ? `
        <div style="display:grid;grid-template-columns:repeat(5,1fr);gap:3px;padding-top:4px;border-top:1px solid ${pal.subtle};text-align:center;">
          ${st.prayerStates.map((p, i) => {
            const act = p.key === st.activeObligatoryKey;
            return `<div style="padding:2px 1px;border:1px solid ${act ? pal.ringColors[i] : 'transparent'};background:${act ? pal.ringColors[i] + '1E' : 'transparent'};"><div style="font-size:8.5px;font-weight:800;color:${act ? pal.ringColors[i] : pal.muted};">${L.prayers[p.key]}</div><div class="mono" style="font-size:9px;color:${act ? '#fff' : pal.text};">${lDig(D.fmt12(p.start, false), lang)}</div></div>`;
          }).join('')}
        </div>` : ''}`;

    return shell(inner, pal, acc, opts);
  }

  // ═══════════════════════════════════════════════════════════════════════════
  // #03 — PHASE-LOCK RAIL (Timeline packed with dates, weather & telemetry)
  // ═══════════════════════════════════════════════════════════════════════════
  function renderD03(s, st, sz, opts) {
    const pal = opts.pal, lang = opts.lang || 'en', L = I18N[lang], op = opts.glassOpacity ?? 0.72;
    const acc = stateAccent(st, pal), loc = locText(s.location, opts.textMode, lang);
    const nextLabel = L.prayers[st.nextPrayer.label.toLowerCase()] || st.nextPrayer.label;

    if (sz === 'small' || sz === 'large') {
      const Lrg = sz === 'large';
      const rows = st.prayerStates.map((p, i) => {
        const col = pal.ringColors[i], isAct = p.temporalState === 'current', isPassed = p.temporalState === 'passed';
        return `
          <div style="display:flex;align-items:center;gap:6px;padding:${Lrg ? '5px 8px' : '2.5px 4px'};border-left:2.5px solid ${isAct ? col : (isPassed ? 'rgba(148,163,184,0.35)' : col + '66')};background:${isAct ? col + '22' : 'transparent'};">
            <svg width="8" height="8" viewBox="0 0 12 12"><polygon points="6,1 11,6 6,11 1,6" fill="${isAct ? col : (isPassed ? '#64748B' : 'none')}" stroke="${isPassed ? '#64748B' : col}" stroke-width="1.6"/></svg>
            <span style="flex:1;font-size:${Lrg ? 11 : 9.5}px;font-weight:700;color:${isPassed ? '#94A3B8' : pal.text};">${L.prayers[p.key]}</span>
            ${Lrg ? `<span class="mono" style="font-size:8px;color:${isAct ? col : '#94A3B8'};font-weight:700;">${isAct ? L.current : (isPassed ? L.passed : L.upcoming)}</span>` : ''}
            <span class="mono" style="font-size:${Lrg ? 10.5 : 9}px;color:${isPassed ? '#94A3B8' : pal.text};">${lDig(D.fmt12(p.start, false), lang)}</span>
          </div>
          ${Lrg && p.key === 'fajr' ? `<div style="margin-left:10px;padding:1.5px 8px;border-left:1px dashed ${pal.voluntary}77;font-size:8.5px;color:${pal.voluntary};display:flex;justify-content:space-between;" class="mono"><span>◇ ${L.sr}</span><span>${lDig(D.fmt12(s.sunrise, false), lang)}</span></div>` : ''}`;
      }).join('');

      return shell(`
        <div style="display:flex;justify-content:space-between;align-items:center;">
          <span dir="ltr" class="tnum" style="font-size:${Lrg ? 15 : 11}px;font-weight:800;">${lDig(D.fmt12(st.nowMin, true), lang)}</span>
          <span class="mono" style="font-size:${Lrg ? 9.5 : 8.5}px;color:${acc};font-weight:700;">${esc(nextLabel)} -${lDig(D.fmtDur(st.nextPrayer.remaining), lang)}</span>
        </div>
        ${Lrg ? `<div style="font-size:9px;color:${pal.muted};display:flex;justify-content:space-between;"><span>${esc(L.gregFull)} · <strong style="color:${acc};">${esc(L.hijri)}</strong></span><span>🌡${lDig(s.location.tempC, lang)}°C 💧${lDig(s.location.humidityPct, lang)}%</span></div>` : ''}
        <div style="display:flex;flex-direction:column;gap:${Lrg ? 3.5 : 1.5}px;flex:1;justify-content:center;">${rows}</div>
        ${Lrg ? `
          <div style="display:flex;justify-content:space-between;align-items:center;padding-top:6px;border-top:1px solid ${pal.subtle};">
            <div style="font-size:8.5px;color:${pal.muted};max-width:52%;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;">
              📍 ${esc(loc)}<br><span class="mono" style="color:${pal.voluntary};">${L.ish} ${lDig(D.fmt12(s.ishraqStart, false), lang)} · ${L.duh} ${lDig(D.fmt12(s.duhaStart, false), lang)}</span>
            </div>
            <div style="display:flex;gap:4px;">
              ${dotMatrixRing(38, st.progress, acc, 'W', '')}
              ${dotMatrixRing(38, st.isDaytime ? st.daylightProgress : 0, pal.voluntary, 'S', '')}
              ${dotMatrixRing(38, s.date.hijriDay / s.date.hijriDaysInMonth, pal.tertiary, 'H', '')}
            </div>
          </div>` : `<div class="mono" style="font-size:8px;color:${pal.muted};display:flex;justify-content:space-between;"><span>${esc(L.hijriShort)}</span><span>${lDig(s.location.tempC, lang)}°C·${lDig(s.location.humidityPct, lang)}%</span></div>`}`, pal, acc, opts, sz === 'small' ? 'padding:8px 9px;' : '');
    }

    const posPct = Math.min(100, Math.max(0, ((st.nowMin - s.fajr) / Math.max(1, s.isha - s.fajr)) * 100));
    const srPct = Math.min(100, Math.max(0, ((s.sunrise - s.fajr) / Math.max(1, s.isha - s.fajr)) * 100));
    return shell(`
      <div style="display:flex;justify-content:space-between;align-items:flex-start;gap:6px;">
        <div style="min-width:0;">
          <div style="display:flex;align-items:baseline;gap:7px;">
            <span dir="ltr" class="tnum" style="font-size:18px;font-weight:800;line-height:1;">${lDig(D.fmt12(st.nowMin, true), lang)}</span>
            <span style="font-size:9.5px;color:${acc};font-weight:700;">${esc(L.hijri)}</span>
          </div>
          <div style="font-size:9.5px;color:${pal.muted};white-space:nowrap;overflow:hidden;text-overflow:ellipsis;max-width:${sz === 'wide' ? '305px' : '225px'};">${esc(L.greg)} · 📍 ${esc(loc)}</div>
        </div>
        <div style="text-align:right;flex-shrink:0;">
          <span class="mono" style="font-size:9.5px;padding:2px 7px;border:1px solid ${acc}66;color:${acc};font-weight:700;">${esc(nextLabel)} -${lDig(D.fmtDur(st.nextPrayer.remaining), lang)}</span>
          <div class="mono" style="font-size:8.5px;color:${pal.muted};margin-top:2px;">🌡${lDig(s.location.tempC, lang)}°C · 💧${lDig(s.location.humidityPct, lang)}%</div>
        </div>
      </div>
      <div style="position:relative;padding:9px 8px;${glassPanel(pal, op)};">
        <div style="position:relative;height:4px;background:rgba(255,255,255,0.16);margin:4px 14px 10px;">
          <div style="height:100%;width:${posPct.toFixed(1)}%;background:linear-gradient(90deg,${pal.primary},${pal.secondary},${pal.tertiary});box-shadow:0 0 10px ${acc};"></div>
          <span style="position:absolute;left:${srPct.toFixed(1)}%;top:-3px;width:8px;height:8px;transform:translateX(-50%) rotate(45deg);border:1.5px solid ${pal.voluntary};background:#050A16;"></span>
          <span style="position:absolute;left:${posPct.toFixed(1)}%;top:-7px;width:2px;height:18px;background:#fff;box-shadow:0 0 8px ${acc};transform:translateX(-50%);"></span>
        </div>
        <div style="display:grid;grid-template-columns:repeat(5,1fr);text-align:center;">
          ${st.prayerStates.map((p, i) => {
            const col = pal.ringColors[i], act = p.temporalState === 'current', past = p.temporalState === 'passed';
            return `<div><div style="font-size:10px;font-weight:800;color:${act ? col : (past ? '#94A3B8' : pal.text)};">${L.prayers[p.key]}</div><div class="mono" style="font-size:9px;color:${past ? '#94A3B8' : pal.text};">${lDig(D.fmt12(p.start, false), lang)}</div></div>`;
          }).join('')}
        </div>
      </div>
      <div class="mono" style="display:flex;justify-content:space-between;font-size:8.5px;color:${pal.muted};">
        <span style="color:${pal.voluntary};">◇ ${L.sr} ${lDig(D.fmt12(s.sunrise, false), lang)}</span>
        <span>${L.ish} ${lDig(D.fmt12(s.ishraqStart, false), lang)}</span>
        <span>${L.duh} ${lDig(D.fmt12(s.duhaStart, false), lang)}</span>
        <span style="color:${pal.alert};">↓${L.ss} ${lDig(D.fmt12(s.sunset, false), lang)}</span>
      </div>`, pal, acc, opts);
  }

  // ═══════════════════════════════════════════════════════════════════════════
  // #04 — QUANTUM RING ARRAY (5 broken arcs + full metadata, window only)
  // ═══════════════════════════════════════════════════════════════════════════
  function renderD04(s, st, sz, opts) {
    const pal = opts.pal, lang = opts.lang || 'en', L = I18N[lang], op = opts.glassOpacity ?? 0.72;
    const acc = stateAccent(st, pal), loc = locText(s.location, opts.textMode, lang);
    const cs = sz === 'small' ? 124 : (sz === 'large' ? 182 : 132);
    const cx = cs / 2, cy = cs / 2;
    const rName = L.ring[st.ringName] || st.ringName;
    const nextLabel = L.prayers[st.nextPrayer.label.toLowerCase()] || st.nextPrayer.label;

    const brokenArcs = st.prayerStates.map((p, i) => {
      const col = pal.ringColors[i], r = (cs / 2 - 9) - i * (sz === 'large' ? 11.5 : 8.5);
      const so = i * 28, td = arcPath(cx, cy, r, so, so + 292);
      const ff = p.temporalState === 'passed' ? 1 : (p.temporalState === 'current' ? Math.max(0.08, p.progress) : 0.01);
      return `<path d="${td}" fill="none" stroke="rgba(255,255,255,0.14)" stroke-width="${sz === 'large' ? 5 : 4.2}"/>${p.temporalState === 'upcoming' ? `<path d="${td}" fill="none" stroke="${col}" stroke-opacity="0.38" stroke-width="1.3" stroke-dasharray="2 5"/>` : `<path d="${arcPath(cx, cy, r, so, so + 292 * ff)}" fill="none" stroke="${col}" stroke-opacity="${p.temporalState === 'passed' ? 0.34 : 1}" stroke-width="${sz === 'large' ? 5 : 4.2}"/>`}`;
    }).join('');

    const core = `
      <svg width="${cs}" height="${cs}" viewBox="0 0 ${cs} ${cs}" style="flex-shrink:0;">
        ${ticksSvg(cx, cy, cs / 2 - 2, 24, 'rgba(255,255,255,0.18)', `${acc}77`, 6, 2, 3.8)}
        ${brokenArcs}
        <text x="${cx}" y="${cy - 9}" text-anchor="middle" fill="${acc}" font-size="${sz === 'large' ? 9.5 : 8}" font-weight="800">${esc(rName)}</text>
        <text x="${cx}" y="${cy + 6}" text-anchor="middle" fill="${pal.text}" font-size="${sz === 'large' ? 15.5 : 12.5}" font-weight="800" dir="ltr" class="tnum">${lDig(D.fmtDur(st.rem), lang)}</text>
        <text x="${cx}" y="${cy + 18}" text-anchor="middle" fill="${pal.muted}" font-size="${sz === 'large' ? 7 : 6}" class="mono">${lDig(D.fmt12(st.nowMin, false), lang)}</text>
      </svg>`;

    const pods = `
      <div style="display:grid;grid-template-columns:repeat(5,1fr);gap:3px;width:100%;">
        ${st.prayerStates.map((p, i) => {
          const col = p.temporalState === 'passed' ? '#94A3B8' : pal.ringColors[i];
          const lbl = p.temporalState === 'passed' ? L.passed : (p.temporalState === 'current' ? L.current : (p.isNext ? L.upcoming : L.later));
          return `<div style="display:flex;justify-content:center;padding:2px 1px;border:1px solid ${p.temporalState === 'current' ? col : pal.subtle};${glassPanel(pal, op)};">${dotMatrixRing(sz === 'large' ? 42 : 33, p.temporalState === 'passed' ? 1 : p.progress, col, p.short, lbl)}</div>`;
        }).join('')}
      </div>`;

    if (sz === 'small') {
      return shell(`
        <div class="mono" style="font-size:8.5px;display:flex;justify-content:space-between;"><strong style="color:${acc};">${esc(L.hijriShort)}</strong><span>${lDig(s.location.tempC, lang)}°C·${lDig(s.location.humidityPct, lang)}%</span></div>
        <div style="display:flex;justify-content:center;flex:1;align-items:center;">${core}</div>
        <div class="mono" style="font-size:8px;color:${pal.muted};text-align:center;">${esc(nextLabel)} -${lDig(D.fmtDur(st.nextPrayer.remaining), lang)} · ${esc(loc)}</div>`, pal, acc, opts, 'padding:8px 9px;');
    }
    if (sz === 'large') {
      return shell(`
        <div style="display:flex;justify-content:space-between;align-items:flex-start;">
          <div style="min-width:0;"><div style="font-size:16px;font-weight:800;line-height:1;" dir="ltr" class="tnum">${lDig(D.fmt12(st.nowMin, true), lang)}</div><div style="font-size:9px;color:${pal.muted};">${esc(L.gregFull)} · <strong style="color:${acc};">${esc(L.hijri)}</strong></div><div style="font-size:9.5px;color:${pal.text};white-space:nowrap;overflow:hidden;text-overflow:ellipsis;">📍 ${esc(loc)}</div></div>
          <div class="mono" style="text-align:right;font-size:8.5px;color:${pal.muted};"><strong style="color:${pal.text};">${lDig(s.location.tempC, lang)}°C</strong> · 💧${lDig(s.location.humidityPct, lang)}%<br><span style="color:${acc};">${esc(nextLabel)} -${lDig(D.fmtDur(st.nextPrayer.remaining), lang)}</span></div>
        </div>
        <div style="display:flex;justify-content:center;">${core}</div>
        ${pods}
        <div class="mono" style="display:flex;justify-content:space-between;font-size:8.5px;color:${pal.muted};">
          <span style="color:${pal.voluntary};">↑${lDig(D.fmt12(s.sunrise, false), lang)} ↓${lDig(D.fmt12(s.sunset, false), lang)}</span>
          <span>${L.ish} ${lDig(D.fmt12(s.ishraqStart, false), lang)}</span>
          <span>${L.duh} ${lDig(D.fmt12(s.duhaStart, false), lang)}</span>
        </div>
        <div style="font-size:8px;color:${pal.muted};text-align:center;">${esc(L.winOnly)}</div>`, pal, acc, opts);
    }
    return shell(`
      <div style="display:flex;align-items:center;gap:10px;height:100%;">
        ${core}
        <div style="flex:1;min-width:0;display:flex;flex-direction:column;gap:5px;justify-content:center;">
          <div style="display:flex;justify-content:space-between;align-items:baseline;">
            <strong dir="ltr" class="tnum" style="font-size:16px;">${lDig(D.fmt12(st.nowMin, true), lang)}</strong>
            <span class="mono" style="font-size:8.5px;color:${pal.text};">${lDig(s.location.tempC, lang)}°C · 💧${lDig(s.location.humidityPct, lang)}%</span>
          </div>
          <div style="font-size:8.5px;color:${pal.muted};white-space:nowrap;overflow:hidden;text-overflow:ellipsis;"><strong style="color:${acc};">${esc(L.hijri)}</strong> · ${esc(L.greg)} · 📍 ${esc(loc)}</div>
          ${pods}
          <div class="mono" style="display:flex;justify-content:space-between;font-size:8px;color:${pal.muted};"><span style="color:${pal.voluntary};">↑${lDig(D.fmt12(s.sunrise, false), lang)} ↓${lDig(D.fmt12(s.sunset, false), lang)}</span><span>${esc(L.winOnly.split('·')[0].trim())}</span></div>
        </div>
      </div>`, pal, acc, opts);
  }

  // ═══════════════════════════════════════════════════════════════════════════
  // #05 — EXO-SOLAR OBSERVATORY (True curve + bars + weather + Hijri grid)
  // ═══════════════════════════════════════════════════════════════════════════
  function renderD05(s, st, sz, opts) {
    const pal = opts.pal, lang = opts.lang || 'en', L = I18N[lang], op = opts.glassOpacity ?? 0.72;
    const acc = stateAccent(st, pal), loc = locText(s.location, opts.textMode, lang);
    const alt = solarAltitudeDeg(s, st.nowMin), qbl = fmtQbl(s.location.lat, s.location.lon, L);
    const nextLabel = L.prayers[st.nextPrayer.label.toLowerCase()] || st.nextPrayer.label;
    const wW = 240, wH = sz === 'large' ? 70 : 48;
    const aY = (a) => wH - 5 - ((a + 25) / 80) * (wH - 10);
    const lineD = Array.from({ length: 49 }, (_, i) => [i / 48 * wW, Math.max(3, Math.min(wH - 3, aY(solarAltitudeDeg(s, i / 48 * 1440))))]).map((pt, i) => `${i === 0 ? 'M' : 'L'}${pt[0].toFixed(1)},${pt[1].toFixed(1)}`).join(' ');
    const curX = (st.nowMin / 1440) * wW, curY = Math.max(3, Math.min(wH - 3, aY(alt)));

    const curve = `<svg width="100%" height="${wH}" viewBox="0 0 ${wW} ${wH}" preserveAspectRatio="none" style="display:block;"><line x1="0" y1="${aY(-0.833).toFixed(1)}" x2="${wW}" y2="${aY(-0.833).toFixed(1)}" stroke="rgba(255,255,255,0.28)" stroke-dasharray="3 3"/><line x1="0" y1="${aY(4.5).toFixed(1)}" x2="${wW}" y2="${aY(4.5).toFixed(1)}" stroke="${pal.voluntary}55" stroke-dasharray="2 4"/><path d="${lineD}" fill="none" stroke="${acc}" stroke-width="2"/><line x1="${curX.toFixed(1)}" y1="0" x2="${curX.toFixed(1)}" y2="${wH}" stroke="${acc}55"/><circle cx="${curX.toFixed(1)}" cy="${curY.toFixed(1)}" r="3.8" fill="${alt >= 0 ? pal.voluntary : pal.secondary}" stroke="#fff" stroke-width="1.3"/></svg>`;
    const mx = Math.max(...st.prayerStates.map((p) => p.durationMin));
    const bars = st.prayerStates.map((p, i) => `<div style="flex:1;display:flex;flex-direction:column;align-items:center;gap:2px;"><div style="height:${sz === 'large' ? 42 : 28}px;width:100%;display:flex;align-items:flex-end;justify-content:center;"><div style="width:8px;height:${Math.max(18, Math.round(p.durationMin / mx * 100))}%;background:${pal.ringColors[i]};opacity:${p.temporalState === 'passed' ? 0.35 : 1};"></div></div><span class="mono" style="font-size:8px;color:${pal.muted};">${p.short}</span></div>`).join('');
    let cal = ''; for (let i = 0; i < s.date.hijriStartWeekday; i++) cal += '<span></span>'; for (let d = 1; d <= s.date.hijriDaysInMonth; d++) cal += `<span class="mono" style="width:14px;height:14px;display:inline-flex;align-items:center;justify-content:center;font-size:8px;${d === s.date.hijriDay ? `border:1px solid ${acc};color:${acc};font-weight:800;` : 'color:#94A3B8;'}">${lDig(d, lang)}</span>`;
    const moon = `<svg width="20" height="20" viewBox="0 0 24 24"><circle cx="12" cy="12" r="9" fill="rgba(15,23,42,0.8)" stroke="${pal.secondary}66"/><path d="M12,3 A9,9 0 1,0 12,21 A6,9 0 1,1 12,3 Z" fill="${pal.secondary}"/></svg>`;

    if (sz === 'small') {
      return shell(`
        <div style="display:flex;justify-content:space-between;font-size:9px;"><strong dir="ltr" class="tnum">${lDig(D.fmt12(st.nowMin, true), lang)}</strong><span class="mono" style="color:${acc};">${lDig(s.location.tempC, lang)}°C·${lDig(s.location.humidityPct, lang)}%</span></div>
        ${curve}
        <div style="display:flex;gap:3px;">${bars}</div>
        <div class="mono" style="display:flex;justify-content:space-between;font-size:8px;color:${pal.muted};"><span>${esc(L.hijriShort)}</span><span style="color:${acc};">${esc(nextLabel)} -${lDig(D.fmtDur(st.nextPrayer.remaining), lang)}</span></div>`, pal, acc, opts, 'padding:8px 9px;');
    }

    if (sz === 'large') {
      return shell(`
        <div style="display:flex;justify-content:space-between;align-items:flex-start;">
          <div style="min-width:0;"><div style="font-size:17px;font-weight:800;line-height:1;" dir="ltr" class="tnum">${lDig(D.fmt12(st.nowMin, true), lang)} <span style="font-size:9.5px;color:${acc};">${esc(L.hijri)}</span></div><div style="font-size:9.5px;color:${pal.muted};">${esc(L.gregFull)} · 📍 ${esc(loc)}</div></div>
          <div style="display:flex;align-items:center;gap:5px;">${moon}<div class="mono" style="font-size:8.5px;text-align:right;"><strong style="color:${pal.text};">${lDig(s.location.tempC, lang)}°C</strong> · 💧${lDig(s.location.humidityPct, lang)}%<br><span style="color:${acc};">${esc(nextLabel)} -${lDig(D.fmtDur(st.nextPrayer.remaining), lang)}</span></div></div>
        </div>
        <div style="padding:6px 8px;${glassPanel(pal, op)};">
          <div class="mono" style="display:flex;justify-content:space-between;font-size:8px;color:${pal.muted};margin-bottom:2px;"><span>ALT ${alt >= 0 ? '+' : ''}${alt.toFixed(1)}°</span><span>-18° · -0.8° · +4.5°</span><span>${L.dayLen} ${lDig(D.fmtDur(s.daylightMin), lang)}</span></div>
          ${curve}
        </div>
        <div style="display:grid;grid-template-columns:1.05fr 0.95fr;gap:7px;flex:1;">
          <div style="padding:6px 8px;${glassPanel(pal, op)};display:flex;flex-direction:column;justify-content:space-between;"><div class="mono" style="font-size:8px;color:${pal.muted};">${L.fardBars}</div><div style="display:flex;gap:3px;">${bars}</div><div class="mono" style="font-size:8px;color:${acc};">${esc(L.ring[st.ringName] || st.ringName)} · ${Math.round(st.progress * 100)}%</div></div>
          <div style="padding:6px;${glassPanel(pal, op)};display:flex;flex-direction:column;gap:3px;"><div class="mono" style="font-size:8px;color:${pal.secondary};display:flex;justify-content:space-between;"><span>${L.hijriMonth}</span><span>${lDig(s.date.hijriYear, lang)}</span></div><div style="display:grid;grid-template-columns:repeat(7,1fr);gap:1px;place-items:center;">${cal}</div></div>
        </div>
        <div class="mono" style="display:flex;justify-content:space-between;font-size:8.5px;color:${pal.muted};">
          <span style="color:${pal.voluntary};">↑${lDig(D.fmt12(s.sunrise, false), lang)} ↓${lDig(D.fmt12(s.sunset, false), lang)}</span>
          <span>${L.ish} ${lDig(D.fmt12(s.ishraqStart, false), lang)} · ${L.duh} ${lDig(D.fmt12(s.duhaStart, false), lang)}</span>
          ${opts.telemetry ? `<span>QBL ${qbl}</span>` : ''}
        </div>`, pal, acc, opts);
    }

    return shell(`
      <div style="display:flex;gap:9px;height:100%;">
        <div style="flex:1.25;min-width:0;display:flex;flex-direction:column;justify-content:space-between;">
          <div style="display:flex;justify-content:space-between;align-items:baseline;">
            <strong dir="ltr" class="tnum" style="font-size:15px;">${lDig(D.fmt12(st.nowMin, true), lang)}</strong>
            <span class="mono" style="font-size:8.5px;color:${acc};">ALT ${alt >= 0 ? '+' : ''}${alt.toFixed(1)}° · ${L.dayLen} ${lDig(D.fmtDur(s.daylightMin), lang)}</span>
          </div>
          ${curve}
          <div class="mono" style="font-size:8px;color:${pal.muted};display:flex;justify-content:space-between;"><span style="white-space:nowrap;overflow:hidden;text-overflow:ellipsis;max-width:56%;">📍 ${esc(loc)}</span><span style="color:${acc};">${esc(nextLabel)} -${lDig(D.fmtDur(st.nextPrayer.remaining), lang)}</span></div>
        </div>
        <div style="flex:0.75;padding:6px;${glassPanel(pal, op)};display:flex;flex-direction:column;justify-content:space-between;">
          <div style="display:flex;justify-content:space-between;align-items:center;"><span class="mono" style="font-size:8px;color:${pal.text};">🌡${lDig(s.location.tempC, lang)}°C 💧${lDig(s.location.humidityPct, lang)}%</span>${moon}</div>
          <div style="display:flex;gap:2px;">${bars}</div>
          <div class="mono" style="font-size:8px;color:${pal.secondary};text-align:center;">${esc(L.hijri)} · ${esc(L.greg)}</div>
        </div>
      </div>`, pal, acc, opts);
  }

  // ═══════════════════════════════════════════════════════════════════════════
  // #06 — STEALTH KEYHOLE VISOR (Frosted visor packed with essentials)
  // ═══════════════════════════════════════════════════════════════════════════
  function renderD06(s, st, sz, opts) {
    const pal = opts.pal, lang = opts.lang || 'en', L = I18N[lang], op = opts.glassOpacity ?? 0.72;
    const acc = stateAccent(st, pal), loc = locText(s.location, opts.textMode, lang);
    const rs = sz === 'small' ? 114 : (sz === 'large' ? 168 : 112);
    const rName = L.ring[st.ringName] || st.ringName;
    const rSub = L.sub[st.subLabel] || st.subLabel;
    const nextLabel = L.prayers[st.nextPrayer.label.toLowerCase()] || st.nextPrayer.label;

    const rg = `
      <svg width="${rs}" height="${rs}" viewBox="0 0 ${rs} ${rs}" style="flex-shrink:0;">
        <circle cx="${rs / 2}" cy="${rs / 2}" r="${rs / 2 - 4}" fill="${glassBg(pal, op, true)}" stroke="${acc}88" stroke-width="1.3"/>
        ${ticksSvg(rs / 2, rs / 2, rs / 2 - 9, 24, 'rgba(255,255,255,0.22)', acc, 6, 2, 4.2)}
        <path d="${arcPath(rs / 2, rs / 2, rs / 2 - 14, 0, Math.max(8, st.progress * 360))}" fill="none" stroke="${acc}" stroke-width="4.5" stroke-linecap="round"/>
        <text x="${rs / 2}" y="${rs / 2 - 10}" text-anchor="middle" fill="${acc}" font-size="${rs * 0.095}" font-weight="800">${esc(rName)}</text>
        <text x="${rs / 2}" y="${rs / 2 + 7}" text-anchor="middle" fill="${pal.text}" font-size="${rs * 0.16}" font-weight="800" dir="ltr" class="tnum">${lDig(D.fmtDur(st.rem), lang)}</text>
        <text x="${rs / 2}" y="${rs / 2 + 21}" text-anchor="middle" fill="${pal.muted}" font-size="${rs * 0.068}" class="mono">${esc(rSub)}</text>
      </svg>`;

    if (sz === 'small') {
      return shell(`
        <div class="mono" style="font-size:8.5px;display:flex;justify-content:space-between;"><strong dir="ltr" class="tnum">${lDig(D.fmt12(st.nowMin, true), lang)}</strong><span style="color:${acc};">${lDig(s.location.tempC, lang)}°C</span></div>
        <div style="display:flex;justify-content:center;flex:1;align-items:center;">${rg}</div>
        <div class="mono" style="font-size:8px;color:${pal.muted};text-align:center;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;">${esc(L.hijriShort)} · 💧${lDig(s.location.humidityPct, lang)}% · ${esc(loc)}</div>`, pal, acc, opts, 'padding:8px;');
    }

    if (sz === 'large') {
      return shell(`
        <div style="text-align:center;">
          <div dir="ltr" class="tnum" style="font-size:28px;font-weight:800;line-height:1;">${lDig(D.fmt12(st.nowMin, true), lang)}</div>
          <div style="font-size:10px;color:${pal.muted};margin-top:2px;">${esc(L.gregFull)} · <strong style="color:${acc};">${esc(L.hijri)}</strong></div>
          <div style="font-size:10.5px;color:${pal.text};margin-top:2px;">📍 ${esc(loc)} · 🌡 ${lDig(s.location.tempC, lang)}°C · 💧 ${lDig(s.location.humidityPct, lang)}%</div>
        </div>
        <div style="display:flex;justify-content:center;">${rg}</div>
        <div class="mono" style="display:flex;justify-content:space-between;font-size:8.5px;color:${pal.muted};padding:4px 8px;${glassPanel(pal, op)};">
          <span style="color:${pal.voluntary};">↑${L.sr} ${lDig(D.fmt12(s.sunrise, false), lang)}</span>
          <span>${L.ish} ${lDig(D.fmt12(s.ishraqStart, false), lang)}</span>
          <span>${L.duh} ${lDig(D.fmt12(s.duhaStart, false), lang)}</span>
          <span style="color:${pal.alert};">↓${L.ss} ${lDig(D.fmt12(s.sunset, false), lang)}</span>
        </div>
        <div style="display:grid;grid-template-columns:repeat(5,1fr);gap:3px;text-align:center;font-size:9px;">
          ${st.prayerStates.map((p, i) => `<div style="padding:3px 1px;border:1px solid ${p.key === st.activeObligatoryKey ? pal.ringColors[i] : 'transparent'};"><div style="color:${pal.ringColors[i]};font-weight:800;">${L.prayers[p.key]}</div><div class="mono" style="color:${pal.text};">${lDig(D.fmt12(p.start, false), lang)}</div></div>`).join('')}
        </div>`, pal, acc, opts);
    }

    const barW = sz === 'wide' ? 326 : 238;
    const clip = opts.framed ? 'clip-path:polygon(12px 0,100% 0,100% 100%,12px 100%,0 50%);' : 'border-radius:999px 0 0 999px;';
    return `
      <div dir="${lang === 'ur' ? 'rtl' : 'ltr'}" style="width:100%;height:100%;display:flex;align-items:center;justify-content:center;">
        <div dir="ltr" style="display:flex;align-items:center;">
          <div dir="${lang === 'ur' ? 'rtl' : 'ltr'}" style="width:${barW}px;padding:10px 28px 10px 20px;margin-right:-24px;${clip}background:${glassBg(pal, op)};backdrop-filter:blur(13px) saturate(135%);-webkit-backdrop-filter:blur(13px) saturate(135%);border:1px solid ${acc}66;border-right:none;box-shadow:inset 0 1px 0 rgba(255,255,255,0.16),0 10px 24px rgba(0,0,0,0.40);display:flex;flex-direction:column;gap:2.5px;">
            <div style="display:flex;justify-content:space-between;align-items:baseline;gap:6px;">
              <span dir="ltr" class="tnum" style="font-size:${sz === 'wide' ? 21 : 18}px;font-weight:800;line-height:1;">${lDig(D.fmt12(st.nowMin, true), lang)}</span>
              <span class="mono" style="font-size:8.5px;color:${pal.text};">🌡${lDig(s.location.tempC, lang)}°C 💧${lDig(s.location.humidityPct, lang)}%</span>
            </div>
            <div style="font-size:8.5px;color:${pal.muted};white-space:nowrap;overflow:hidden;text-overflow:ellipsis;">${esc(L.greg)} · <strong style="color:${acc};">${esc(L.hijri)}</strong></div>
            <div style="font-size:9.5px;color:${pal.text};white-space:nowrap;overflow:hidden;text-overflow:ellipsis;">📍 ${esc(loc)}</div>
            <div class="mono" style="font-size:8.2px;color:${pal.muted};display:flex;gap:7px;flex-wrap:wrap;">
              <span style="color:${pal.voluntary};">↑${lDig(D.fmt12(s.sunrise, false), lang)}</span>
              <span style="color:${pal.alert};">↓${lDig(D.fmt12(s.sunset, false), lang)}</span>
              <span style="color:${acc};">${esc(nextLabel)} -${lDig(D.fmtDur(st.nextPrayer.remaining), lang)}</span>
            </div>
          </div>
          <div style="z-index:2;border-radius:999px;background:${glassBg(pal, op, true)};backdrop-filter:blur(12px);-webkit-backdrop-filter:blur(12px);filter:drop-shadow(0 0 16px ${acc}33);">${rg}</div>
        </div>
      </div>`;
  }

  function render(id, s, st, sz, opts) {
    switch (id) {
      case 'd01': return renderD01(s, st, sz, opts);
      case 'd02': return renderD02(s, st, sz, opts);
      case 'd03': return renderD03(s, st, sz, opts);
      case 'd04': return renderD04(s, st, sz, opts);
      case 'd05': return renderD05(s, st, sz, opts);
      case 'd06': return renderD06(s, st, sz, opts);
      default: return renderD01(s, st, sz, opts);
    }
  }

  global.AlienHudSuite = { PALETTES, DESIGNS, I18N, render, solarAltitudeDeg, qiblaBearingDeg };
})(window);
