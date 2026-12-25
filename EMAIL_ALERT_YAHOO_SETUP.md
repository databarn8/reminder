# Yahoo Mail → sound alert (Option 1) — phone setup note

Updated: 2026-12-25 · App version: **5.2 (versionCode 43)**

The Reminder app reads **Yahoo Mail app notifications** on the phone. It does **not** log in to Yahoo or store a Yahoo password. It plays the chosen alert sound only when a new Yahoo Mail notification mentions the configured sender, and can auto-create a repeating reminder.

## Auto reminder + notification style (v5.0)

When a matching Yahoo Mail notification arrives and **Auto reminder — 5 alerts, 5 min apart** is ON:

- Reminder creates a task in category **`Yahoo Mail`**:
  - Content: `New email from ohis.test@gmail.com` + subject from the notification (technical notification noise removed).
  - Total **5 alerts**, 5 minutes apart: first due **5 minutes later**, then +10, +15, +20 and +25 minutes from the email (or until STOP REPEATING / dismissed/deleted/turned off).
- The alert uses the selected **Alert sound** (`Strong`/`ALARM` by default) and the selected **flash color / size**.
- **Alert style options** in Reminder → Settings → Email Alerts:
  - Colors: Yellow, Orange, Red, Green, Blue, Purple, Teal, Pink
  - Sizes: **Tiny**, **1/3 screen**, **Full screen**
  - **Preview alert style** button shows the chosen color/size without sound.
- **Default / current phone choice:** flash color **Blue**, flash size **Tiny** (fresh defaults also Blue + Tiny).
- Turning OFF **Play sound for matching mail** or **Auto reminder** stops future alerts and cancels active Yahoo Mail reminder alarms.
- **Stop active email reminder alarms** button cancels alarms for active `Yahoo Mail` reminders immediately.
- `NotificationScheduler` repeat chain uses the standard reminder alarm pipeline; `STOP REPEATING` on the alert screen cancels the remaining repeats.


## What makes the sound

- **Target sender:** `ohis.test@gmail.com, L Hockey` (comma-separated aliases; Yahoo shows the Gmail display name `L Hockey` for web-sent mail instead of the address)
- **Yahoo account:** `xu100@yahoo.com`
- **Sound:** `Strong` (the app's alarm-stream alert tone)
- **Only this sender:** other senders do not play Reminder's sound. Ongoing notifications and Yahoo group summaries are skipped; repeated updates are de-duplicated.
- **Yahoo's own "Other mail" channel is silent (importance 2)**; the sound you hear for the special sender is Reminder's alert tone.

## What is currently ON on the phone

### Reminder app
- **Notification access:** ON for
  `com.reminder.app/com.reminder.app.utils.YahooMailNotificationListener`
- **Play sound for matching mail:** ON
- **Auto reminder — 5 alerts, 5 min apart:** ON
- **Target sender:** `ohis.test@gmail.com, L Hockey` (aliases supported; comma/semicolon/newline separated; the first alias is shown in the reminder title)
- **Sound:** `Strong`
- **Flash color:** `Blue`
- **Flash size:** `Tiny`

### Yahoo Mail app notification settings
- **In-app setting:** `Just the email categories I choose`
  - **People:** ON
  - Deals / Travel / Package tracking: OFF

### Yahoo Mail Android notification channels
- **Other mail** — **ON** (importance 2, silent from Yahoo) — **REQUIRED** for the special-sender alert; `ohis.test@gmail.com` test messages arrive on this channel.
- **Mail from people** — ON (importance 3) — kept as normal Yahoo behavior; **not required** for the special-sender alert.
- Turned **OFF** (importance 0):
  - Deals mail
  - Travel mail
  - Package delivery mail
  - Wishlist price drops
  - General alerts, Miscellaneous, Reminders, Content notifications, Mail sync, Account security alerts (left/kept off)

### Battery / background
- Yahoo Mail added to Android battery optimization whitelist (`deviceidle whitelist`).
- Background activity allowed (`RUN_ANY_IN_BACKGROUND: allow`).
- Yahoo Mail's process is normally left alive in the background; avoid swiping Yahoo Mail away from recents if alerts stop.

## Quick ways to turn the special alert OFF / reduce noise

1. **Fastest / safest at work:** Reminder → **Settings → Email Alerts** → turn **Play sound for matching mail** OFF.
2. Turn off Reminder's notification access:
   **Android Settings → Notification access → Reminder email alerts OFF**.
3. To stop all Yahoo "Other mail" notifications (this also stops the special alert):
   **Android Settings → Apps → Yahoo Mail → Notifications → Other mail OFF**.
4. To reduce other Yahoo Mail sounds:
   **Android Settings → Apps → Yahoo Mail → Notifications → Mail from people OFF**.
5. To remove the feature completely, uninstall the Reminder update or clear its data.

## Verify the feature

- **Test sound:** Reminder → Settings → Email Alerts → **Test sound**
- **Simulated match:** **Test match + sound**
- **Real send from this machine:**

```bash
bash /home/pinetree/AI/refactor3/kiro/notify.sh "notification test N" "message body"
```

- **Diagnostic:** Reminder → Settings → Email Alerts → **Diagnostic** (shows last Yahoo notification text, `Target matched: YES/NO`, last alert time, count, and skip reason).

Last verified with `notify.sh` test 8: reminder #161 created with `repeatPattern {"alertRepeatIntervalMinutes":5,"alertRepeatCount":5}` and Blue/Tiny config; primary at +5 min and 4 repeats 5 min apart. Earlier `notify.sh` test 7 and SMTP display-name (`L Hockey`) tests verified sender matching and reminder creation. All test reminders were deleted/canceled afterward. Also live-verified Tiny/Blue and 1/3-screen/Green alert layouts and the in-app **Preview alert style** button.
