# MotriLog – Vehicle Maintenance & Expense Tracker

CS 526 term project. Native Android app in Java.

## Open and run

1. Open the `MotriLog` folder in Android Studio (File > Open).
2. Wait for Gradle sync, then press Run on an emulator or a phone (Android 8.0 / API 26 or newer).

Build output goes to `%LOCALAPPDATA%\MotriLogBuild` instead of `app\build`, because OneDrive
locks files in the build folder and breaks the build. The APK is at:

`%LOCALAPPDATA%\MotriLogBuild\app\outputs\apk\debug\app-debug.apk`

## Project structure (`app/src/main/java/com/motrilog/app`)

| Package | Contents |
|---|---|
| `model` | `Vehicle`, `MaintenanceRecord`, `Reminder`, `OdometerReading` |
| `data` | `DatabaseHelper` (SQLiteOpenHelper, DB version 2): 4 tables, CRUD and report queries; `DrivingStats` (km per day, estimated odometer) |
| `ui` | 10 Activities + 3 RecyclerView adapters + `widget/GaugeView`, `widget/OdometerView` (custom Canvas views) + `BaseActivity` (toolbar, loading bar, `loadInBackground()`) |
| `reminder` | `ReminderScheduler` (AlarmManager), `ReminderReceiver`, `BootReceiver`, `ReminderCheckService` (JobService), `ReminderLogic`, `NotificationHelper` |
| `util` | `AppExecutors` (background database thread), `CarCatalog` (makes and models), `OdometerInput` (km / thousand km field), `DateUtils`, `Format`, `ServiceTypes` (default life span per service type) |

## Activities

| Activity | Purpose |
|---|---|
| `SplashActivity` | Launcher: animated gauge (ignition sweep → check mark) and rolling odometer, then MainActivity |
| `MainActivity` | Dashboard: month/year cost, vehicle list, next reminder |
| `AddEditVehicleActivity` | Add / edit / delete a vehicle |
| `VehicleDetailsActivity` | Vehicle info, service history, update odometer, find workshops (map) |
| `AddEditRecordActivity` | Add / edit a service, receipt photo (camera), call workshop (dialer) |
| `RemindersActivity` | Reminders list, on/off switch, "Done" moves to next due date |
| `AddEditReminderActivity` | Date and/or mileage reminder with repeat interval |
| `ReportsActivity` | Monthly costs per vehicle and year, share report |
| `SettingsActivity` | Language (Arabic / English), monthly odometer reminder day, show tutorial |
| `OnboardingActivity` | First-launch tutorial (4 pages), asks for the notification permission |

## Implicit Intents

- Camera: `MediaStore.ACTION_IMAGE_CAPTURE` (via `ActivityResultContracts.TakePicture`) + `FileProvider`
- Dialer: `Intent.ACTION_DIAL` with `tel:`
- Map: `Intent.ACTION_VIEW` with `geo:0,0?q=...`
- Share: `Intent.ACTION_SEND` (`text/plain`) with a chooser
- View receipt: `Intent.ACTION_VIEW` on the photo

## How reminders work

- A reminder is due on a date, at an odometer value, or both (the earlier one wins).
- For mileage, the due date is estimated from the km per day: from the odometer readings once they
  cover 14+ days, before that from the user's "km per month" estimate (vehicle form) / 30.
- The odometer today is estimated (last reading + km per day x days since), so "km left" goes down daily.
- `ReminderScheduler` sets one AlarmManager alarm per active reminder at 9:00: 7 days early for
  inspection, registration and insurance; for services when about 500 km are left (or 3 days before the date).
- `ReminderReceiver` shows the notification; `BootReceiver` reschedules after a restart.
- `ReminderCheckService` runs daily to update the estimates and send the monthly
  "update your odometer" notification.
- Logging a service with "Remind me about the next service" ticked moves that service's
  reminder forward, or creates one from the default life span in `ServiceTypes`.

## Threads and progress bars

- All database work runs on one background thread (`AppExecutors`); results go back to the UI thread.
- Every screen shows a progress bar under the toolbar while it loads (`BaseActivity.loadInBackground()`).
- The launch animation reads the odometer to show from SQLite on the database thread while the gauge animates.
- Reminder and vehicle cards show a progress bar of how much of the service interval is used.

## Car make logos

Vehicle cards show the make's initials. To show a real logo, add a licensed image named
`make_<make>` to `app/src/main/res/drawable/` (for example `make_toyota.png`, `make_land_rover.png`);
`CarCatalog.logoRes()` picks it up automatically. Car logos are trademarks: use files you have the right to use.

## Quick test of a notification

Add a reminder for **Insurance renewal** with today's date: the notification appears within
seconds (documents are notified 7 days before the due date).
