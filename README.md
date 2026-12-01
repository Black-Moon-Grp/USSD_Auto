# USSD Automator

Minimal Android app (Kotlin) that dials a starting USSD code (for example `*800#`), waits for the carrier menu dialog, types a sequence of replies (for example `1` or `1,2`), taps Send, and shows the last response.

Version **1.1.0** adds multiple saved **scheduled tasks** (exact alarms, run history, screen wake from off).

This is for automating **your own** carrier USSD menus on a phone you control. Android has no official API for multi-step USSD, so the app uses an AccessibilityService that is active only while a session you started (or a task you scheduled) is running.

## Build

Requires JDK 17+ and Android SDK 34.

```bash
echo "sdk.dir=$ANDROID_HOME" > local.properties
./gradlew :app:assembleDebug
```

The debug APK is at `app/build/outputs/apk/debug/app-debug.apk`.

## Install

See `INSTALL-FA.md` (Persian) for permissions, scheduling, and the Samsung lock-screen caveat.
