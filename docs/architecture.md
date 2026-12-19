# Architecture and Data Flow

## Package structure

| Package / path | Responsibility |
|---|---|
| `com.auto.schedule` (`MainActivity`) | Single Activity with splash animation, three tabs/screens, day timeline, calendar UI, profile form, manual/background refresh, notification permission handling. |
| `com.auto.schedule.constants` (`Constants`) | Server URL, `UNIVERSITY_ZONE` (`Europe/Kiev`), faculty id→name map, department list, faculty name lookup. |
| `com.auto.schedule.model` | Plain data models/enums: `UserData` (abstract), `Student`, `Teacher`, `UserRole`, `Lesson`, `Schedule`, `LessonStatus`, `SchedulePeriod`, `Message`. Mostly Android-independent. |
| `com.auto.schedule.data` | Network + parsing + persistence: `GetDataSchedule` interface, `HttpSchedule` base, `GetStudySchedule`, `GetTeacherSchedule`, `ObjectListClient`, `ObjectListParser`, `GroupCourse`, `GroupSubgroup`, `RetrieveSchedule`, `CreateSchedule`, `ScheduleRange`, `Storage`, `ScheduleDatabaseHelper`. |
| `com.auto.schedule.reminder` | `ReminderReceiver` (BroadcastReceiver/scheduler coordination), `ReminderJobService` (JobService background work), `ReminderRules` (pure day/time rules), `FormingMessage` (reminder message creation), `ReminderKey` (stable ids), `ReminderFactory` (AlarmManager scheduling), `NotificationSender` (notification channel/posting). |
| `com.auto.schedule.ui` | `CalendarModel` (Android-free calendar grid/month/picker helpers), `TerminalButton` (custom monospace button). |
| `src/main/res` | XML layouts, drawables, colors/dimens/strings/styles, `xml/data_extraction_rules.xml`. |
| `src/test/java` | JUnit 4 tests mirroring `data`, `model`, `reminder`, `ui` packages. |
| `docs/diagram/class_diagram.drawio` | Draw.io class diagram for main classes and packages. It may lag behind code; update it when a task changes public class structure. |

## Key classes

