# 🔔 BellTime

**Native, offline-first, ad-free Android app for students — know exactly how long is left in class, instantly.**

BellTime is a school timetable companion built for the "under the desk" glance: a persistent countdown, a home-screen widget, and a clean Material 3 Expressive dashboard that tells you what class is happening, which room you're in, and what's coming next.

> No account. No ads. No analytics. No tracking. No internet connection required.

---

## ✨ Features

### ⌛ Live Class Countdown & Dashboard
- Dynamic **Material 3 Expressive** dashboard with a real-time 1-second countdown
- Current class details: subject, **room number**, and **next class** info
- Remaining classes for the day, all visible at a glance

### 📅 Timetable, Rotations & Quick Shifts
- Weekly schedule builder with an **interactive calendar grid** (marked dates, task drawer)
- **Subject-level reminders**: Homework, Exam, Other
- **Quick Shift** — temporary daily overrides: reorder, add/remove classes, or override durations for a single day
- **Shift Rotation Engine** — automated 2-week / custom shift rotation across the school year with an 8-week preview

### 🎓 Academic & Schedule Management
- Configurable **Winter Break** and **Summer Break** date boundary ranges (from–to dates) integrated into schedule and calendar logic
- **Permanent & Recurring Holidays**: Support for adding, viewing, and removing fixed annual/recurring holidays (e.g. fixed month/day holidays)
- **Automatic Non-School Day Detection**: Displays custom day-off tags ("Holiday", "Absent", "Break") and pending reminders on non-school days
- **Year Rollover Schedule Import**: Seamlessly import new school schedules for the new academic year while strictly preserving user settings, themes, and focus session stats

### 👀 Live Glance Surfaces
- **Persistent notification** (foreground service): status-bar countdown for the current and upcoming class, with off-hours dismissal.
- **Home-screen widget** (Glance): live countdown, upcoming class, translucent **opacity slider**, and off-hours toggle

### 🍅 Focus Timer
- Built-in Pomodoro-style **focus timer** with a dedicated home-screen widget — live progress, session controls, and session history

### 🔊 Sound & DND Automation
- Automatically switch to **Do Not Disturb / Silent / Vibrate** during active school hours
- Restores your previous or preset sound state automatically when school ends

### 🎨 Customization & Themes
- Accent color picker, and Light / Dark / **OLED Black** / System / Time-based themes

### 🤖 AI Timetable Import (Bring-Your-Own)
- Copy a **template prompt**, paste it with your schedule into ChatGPT, Gemini, or Claude
- Paste the response back and BellTime imports it with **strict JSON parsing** — a manual native builder is also included

### 💾 Export / Import
- Export your data to a `.btb` backup file (or JSON) and import it back anytime, fully offline

---

## 🧱 Tech Stack

| Layer | Technology |
|---|---|
| Language | **Kotlin** |
| UI | **Jetpack Compose** with **Material 3 Expressive** |
| Navigation | **Jetpack Navigation 3** (state-driven) |
| Adaptive layout | **Compose Material Adaptive** (multi-pane / responsive) |
| State & concurrency | Kotlin Coroutines, `StateFlow`, ViewModel |
| Persistence | **Room** database, Preferences **DataStore** |
| Widgets | **Glance** (app widgets + Material 3) |
| Services | Foreground Services, WorkManager |
| Serialization | kotlinx.serialization, Moshi |

## 🛠 Requirements

- Android **6.0 (API 23)** or higher
- **JDK 25** and the **Android SDK (compile SDK 37)** — or simply [Android Studio](https://developer.android.com/studio) (recent version)
- Gradle **9.6** (bundled via the wrapper — no manual install needed)

## 🏗 Building from source

```bash
git clone <your-repo-url>
cd BellTime

# Build debug APK
./gradlew assembleDebug

# Run unit tests
./gradlew testDebugUnitTest
```

Windows: use `gradlew.bat` instead of `./gradlew`.

The debug APK is written to `app/build/outputs/apk/debug/`.

---

## 🔒 Privacy

BellTime is **offline-first**: your schedules and settings stay on your device. There is no account, no tracking, and no third-party analytics.

- **Android Auto Backup** is enabled — your local data may be backed up to Google Drive as managed by your Android system settings
- Manual `.btb` exports are created only when you choose to export
- The optional AI import is **bring-your-own** — BellTime never talks to an AI service

See the full **[Privacy Policy](belltime_privacy_policy.md)** for details.

## 📜 License

This project is licensed under the **GNU General Public License v3.0** — see the [LICENSE](LICENSE) file for the full text.

## 📦 Distribution

BellTime is distributed via **Google Play**, **GitHub**, and **F-Droid**.

## 📧 Contact

**VikNikUX** · [viknikux@gmail.com](mailto:viknikux@gmail.com)
