# Digital Muslim

**Creator:** Mufti Rejwan Madini

Digital Muslim is a native Android companion app built with Kotlin, Jetpack Compose and Material 3.

## Included modules
- Prayer times calculated offline using MWL, Karachi, Egyptian and ISNA conventions.
- Hanafi and Standard Asr calculation.
- High-latitude fallback choices: angle-based, middle-of-night and one-seventh.
- Per-prayer manual minute adjustments and editable coordinates.
- Daily prayer notifications for Fajr, Dhuhr, Asr, Maghrib and Isha.
- Optional playback of an Adhan audio file selected by the user. The app does not bundle a recording.
- Prayer tracker with date history, qaza completion tracking, monthly totals and personal notes.
- Qibla bearing and rotation-vector compass where supported.
- Live weather through Open-Meteo (internet required; no embedded API key).
- Zakat arithmetic calculator with manually entered Nisab.
- Tasbih with multiple counters and configurable targets.
- Estimated tabular Hijri date.
- Password-protected encrypted backup and restore using PBKDF2 key derivation and AES-256-GCM.
- Bengali and English interface options.
- Two appearance themes: Classic Ivory and Deep Green.
- In-app project support and creator credit.

## Excluded from this project scope
Quran reader, Hadith collections, Dua/Adhkar library and Ramadan tracker are not part of the current app scope.

## Privacy and operation
- No advertisements or mandatory account.
- Prayer records, counters, notes and settings are stored locally; Android cloud auto-backup is disabled.
- Weather requests send the configured coordinates to Open-Meteo.
- Backup files are encrypted before export. The user-selected password is not stored. Losing the password makes the backup unrecoverable.
- The selected Adhan audio URI is device-specific and is not included in backup files; select the audio again after restoring on another device.
- No location permission is required for manual coordinate entry.

## Build
GitHub Actions builds a debug APK using JDK 17 and Android SDK 35. A successful debug build is not a signed release APK. Release signing and physical-device testing are separate requirements.

## Remaining validation
- Compare calculated prayer times against trusted local mosque timetables.
- Test alarm delivery, notification permission flow, reboot/time-zone rescheduling and Adhan playback on physical Android devices.
- Complete Bengali/English review of every screen and dialog.
- Run restore corruption/wrong-password tests and broader automated tests.
- Configure a secure release keystore and generate a signed release APK.

This repository is under active development. Prayer-time calculations are estimates and should be checked against a trusted local timetable.