- **`MainActivity`** — owns UI state (`data`, three-day `window` map `date-1 .. date+1`, `period`, `customRange`, `dayDate`, active `Tab`). `loader()` restores user data and period/range settings; `loadWindow(date)` loads only the three needed days from disk via `Storage.loadSchedule3Days()`; tab/day/back/swipe/calendar-open navigation reads from `Storage` only and never triggers a network request. `refreshSchedule()` runs the network request in a background thread with `scheduleRequestId`/profile guards, persists the fetched range per day with `Storage.saveScheduleWeek(context, fetched, requestRange)`, delegates reminders to `ReminderReceiver.scheduleFromDays()`, reloads the window and releases the fetched list.
- **`RetrieveSchedule`** — maps `UserRole` to a `GetDataSchedule` implementation via `EnumMap` (`STUDENT` → `GetStudySchedule`, `TEACHER` → `GetTeacherSchedule`), fetches schedule XML, delegates parsing to `CreateSchedule`. `retrieveDay()` fetches a single-day range and selects that day.
- **`HttpSchedule`** — shared GET request to `/timetable_export.cgi` (the `#form_begin` export form) with `req_type=rozklad`, `req_format=xml`, `ros_text=separated`, `all_stream_components=yes`, `coding_mode=WINDOWS-1251`, `begin_date`/`end_date` (`dd.MM.yyyy`), `req_mode` and `OBJ_name`; query parameters are encoded in `windows-1251` and the response is decoded using the `Content-Type` charset (fallback `windows-1251`). It strips a `#form_begin` fragment if present and expects XML in `Accept`. `GetStudySchedule` sends `req_mode=group`, `OBJ_name=<group name>`; `GetTeacherSchedule` sends `req_mode=teacher`, `OBJ_name=<teacher name>` (never object IDs).
- **`ObjectListClient` / `ObjectListParser` / `GroupCourse`** — fetch and filter `obj_list` XML (`req_type=obj_list`, `req_format=xml`, `coding_mode=WINDOWS-1251`). `ObjectListClient` builds GET requests for groups (`req_mode=group`) or teachers (`req_mode=teacher`). Because the server returns the whole list regardless of extra parameters, `ObjectListParser` streams the XML with SAX and collects only items of the selected department/faculty; the raw XML is dropped after parsing. `GroupCourse` derives course 1–4 for bachelor groups and 5–6 for master groups (`м`/`мз` prefix before admission year) from the group name and current academic year (starts September 1). `GroupSubgroup` extracts the subgroup number from the trailing `-<year>-<subgroup>` part of the group name, ignores trailing letters after the number (e.g. `ІП-25-1К` is subgroup `1`), treats groups without an explicit subgroup as subgroup `1`, lists unique subgroups, and filters groups by selected subgroup while preserving original server names.
- **`CreateSchedule`** — two-stage XML parser for `psrozklad_export/roz_items/item`: `parsing()` streams the XML with SAX and extracts flat records from `date`, `lesson_number`, `lesson_time`, `title`, `type`, `room`, `group`, `teacher`/`teachers_add`, `online`; it validates the root and server `code` (`-4` means no lessons, other non-zero codes raise an error). `forming()` builds `Lesson`s, composes subject as `title (type, room)` (or `дистанційно` when no room and `online` is set), assigns unique id `date#number#ordinal` for duplicate slot numbers; `creating()` groups by day sorted by date/time; `selectDay()` filters a range to one date.
- **`ScheduleRange`** — immutable inclusive date range; `current()` is 7 days from today (`today..today+6`), `forDay()`, `covering()`, formatting `dd.MM.yyyy` for server/UI. Daily/Monthly rules in `CalendarModel` are Android-free.
- **`Storage`** — stateless facade over SQLite (`auto_schedule.db`, via `ScheduleDatabaseHelper`) and SharedPreferences (detailed below). Schedule APIs: `saveScheduleFD()`/`loadScheduleFD()` (single reminder snapshot), `saveScheduleDay()`/`loadScheduleDay()`, `saveScheduleDays()`, `loadSchedule3Days(context, day)`, `saveScheduleWeek(context, List<Schedule>)` and `saveScheduleWeek(context, List<Schedule>, ScheduleRange)`, `loadLessonDays()`, `countScheduleDays()`, `countLessons()`, `loadScheduleUpdateTime()`, `clearSchedule()`. Preference APIs: `saveUserData()`/`loadUserData()`, `saveSchedulePeriod()`/`loadSchedulePeriod()`, `saveCustomScheduleRange()`/`loadCustomScheduleRange()`.
- **`ReminderReceiver` / `ReminderJobService`** — alarm/broadcast entry points and background job execution; see reminder flow.
- **`CalendarModel`** — `lessonDays()`, `monthsWithLessons()`, `firstMonth()` (month of earliest lesson day with fallback), `academicMonths()` (September–June; July/August point to next academic year), `month()` builds Monday-first cells, `isPickerDateClickable()` prevents picking an end before start.

## Schedule flow (manual / UI refresh)

1. `MainActivity` determines active range from `SchedulePeriod`: `WEEK` → `ScheduleRange.current()`, `DAY` → today only, `CUSTOM` → stored `ScheduleRange` (fallback to current week if missing).
2. `refreshSchedule(silent)` runs `new RetrieveSchedule().retrieve(data, range)` on a background thread and keeps the returned `List<Schedule>` only transiently. Stale responses are dropped via `scheduleRequestId`; if profile changed during request, the result is discarded and retried.
3. The fetched range is stored per calendar day in SQLite via `Storage.saveScheduleWeek(context, fetched, requestRange)` (one row per date in the range, including cached empty days at range edges/gaps). `ReminderReceiver.scheduleFromDays()` selects/stores the reminder target day (`scheduleFD`) and plans alarms. `MainActivity` then reloads only the 3-day window (`date-1`, `date`, `date+1`) from disk and releases the fetched list, so raw schedule JSON is never retained in memory.
4. Day swipe/click, tab switches, back navigation and calendar day opens only query SQLite (`Storage.loadSchedule3Days()`, `loadLessonDays()`, `loadScheduleDay()`); they never start network requests. Vertical scroll/day rendering uses the in-memory 3-day window only.
5. Parse failures/timeouts surface as `RuntimeException`; non-silent refresh shows a Ukrainian toast with `Storage.countScheduleDays()`.

