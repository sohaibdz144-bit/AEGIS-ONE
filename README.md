# AEGIS ONE

Privacy-first Android anti-theft companion prototype, built with Kotlin and Jetpack Compose.

## Version 0.6.0
- Added an explicit Android-to-desktop JSON snapshot export using the Android document picker.
- Added a local Python/Tkinter desktop viewer for exported snapshots.
- The snapshot excludes emergency contact details and location coordinates; export is manual and no network connection or background sync is used.
- Added CI syntax validation for the desktop companion.

## Version 0.5.1
- Fixed biometric prompt host compatibility by using FragmentActivity.
- Moved the initial biometric prompt until after the Compose content is installed.

## Previous version 0.5.0
- Dark security dashboard and battery indicator.
- Optional app lock using Android BiometricPrompt: strong biometric or the device's screen credential.
- Emergency contact number stored locally; opens the SMS app with a draft for the owner to review and send.
- Owner-triggered last-known location lookup and explicit share sheet.
- Manual audible finder alarm.
- Local event history with export and clear controls.

## Build
Open in Android Studio with JDK 17 and Android SDK 35, sync Gradle, then run the app configuration. GitHub Actions builds a debug APK and uploads it as an artifact after a successful build.\n\n### Desktop companion\nRun `python desktop/aegis_desktop.py` on a computer with Python 3.10+ and Tkinter available. In the Android app, choose **تصدير نسخة للوحة الكمبيوتر**, save the JSON file, then open it in the desktop viewer. This is an offline, manual transfer workflow, not live pairing or remote tracking.

## Privacy and limits
- The app lock uses Android's system authentication prompt; it does not collect or store biometric data.
- The emergency number is entered by the user and stored in app-private preferences. The SMS is only a draft; the app does not send it automatically.
- Location is read only after a user action and permission grant. The app reads the last known location, which may be stale.
- Location sharing and event export require a separate user action.
- No covert recording, hidden surveillance, or lock-screen attempt monitoring.
- A regular app cannot prevent power-off or operate after full shutdown.

## Status
Source version **0.5.1** committed. The APK must still pass the latest CI build and be tested on a real device before it is considered release-ready.
