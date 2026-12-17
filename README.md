# AutoSchedule

An Android app that shows a university timetable and reminds you about lessons.

## Features

- Bottom navigation with three tabs: schedule, calendar and profile
- Day schedule with swipe navigation inside the loaded date range
- Calendar with week, day and custom-period modes; only months with lessons are shown
- Profile form for student or teacher data; the schedule can be refreshed manually
- Sends a notification 10 minutes before a lesson starts
- Refreshes the schedule automatically every day at 7:30
- After the last lesson, loads the next day's schedule and schedules its reminders
- Profile, cached schedule, selected period and reminders are stored only on the device, are excluded from backups and device-to-device transfer, and are removed when the app is uninstalled

## Screenshots

| Schedule | Profile |
|:---:|:---:|
| ![Schedule](/screenshots/schedule.jpg) | ![Profile](/screenshots/profile.jpg) |

## Build

```bash
./build.sh
```

The signed app is written to `app-signed.apk`. Android 8.0 or newer is required.
