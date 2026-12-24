<h1 align="center">Sujud Counter</h1>

<p align="center">
  <b>Keep count of your rakaat without thinking about it.</b><br>
  Lay your phone on the prayer mat and pray: it counts every sujud and rakaat for you.<br>
  It also has Shia prayer times, the Qibla and a calendar of Shia occasions with reminders.
</p>

<p align="center">
  <a href="https://github.com/autonomx/sujud-counter/releases/latest"><img alt="Download the APK" src="https://img.shields.io/github/v/release/autonomx/sujud-counter?label=Download%20APK&style=for-the-badge&color=00A383"></a>
  <img alt="Android 13 and later" src="https://img.shields.io/badge/Android-13%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white">
  <img alt="English and Farsi" src="https://img.shields.io/badge/English%20%7C%20%D9%81%D8%A7%D8%B1%D8%B3%DB%8C-555?style=for-the-badge">
</p>

<p align="center">
  <img src="docs/screenshots/counter.png" width="200" alt="The counter during prayer">
  <img src="docs/screenshots/prayer-times.png" width="200" alt="Shia prayer times">
  <img src="docs/screenshots/calendar.png" width="200" alt="Calendar of Shia occasions">
  <img src="docs/screenshots/occasions.png" width="200" alt="The month's occasions with reminder bells">
</p>

---

## 📲 Download

1. On your Android phone, open the **[latest release](https://github.com/autonomx/sujud-counter/releases/latest)** and tap **SujudCounter-…apk**.
2. Open the downloaded file. If Android asks, allow your browser or Files app to install apps.
3. Tap **Install**, then open **Sujud Counter**.

It needs Android 13 or later. Future versions install over the old one and keep your settings.

---

## ✨ What it does

### 🧎 Counts sujud and rakaat for you

<img src="docs/screenshots/start.png" width="200" align="right" alt="Where to place the phone">

Place your phone flat on the prayer mat, screen up, where your chest will be in sujud. Press **Start** and pray as usual.

- **No buttons to press while you pray.** The front camera notices the light dropping when you go down into sujud and coming back when you rise. Two sujud make one rakaat.
- **Feel it, don't look.** The phone vibrates once for each sujud and twice when a rakaat is complete.
- **Your way:** show completed rakaat or the one you are in, stop at a maximum (for example 4), set the text size and brightness, and pause, step back or reset at any time.
- **Private:** only the brightness of the camera image is used. The image is never saved or sent anywhere.

<br clear="right">

### 🕌 Shia prayer times

- Fajr, sunrise, Dhuhr, Asr, sunset, Maghrib, Isha and Islamic midnight, calculated for where you are.
- Tehran (Institute of Geophysics) or Jafari method. Midnight is halfway between sunset and the next Fajr.
- A countdown to the next prayer, and an optional reminder for each prayer.

### 📅 A calendar of Shia occasions

<img src="docs/screenshots/calendar-fa.png" width="200" align="right" alt="The calendar in Farsi, in Solar Hijri months">

- A full month view in **Gregorian, Hijri or Solar Hijri** months, with the other calendar's date on every day.
- **About 50 occasions across the year:** the births and martyrdoms of the Ahl al-Bayt, Tasu'a and Ashura, Arba'een, the Nights of Qadr, Eid al-Fitr, al-Adha and al-Ghadir, Mab'ath and more.
- **Colour-coded:** green for celebrations, purple for mourning, amber for other occasions. Days that are public holidays in Iran are shown in red.
- **Your moon sighting:** move the Hijri dates a day or two earlier or later so they match the moon sighting you follow.

<br clear="right">

### 🔔 Never miss an occasion

- Tap the bell next to any occasion, or choose **Major** or **All** at once.
- Get the reminder **on the day**, **the evening before**, or both, at times you choose.
- Tap the notification to open the calendar on that day.

### 🧭 The Qibla, three ways

<p>
  <img src="docs/screenshots/qibla-compass.png" width="200" alt="Qibla compass">
  <img src="docs/screenshots/qibla-map.png" width="200" alt="Qibla line on the map">
  <img src="docs/screenshots/qibla-sun.png" width="200" alt="Qibla by the sun">
</p>

- **Compass:** corrected for magnetic declination. It warns you when metal or electronics nearby are throwing it off.
- **Map:** a line from where you stand to the Kaaba, over OpenStreetMap, so you can see which wall or corner it crosses.
- **Sun:** the times today when the sun lines up with the Qibla. Stand with the sun behind you and you're facing the Qibla, with no compass needed. You can also use the sun to calibrate the compass where you pray.

### 🌐 English and فارسی

The whole app is in English and Farsi. Farsi is right to left, uses Persian digits and opens the calendar in Solar Hijri months.

---

## 🔒 Privacy

- No account, no ads, no analytics, no tracking.
- The camera is used only to measure brightness. No picture is ever stored or sent.
- Your location stays on your phone. It's used for prayer times and the Qibla.
- The only thing the app downloads is OpenStreetMap map tiles, for the area you view on the Qibla map.

| Permission | Why |
|---|---|
| Camera | Counting sujud |
| Location | Prayer times and the Qibla |
| Notifications | Prayer and occasion reminders |
| Alarms & reminders (optional) | Reminders exactly on time; without it they can arrive up to 10 minutes late |

---

## 📏 Accuracy notes

- **Prayer times** are cross-checked in the tests against the [adhan](https://github.com/batoulapps/adhan-java) library.
- **Hijri dates** follow the Umm al-Qura calendar. Local moon sighting can differ by a day, which is what the adjustment is for.
- **Occasion dates** follow Iran's official calendar where narrations differ.
- **Compasses** in phones are easily disturbed indoors. If the compass warns about interference, use the map or the sun instead.

---

## 🛠️ Build from source

Requires JDK 17+ and the Android SDK (platform 37.1).

```sh
./gradlew testDebugUnitTest assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

The unit tests replay recorded prayer sessions (`app/src/test/resources/sessions`), check the prayer times against adhan, and cover the calendar maths and reminder scheduling.

Release builds (`./gradlew assembleRelease`) are shrunk with R8. They are signed from a properties file outside the repo (`~/.sujud-counter/signing.properties`, or `-PsujudSigning=<path>`), with `storeFile`, `storePassword`, `keyAlias` and `keyPassword`. Without that file the release APK is left unsigned.
