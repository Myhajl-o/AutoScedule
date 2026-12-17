# Code Style and Conventions

## Language conventions

- **User-facing strings and existing code comments/Javadoc are Ukrainian.** Preserve Ukrainian when editing UI text and comments. New user-facing strings should also be Ukrainian.
- **Identifiers are English** (classes, methods, fields, packages, resource names). Some legacy names are non-English (for example `Constants.domen`, `draving()`, `scheduleFD`); keep compatibility unless a task explicitly renames them.
- **Agent-facing documentation is English** (`AGENTS.md`, `docs/*.md`).
- Put new user-facing text in `res/values/strings.xml` with descriptive snake_case names (existing code also contains a few inline Ukrainian toast strings in `MainActivity`; prefer string resources for new text).

## Java formatting and style

- Package root: `com.auto.schedule`; subpackages `constants`, `model`, `data`, `reminder`, `ui`.
- Indentation: **2 spaces**, no tabs. Braces on the same line (K&R style). Lines generally kept under ~100 characters.
- Naming: `PascalCase` classes/enums, `camelCase` methods/fields, `UPPER_SNAKE_CASE` constants, `Tab` enum values uppercase.
- Source/target is Java 8. The codebase commonly uses anonymous inner classes (`new Runnable() { ... }`, `View.OnClickListener`) and explicit generic types; follow surrounding style. Avoid adding dependencies or language features above Java 8/Android API 26.
- Models (`Lesson`, `Schedule`, `Message`, `Student`, `Teacher`) use public fields and simple constructors; enums (`LessonStatus`, `SchedulePeriod`, `UserRole`) use static factory/parsing helpers.
- Utility classes are `final` with a private constructor and static methods (`Storage`, `ScheduleRange`, `CalendarModel`, `ReminderKey`, `ReminderRules`, `Constants`). `Storage` is stateless and takes `Context` per call to avoid leaks.
- Keep Android-independent logic free of `android.*` imports where practical (for example `CreateSchedule`, `ScheduleRange`, `CalendarModel`, `ReminderRules`, `FormingMessage`, model classes) so it is unit-testable with plain JUnit.
- Keep `Javadoc` on public/non-trivial classes and methods in the existing Ukrainian style; comments should explain reasoning/edge cases (migration, stale requests, timezone, fallbacks), not restate code.
- Threading patterns: network and job work on background threads; UI updates via `runOnUiThread`; guard stale schedule responses with request/profile checks. Do not perform network I/O on the main thread.
- Error handling: validate arguments with `IllegalArgumentException`, wrap network/parse failures in `IllegalStateException` with Ukrainian messages; corrupted preferences are treated as absent rather than crashing.

## XML and resources

- `src/main/res` uses:
  - `layout/`: screen/layout names `activity_*.xml`, `screen_*.xml`, `view_*.xml`, `item_*.xml`; IDs `snake_case` (for example `profile_faculty`, `calendar_done`, `lesson_subject`).
  - `drawable/`: backgrounds `bg_*.xml`, icons `ic_*.xml`/`ic_*.png`; `drawable-nodpi/` for raster logos/images.
  - `values/`: `colors.xml`, `dimens.xml`, `strings.xml`, `styles.xml`. Colors are semantic (`screen_bg`, `button_bg`, `text_on_light`, `status_*`); dimensions semantic (`screen_padding`, `header_logo_size`, etc.); strings prefixed by area (`profile_*`/`label_*`/`msg_*`, `calendar_*`, `schedule_*`, `status_*`).
  - `color/`: state lists (`tab_text.xml`, `role_segment_text.xml`).
  - `xml/data_extraction_rules.xml`: backup/transfer exclusions.
- Use framework widgets/styles only (no AndroidX/Material Components). Common styles are `AppTheme` and `Widget.AutoSchedule.*` (`Tab`, `TabIcon`, `TabLabel`, `Button`, `Input`, `DropDown`, `PeriodDropDown`, `RoleSegment`, `CourseNumber`, `Label`).
- Layout/style patterns:
  - Avoid hardcoded colors/dimensions in layouts when a `@color`/`@dimen` exists. Existing layouts use 4-space XML indentation; `values/*.xml` use 2-space indentation — match the file you edit.
  - Reuse custom drawable backgrounds (`bg_button`, `bg_input`, `bg_spinner`, `bg_calendar_day_*`, etc.) rather than material defaults; selected states are handled with `android:state_selected` / color state lists.
  - `activity_main.xml` includes `activity_schedule_day.xml`, `activity_schedule_calendar.xml`, and `screen_profile.xml`; tabs switch visibility of these included screens rather than recreating them. Preserve view state and IDs.
  - Dynamic rows/cards (day timeline, calendar cells, picker grids) are inflated from `item_timeline_row.xml`, `item_lesson_card.xml`, `item_faculty_spinner.xml`, `view_empty_schedule.xml` or built programmatically in `MainActivity`.
  - Theme is monospace, light cream background (`#FFFBF0`), `#DDA180` accent, black text on buttons.
- Do not modify generated/build output (`target/`, `app-signed.apk`, etc.) or the static website under `site/`.

## Test conventions

- Tests live in `src/test/java` mirroring main packages; JUnit 4 (`org.junit.Test`, `org.junit.Assert.*`).
- Tests cover pure Java/domain behavior: `CreateScheduleTest`, `ScheduleRangeTest`, `LessonStatusTest`, `UserDataTest`, `CalendarModelTest`, `ReminderKeyTest`, `ReminderRulesTest`, `FormingMessageTest`.
- Keep tests deterministic: pass explicit dates/times via package-private test overloads (for example `ReminderRules.targetDay(schedule, today, time)`, `FormingMessage.forming(schedule, day, now)`, `ScheduleRange.current(today)`) instead of depending on the wall clock, timezone, or sleeps. Test methods use descriptive `camelCase` names.
- Add or update JUnit tests for changed parsing, model, calendar, range, or reminder behavior. No Android instrumentation/emulator tests are configured; `mvn -B test` runs the suite.
- Small hand-built HTML fixtures are used to test server parsing (`CreateScheduleTest`); prefer real markup patterns from the timetable server.
