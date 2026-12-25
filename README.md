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

- **Feeds and News setup**: 17 public RSS feeds grouped into kinds — World &
  top stories, UK, Business, Technology, Science & health, Sports,
  Entertainment & arts. Open **📰 News → ⚙ News setup** to check the kinds you
  want, set optional **Words to keep** (comma-separated words that must appear
  in the title or summary), or reset to defaults (BBC World, NPR News, Hacker
  News). Choices save immediately; returning to News refreshes automatically.
  Unchecked kinds are hidden, while followed stories stay visible.
- **Search saved news**: the magnifier in the News top bar opens a text search
  over every saved headline's title, summary and source (all words must match).
  Cancel closes it; zero-match states explain what is filtered.
- **Offline by design**: titles, summaries, source and dates live in a Room
  table; the list, the detail sheet and the day grouping work with no
  connection. Only "Open original" needs one. The News icon lives in the home
  top bar; the month calendar still marks days with headlines using a small
  blue dot and count.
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