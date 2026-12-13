# Voice input: date and time

Speak (or type) the day and the clock time in the same sentence. The editor fills
them in, and `Save` uses exactly what the Date and Time cards show.

## What to say

| Say | Date | Time |
|---|---|---|
| `call mom tomorrow at 3pm` | Tomorrow | 3:00 PM |
| `call mom tomorrow at 9:30am` | Tomorrow | 9:30 AM |
| `call mom friday at 5pm` | next Friday (today counts) | 5:00 PM |
| `call mom today at 7pm` | Today | 7:00 PM |
| `call mom tonight` | Today | 8:00 PM |
| `call mom tomorrow morning` | Tomorrow | 9:00 AM |
| `call mom tomorrow afternoon` | Tomorrow | 2:00 PM |
| `call mom tomorrow evening at 7` | Tomorrow | 7:00 PM |
| `call mom at noon` | unchanged | 12:00 PM |
| `call mom in 3 days at 9am` | +3 days | 9:00 AM |
| `call mom next week` | +7 days | unchanged |
| `call mom next monday at 9am` | the coming Monday | 9:00 AM |
| `call mom on dec 20 at 10am` | Dec 20 (next occurrence) | 10:00 AM |
| `call mom on 2027-01-05 at 8am` | 2027-01-05 | 8:00 AM |

Rules worth knowing:

- An hour without am/pm is a guess, and the app says so: `at 3` becomes 3:00 PM
  with a note under the preview. 1-6 -> PM, 7-11 -> AM, 12 -> noon. Say `3pm`
  and the note disappears.
- A period word fixes the guess: `evening at 7` is 7:00 PM, `night at 9` is
  9:00 PM, `night at 2` is 2:00 AM.
- `15:30` is read literally (no note).
- A day word with no time keeps the time already in the card (new reminders
  start at now + 15 minutes), and a time with no day word keeps the date
  already in the card (new reminders start one week out).
- Words the parser does not take as a date: "in a few days", "sometime",
  "the weekend".

## What changed

- The editor's 🎤 button used to hand the phrase to `MainActivity`, which saved
  a reminder **15 minutes from now** and ignored every spoken date and time.
  It now returns the phrase into the text box (`rememberLauncherForActivityResult`)
  so the same parser as typing runs and nothing is saved until you press Save.
- `VoiceDateTimeParser` (pure, unit tested in
  `app/src/test/java/com/reminder/app/utils/VoiceDateTimeParserTest.kt`) owns the
  grammar. It replaced the two ad-hoc extractors in `InputScreen`.
- Google Assistant / "take a note" / Share still save immediately (there is no
  editor in that flow), but they now read the spoken date and time too, and a
  time that has already passed rolls to tomorrow.
- The `Morning / Afternoon / Evening / Night` chips in the time list now set the
  matching clock time instead of only changing the label.

## Deliberate defaults (not bugs)

- A new reminder starts on the date **one week from today** (the `1W` preset)
  and at **now + 15 minutes**.
- Repeating the same reminder sentence does not overwrite a date or time you
  picked by hand unless the sentence names a different one.
