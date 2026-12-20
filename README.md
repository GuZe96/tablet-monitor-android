# Tablet Monitor - Android app

> **Tablet Monitor is two apps that only work together: install both.**

| Part | Runs on | Download |
|---|---|---|
| [**PC program**](https://github.com/GuZe96/tablet-monitor-desktop) | Windows 11 | [TabletMonitor.exe](https://github.com/GuZe96/tablet-monitor-desktop/releases/latest) |
| **Tablet app** (you are here) | Android 11 or later | [TabletMonitor.apk](https://github.com/GuZe96/tablet-monitor-android/releases/latest) |

The app to put on the tablet: it shows the extra Windows monitor streamed by the PC program and sends your
touches back. It also shows the tablet's battery. On its own it only says "Waiting for your PC".

**[Full installation and usage guide](https://github.com/GuZe96/tablet-monitor-desktop#readme)**

Requires Android 11 or later, with USB debugging on.

## Install

Download `TabletMonitor.apk` from the release, then:

    adb install -r TabletMonitor.apk

The program on the PC opens the connection.

### Keep Wireless debugging on (optional)

Android turns Wireless debugging off when Wi-Fi drops or the tablet restarts. To let the app turn it back on
while it is open, grant it this permission once (with USB or Wireless debugging on):

    adb shell pm grant it.tabletmonitor android.permission.WRITE_SECURE_SETTINGS

It is kept across updates, but lost if you uninstall the app. After a restart, open the app once.

## Build

Requires Android Studio (JDK and SDK):

    .\gradlew.bat assembleDebug testDebugUnitTest

The APK is created in `app\build\outputs\apk\debug`.

The published APK is a signed release build:

    powershell -ExecutionPolicy Bypass -File release.ps1

It asks for the signing key password and writes `TabletMonitor.apk`. The first time it creates the key in
`%USERPROFILE%\.android\tabletmonitor-release.jks`: back it up, updates must be signed with the same key.

## License

[MIT](LICENSE).
