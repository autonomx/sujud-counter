# Sujud Counter

Android app that counts sujud and rakaat during prayer, plus Shia prayer times and the Qibla.

## Features

- **Counter.** Put the phone flat under your chest. The front camera measures how much darker the scene gets when you go down for sujud, adjusting for the camera's exposure. Two sujud make one rakaat. Vibrates on each sujud and each completed rakaat, with an optional maximum.
- **Prayer times (Shia).** Tehran (Institute of Geophysics) or Jafari method. Midnight is halfway between sunset and Fajr. Optional reminders.
- **Qibla.**
  - Compass: corrected for magnetic declination, with warnings for magnetic interference and calibration.
  - Map: a great-circle line to the Kaaba on OpenStreetMap.
  - Sun: today's times when the sun lines up with the Qibla, and sun calibration of the compass.
- English and Farsi.

## Build

Requires JDK 17+ and the Android SDK (platform 37.1).

```sh
./gradlew testDebugUnitTest assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

The unit tests replay recorded prayer sessions (`app/src/test/resources/sessions`). They also cross-check the prayer times against the [adhan](https://github.com/batoulapps/adhan-java) library.
