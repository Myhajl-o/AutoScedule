# Project Overview

## What the app is

AutoSchedule (**Розклад ІФНТУНГ**) is a native Android app that displays the university timetable for students and teachers of IFNTUNG (Івано-Франківський національний технічний університет нафти і газу) and reminds users about upcoming lessons. It reads the schedule from the university's «ПС-Розклад v.5.4» web timetable (`https://dekanat.nung.edu.ua/cgi-bin/timetable.cgi`, page `n=700`), parses the HTML, and caches it on the device. There is no account system or backend owned by the app.

## Target users

- **Students** — select faculty, course (1–6), and group.
- **Teachers** — enter a teacher name string as accepted by the server (for example `Прізвище Ім'я` or `Прізвище* Ім'я`).

## Main features

- Bottom navigation with three tabs: **Розклад** (day schedule), **Календар** (calendar), and **Профіль** (profile).
- Day schedule with horizontal swipe navigation within the loaded date range, fixed time slots, and lesson statuses (past/ongoing/upcoming).
- Calendar with week, day, and custom-period modes. Normal mode shows only months containing lessons; custom range picker shows the academic year (September–June) and allows picking an inclusive start/end range.
- Profile form for student or teacher data; saving new profile data clears cached schedule and reminders, then refetches.
- Manual schedule refresh from the day header; background refresh on app resume.
- Local notification 10 minutes before each lesson starts.
- Daily automatic schedule check at 7:30.
- After the last lesson of the day (or 16:00 if there are no lessons), silently loads the next day's schedule and schedules its reminders.
- Profile, cached schedule, selected period, and reminders are stored only on the device, are excluded from backups and device-to-device transfer, and are removed when the app is uninstalled.

## Platforms and technical baseline

Verified from `pom.xml`, `src/main/AndroidManifest.xml`, `build.sh`, `buildspec.yml`, and the GitHub workflow:

- **Minimum Android:** 8.0 (API 26); manifest `minSdkVersion="26"`, D8 `--min-api 26`.
- **Target/compile SDK:** 36 (`platforms/android-36`).
- **Build tools:** 36.0.0.
- **Java:** source/target 1.8; CI runs on JDK 21. Uses `java.time` APIs (available from API 26).
- **Dependencies:** Android platform jar only at compile time; JUnit 4.13.2 for tests. No AndroidX or third-party runtime libraries.
- **Maven coordinates/version:** `com.auto.schedule:autoschedule:2.2`. Manifest currently has `versionCode="2"` and `versionName="2.0"`; release tags come from the `pom.xml` version.
- **Build artifact:** `app-signed.apk` in the repository root, signed with the repository's `debug.keystore` (created locally by `build.sh` if missing).

## Important product constraints

- **Language:** all user-facing UI text and existing code comments are Ukrainian. Keep new UI strings and comments in Ukrainian unless the task says otherwise. Agent documentation is English.
- **Local-only data:** everything is stored in private `SharedPreferences`. Do not add cloud sync, accounts, or analytics.
- **Backup/uninstall behavior:** `allowBackup="false"`, `fullBackupContent="false"`, `hasFragileUserData="false"`, and `res/xml/data_extraction_rules.xml` excludes all domains from both cloud backup and device transfer. Uninstalling the app removes all local data.
- **Timezone:** server times are local to Ivano-Frankivsk and interpreted with `Constants.UNIVERSITY_ZONE` (`Europe/Kiev`), not the device timezone.
- **Permissions:** `INTERNET`, `ACCESS_NETWORK_STATE`, `POST_NOTIFICATIONS`, `RECEIVE_BOOT_COMPLETED`, `SCHEDULE_EXACT_ALARM`, `USE_EXACT_ALARM`. On Android 13+ notification permission is requested at runtime; exact alarms fall back to inexact alarms if unavailable.
- **Interface style:** framework widgets and custom XML drawables only; monospace font, cream background `#FFFBF0`, accent `#DDA180`; single `MainActivity` with three included screens whose visibility is toggled rather than recreated.
- **Server format:** HTML in `windows-1251`. Parsing depends on the server markup (`<h4>` day headers, timetable table rows, span classes such as `p_name`, `p_type_name`, `t_name`, `room_name`, `gr2_name`/`gr_name`, `remote_work`). Changes to parsing should be covered by JUnit tests with representative HTML.
- **Static website:** `site/` contains the static website (HTML/CSS/assets). It is unrelated to app runtime behavior; do not edit it for app tasks unless asked.
