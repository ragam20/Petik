# Petik

Petik is an offline tuner for six-string acoustic and electric guitars on Android 9 and up.
Pluck a string to see the note and how many cents sharp or flat it is.

## Screenshots

<p align="center">
  <img src="docs/screenshots/tuner.png" width="30%" alt="E Standard tuner with a semicircular meter and six-string headstock">
  <img src="docs/screenshots/tunings.png" width="30%" alt="Tuning catalog with 50 presets, search, and favorites">
  <img src="docs/screenshots/settings.png" width="30%" alt="Settings for display, tuning, backups, and language">
</p>

## Features

- Tune in real time with automatic or manual string selection.
- Search 50 built-in tunings, including Drop D and DADGAD, and save favorites.
- Create presets by entering notes or playing each open string.
- Switch tunings in Guided mode, starting with the strings that need adjustment.
- Customize the meter, theme, tuning tolerance, and A4 calibration.

## Tech stack

Built with Kotlin, Jetpack Compose, Hilt, and Room. Google Oboe handles audio input
with AudioRecord as a fallback. YIN detects pitch and MPM checks uncertain readings.

## Getting started

Open the project in Android Studio with JDK 17. Install Android SDK Platform 37,
NDK `29.0.14206865`, and CMake `3.22.1` through SDK Manager. Sync Gradle, then
run this command from the project root to build a debug APK.

```sh
./gradlew :app:assembleDebug
```

## Privacy

Petik is ad-free and requires no account. It analyzes pitch on your device
and never saves or uploads microphone audio.
