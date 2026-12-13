# Tablet Monitor - Android app

The app to put on the tablet: it shows the extra Windows monitor streamed by the PC program
(repository `tablet-monitor-desktop`) and sends your touches back. It also shows the tablet's battery.

Requires Android 11 or later, with USB debugging on.

## Install

Download `TabletMonitor.apk` from the release, then:

    adb install -r TabletMonitor.apk

The program on the PC opens the connection.

## Build

Requires Android Studio (JDK and SDK):

    .\gradlew.bat assembleDebug testDebugUnitTest

The APK is created in `app\build\outputs\apk\debug`.
