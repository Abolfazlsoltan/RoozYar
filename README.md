# RoozYar | روزیار 🌸

A Persian, RTL-first Android attendance and work-income tracker.

## What it does

- Starts from **Saturday, 14 Azar 1405** (5 December 2026).
- Creates a six-day work week (Saturday through Thursday); Fridays are never listed.
- Shows one week at a time. On first launch, the earliest week with unrecorded past days opens; when those days are resolved, the view advances to the next week.
- Every day starts with the default shift **08:00–13:00 (5 hours)**.
- Edit a day's start/end time, confirm it with the check button, or mark it removed with the red X.
- Removed days are shown with a red strikethrough and count as zero work hours.
- Calculates monthly attended hours and estimated income from the editable hourly wage in toman.
- History is grouped by month, then week, then day. Dates and the live clock follow the phone's local date, time and time zone.
- Saves records and profile settings locally on the Android device. No account or server is required.

## Build

Open the project in Android Studio (JDK 17, Android SDK 35), or run:

```bash
gradle wrapper --gradle-version 8.11.1
./gradlew assembleDebug
```

The APK is created at `app/build/outputs/apk/debug/app-debug.apk`.

## GitHub Actions

Every push to `main` and every manual workflow run builds a debug APK. Download it from the workflow run's **Artifacts** section as `RoozYar-debug-apk`.

## Privacy

All attendance data and the hourly rate are stored in the app's private SharedPreferences on the device. Nothing is uploaded.