## Profile flow

- Form supports `Student` (faculty from `Constants.FACULTIES`, course 1–6, subgroup, group) and `Teacher` (department from `Constants.DEPARTMENTS`, teacher name). Students/teachers are chosen from drop-downs. The group drop-down stays disabled until a faculty is chosen; then groups XML is fetched, filtered to that faculty and filtered further by the selected course. The subgroup selector uses the same clickable-number widget as the course selector, appears below the course selector only after a faculty is chosen and only when the course's groups contain more than one subgroup (hidden when there is at most one subgroup), and filters the group drop-down. Selecting a subgroup is required when multiple subgroups are available; the saved student's subgroup is preselected on form restore. The teacher drop-down stays disabled until a department is chosen; then teachers XML is fetched and filtered to that department. Stale async responses are ignored via request ids. Whole XML is held only during the request/parse and discarded afterwards; only the selected department's list remains.
- `Teacher` stores only the trimmed raw name; legacy saved teachers without a department are shown as a disabled value and remain savable until the user picks a department/teacher. `Student` trims the group but preserves the user's letter case.
- `UserData.toValues()` yields `[role, ...fields]`; `UserData.fromValues()` restores the subclass, including legacy student-only format without role. Stored via `Storage.saveUserData()` in prefs `auto_schedule`.
- `MainActivity.applyUserData()` clears the in-memory window and all schedule tables (`Storage.clearSchedule()`), cancels/replaces old reminders, keeps the form state that was just saved, and refetches schedule.
- Profile state status line shows loaded day/lesson counts and update time via `draving()` using `Storage.countScheduleDays()`, `Storage.countLessons()` and `Storage.loadScheduleUpdateTime()`.

## Calendar flow

- `CalendarModel.lessonDays(List<Schedule>)` derives dates that actually have lessons (not empty `Schedule` entries). `MainActivity` instead uses the lightweight SQL query `Storage.loadLessonDays()` (`lesson_count > 0`) so the calendar never loads full schedules into memory; normal calendar renders only `monthsWithLessons()`. `CalendarModel.firstMonth()` provides the earliest lesson month with a fallback date.
- Picker mode renders `academicMonths(today)` and allows two-step inclusive start/end selection; confirming saves `CUSTOM` period/range via `Storage`, clears cached schedule (it belonged to the old period), and refetches.
- Changing between `WEEK`/`DAY`/`CUSTOM` persists `schedulePeriod`, clears cached schedule, and refetches. `Storage.loadSchedulePeriod()` defaults to `WEEK`; custom period without range falls back to `WEEK`.

## Reminder flow

