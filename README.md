# Android Reminder App

A complete Android reminder app with voice input, local storage, and notifications.

## Features
- Voice and text input for reminders
- Categories (Work, Family, Personal) 
- Importance levels (1-10)
- Local storage with Room database
- Timely notifications with AlarmManager
- Export/Import functionality (CSV/JSON)
- Material Design 3 UI
- Calendar integration
- Smart voice processing
- Email notifications
- Screen flash notifications

## Requirements
- Android Studio Arctic Fox or later
- Android SDK API 24+
- Java 11+

## News (offline reading)

A second, deliberately separate surface for headlines, so the list can be
organised later without opening a browser.

- **Feeds**: BBC World, NPR News and Hacker News (plain RSS, no key).
  `NewsFetcher` + `RssParser` (DOM, so the parser runs in JVM tests) and a
  60-day prune.
- **Offline by design**: titles, summaries, source and dates live in a Room
  table; the list, the detail sheet and the day grouping work with no
  connection. Only "Open original" needs one.
- **Same calendar**: the main reminder screen shows a **News** card with the
  unread count. News groups by day, and the month calendar marks days that have
  headlines with a small blue dot and count.
- **Capture as a reminder**: the + on a row opens the reminder editor
  pre-filled with the headline, source, article date and link. The reminder is
  scheduled for the next hour (or 9 am tomorrow when it is already late) — the
  article date stays in the text, so this is a follow-up, not a replay.
- **Follow and chain**: starring a headline names its story from the title's
  topic words and attaches past headlines sharing at least two of them. Later
  matching headlines join automatically, and the detail sheet lists "Earlier on
  this story" in date order.
- **No migration risk**: news has its own database file (`news_database`), so
  the reminders database and its schema are untouched.

## Build
```bash
./gradlew build
```

## Project Structure
- `app/src/main/java/com/reminder/app/` - Main source code
- `app/src/main/res/` - Android resources
- `app/build.gradle` - App-level build configuration

## Key Components
- `Reminder.kt` - Data entity
- `ReminderDao.kt` - Database access
- `ReminderViewModel.kt` - Business logic
- `SpeechManager.kt` - Voice input/output
- `NotificationScheduler.kt` - Alarm notifications
- `CalendarScreen.kt` - Calendar interface
- `SmartVoiceProcessor.kt` - Advanced voice processing