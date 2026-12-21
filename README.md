# FocusLock Android

The editable project is in `android/`. Build with Java 17, Gradle 8.9 and Android SDK 35 using `gradle -p android :app:assembleDebug`. GitHub Actions uploads the debug APK as FocusLock-APK.

## Setup
Install the APK, enable FocusLock in Android Accessibility settings, select distracting apps and set the session duration. Start a session. Select the official Telegram app to enable the 5, 10 or 15 minute study access buttons. Access expires at the earlier of the session end and the selected interval. Session selections are snapshotted at start. The in-app stop control cannot end a running session early.

## Authentication and storage
The source contains no account server, login, credentials or access tokens. Android grants the accessibility permission through system settings. Private SharedPreferences hold selected package names and session timestamps. GitHub Actions uses its platform-provided checkout credentials with read-only contents permission. No credentials are embedded in the app.

## Limits
Accessibility detects foreground window changes and opens a lock screen. It cannot guarantee blocking on every Android device. The user can disable accessibility, force-stop or uninstall the app, change the clock, or use safe mode. Device Owner provisioning is needed for stronger managed-device enforcement. Telegram access opens the whole app; it cannot restrict access to notes or chats. Device testing is still needed.
