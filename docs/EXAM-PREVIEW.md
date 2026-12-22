# FocusLock exam previews

These are cumulative engineering previews from 3.0. Only portions of the planned feature set are implemented. The final preview uses com.focuslock.app.preview7 for separate installation. Do not remove an existing installation or assume CI debug signatures will match. No signing material is stored here.

## Device checklist before relying on protection

- Use the Preview 7 service only during the test. Review block selections and exclude essential apps, exam login, browser and OTP providers. Accessibility watches package changes, not page contents. Home redirection is best effort.
- Test notification receipt. Exercise a one-minute drill with a nonessential app. Check icon, notification, link, screen off/on and restart. AlarmManager delivery can be delayed. No exact alarm permission is requested.
- Add a future exam. Confirm local Persian date, start, duration, lead time and travel reminder. Repeat with overlapping exams. Check expiration of a study pass while the app stays open. It permits the whole app, up to two starts of five minutes per exam. Normal focus restrictions still apply.
- Check time changes, battery saver, disabled permissions, quick switching, split-screen and simultaneous normal sessions. Do not depend on these previews as the only alarm. Foreground detection can be stale.
- Verify emergency removal of one exam leaves other rules intact. Check cancellation, editing, anonymous calendar, CSV, audio cleanup, study cards and manual group invites.
- The web reader sends requests to a selected HTTPS host. No chat model or synchronization backend is included. Web restrictions do not extend into native social apps.
- Device testing, production signing, upgrade migration and full roadmap coverage are pending.
