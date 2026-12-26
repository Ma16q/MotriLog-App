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
| `model` | `Vehicle`, `MaintenanceRecord`, `FuelEntry`, `Reminder`, `OdometerReading` |
| `data` | `DatabaseHelper` (SQLiteOpenHelper, DB version 5): 5 tables, CRUD and report queries; `DrivingStats` (km per day, estimated odometer); `FuelStats` (km per litre); `Backup` (save and restore one file) |
| `report` | `CarHistory` (what the buyer of a car is told, without estimates), `ReceiptPhoto` (a receipt photo upright and small enough for a page), `SaleReport` (draws the A4 pages of the buyer report on a Canvas, into a `PdfDocument`) |
| `ui` | 13 Activities + 4 RecyclerView adapters + `widget/GaugeView`, `widget/OdometerView` (custom Canvas views) + `BaseActivity` (toolbar, loading bar, `loadInBackground()`) |
| `reminder` | `ReminderScheduler` (AlarmManager), `ReminderReceiver`, `BootReceiver`, `ReminderCheckService` (JobService), `ReminderLogic`, `NotificationHelper` |
| `util` | `AppExecutors` (background database thread), `CarCatalog` (makes and models), `OdometerInput` (km / thousand km field), `DateUtils`, `Format`, `ServiceTypes` (default life span per service type) |

## Activities

| Activity | Purpose |
|---|---|
| `SplashActivity` | Launcher: animated gauge (ignition sweep → check mark) and rolling odometer, then MainActivity |
| `MainActivity` | Dashboard: month/year cost, vehicle list, next reminder |
| `AddEditVehicleActivity` | Add / edit / delete a vehicle |
| `VehicleDetailsActivity` | Vehicle info, service history, update odometer, fuel log, buyer report, find workshops (map) |
| `AddEditRecordActivity` | Add / edit a service, receipt photo (camera), call workshop (dialer) |
| `FuelLogActivity` | Fill-ups of a vehicle, km per litre, fuel cost |
| `AddEditFuelActivity` | Add / edit / delete a fill-up |
| `RemindersActivity` | Reminders list, on/off switch, "Done" moves to next due date |
| `AddEditReminderActivity` | Date and/or mileage reminder with repeat interval |
| `SaleReportActivity` | Buyer report: switches for what the buyer sees (receipts, workshops, notes, costs, plate), a preview of the real PDF pages (`PdfRenderer`), share or save the PDF |
| `ReportsActivity` | Monthly costs (services and fuel) and fuel consumption per vehicle and year, share report |
| `SettingsActivity` | Language (Arabic / English), monthly odometer reminder day, backup file, show tutorial |
| `OnboardingActivity` | First-launch tutorial (4 pages), asks for the notification permission |

## Implicit Intents

- Camera: `MediaStore.ACTION_IMAGE_CAPTURE` (via `ActivityResultContracts.TakePicture`) + `FileProvider`
- Dialer: `Intent.ACTION_DIAL` with `tel:`
- Map: `Intent.ACTION_VIEW` with `geo:0,0?q=...`
- Share: `Intent.ACTION_SEND` (`text/plain`) with a chooser
- Share the buyer report: `Intent.ACTION_SEND` (`application/pdf`) with a `FileProvider` URI from the cache folder
- Save the buyer report: `Intent.ACTION_CREATE_DOCUMENT` (via `ActivityResultContracts.CreateDocument`)
- View receipt: `Intent.ACTION_VIEW` on the photo
- Backup file: `Intent.ACTION_CREATE_DOCUMENT` and `Intent.ACTION_OPEN_DOCUMENT` (via
  `ActivityResultContracts.CreateDocument` and `OpenDocument`), so no storage permission is needed

## How reminders work

- A reminder is due on a date, at an odometer value, or both (the earlier one wins).
- For mileage, the due date is estimated from the km per day: from the odometer readings once they
  cover 14+ days, before that from the user's "km per month" estimate (vehicle form) / 30.
- The odometer today is estimated (last reading + km per day x days since), so "km left" goes down daily.
- `ReminderScheduler` sets one AlarmManager alarm per active reminder at 9:00: 7 days early for
  inspection, registration and insurance; for services when about 500 km are left (or 3 days before the date).
- `ReminderReceiver` shows the notification and marks it as sent only if it was shown; if notifications
  are off, the reminder is shown once they are allowed and the app opens. `BootReceiver` reschedules after a restart.