- **Constants:** remind 10 minutes before lesson (`FormingMessage.REMIND_BEFORE_MINUTES`); daily check 7:30 (`ReminderReceiver`); after-lessons refresh 5 minutes after last lesson end, or 16:00 if no lessons (`ReminderRules`); stale reminder threshold 30 minutes; delivered-key TTL 6 hours.
- **Scheduling:** `ReminderReceiver.scheduleDaily()` sets an exact-ish `AlarmManager` alarm for next 7:30 (`REQUEST_DAILY`). After-last-lesson alarm uses `REQUEST_AFTER_LESSONS` and action `ACTION_REFRESH_AFTER_LESSONS`.
- **Daily 7:30 (`ACTION_DAILY_CHECK`):** schedules next daily alarm immediately, restores reminders from stored `scheduleFD` without network, enqueues `ReminderJobService.JOB_DAILY`. Job calls `dailyCheck()`: fetches fresh schedule for today via `RetrieveSchedule` using a range covering today..today+6 and target day; validates profile unchanged; persists fresh `scheduleFD` and, for non-CUSTOM UI periods, saves the fetched range per day with `Storage.saveScheduleWeek(context, days, uiRange)` (UI period `WEEK` → current week, `DAY` → today; `CUSTOM` leaves UI schedule update to `MainActivity`); plans reminders; schedules after-lessons alarm (or immediately runs `silentRefresh()` if that time already passed). If network fails or returns an empty schedule while a usable stored schedule exists, it uses the fallback without overwriting the cached UI data; otherwise it retries via job backoff.
- **After last lesson (`ACTION_REFRESH_AFTER_LESSONS`):** enqueues `JOB_SILENT` → `silentRefresh()` fetches target day (today or next day per `ReminderRules.targetDay()`), saves fetched non-CUSTOM UI range per day plus `scheduleFD`, plans reminders, and ensures next daily alarm. Profile changes cancel this alarm.
- **Boot / app update / time or timezone change:** `ReminderReceiver` handles manifest intents, restores daily alarm + stored reminders, and enqueues `JOB_BOOT` → `bootCheck()`.
- **Message/notification creation:** `FormingMessage.forming(schedule, day, now)` filters to that day's unstarted lessons; if less than 10 minutes remain, reminder time becomes now; text is Ukrainian and includes subject and time (e.g. `Через 10 хв: ... о 09:00`). `Message` carries stable `key` from `ReminderKey.of(lesson)` (`lesson.id`, else subject/start fallback).
- **Alarm booking:** `ReminderFactory.run()` cancels previously recorded request codes (`auto_schedule_reminders` prefs), dedupes by request code/stable key, schedules via `setExactAndAllowWhileIdle` with fallback to `setAndAllowWhileIdle` on `SecurityException`; past trigger times become now+1s. `ReminderReceiver` shows alarm via `NotificationSender`, skips duplicates in `auto_schedule_delivered` pref (entries are scoped by current profile and cleared on profile change) and stale deliveries.
- **Notification:** `NotificationSender` lazily creates high-importance channel `lesson_reminders_alarm` (deletes legacy `lesson_reminders`), checks `POST_NOTIFICATIONS` on API 33+ and system notification enabled state, opens `MainActivity` on tap.
- **Job retries:** `ReminderJobService` runs jobs on a background thread, uses `auto_schedule_jobs` prefs to retry failed jobs up to 3 times with 15-minute linear backoff; requires `NETWORK_TYPE_ANY`. `onStopJob()` marks the execution cancelled, interrupts its worker and suppresses `jobFinished()`/retry accounting for the stopped execution.

## Persistence and backup/uninstall behavior

Schedule data is stored per calendar day in private SQLite database `auto_schedule.db` (helper `ScheduleDatabaseHelper`); user data and UI settings remain in private `SharedPreferences`, so raw schedule JSON strings are not held in memory or across whole ranges in preferences:

- `auto_schedule.db`:
  - `schedule_days(day TEXT PRIMARY KEY, schedule_json TEXT NOT NULL, update_time TEXT, lesson_count INTEGER NOT NULL)` — one row per date (`LocalDate.toString()`), including cached empty days inside saved UI ranges; `lesson_count` supports lightweight calendar queries and counts without parsing JSON.
  - `schedule_meta(meta_key TEXT PRIMARY KEY, meta_value TEXT)` — `update_time` holds latest schedule update timestamp.
  - `schedule_reminder(id INTEGER PRIMARY KEY CHECK (id = 1), schedule_json TEXT NOT NULL, update_time TEXT)` — single-day reminder snapshot written by `saveScheduleFD()`, preserving reminder fallback behavior.
