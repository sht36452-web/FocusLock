# FocusLock 3.0
Build the android directory with Java 17 and Gradle 8.9 using gradle -p android :app:testDebugUnitTest :app:assembleDebug. The root ZIP is historical v1 only.

Enable Accessibility, review the block list and try a one minute session first. Session choices freeze on start. Study passes grant full access to one selected app at a time for 2, 5, 10 or 15 minutes. Two starts per rolling hour, ten minutes after each reserved end, even after early return. Statistics include elapsed scheduled sessions recorded on completion, even if Android suspended enforcement.

Window events are best effort. No network permission. Split screen, other profiles, alternate apps, reboot, clock changes across boots, uninstall or disabling the service can bypass limits. Keep essential apps available. Test on a physical device before relying on enforcement.

## 3.0
Custom numeric keypad and sheets, animated dial, optional trusted PIN or delayed exit, weekly window and Pomodoro phases, themes, PDF copies and reading position. Time includes breaks, while the study total excludes scheduled breaks. Automatic starts depend on Accessibility running and device wakefulness. Day boundaries use local time. No device management or uninstall protection. Only import trusted PDFs. The APK produced by CI uses a temporary debug certificate. Back up original files before changing builds.

For stable release signing, keep a private keystore outside this checkout. Supply FOCUSLOCK_KEYSTORE (absolute path), FOCUSLOCK_STORE_PASSWORD, FOCUSLOCK_ALIAS and FOCUSLOCK_KEY_PASSWORD in a trusted environment. Run gradle -p android :app:assembleRelease. Keep the same keystore and increase versionCode on updates. Never add keys or passwords to the repository. Pull-request builds do not receive release credentials.
