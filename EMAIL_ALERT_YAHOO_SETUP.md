# Yahoo Mail → sound alert (Option 1) — phone setup note

Updated: 2026-12-25 · App version: **4.9 (versionCode 40)** · Commit `a4b3c78`

The Reminder app reads **Yahoo Mail app notifications** on the phone. It does **not** log in to Yahoo or store a Yahoo password. It plays the chosen alert sound only when a new Yahoo Mail notification mentions the configured sender.

## What makes the sound

- **Watched sender:** `ohis.test@gmail.com` (editable in Reminder → Settings → Email Alerts)
- **Yahoo account:** `xu100@yahoo.com`
- **Sound:** `Strong` (the app's alarm-stream alert tone)
- **Only this sender:** other senders do not play Reminder's sound. Ongoing notifications and Yahoo group summaries are skipped; repeated updates are de-duplicated.
- **Yahoo's own "Other mail" channel is silent (importance 2)**; the sound you hear for the special sender is Reminder's alert tone.

## What is currently ON on the phone

### Reminder app
- **Notification access:** ON for
  `com.reminder.app/com.reminder.app.utils.YahooMailNotificationListener`
- **Play sound for matching mail:** ON
- **Target sender:** `ohis.test@gmail.com`
- **Sound:** `Strong`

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

Last verified with `notify.sh` test 6: `Target matched: true`, alert count incremented, sound played.
