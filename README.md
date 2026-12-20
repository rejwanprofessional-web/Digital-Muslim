# Digital Muslim

**Creator:** Mufti Rejwan Madini

Digital Muslim is a native Android Islamic companion app built with Kotlin, Jetpack Compose and Material 3.

## Current implementation
- Seven appearance themes, including Liquid Glass, Midnight Blue, Deep Forest, Soft Ivory, Ocean Teal and Rose.
- Prayer times calculated on-device using the selected 18° Fajr/Isha and Hanafi Asr assumptions, with editable coordinates.
- Prayer tracker with date history, qaza completion tracking, monthly totals and personal notes.
- Qibla bearing and rotation-vector compass where supported by the device.
- Live weather through Open-Meteo (internet required; no embedded API key).
- Ramadan personal fasting and Taraweeh log, with editable Suhoor/Iftar reference times.
- Basic Zakat arithmetic calculator with manually entered Nisab.
- Tasbih with multiple dhikr counters and configurable targets.
- Estimated tabular Hijri date.
- Local JSON backup and restore with a confirmation step.
- In-app project support and creator credit.

## Religious-content integrity
Quran, Hadith and Dua content must not be fabricated or imported from an unverified or unlicensed source. The Arabic Quran text may be distributed only with the required verbatim Tanzil attribution and link, and must not be modified. Bengali translation editions require clear reuse/redistribution permission and exact translator/edition credits. Hadith datasets require source, edition, numbering and grading provenance. Community datasets are not treated as authoritative merely because they are labelled open-source.

## Privacy and operation
- No advertisements or mandatory account.
- Prayer records, counters, notes and settings are stored locally.
- Weather requests send the configured coordinates to Open-Meteo.
- Backup exports are currently unencrypted. Users should store exported files securely.
- No location permission is required for manual coordinate entry.

## Build
GitHub Actions builds a debug APK using JDK 17 and Android SDK 35. A successful debug build is not a Play Store release; release signing and device testing are separate requirements.

## Known limitations before a public release
- Full offline Quran reader with an approved Bengali translation edition.
- Fully sourced Hadith and Dua libraries.
- Configurable prayer calculation methods, high-latitude rules, manual adjustments and verified local timetable comparison.
- Reliable prayer notifications/Adhan and reboot/time-zone rescheduling.
- Full Ramadan calendar and calculated local Suhoor/Iftar.
- Encrypted backup, restore validation and automated tests.
- Release signing, accessibility review and physical-device QA.

This repository is under active development. Do not treat the current build as a complete religious reference or a production release.
