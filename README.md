# AEGIS ONE

**A privacy-first Android anti-theft companion.**

AEGIS ONE is an Android app foundation for a device owner who wants clear, consent-based safety tools. The first prototype includes a dark Compose dashboard and an on-demand last-known-location check.

## Current prototype
- Android app scaffold (Kotlin + Jetpack Compose).
- Runtime permission request for coarse/fine location.
- User-triggered display of the last location Android has stored.
- GitHub Actions workflow to build a debug APK.

## Planned, transparent features
- Local security event history.
- A visible audible alert initiated by the owner.
- Optional owner-controlled location sharing with explicit permissions and a secure backend.
- A companion web dashboard after authentication and backend design.

## Build
Open this repository in Android Studio with JDK 17 and Android SDK 35, sync Gradle, then run the app configuration. The **Android build** GitHub Actions workflow builds a debug APK and uploads it as an artifact.

## Platform and privacy limits
A normal Android app cannot prevent the power-off action, run after the phone is fully shut down, silently access the lock-screen camera/microphone, or read failed lock-screen unlock attempts. AEGIS ONE will not implement covert recording, hidden surveillance, or Android permission bypasses.

Location in this prototype is read only after the owner taps the location button and grants Android permission. It reads the last known location; it does not yet run continuous background tracking or send data to a server.

## Status
Prototype foundation: **0.1.0**. Source scaffold only; not yet verified as a successful APK build.
