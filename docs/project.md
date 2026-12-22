# Project Overview

## What the app is

AutoSchedule (**Розклад ІФНТУНГ**) is a native Android app that displays the university timetable for students and teachers of IFNTUNG (Івано-Франківський національний технічний університет нафти і газу) and reminds users about upcoming lessons. It reads the schedule from the university's «ПС-Розклад» export CGI (`https://dekanat.nung.edu.ua/cgi-bin/timetable_export.cgi#form_begin`) in XML format, parses it, and caches it on the device. There is no account system or backend owned by the app.

## Target users

- **Students** — select faculty, course (1–6), group number (1–2 only when the course's groups have more than one group number; trailing letters near the number like `ІП-25-1К` are ignored for group-number classification), and a group from the list loaded for that faculty (the list narrows with the selected course and group number). They can also optionally choose a study subgroup 1 or 2; re-tapping the selected number clears the choice. When a study subgroup is selected, lessons marked for the other subgroup are dropped before caching and reminder scheduling, while unmarked/stream lessons remain; with no selection all lessons are kept.
- **Teachers** — select a department, then choose a teacher name from the list loaded for that department (server format `Прізвище І.Б.`).

## Main features

- Bottom navigation with three tabs: **Розклад** (day schedule), **Календар** (calendar), and **Профіль** (profile). A single `#DDA180` rounded pill smoothly moves and resizes under the active tab over 90 ms.
- Day schedule with horizontal swipe navigation within the loaded date range, fixed time slots, and lesson statuses (past/ongoing/upcoming). The day content (weekday, date number, lesson list) follows the finger, with the neighboring day sliding in from the side; release completes or cancels the transition in 90 ms.
- Calendar with week, day, and custom-period modes. Normal mode shows only months containing lessons; custom range picker shows the academic year (September–June) and allows picking an inclusive start/end range.
- Profile form for student or teacher data; saving new profile data clears cached schedule and reminders, then refetches. The role switch, course 1–6 selector, group-number selector, and optional study subgroup 1–2 selector each use a shared sliding `#DDA180` indicator that moves and resizes over 90 ms with deceleration.
- Settings screen opened from a gray gear button in the profile header: separate screen with centered «Налаштування»/«Settings» title, rounded `#DDA180` black-arrow back button, and hidden bottom navigation. Contains three controls: «Сповіщення» toggle (default on; turning off cancels scheduled reminders and clears posted system notifications, turning on immediately restores reminder generation), «Тема» toggle (default on = light, off = dark with `#FFFBF0`→`#242220` and `#DDA180`→`#6F4E37`), and «Мова» button toggling the full UI language «Укр» ↔ «Eng» (labels, dates, settings, notifications) while leaving server-provided lesson content unchanged. The schedule status text (loaded days/lessons and update time) is displayed at the bottom of the settings screen. Does not touch network or schedule data.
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
- **Interface style:** framework widgets and custom XML drawables only; monospace font, light theme background `#FFFBF0`/accent `#DDA180` and dark theme background `#242220`/accent `#6F4E37`; single `MainActivity` with included screens whose visibility is toggled rather than recreated.
- **Server format:** XML (`psrozklad_export` with `roz_items/item`) and `obj_list` XML, both served in `windows-1251`. Schedule requests use `req_format=xml`, `ros_text=separated`, `all_stream_components=yes`, and `OBJ_name=<group or teacher name>`. Parsing depends on item tags such as `date`, `lesson_number`, `lesson_time`, `title`, `type`, `room`, `group`, `teacher`, `teachers_add`, `online`, and `code` (error codes are reported; `-4` means no lessons). Subgroup filtering reads `(підгр. N)` markers from the parsed `group` field (with `title`/subject fallback). Changes to parsing should be covered by JUnit tests with representative XML.
- **Static website:** `site/` contains the static website (HTML/CSS/assets). It is unrelated to app runtime behavior; do not edit it for app tasks unless asked.