- `ReminderCheckService` runs daily to update the estimates and send the monthly
  "update your odometer" notification.
- Logging a service with "Remind me about the next service" ticked moves that service's
  reminder forward, or creates one from the default life span in `ServiceTypes`.

## How fuel consumption is measured

- A fill-up is 91 or 95. A car's first fill-up asks for it; after that the form starts with the fuel of the
  car's last fill-up, and it can be changed.
- The pump shows the amount paid first, so the litres are estimated from it: the price per litre of the newest
  fill-up of that fuel, or 2.18 SAR (91) and 2.33 SAR (95) before there is one (`FuelTypes`). Litres typed by
  the user are kept as they are.

- From one full tank to the next: the km between them divided by all the litres added since the first one.
- A partial fill-up shows no km per litre of its own; its litres count in the tank that the next full fill-up ends.
- The average is all km divided by all litres, so a long tank counts more than a short one. It appears after two full tanks.
- A fill-up's odometer also updates the vehicle, so reminders by mileage get more exact.

## Backup file

- Settings > Backup saves `MotriLog-<date>.zip` where the user chooses: `backup.json` (all tables and the
  monthly reminder day) and the receipt photos.
- Restoring reads and checks the whole file, shows what it contains, and replaces the current data only after
  the user confirms. The rows are written in one transaction: if anything fails, the current data stays.
- A backup from an older version of the app can be restored; one from a newer version is refused with a message.

## Buyer report (PDF)

- On a car's page, *Buyer report* makes a PDF of the car's history to send to someone who wants to buy it.
- Page 1: the car, the last real odometer reading and its day (never the app's estimate), km per month and
  km per litre when they are known, the number of services and how many were written within a week of the
  service, a chart of the odometer, and the last service of each kind with the next one due. Then the full
  service log, and the receipt photos with the same numbers as in the log.
- The seller chooses what the buyer sees; costs and the plate number are hidden at first. The choices stay
  when the screen turns.
- An odometer reading lower than an earlier one cannot be right. The report leaves it out, and the screen
  shows it to the seller before sharing.
- Each page says that the owner entered this history and that it does not replace an inspection. The day a
  service was written comes from the phone's clock, so the report never calls anything verified.
- The pages are drawn in the app's language and direction, always in the light colours. In a test with ten
  phone-size receipt photos the file was 3.2 MB.

## Threads and progress bars

- List loads and form saves use a single background thread through `AppExecutors`. Some form lookups, such as loading an existing vehicle or checking for a matching reminder, run on the UI thread.
- Screens using `BaseActivity.loadInBackground()` show a progress bar under the toolbar and receive results on the UI thread.
- The buyer report is made on the database thread too, and the preview draws each page when it scrolls into view.
- The launch animation reads the odometer to show from SQLite on the database thread while the gauge animates.
- Reminder and vehicle cards show a progress bar of how much of the service interval is used.

## Car make logos

`LogoLoader` downloads a make's logo once from the public
[car-logos-dataset](https://github.com/filippofilip95/car-logos-dataset) (6–45 KB each) on a network
thread and caches it in the app's cache folder, so it shows offline afterwards and the APK stays small.
Without internet the card shows the make's initials. A bundled `res/drawable/make_<make>.png`, if added,
is used instead. Logos are their makers' trademarks, used only to identify the make.

## Building from the command line while Android Studio is open

Both use `%LOCALAPPDATA%\MotriLogBuild` by default and can lock each other's files. Point the
command-line build elsewhere: `MOTRILOG_BUILD_DIR=C:/Users/<you>/AppData/Local/MotriLogBuildCli ./gradlew assembleDebug`.

## Tests

`./gradlew test`, or right-click `app/src/test/java` in Android Studio > Run.

They run on the computer with [Robolectric](https://robolectric.org), without a phone, and the first run
downloads about 500 MB. They cover the fuel calculations, the reminder and driving-rate calculations, updating the database from versions 1 to 4, the litres estimated from the cost,
saving and restoring a backup (also from damaged files), the pages of the buyer report (drawn on bitmaps,
because Robolectric has no `PdfDocument`), and opening every screen in English and Arabic on
Android 8 and Android 15.

## Quick test of a notification

Add a reminder for **Insurance renewal** with today's date: the notification appears within
seconds (documents are notified 7 days before the due date).
