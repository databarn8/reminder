# Email alert feedback from the owner (2026-12-25, relayed by Kiro)

1. Remove the "New email from ohis..." text from the notification.
2. Put the date and time on the same line as the message.
3. Remove the edit and download icons so the whole notification fits on one line.
4. Flash notification still does not fire for incoming test emails.
   - Test emails come from `ohis.test@gmail.com` to the owner's Yahoo inbox,
     subject starts with `aistock: ` (e.g. "aistock: notification test 7 11:3x").
   - Check that the sender match uses the email address (not only a display name
     like "L Hockey"), and that ohis.test@gmail.com is in the sender list.
5. NEW SETTING: give the owner a setup choice to turn OFF flash and to turn OFF
   sound for email notifications (two separate toggles, saved across restarts).

Kiro can send more test emails on request (`bash /home/pinetree/AI/refactor3/kiro/notify.sh "subject" "body"`).

## Captured page (added 2026-12-25)
6. Rename the "Photos / OCR" tab (CapturedScreen.kt line 39, `PHOTOS("PHOTOS", "Photos / OCR")`) to "OCR" to save horizontal space, so all 4
   items fit on one line (no wrapping or scrolling).
7. Email "Tiny" flash now fires (confirmed by owner), but a big blue box also appears
   in the middle of the screen. Remove that box: the Tiny style should show only the
   small notification, nothing centered on screen.
