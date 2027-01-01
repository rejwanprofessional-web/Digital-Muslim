/**
 * ISOLATED PROTOTYPE RENDERERS — 5 Distinct Android Home Screen Widget Concepts
 *
 * Inspired by the user's three visual references:
 *  1) Hand-drawn "New HUD Designs" notebook sketch (raised circular gauge, keyhole pill,
 *     stepped asymmetric silhouette, vertical rail + 3-ring strip, compact pill schedule).
 *  2) Neon radial HUD gauges, concentric multi-ring tracker, calendar dot matrix.
 *  3) Smooth daylight progression wave, rounded vertical duration bars, analytics cards.
 *
 * Completely independent from the existing Android production app.
 */
(function (global) {
  'use strict';

  const D = global.WidgetPrototypeData;

  const WIDGET_CATALOG = [
    {
      id: 'w1',
      title: '1. Circular Prayer Ring',
      subtitle: 'Keyhole pill silhouette + large 24h dial with 5 prayer, Sunrise & Sunset markers',
      accent: '#22F3E4',
      androidNote: 'Transparent RelativeLayout + 9-patch pill overlapping a Canvas-rendered Bitmap ring.'
    },
    {
      id: 'w2',
      title: '2. Prayer & Location Dashboard',
      subtitle: 'Raised circular gauge sketch with clock, Hijri, location, weather & sunrise/sunset',
      accent: '#3B82F6',
      androidNote: 'TextClock + TextViews in stepped container + dual-gradient Canvas ring Bitmap.'
    },
    {
      id: 'w3',
      title: '3. Five Prayer Timeline',
      subtitle: 'Past / active / upcoming rail for 5 Fard prayers + distinct Sunrise/Ishraq/Duha markers',
      accent: '#8B5CF6',
      androidNote: 'Horizontal pill strip (4×2 / 5×2) or tall vertical rail card (2×2 / 4×4) via LinearLayout.'
    },
    {
      id: 'w4',
      title: '4. Multi-Ring Prayer Tracker',
      subtitle: 'Smartwatch-inspired 5 concentric rings & mini-gauges (time window only, never completion)',
      accent: '#EC4899',
      androidNote: 'Single Canvas Bitmap for 5 concentric arcs + 5 compact mini-ring Bitmaps.'
    },
    {
      id: 'w5',
      title: '5. Advanced Prayer Analytics',
      subtitle: 'Daylight wave, duration bars, Hijri calendar grid, location & voluntary window strip',
      accent: '#38BDF8',
      androidNote: 'Canvas daylight wave + duration bar Bitmap + lightweight LinearLayout Hijri grid.'
    }
  ];

  function esc(str) {
    return String(str)
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;');
  }

  function locText(loc, textMode) {
    if (textMode === 'long') return loc.longName;
    if (textMode === 'short') return loc.shortName;
    return loc.name;
  }

  // Helper: SVG radial ticks around a circle
  function svgTicks(cx, cy, rOuter, count, color, majorColor) {
    let out = '';
    for (let i = 0; i < count; i++) {
      const a = (i * (360 / count) - 90) * Math.PI / 180;
      const major = i % (count / 4) === 0;
      const len = major ? 6.5 : 3.5;
      const x1 = cx + (rOuter - len) * Math.cos(a);
      const y1 = cy + (rOuter - len) * Math.sin(a);
      const x2 = cx + rOuter * Math.cos(a);
      const y2 = cy + rOuter * Math.sin(a);
      out += `<line x1="${x1.toFixed(1)}" y1="${y1.toFixed(1)}" x2="${x2.toFixed(1)}" y2="${y2.toFixed(1)}" stroke="${major ? majorColor : color}" stroke-width="${major ? 1.8 : 1.0}" stroke-linecap="round" />`;
    }
    return out;
  }

  // Helper: SVG arc path from startDeg to endDeg (0° = 12 o'clock)
  function svgArcPath(cx, cy, r, startDeg, endDeg) {
    const sweep = Math.max(0.1, Math.min(359.9, endDeg - startDeg));
    const s = (startDeg - 90) * Math.PI / 180;
    const e = (startDeg + sweep - 90) * Math.PI / 180;
    const x1 = cx + r * Math.cos(s), y1 = cy + r * Math.sin(s);
    const x2 = cx + r * Math.cos(e), y2 = cy + r * Math.sin(e);
    const large = sweep > 180 ? 1 : 0;
    return `M ${x1.toFixed(2)} ${y1.toFixed(2)} A ${r} ${r} 0 ${large} 1 ${x2.toFixed(2)} ${y2.toFixed(2)}`;
  }

  // Helper: Glow ring SVG (reusable for W2 & W3 micro rings)
  function miniRingSvg(size, progress, color, centerTop, centerBottom, opts = {}) {
    const cx = size / 2, cy = size / 2;
    const stroke = opts.stroke || Math.max(4, size * 0.088);
    const r = cx - stroke * 1.15;
    const circ = 2 * Math.PI * r;
    const pct = Math.max(0, Math.min(1, progress));
    const dash = (pct * circ).toFixed(2);
    const ang = (pct * 360 - 90) * Math.PI / 180;
    const dotX = cx + r * Math.cos(ang);
    const dotY = cy + r * Math.sin(ang);
    const gradId = `g_${Math.random().toString(36).slice(2, 8)}`;
    const color2 = opts.color2 || (opts.alert ? '#A31D2D' : '#3B82F6');
    return `
      <svg width="${size}" height="${size}" viewBox="0 0 ${size} ${size}" style="overflow:visible;flex-shrink:0;">
        <defs>
          <linearGradient id="${gradId}" x1="0%" y1="0%" x2="100%" y2="100%">
            <stop offset="0%" stop-color="${color}" />
            <stop offset="100%" stop-color="${color2}" />
          </linearGradient>
          <filter id="glow_${gradId}" x="-30%" y="-30%" width="160%" height="160%">
            <feGaussianBlur stdDeviation="2.6" result="b" />
            <feMerge><feMergeNode in="b"/><feMergeNode in="SourceGraphic"/></feMerge>
          </filter>
        </defs>
        <circle cx="${cx}" cy="${cy}" r="${r - stroke * 0.65}" fill="#080D1C" stroke="rgba(148,163,184,0.12)" stroke-width="0.8" />
        ${opts.ticks ? svgTicks(cx, cy, r - stroke * 0.85, 24, 'rgba(148,163,184,0.28)', 'rgba(226,232,240,0.55)') : ''}
        <circle cx="${cx}" cy="${cy}" r="${r}" fill="none" stroke="rgba(30,41,59,0.9)" stroke-width="${stroke}" />
        <circle cx="${cx}" cy="${cy}" r="${r}" fill="none" stroke="url(#${gradId})" stroke-width="${stroke}"
          stroke-linecap="round" stroke-dasharray="${dash} ${circ.toFixed(2)}" transform="rotate(-90 ${cx} ${cy})"
          filter="url(#glow_${gradId})" style="transition:stroke-dasharray 0.35s ease;" />
        ${pct > 0.01 ? `<circle cx="${dotX.toFixed(1)}" cy="${dotY.toFixed(1)}" r="${stroke * 0.58}" fill="${color}" opacity="0.55"/>
          <circle cx="${dotX.toFixed(1)}" cy="${dotY.toFixed(1)}" r="${stroke * 0.28}" fill="#fff"/>` : ''}
        ${centerTop ? `<text x="${cx}" y="${cy - size * (centerBottom ? 0.10 : 0)}" text-anchor="middle" dominant-baseline="central" fill="${color}" font-size="${opts.topFs || size * 0.10}" font-weight="700" letter-spacing="0.06em">${esc(centerTop)}</text>` : ''}
        ${centerBottom ? `<text x="${cx}" y="${cy + size * 0.09}" text-anchor="middle" dominant-baseline="central" fill="#F8FAFC" font-size="${opts.botFs || size * 0.15}" font-weight="700" class="tnum">${esc(centerBottom)}</text>` : ''}
        ${opts.sub ? `<text x="${cx}" y="${cy + size * 0.23}" text-anchor="middle" dominant-baseline="central" fill="${opts.alert ? '#FDA4AF' : '#94A3B8'}" font-size="${size * 0.062}" font-weight="700" letter-spacing="0.06em">${esc(opts.sub)}</text>` : ''}
      </svg>`;
  }

  // ═══════════════════════════════════════════════════════════════════════════
  // WIDGET 1: CIRCULAR PRAYER RING (Keyhole pill sketch + 24h segmented dial)
  // ═══════════════════════════════════════════════════════════════════════════
  function renderWidget1(schedule, st, size, textMode) {
    const loc = locText(schedule.location, textMode);
    const dialSize = size === 'small' ? 168 : (size === 'large' ? 236 : 158);
    const cx = dialSize / 2, cy = dialSize / 2;
    const r = cx - 18;
    const minToDeg = (m) => ((m % 1440) / 1440) * 360;
    const nowDeg = minToDeg(st.nowMin);

    // 5 obligatory markers + Sunrise + Sunset on the 24h perimeter
    let markers = '';
    const pts = schedule.obligatory.map((p) => ({
      deg: minToDeg(p.start),
      label: p.short,
      color: p.color,
      active: st.activeObligatoryKey === p.key
    }));
    pts.forEach((pt) => {
      const a = (pt.deg - 90) * Math.PI / 180;
      const mx = cx + r * Math.cos(a), my = cy + r * Math.sin(a);
      const lx = cx + (r + 11) * Math.cos(a), ly = cy + (r + 11) * Math.sin(a);
      markers += `<circle cx="${mx.toFixed(1)}" cy="${my.toFixed(1)}" r="${pt.active ? 4.4 : 3.0}" fill="${pt.color}" stroke="#070B16" stroke-width="1.2" />`;
      if (size === 'large') {
        markers += `<text x="${lx.toFixed(1)}" y="${ly.toFixed(1)}" text-anchor="middle" dominant-baseline="central" fill="${pt.active ? '#fff' : pt.color}" font-size="9.5" font-weight="700">${pt.label}</text>`;
      }
    });

    // Sunrise / Sunset markers (distinct diamond/triangle ticks)
    const srDeg = minToDeg(schedule.sunrise), ssDeg = minToDeg(schedule.sunset);
    const srA = (srDeg - 90) * Math.PI / 180, ssA = (ssDeg - 90) * Math.PI / 180;
    const srX = cx + (r - 9) * Math.cos(srA), srY = cy + (r - 9) * Math.sin(srA);
    const ssX = cx + (r - 9) * Math.cos(ssA), ssY = cy + (r - 9) * Math.sin(ssA);
    const daylightArc = svgArcPath(cx, cy, r - 9, srDeg, ssDeg);

    const dialSvg = `
      <svg width="${dialSize}" height="${dialSize}" viewBox="0 0 ${dialSize} ${dialSize}" style="overflow:visible;flex-shrink:0;">
        <defs>
          <linearGradient id="w1_grad" x1="0%" y1="0%" x2="100%" y2="100%">
            <stop offset="0%" stop-color="${st.isEmergency ? '#FF3D68' : '#22F3E4'}" />
            <stop offset="55%" stop-color="${st.isEmergency ? '#EC4899' : '#3B82F6'}" />
            <stop offset="100%" stop-color="${st.isEmergency ? '#FF3D68' : '#8B5CF6'}" />
          </linearGradient>
          <filter id="w1_glow" x="-30%" y="-30%" width="160%" height="160%">
            <feGaussianBlur stdDeviation="3" result="b"/>
            <feMerge><feMergeNode in="b"/><feMergeNode in="SourceGraphic"/></feMerge>
          </filter>
        </defs>
        <circle cx="${cx}" cy="${cy}" r="${r + 2}" fill="#090F20" stroke="rgba(34,243,228,0.16)" stroke-width="1" />
        ${svgTicks(cx, cy, r - 14, 36, 'rgba(148,163,184,0.22)', 'rgba(34,243,228,0.48)')}
        <!-- Outer 24h track -->
        <circle cx="${cx}" cy="${cy}" r="${r}" fill="none" stroke="rgba(30,41,59,0.9)" stroke-width="6.5" />
        <!-- Inner daylight arc (Sunrise -> Sunset) -->
        <path d="${daylightArc}" fill="none" stroke="rgba(251,191,36,0.48)" stroke-width="2.6" stroke-linecap="round" />
        <!-- Active prayer window progress -->
        <path d="${svgArcPath(cx, cy, r, nowDeg - st.progress * 60, nowDeg)}" fill="none" stroke="url(#w1_grad)" stroke-width="7" stroke-linecap="round" filter="url(#w1_glow)" />
        <!-- Current time pointer dot -->
        <circle cx="${(cx + r * Math.cos((nowDeg - 90) * Math.PI / 180)).toFixed(1)}" cy="${(cy + r * Math.sin((nowDeg - 90) * Math.PI / 180)).toFixed(1)}" r="5" fill="#fff" stroke="${st.accent}" stroke-width="2.4" filter="url(#w1_glow)" />
        ${markers}
        <circle cx="${srX.toFixed(1)}" cy="${srY.toFixed(1)}" r="3.2" fill="#FBBF24" />
        <circle cx="${ssX.toFixed(1)}" cy="${ssY.toFixed(1)}" r="3.2" fill="#EC4899" />
        <!-- Center: Current Time + Next Prayer Countdown -->
        <text x="${cx}" y="${cy - 17}" text-anchor="middle" fill="${st.accent}" font-size="${size === 'large' ? 11.5 : 9.5}" font-weight="700" letter-spacing="0.09em">${esc(st.ringName)} · ${st.isVoluntary ? 'VOL' : (st.isProhibited ? 'WAIT' : 'NOW')}</text>
        <text x="${cx}" y="${cy + 3}" text-anchor="middle" fill="#F8FAFC" font-size="${size === 'large' ? 28 : 20}" font-weight="800" class="tnum">${esc(D.fmt12(st.nowMin, false))}</text>
        <text x="${cx}" y="${cy + (size === 'large' ? 24 : 19)}" text-anchor="middle" fill="#94A3B8" font-size="${size === 'large' ? 11 : 9.5}" font-weight="600">${esc(st.nextPrayer.label)} in <tspan fill="#22F3E4" font-weight="700">${esc(D.fmtDur(st.nextPrayer.remaining))}</tspan></text>
      </svg>`;

    if (size === 'small') {
      return `<div class="wx-surface ${st.isEmergency ? 'alert' : ''}" style="align-items:center;justify-content:center;padding:6px;">${dialSvg}</div>`;
    }

    if (size === 'medium' || size === 'wide') {
      // Exact bottom hand-drawn keyhole pill silhouette!
      const pillW = size === 'wide' ? '286px' : '212px';
      return `
        <div style="width:100%;height:100%;display:flex;align-items:center;justify-content:center;position:relative;">
          <div style="display:flex;align-items:center;position:relative;">
            <div style="width:${pillW};padding:12px 26px 12px 16px;margin-right:-24px;border-radius:999px 0 0 999px;background:linear-gradient(90deg,#0A1122,#0E1730);border:1.2px solid ${st.isEmergency ? 'rgba(255,61,104,0.58)' : 'rgba(34,243,228,0.34)'};border-right:none;display:flex;flex-direction:column;gap:4px;box-shadow:0 10px 26px rgba(0,0,0,0.45);">
              <div style="font-size:10px;text-transform:uppercase;letter-spacing:0.08em;color:${st.accent};font-weight:700;">${esc(st.statusLabel)}</div>
              <div style="font-size:12px;color:#E2E8F0;font-weight:600;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;">📍 ${esc(loc)}</div>
              <div style="display:flex;gap:10px;font-size:10.5px;color:#94A3B8;" class="mono">
                <span style="color:#FBBF24;">↑ ${D.fmt12(schedule.sunrise, false)}</span>
                <span style="color:#EC4899;">↓ ${D.fmt12(schedule.sunset, false)}</span>
                ${size === 'wide' ? `<span style="color:#22F3E4;">Next: ${esc(st.nextPrayer.label)} ${D.fmtDur(st.nextPrayer.remaining)}</span>` : ''}
              </div>
            </div>
            <div style="border-radius:999px;padding:6px;background:linear-gradient(145deg,#0C152B,#070C1A);border:1.4px solid ${st.isEmergency ? 'rgba(255,61,104,0.68)' : 'rgba(34,243,228,0.46)'};box-shadow:0 0 24px ${st.isEmergency ? 'rgba(255,61,104,0.22)' : 'rgba(34,243,228,0.18)'};z-index:2;">
              ${dialSvg}
            </div>
          </div>
        </div>`;
    }

    // Large (4x4)
    return `
      <div class="wx-surface ${st.isEmergency ? 'alert' : ''}" style="justify-content:space-between;align-items:center;padding:14px;">
        <div style="width:100%;display:flex;justify-content:space-between;align-items:center;font-size:11px;color:#94A3B8;">
          <span style="color:#E2E8F0;font-weight:600;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;max-width:65%;">📍 ${esc(loc)}</span>
          <span style="color:#FBBF24;" class="mono">↑ ${D.fmt12(schedule.sunrise, false)} · <span style="color:#EC4899;">↓ ${D.fmt12(schedule.sunset, false)}</span></span>
        </div>
        ${dialSvg}
        <div style="width:100%;display:flex;justify-content:space-between;gap:6px;font-size:10px;padding:6px 8px;border-radius:12px;background:rgba(15,23,42,0.72);border:1px solid rgba(148,163,184,0.12);">
          ${schedule.obligatory.map((p) => `<div style="text-align:center;flex:1;">
            <div style="color:${p.color};font-weight:700;">${p.label}</div>
            <div style="color:#CBD5E1;" class="mono">${D.fmt12(p.start, false)}</div>
          </div>`).join('')}
        </div>
      </div>`;
  }

  // ═══════════════════════════════════════════════════════════════════════════
  // WIDGET 2: PRAYER & LOCATION DASHBOARD (Top asymmetric raised-ring sketch)
  // ═══════════════════════════════════════════════════════════════════════════
  function renderWidget2(schedule, st, size, textMode) {
    const loc = locText(schedule.location, textMode);
    const L = schedule.location;
    const d = schedule.date;
    const ringSize = size === 'small' ? 92 : (size === 'large' ? 132 : 112);
    const ring = miniRingSvg(ringSize, st.progress, st.accent, st.ringName, D.fmtDur(st.rem), {
      ticks: true,
      alert: st.isEmergency,
      sub: st.subLabel,
      color2: st.isEmergency ? '#FF3D68' : '#8B5CF6'
    });

    if (size === 'small') {
      return `
        <div class="wx-surface ${st.isEmergency ? 'alert' : 'blue-edge'}" style="justify-content:space-between;align-items:center;padding:10px;">
          <div style="width:100%;display:flex;justify-content:space-between;font-size:10px;color:#94A3B8;">
            <span class="tnum" style="color:#F8FAFC;font-weight:700;">${D.fmt12(st.nowMin, true)}</span>
            <span style="color:#22F3E4;">${L.tempC}°C</span>
          </div>
          ${ring}
          <div style="font-size:10px;color:#CBD5E1;width:100%;text-align:center;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;">📍 ${esc(loc)}</div>
        </div>`;
    }

    const compactStrip = `
      <div style="display:grid;grid-template-columns:repeat(5,1fr);gap:4px;margin-top:auto;padding-top:8px;border-top:1px solid rgba(34,243,228,0.14);">
        ${st.prayerStates.map((p) => {
          const act = p.key === st.activeObligatoryKey;
          return `<div style="padding:4px 2px;border-radius:10px;text-align:center;background:${act ? 'rgba(59,130,246,0.16)' : 'transparent'};border:1px solid ${act ? p.color : 'transparent'};">
            <div style="font-size:9.5px;font-weight:700;color:${act ? p.color : '#CBD5E1'};">${p.label}</div>
            <div style="font-size:10px;color:${act ? '#fff' : '#94A3B8'};" class="mono">${D.fmt12(p.start, false)}</div>
          </div>`;
        }).join('')}
      </div>`;

    // Raised circular gauge silhouette echoing the top hand-drawn sketch!
    return `
      <div style="width:100%;height:100%;position:relative;display:flex;flex-direction:column;justify-content:flex-end;">
        <div class="wx-surface ${st.isEmergency ? 'alert' : 'blue-edge'}" style="height:${size === 'large' ? '92%' : '90%'};border-radius:22px 46px 22px 22px;padding:${size === 'large' ? '14px 16px' : '11px 14px'};overflow:visible;">
          <div style="display:flex;justify-content:space-between;align-items:center;gap:10px;">
            <div style="min-width:0;flex:1;display:flex;flex-direction:column;gap:3px;">
              <div style="font-size:${size === 'wide' ? 32 : 28}px;font-weight:800;line-height:1;letter-spacing:-0.02em;" class="tnum">${D.fmt12(st.nowMin, true)}</div>
              <div style="font-size:11px;color:#CBD5E1;">${esc(d.gregorian)}</div>
              <div style="font-size:11px;font-weight:700;color:#22F3E4;">${d.hijriDay} ${d.hijriMonthName} ${d.hijriYear} AH</div>
              <div style="font-size:10.5px;color:#94A3B8;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;">📍 ${esc(loc)}</div>
              <div style="display:flex;flex-wrap:wrap;gap:8px;font-size:10.5px;color:#CBD5E1;margin-top:2px;">
                <span>🌡 <strong style="color:#F8FAFC;">${L.tempC}°C</strong> <span style="color:#64748B;">(sim)</span></span>
                <span>💧 ${L.humidityPct}%</span>
                <span style="color:#FBBF24;" class="mono">↑ ${D.fmt12(schedule.sunrise, false)}</span>
                <span style="color:#EC4899;" class="mono">↓ ${D.fmt12(schedule.sunset, false)}</span>
              </div>
              <div style="margin-top:3px;font-size:10.5px;color:#94A3B8;">Next: <strong style="color:#22F3E4;">${esc(st.nextPrayer.label)}</strong> in <strong class="mono" style="color:#F8FAFC;">${D.fmtDur(st.nextPrayer.remaining)}</strong></div>
            </div>
            <!-- Raised circular gauge protruding slightly top-right -->
            <div style="margin-top:-26px;margin-right:-4px;border-radius:999px;padding:4px;background:radial-gradient(circle,#0F1A36,#070C1A);border:1.4px solid ${st.isEmergency ? 'rgba(255,61,104,0.68)' : 'rgba(59,130,246,0.52)'};box-shadow:0 0 22px ${st.isEmergency ? 'rgba(255,61,104,0.22)' : 'rgba(59,130,246,0.22)'};">
              ${ring}
            </div>
          </div>
          ${size === 'large' ? `
            <div style="display:grid;grid-template-columns:1fr 1fr;gap:8px;margin-top:12px;">
              <div style="padding:8px 10px;border-radius:12px;background:rgba(15,23,42,0.72);border:1px solid rgba(34,243,228,0.16);font-size:10.5px;">
                <div style="color:#64748B;text-transform:uppercase;font-size:9px;letter-spacing:0.06em;">Ishraq (Voluntary)</div>
                <div style="color:#38BDF8;font-weight:700;" class="mono">${D.fmt12(schedule.ishraqStart, false)} – ${D.fmt12(schedule.duhaStart, false)}</div>
              </div>
              <div style="padding:8px 10px;border-radius:12px;background:rgba(15,23,42,0.72);border:1px solid rgba(139,92,246,0.22);font-size:10.5px;">
                <div style="color:#64748B;text-transform:uppercase;font-size:9px;letter-spacing:0.06em;">Duha (Voluntary)</div>
                <div style="color:#C4B5FD;font-weight:700;" class="mono">${D.fmt12(schedule.duhaStart, false)} – ${D.fmt12(schedule.zawalStart, false)}</div>
              </div>
            </div>
            <div style="margin-top:8px;padding:7px 10px;border-radius:12px;background:rgba(255,61,104,0.08);border:1px solid rgba(255,61,104,0.22);font-size:10px;color:#FDA4AF;display:flex;justify-content:space-between;">
              <span>Solar Noon Zawal (Prohibited)</span>
              <span class="mono">${D.fmt12(schedule.zawalStart, false)} – ${D.fmt12(schedule.zawalEnd, false)}</span>
            </div>` : ''}
          ${size === 'large' || size === 'wide' ? compactStrip : ''}
        </div>
      </div>`;
  }

  // ═══════════════════════════════════════════════════════════════════════════
  // WIDGET 3: FIVE PRAYER TIMELINE (Vertical rail + 3 rings / Horizontal pill)
  // ═══════════════════════════════════════════════════════════════════════════
  function renderWidget3(schedule, st, size, textMode) {
    const loc = locText(schedule.location, textMode);
    if (size === 'small' || size === 'large') {
      // Middle-left hand-drawn sketch: tall card with top tab + stacked rows + 3 micro rings tab!
      const isLarge = size === 'large';
      const rows = st.prayerStates.map((p) => {
        const dotBg = p.temporalState === 'current' ? p.color : (p.temporalState === 'passed' ? 'rgba(148,163,184,0.45)' : 'transparent');
        const rowBg = p.temporalState === 'current' ? `rgba(139,92,246,0.16)` : 'transparent';
        return `
          <div style="display:flex;align-items:center;gap:8px;padding:${isLarge ? '7px 10px' : '4px 6px'};border-radius:10px;background:${rowBg};border:1px solid ${p.temporalState === 'current' ? p.color : 'transparent'};">
            <span style="width:9px;height:9px;border-radius:999px;background:${dotBg};border:2px solid ${p.temporalState === 'passed' ? '#64748B' : p.color};flex-shrink:0;"></span>
            <span style="font-size:${isLarge ? 12.5 : 10.5}px;font-weight:700;color:${p.temporalState === 'passed' ? '#64748B' : '#F1F5F9'};flex:1;">${p.label}</span>
            ${isLarge ? `<span style="font-size:9.5px;text-transform:uppercase;color:${p.temporalState === 'current' ? p.color : '#64748B'};font-weight:700;">${p.temporalState === 'current' ? 'Active' : (p.temporalState === 'passed' ? 'Passed' : 'Next')}</span>` : ''}
            <span style="font-size:${isLarge ? 12 : 10}px;color:${p.temporalState === 'passed' ? '#64748B' : '#E2E8F0'};" class="mono">${D.fmt12(p.start, false)}</span>
          </div>
          ${isLarge && p.key === 'fajr' ? `<div style="display:flex;align-items:center;gap:6px;padding:3px 10px;margin-left:14px;border-left:1px dashed rgba(251,191,36,0.45);font-size:10px;color:#FBBF24;">
            <span>◆ Sunrise (non-obligatory)</span><span class="mono" style="margin-left:auto;">${D.fmt12(schedule.sunrise, false)}</span>
          </div>` : ''}`;
      }).join('');

      return `
        <div class="wx-surface ${st.isEmergency ? 'alert' : 'purple-edge'}" style="padding:${isLarge ? '12px 14px' : '8px 10px'};gap:6px;">
          <div style="display:flex;justify-content:space-between;align-items:center;">
            <span style="font-size:9.5px;text-transform:uppercase;letter-spacing:0.08em;color:#C4B5FD;font-weight:700;">5 Prayers</span>
            <span style="font-size:10px;color:#22F3E4;font-weight:700;" class="mono">${esc(st.nextPrayer.label)} ${D.fmtDur(st.nextPrayer.remaining)}</span>
          </div>
          <div style="display:flex;flex-direction:column;gap:${isLarge ? 4 : 2}px;flex:1;justify-content:center;">${rows}</div>
          ${isLarge ? `
            <div style="display:flex;justify-content:space-between;align-items:center;padding-top:8px;border-top:1px solid rgba(139,92,246,0.2);">
              <div style="font-size:10px;color:#94A3B8;max-width:52%;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;">📍 ${esc(loc)}<br><span style="color:#64748B;">Ishraq ${D.fmt12(schedule.ishraqStart, false)} · Duha ${D.fmt12(schedule.duhaStart, false)}</span></div>
              <div style="display:flex;gap:5px;">
                ${miniRingSvg(42, st.progress, st.accent, '', '', { stroke: 4 })}
                ${miniRingSvg(42, st.isDaytime ? st.daylightProgress : 0, '#FBBF24', '', '', { stroke: 4, color2: '#EC4899' })}
                ${miniRingSvg(42, (schedule.date.hijriDay / schedule.date.hijriDaysInMonth), '#8B5CF6', '', '', { stroke: 4, color2: '#22F3E4' })}
              </div>
            </div>` : ''}
        </div>`;
    }

    // Medium (4x2) / Wide (5x2): Horizontal pill timeline matching middle-right sketch!
    return `
      <div class="wx-surface ${st.isEmergency ? 'alert' : 'purple-edge'}" style="justify-content:space-between;padding:12px 16px;">
        <div style="display:flex;justify-content:space-between;align-items:center;gap:8px;">
          <div>
            <div style="font-size:10px;text-transform:uppercase;letter-spacing:0.08em;color:#C4B5FD;font-weight:700;">Daily Timeline · 5 Obligatory</div>
            <div style="font-size:11px;color:#94A3B8;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;max-width:220px;">📍 ${esc(loc)}</div>
          </div>
          <div style="padding:4px 10px;border-radius:999px;background:rgba(139,92,246,0.16);border:1px solid rgba(139,92,246,0.45);font-size:11px;font-weight:700;color:#E9D5FF;" class="mono">
            ${esc(st.nextPrayer.label)} in ${D.fmtDur(st.nextPrayer.remaining)}
          </div>
        </div>
        <!-- Glowing horizontal pill strip -->
        <div style="position:relative;padding:14px 12px;border-radius:18px;background:rgba(7,12,24,0.86);border:1px solid rgba(139,92,246,0.28);">
          <div style="position:relative;height:4px;background:rgba(51,65,85,0.8);border-radius:99px;margin:0 16px 14px;">
            <div style="position:absolute;left:0;top:0;height:100%;width:${Math.min(100, Math.max(4, ((st.nowMin - schedule.fajr) / Math.max(1, schedule.isha - schedule.fajr)) * 100)).toFixed(1)}%;background:linear-gradient(90deg,#22F3E4,#3B82F6,#8B5CF6,#EC4899);border-radius:99px;box-shadow:0 0 12px rgba(34,243,228,0.5);"></div>
          </div>
          <div style="display:grid;grid-template-columns:repeat(5,1fr);gap:4px;text-align:center;">
            ${st.prayerStates.map((p) => {
              const isAct = p.temporalState === 'current';
              const isPassed = p.temporalState === 'passed';
              return `<div>
                <div style="font-size:11px;font-weight:700;color:${isAct ? p.color : (isPassed ? '#64748B' : '#F1F5F9')};">${p.label}</div>
                <div style="font-size:10.5px;color:${isAct ? '#fff' : (isPassed ? '#475569' : '#94A3B8')};" class="mono">${D.fmt12(p.start, false)}</div>
                <div style="font-size:8.5px;text-transform:uppercase;color:${isAct ? p.color : (isPassed ? '#475569' : '#64748B')};font-weight:700;margin-top:2px;">${isAct ? 'Active' : (isPassed ? 'Passed' : 'Upcoming')}</div>
              </div>`;
            }).join('')}
          </div>
        </div>
        <div style="display:flex;justify-content:space-between;font-size:9.5px;color:#94A3B8;" class="mono">
          <span style="color:#FBBF24;">◆ Sunrise ${D.fmt12(schedule.sunrise, false)}</span>
          <span style="color:#38BDF8;">Ishraq ${D.fmt12(schedule.ishraqStart, false)}</span>
          <span style="color:#C4B5FD;">Duha ${D.fmt12(schedule.duhaStart, false)}</span>
        </div>
      </div>`;
  }

  // ═══════════════════════════════════════════════════════════════════════════
  // WIDGET 4: MULTI-RING PRAYER TRACKER (5 concentric rings + 5 mini dials)
  // NEVER implies a prayer has been performed — time-window state only!
  // ═══════════════════════════════════════════════════════════════════════════
  function renderWidget4(schedule, st, size) {
    const cSize = size === 'small' ? 148 : (size === 'large' ? 196 : 148);
    const cx = cSize / 2, cy = cSize / 2;
    const rings = st.prayerStates.map((p, idx) => {
      const r = (cSize / 2 - 10) - idx * (size === 'large' ? 12.5 : 9.5);
      const circ = 2 * Math.PI * r;
      const pct = p.temporalState === 'passed' ? 1 : (p.temporalState === 'current' ? Math.max(0.08, p.progress) : 0.02);
      const dash = (pct * circ).toFixed(2);
      const opacity = p.temporalState === 'passed' ? '0.35' : (p.temporalState === 'current' ? '1' : '0.28');
      const dashArr = p.temporalState === 'upcoming' ? `3 5` : `${dash} ${circ.toFixed(2)}`;
      return `
        <circle cx="${cx}" cy="${cy}" r="${r}" fill="none" stroke="rgba(30,41,59,0.75)" stroke-width="${size === 'large' ? 7 : 5.5}" />
        <circle cx="${cx}" cy="${cy}" r="${r}" fill="none" stroke="${p.color}" stroke-opacity="${opacity}" stroke-width="${size === 'large' ? 7 : 5.5}"
          stroke-linecap="round" stroke-dasharray="${dashArr}" transform="rotate(-90 ${cx} ${cy})"
          style="transition:stroke-dasharray 0.35s ease;" />`;
    }).join('');

    const concentricSvg = `
      <svg width="${cSize}" height="${cSize}" viewBox="0 0 ${cSize} ${cSize}" style="flex-shrink:0;">
        ${rings}
        <text x="${cx}" y="${cy - 8}" text-anchor="middle" fill="${st.accent}" font-size="${size === 'large' ? 11 : 9}" font-weight="700" letter-spacing="0.08em">${esc(st.ringName)}</text>
        <text x="${cx}" y="${cy + 10}" text-anchor="middle" fill="#F8FAFC" font-size="${size === 'large' ? 18 : 14}" font-weight="800" class="tnum">${D.fmtDur(st.rem)}</text>
      </svg>`;

    const miniGrid = `
      <div style="display:grid;grid-template-columns:repeat(${size === 'large' ? 5 : 5},1fr);gap:4px;width:100%;">
        ${st.prayerStates.map((p) => {
          const pct = p.temporalState === 'passed' ? 1 : p.progress;
          const col = p.temporalState === 'passed' ? '#475569' : p.color;
          const stateTxt = p.temporalState === 'passed' ? 'Passed' : (p.temporalState === 'current' ? 'Active' : (p.isNext ? 'Next' : 'Later'));
          return `<div style="display:flex;flex-direction:column;align-items:center;gap:2px;padding:4px 2px;border-radius:10px;background:${p.isNext || p.temporalState === 'current' ? 'rgba(236,72,153,0.10)' : 'rgba(15,23,42,0.55)'};border:1px solid ${p.temporalState === 'current' ? p.color : (p.isNext ? 'rgba(236,72,153,0.45)' : 'rgba(148,163,184,0.10)')};">
            ${miniRingSvg(size === 'large' ? 44 : 34, pct, col, p.short, '', { stroke: 4, topFs: 11 })}
            <div style="font-size:8.5px;color:${p.temporalState === 'current' ? p.color : '#94A3B8'};font-weight:700;text-transform:uppercase;">${stateTxt}</div>
          </div>`;
        }).join('')}
      </div>`;

    if (size === 'small') {
      return `
        <div class="wx-surface ${st.isEmergency ? 'alert' : ''}" style="align-items:center;justify-content:center;padding:6px;border-color:rgba(236,72,153,0.38);">
          ${concentricSvg}
          <div style="font-size:8.5px;color:#94A3B8;margin-top:-2px;">Time status only</div>
        </div>`;
    }

    if (size === 'large') {
      return `
        <div class="wx-surface ${st.isEmergency ? 'alert' : ''}" style="justify-content:space-between;align-items:center;padding:14px;border-color:rgba(236,72,153,0.36);">
          <div style="width:100%;display:flex;justify-content:space-between;font-size:10.5px;">
            <span style="color:#F472B6;font-weight:700;text-transform:uppercase;letter-spacing:0.08em;">Multi-Ring Time Dial</span>
            <span style="color:#94A3B8;">Next: <strong style="color:#22F3E4;">${esc(st.nextPrayer.label)}</strong></span>
          </div>
          ${concentricSvg}
          ${miniGrid}
          <div style="font-size:9.5px;color:#64748B;text-align:center;">Time window status only · does not indicate whether a prayer was performed</div>
        </div>`;
    }

    return `
      <div class="wx-surface ${st.isEmergency ? 'alert' : ''}" style="flex-direction:row;align-items:center;gap:12px;padding:10px 14px;border-color:rgba(236,72,153,0.36);">
        ${concentricSvg}
        <div style="flex:1;min-width:0;display:flex;flex-direction:column;gap:8px;">
          <div style="display:flex;justify-content:space-between;align-items:center;">
            <span style="font-size:10px;text-transform:uppercase;letter-spacing:0.07em;color:#F472B6;font-weight:700;">5 Concentric Windows</span>
            <span style="font-size:10px;color:#22F3E4;font-weight:700;" class="mono">${D.fmt12(st.nowMin, false)}</span>
          </div>
          ${miniGrid}
          <div style="font-size:9px;color:#64748B;">Time status only · never implies prayer completion</div>
        </div>
      </div>`;
  }

  // ═══════════════════════════════════════════════════════════════════════════
  // WIDGET 5: ADVANCED PRAYER ANALYTICS (Daylight wave + bars + Hijri grid)
  // ═══════════════════════════════════════════════════════════════════════════
  function renderWidget5(schedule, st, size, textMode) {
    const loc = locText(schedule.location, textMode);
    const d = schedule.date;

    // Smooth solar elevation wave SVG (inspired by neon area chart in ref 2 & 3)
    const wW = size === 'wide' ? 230 : (size === 'small' ? 160 : 210);
    const wH = size === 'large' ? 76 : 56;
    const pts = [];
    for (let i = 0; i <= 24; i++) {
      const t = i / 24;
      const x = t * wW;
      const y = wH - 8 - Math.sin(t * Math.PI) * (wH - 18);
      pts.push([x, y]);
    }
    const linePath = pts.map((p, i) => `${i === 0 ? 'M' : 'L'}${p[0].toFixed(1)},${p[1].toFixed(1)}`).join(' ');
    const areaPath = `${linePath} L${wW},${wH} L0,${wH} Z`;
    const sunT = st.isDaytime ? st.daylightProgress : 0;
    const sunX = sunT * wW;
    const sunY = wH - 8 - Math.sin(sunT * Math.PI) * (wH - 18);

    const waveSvg = `
      <svg width="100%" height="${wH}" viewBox="0 0 ${wW} ${wH}" preserveAspectRatio="none" style="display:block;">
        <defs>
          <linearGradient id="w5_area" x1="0%" y1="0%" x2="100%" y2="0%">
            <stop offset="0%" stop-color="#22F3E4" stop-opacity="0.34" />
            <stop offset="50%" stop-color="#3B82F6" stop-opacity="0.30" />
            <stop offset="100%" stop-color="#EC4899" stop-opacity="0.34" />
          </linearGradient>
          <linearGradient id="w5_line" x1="0%" y1="0%" x2="100%" y2="0%">
            <stop offset="0%" stop-color="#22F3E4" />
            <stop offset="50%" stop-color="#8B5CF6" />
            <stop offset="100%" stop-color="#EC4899" />
          </linearGradient>
        </defs>
        <path d="${areaPath}" fill="url(#w5_area)" />
        <path d="${linePath}" fill="none" stroke="url(#w5_line)" stroke-width="2.2" />
        ${st.isDaytime ? `<circle cx="${sunX.toFixed(1)}" cy="${sunY.toFixed(1)}" r="4.5" fill="#FBBF24" stroke="#fff" stroke-width="1.6" />` : ''}
      </svg>`;

    // Rounded vertical duration bars for the 5 obligatory prayers
    const maxDur = Math.max(...st.prayerStates.map((p) => p.durationMin));
    const barsHtml = st.prayerStates.map((p) => {
      const hPct = Math.max(20, Math.round((p.durationMin / maxDur) * 100));
      return `<div style="display:flex;flex-direction:column;align-items:center;gap:3px;flex:1;">
        <div style="height:${size === 'large' ? 54 : 38}px;width:100%;display:flex;align-items:flex-end;justify-content:center;">
          <div style="width:12px;height:${hPct}%;border-radius:99px;background:linear-gradient(180deg,${p.color},${p.color}55);box-shadow:${p.temporalState === 'current' ? `0 0 12px ${p.color}` : 'none'};opacity:${p.temporalState === 'passed' ? 0.4 : 1};"></div>
        </div>
        <div style="font-size:8.5px;color:${p.temporalState === 'current' ? p.color : '#94A3B8'};font-weight:700;">${p.short}</div>
      </div>`;
    }).join('');

    // Compact Hijri mini-calendar grid (inspired by ref 2 matrix)
    let calCells = '';
    for (let i = 0; i < d.hijriStartWeekday; i++) calCells += '<span></span>';
    for (let day = 1; day <= d.hijriDaysInMonth; day++) {
      const isToday = day === d.hijriDay;
      calCells += `<span style="width:16px;height:16px;border-radius:5px;display:inline-flex;align-items:center;justify-content:center;font-size:8.5px;${isToday ? 'background:linear-gradient(135deg,#22F3E4,#8B5CF6);color:#041319;font-weight:800;' : 'color:#94A3B8;'}">${day}</span>`;
    }

    if (size === 'small') {
      return `
        <div class="wx-surface ${st.isEmergency ? 'alert' : ''}" style="justify-content:space-between;padding:10px;">
          <div style="font-size:9.5px;color:#38BDF8;font-weight:700;text-transform:uppercase;">Daylight · ${D.fmtDur(schedule.daylightMin)}</div>
          ${waveSvg}
          <div style="display:flex;align-items:flex-end;gap:4px;">${barsHtml}</div>
          <div style="display:flex;justify-content:space-between;font-size:9.5px;" class="mono">
            <span style="color:#FBBF24;">↑ ${D.fmt12(schedule.sunrise, false)}</span>
            <span style="color:#22F3E4;">${esc(st.nextPrayer.label)} ${D.fmtDur(st.nextPrayer.remaining)}</span>
          </div>
        </div>`;
    }

    if (size === 'large') {
      return `
        <div class="wx-surface ${st.isEmergency ? 'alert' : ''}" style="justify-content:space-between;padding:14px;gap:8px;">
          <div style="display:flex;justify-content:space-between;align-items:flex-start;">
            <div>
              <div style="font-size:10px;text-transform:uppercase;letter-spacing:0.08em;color:#38BDF8;font-weight:700;">Prayer Analytics · ${esc(d.hijriMonthName)} ${d.hijriYear}</div>
              <div style="font-size:11px;color:#CBD5E1;max-width:210px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;">📍 ${esc(loc)}</div>
            </div>
            <div style="padding:4px 9px;border-radius:10px;background:rgba(34,243,228,0.12);border:1px solid rgba(34,243,228,0.34);font-size:10.5px;font-weight:700;color:#22F3E4;" class="mono">
              ${esc(st.nextPrayer.label)} ${D.fmtDur(st.nextPrayer.remaining)}
            </div>
          </div>
          <!-- Daylight wave box -->
          <div style="padding:8px 10px;border-radius:14px;background:rgba(15,23,42,0.72);border:1px solid rgba(56,189,248,0.18);">
            <div style="display:flex;justify-content:space-between;font-size:10px;margin-bottom:4px;" class="mono">
              <span style="color:#FBBF24;">↑ Sunrise ${D.fmt12(schedule.sunrise, false)}</span>
              <span style="color:#CBD5E1;">Day ${D.fmtDur(schedule.daylightMin)} · Night ${D.fmtDur(schedule.nightMin)}</span>
              <span style="color:#EC4899;">↓ ${D.fmt12(schedule.sunset, false)}</span>
            </div>
            ${waveSvg}
          </div>
          <!-- Bottom split: Duration Bars + Hijri Calendar Matrix -->
          <div style="display:grid;grid-template-columns:1.1fr 0.9fr;gap:10px;flex:1;align-items:stretch;">
            <div style="padding:8px 10px;border-radius:14px;background:rgba(15,23,42,0.72);border:1px solid rgba(148,163,184,0.12);display:flex;flex-direction:column;justify-content:space-between;">
              <div style="font-size:9.5px;color:#94A3B8;font-weight:700;text-transform:uppercase;">Window Durations (5 Fard)</div>
              <div style="display:flex;gap:4px;">${barsHtml}</div>
              <div style="font-size:9.5px;color:#64748B;" class="mono">Active: <span style="color:${st.accent};">${esc(st.ringName)}</span> ${Math.round(st.progress * 100)}%</div>
            </div>
            <div style="padding:8px;border-radius:14px;background:rgba(15,23,42,0.72);border:1px solid rgba(139,92,246,0.22);display:flex;flex-direction:column;gap:4px;">
              <div style="font-size:9px;color:#C4B5FD;font-weight:700;text-transform:uppercase;display:flex;justify-content:space-between;"><span>${d.hijriMonthName}</span><span>${d.hijriYear}</span></div>
              <div style="display:grid;grid-template-columns:repeat(7,1fr);gap:2px;place-items:center;">${calCells}</div>
            </div>
          </div>
          <div style="display:flex;justify-content:space-between;font-size:9.5px;color:#94A3B8;" class="mono">
            <span>Ishraq (Vol.) ${D.fmt12(schedule.ishraqStart, false)}</span>
            <span>Duha (Vol.) ${D.fmt12(schedule.duhaStart, false)}</span>
            <span style="color:#64748B;">${schedule.location.lat.toFixed(2)}°N, ${schedule.location.lon.toFixed(2)}°E</span>
          </div>
        </div>`;
    }

    // Medium / Wide
    return `
      <div class="wx-surface ${st.isEmergency ? 'alert' : ''}" style="flex-direction:row;align-items:stretch;gap:12px;padding:12px 14px;">
        <div style="flex:1.15;min-width:0;display:flex;flex-direction:column;justify-content:space-between;">
          <div>
            <div style="font-size:9.5px;color:#38BDF8;font-weight:700;text-transform:uppercase;letter-spacing:0.07em;">Daylight Progression · ${D.fmtDur(schedule.daylightMin)}</div>
            <div style="font-size:10.5px;color:#CBD5E1;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;">📍 ${esc(loc)}</div>
          </div>
          ${waveSvg}
          <div style="display:flex;justify-content:space-between;font-size:10px;" class="mono">
            <span style="color:#FBBF24;">↑ ${D.fmt12(schedule.sunrise, false)}</span>
            <span style="color:#EC4899;">↓ ${D.fmt12(schedule.sunset, false)}</span>
            <span style="color:#22F3E4;">${esc(st.nextPrayer.label)} ${D.fmtDur(st.nextPrayer.remaining)}</span>
          </div>
        </div>
        <div style="flex:0.85;padding:8px;border-radius:14px;background:rgba(15,23,42,0.72);border:1px solid rgba(148,163,184,0.14);display:flex;flex-direction:column;justify-content:space-between;">
          <div style="font-size:9px;color:#94A3B8;font-weight:700;text-transform:uppercase;">5 Fard Durations</div>
          <div style="display:flex;gap:3px;">${barsHtml}</div>
          <div style="font-size:9px;color:#C4B5FD;text-align:center;">${d.hijriDay} ${d.hijriMonthName} ${d.hijriYear} AH</div>
        </div>
      </div>`;
  }

  function renderWidget(id, schedule, st, size, textMode) {
    switch (id) {
      case 'w1': return renderWidget1(schedule, st, size, textMode);
      case 'w2': return renderWidget2(schedule, st, size, textMode);
      case 'w3': return renderWidget3(schedule, st, size, textMode);
      case 'w4': return renderWidget4(schedule, st, size);
      case 'w5': return renderWidget5(schedule, st, size, textMode);
      default: return renderWidget1(schedule, st, size, textMode);
    }
  }

  global.WidgetPrototypeRenderers = {
    WIDGET_CATALOG,
    renderWidget
  };
})(window);