- `auto_schedule` (SharedPreferences):
  - `userData` — JSON array `[role, ...fields]`.
  - `schedulePeriod` — `WEEK`/`DAY`/`CUSTOM` enum name.
  - `customRangeStart` / `customRangeEnd` — ISO `LocalDate` strings.
  - Legacy schedule keys are lazily migrated on first `Storage` access and then removed: `scheduleFD` → `schedule_reminder`; `scheduleAll` (or legacy `scheduleFW`/`schedule`) → `schedule_days` grouped by lesson date with cached empty days filling gaps between lesson dates and today; `scheduleUpdateTime` → `schedule_meta.update_time`. Existing DB data is never overwritten by stale legacy keys. Corruption is treated as missing data.
  - JSON model fields: `Schedule{updateTime, sched[]}`, `Lesson{id, subject, startsAt, endsAt, group, teacher}`; timestamps use `ZonedDateTime.toString()`/`parse`.
- `auto_schedule_reminders` — `scheduled_codes` set of AlarmManager request codes.
- `auto_schedule_delivered` — `delivered` set of `timestamp|key` entries for duplicate suppression.
- `auto_schedule_jobs` — `retry_<jobId>` counters for job retry backoff.
- Corrupted JSON/preferences are handled as missing values (no crash).

Backup/uninstall:

- `AndroidManifest.xml` sets `android:allowBackup="false"`, `android:fullBackupContent="false"`, `android:hasFragileUserData="false"`.
- `res/xml/data_extraction_rules.xml` excludes `root`, `file`, `database`, `sharedpref`, `external` and device-transfer equivalents from both cloud backup and device transfer.
- All data is in private app storage, so uninstalling the app removes it. Do not introduce external/shared storage or server-side persistence without a task requirement.

## Build and test pipeline

- **Canonical command:** `./build.sh` from repo root; requires `ANDROID_HOME` with `platforms/android-36` and `build-tools/36.0.0`. Steps:
  0. Create `debug.keystore` if missing (`keytool` debug key, password `android`).
  1. `mvn -B clean test` — compile and run JUnit tests via surefire.
  2. Package resources with `aapt package` into `target/autoschedule-unsigned.apk`, jar compiled classes, convert to DEX with `d8 --release --min-api 26`, add `classes.dex` to APK.
  3. `zipalign -f -p 4` and verify alignment.
  4. Sign with `apksigner` using `debug.keystore` → `app-signed.apk`.
  5. Verify signature/alignment and print size + SHA-256.
- **`pom.xml`:** version `2.2`, packaging `apk`, Java 8 compiler, system-scoped `android.jar` from `$ANDROID_HOME/platforms/android-36/android.jar`, JUnit 4.13.2, `android-maven-plugin` 4.6.0 configured for platform 36/buildTools 36.0.0 (with JAXB deps), surefire 3.2.5. The script's manual aapt/d8/signing pipeline is the canonical artifact path.
- **CI:** `.github/workflows/android-release.yml` runs on pushes to `master`, PRs, and manual dispatch on `ubuntu-24.04` with JDK 21; installs Android SDK packages (`platforms;android-36`, `build-tools;36.0.0`, `platform-tools`) plus legacy SDK tools required by `android-maven-plugin` 4.6.0, configures Google Maven Central mirror, runs `bash ./build.sh`, uploads `app-signed.apk` artifact. On `master`, release job reads version from `pom.xml` via Maven help plugin, verifies tag points to same commit if it exists, and creates GitHub release with APK if no release for that version exists.
- **`buildspec.yml`:** AWS CodeBuild equivalent with `ANDROID_HOME=/opt/android-sdk`, same SDK installs/legacy tools/Maven mirror, runs `bash ./build.sh`, outputs `app-signed.apk`.

## Class diagram

The repository class diagram is at `docs/diagram/class_diagram.drawio` (Draw.io format). It covers main classes (`MainActivity`, models, data/reminder/storage helpers, UI helpers) and is intended as an overview; verify against source when making architectural changes.
