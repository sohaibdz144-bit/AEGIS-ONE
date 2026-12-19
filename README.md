# AEGIS ONE

**A privacy-first Android anti-theft companion.**

AEGIS ONE is an Android prototype built with Kotlin and Jetpack Compose.

## Version 0.4.0
- Dark security dashboard.
- Owner-triggered display of Android's last-known location, after runtime permission.
- Optional manual sharing of that location through Android's share sheet.
- Manual audible finder alarm; it stops when the app is paused.
- Local event history (up to 30 entries), with export and clear actions.
- Battery percentage display.

## Build
Open in Android Studio with JDK 17 and Android SDK 35, sync Gradle, then run the app configuration. GitHub Actions builds a debug APK and uploads it as an artifact when the workflow succeeds.

## Privacy and platform boundaries
- Location is read only after the user taps the location button and grants permission.
- Location is not uploaded automatically. Sharing requires a separate user action in Android's share sheet.
- Event history stays in app-private local preferences unless the user explicitly exports it.
- The app does not covertly record audio/video or monitor failed lock-screen attempts.
- A regular Android app cannot block the power-off action or keep running after full shutdown.
- The location feature reads the last known location and may be stale; it is not live tracking.

## Status
Version 0.4.0 source has been committed. Treat the APK as unverified until the latest GitHub Actions run completes successfully and the app is tested on a physical device.
