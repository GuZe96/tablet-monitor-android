# Tablet Monitor - app Android

L'app da mettere sul tablet: mostra il monitor aggiuntivo di Windows trasmesso dal programma per PC
(repository `tablet-monitor-desktop`) e gli rimanda i tocchi. Mostra anche la batteria del tablet.

Serve Android 11 o successivo, con il debug USB acceso.

## Installare

Scarica `TabletMonitor.apk` dalla release, poi:

    adb install -r TabletMonitor.apk

Il collegamento lo apre il programma sul PC.

## Compilare

Serve Android Studio (JDK e SDK):

    .\gradlew.bat assembleDebug testDebugUnitTest

L'APK esce in `app\build\outputs\apk\debug`.
