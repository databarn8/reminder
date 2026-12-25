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
- Named alert setups (S1, S2, …): flash color/size, sound and vibration, selectable per reminder with a default when unset

## Requirements
- Android Studio Arctic Fox or later
- Android SDK API 24+
- Java 11+

## News (offline reading)

A second, deliberately separate surface for headlines, so the list can be
organised later without opening a browser.

- **Feeds and News setup**: 25 public RSS feeds grouped into kinds — World &
  top stories, UK, Business, **Markets & finance**, Technology, Science &
  health, Sports, Entertainment & arts. **Markets & finance** carries
  MarketWatch Top Stories, MarketWatch Breaking News, CNBC Finance, CNBC
  International, Bloomberg Markets, NYT Business, Investing.com Markets and
  Economist Finance. Open **📰 News → ⚙ News setup** to check the kinds you
  want, set optional **Words to keep** (comma-separated words that must appear
  in the title or summary), or reset to defaults (BBC World, NPR News, Hacker
  News, MarketWatch Top Stories, MarketWatch Breaking News). Choices save
  immediately; returning to News refreshes automatically. Unchecked kinds are
  hidden, while followed stories stay visible. News has no push alerts — it is
  an on-demand offline reader (tap refresh or open News to fetch).
- **Junk filter + buckets**: **News → ⚙ News setup → Junk filter** is on by
  default. Junk headlines (personal-finance advice letters like MarketWatch
  Moneyist, "I'm… / My husband… / Should I…" columns, plus editable junk
  words/phrases) are skipped before saving and existing auto-detected junk is
  removed from the saved library. The tag icon on a headline opens the bucket
  chooser: **Good**, **Review** and **Junk**. Good/Review get their own filter
  chips and override the automatic filter; Junk hides the headline immediately,
  learns a topic signature from its title so similar future headlines are
  skipped, and stays in the **Junk bucket** list in News setup for restore or
  permanent delete. The setup page also lets you turn junk filtering off, edit
  phrases, toggle the first-person advice rule, clear learned patterns, and
  shows how many junk headlines were filtered on the last refresh.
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

## Alert setups (S1, S2, …)

- **Settings → Alert Settings** manages named setups **S1, S2, …**. Each setup
  holds the full alert style: **Flash** on/off, flash **color** (Yellow,
  Orange, Red, Green, Blue, Purple, Teal, Pink) and **size** (Tiny, 1/3 screen,
  Full screen), plus vibration and sound (type, volume, times).
- Setup chips switch which setup is being edited. **+ Add S#** copies the
  selected setup's style, **Make default** marks one setup with ★, **Delete**
  removes a setup (the last setup cannot be deleted; deleting the default moves
  ★ to another setup).
- Every reminder editor shows an **Alert Setup** chip row: **Default (S#)**
  follows whatever setup is currently default, while picking **S1**, **S2**, …
  pins that reminder to that setup (`reminders.alertSetupId`, DB v25). The
  chosen/default setup is resolved when the alert fires, so edits and default
  changes apply without rescheduling.
- Fresh installs seed **S1 = Blue · Tiny** as the default. Existing reminders
  with the old default `{}` config follow the default setup; legacy custom
  per-reminder configs stay, and captured **Yahoo Mail** reminders keep their
  own minimal email style. First-run migration adds the nullable column
  without touching existing rows.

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