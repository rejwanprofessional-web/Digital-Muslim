# Digital Muslim — 5 New Android Home Screen Widget Prototypes (Isolated)

> **ISOLATION NOTICE**: This directory (`/widget-prototypes/`) is strictly isolated from the existing Android production codebase. No existing app components, UI screens, database models, navigation, services, dependencies, or the existing `WaqtHudWidgetProvider` were modified for this project.

## Five Widget Concepts
1. **Circular Prayer Ring** — Large neon dial with current time in the center, 5 obligatory prayer markers (`F/D/A/M/I`), Sunrise & Sunset markers, and keyhole pill layout inspired by your hand-drawn sketch.
2. **Prayer & Location Dashboard** — Asymmetric stepped card with raised circular gauge, clock, Gregorian & Hijri dates, location, temperature/humidity (simulated), sunrise/sunset, and next-prayer countdown.
3. **Five Prayer Timeline** — Past / active / upcoming time-state rail for the 5 obligatory prayers plus distinct Sunrise, Ishraq, and Duha non-obligatory markers (horizontal pill & vertical tall-card layouts).
4. **Multi-Ring Prayer Tracker** — Smartwatch-inspired 5 concentric glowing rings and 5 individual circular mini-indicators. Strictly displays **temporal window state only** — never implies a prayer was performed.
5. **Advanced Prayer Analytics** — Daily schedule with proportional duration bars, smooth Sunrise→Sunset daylight wave, next-prayer countdown, compact Hijri calendar grid (`Rajab 1448 AH`), location coordinates, and voluntary window strip.

## Simulated vs. Real Reference Data
- **Prayer Time Math**: Read-only JS replica of `PrayerTimeEngine.kt` equations for **January 1, 2027** (Karachi `18°/18°`, Hanafi Asr `2×`, `+4.5°` spear height, `2m` Dhuhr safety offset).
- **Simulated / Sample Data**: Weather (`16°C`, `92%` humidity, condition label), Hijri month calendar layout, simulated playback clock speed (`1×` / `60×`), and continuous web ring glow animations (native Android widgets update on minute/boundary ticks).

## How to Run the Local Web Preview
```bash
cd widget-prototypes
python3 -m http.server 8080
```
Then open `http://localhost:8080` in your browser (or open the standalone HTML artifact directly in Antigravity).

## Files in This Prototype Package
- `widget-prototypes/index.html` — Preview Studio shell
- `widget-prototypes/styles.css` — Deep Midnight / Neon HUD styling
- `widget-prototypes/prayer-data.js` — Read-only astronomical replica & sample presets
- `widget-prototypes/widgets.js` — All 5 widget renderers across Small/Medium/Large/Wide
- `widget-prototypes/ANDROID_COMPATIBILITY.md` — Native Android AppWidget implementation notes
- `widget-prototypes/README.md` — This file

## Integration Status
**STOPPED FOR REVIEW.** Nothing has been merged, pushed, or integrated into the production Android application.
