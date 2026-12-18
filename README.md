# Feierabend – Zeiterfassung & Gleitzeit

Free and open-source time tracking for **a single person** on Android. Clock in, clock out and take breaks, with a flextime balance, a vacation account and public holidays for each German federal state. There are no ads, no tracking and no account. Your data stays on the device or on your own WebDAV server.

The app UI is in German, because it targets German working-time rules (public holidays, Gleitzeit, ArbZG).

> Feierabend is an independent project. Its feature set follows classic "Stempeluhr" (time clock) apps, but it contains no third-party code and is not affiliated with any other vendor. It was previously called OpenStempel.

## Features

| Area | What it does |
| --- | --- |
| Time stamps | Clock in, clock out, break. Each day's entries can be edited afterwards, including entries that cross midnight. Stamping on a full vacation or flex day removes that day off |
| End of day | Shows when you reach today's target ("Feierabend um 16:12"), including the legal break, in the app and the widget |
| Widget | Home-screen widget with **Kommen / Pause / Gehen** buttons, current status, today's time and balance |
| Quick settings tile | Clock in from the status bar. While clocked in, the tile opens the clock-out dialog |
| Reminders | Notifications when a break is due after 6 hours, shortly before the 10-hour limit, and when you are still clocked in at 8 pm. Each can be switched off |
| Legal checks | Warns about less than 11 hours of rest between two working days (ArbZG §5) and about more than 10 hours of work (ArbZG §3) |
| Breaks | The break button works as a stopwatch. When clocking out, a dialog summarizes the day and lets you add a forgotten break from up to three presets (default 15/30/45 min). Breaks can be deducted automatically, either a fixed amount or the legal minimum (ArbZG §4) |
| Absences | Vacation (full or half day), sick leave, **flex day** (full or half), business trip, other paid absence. Date ranges skip weekends and public holidays automatically |
| Public holidays | Computed offline for all 16 federal states. Christmas Eve and New Year's Eve count as half days by default. Optional regional holidays (Assumption Day in Bavaria, Corpus Christi in Saxony/Thuringia, Augsburg Peace Festival) |
| Accounts | Flextime balance with a starting carry-over and optional upper and lower limits, and a vacation account that carries remaining days into the next year |
| Working-time model | One daily target (net, without breaks) for Monday to Friday |
| Month view | Target vs. worked time, flex days, balance, and the vacation account: days taken this month, total for the year, days left. Exports a time sheet as PDF or CSV |
| Backup | Own settings screen. WebDAV (Nextcloud, ownCloud, Synology, Apache/nginx, rclone, …), on demand or automatically daily/weekly, with rotation. Local JSON export and import as well |

## Flex days

A flex day ("Gleittag") credits no working time. The target time of **that particular day** stays in place, so it is deducted from the flextime balance. No break is involved: a flex day deducts exactly the daily target.

- The deduction is shown as its own "Gleittag" line on the today card, in the day view and in the month view.
- A half flex day deducts half of that day's target time.
- On a half holiday (for example Christmas Eve), a flex day deducts only the target time that is left.
- On a public holiday or a day without target time, nothing is deducted. Date ranges skip those days.
- A flex day before the tracking start still counts. Days before the tracking start stay neutral unless something is booked on them.

The absence dialog shows the deduction for each day before you save. `TimeCalculatorTest` covers this.

## Building

You need Android Studio (Ladybug or newer), or JDK 17/21 with Android SDK 35.

```bash
./gradlew assembleDebug          # APK in app/build/outputs/apk/debug/
./gradlew installDebug           # install on a connected device or emulator
./gradlew testDebugUnitTest      # unit tests for the calculation logic
```

> Gradle 8.11 does not run on JDK 25. Use the JDK bundled with Android Studio, or point `JAVA_HOME` to JDK 17 or 21.

### VS Code

Open `.vscode/Feierabend.code-workspace`. VS Code suggests the recommended extensions (Kotlin, Gradle, XML, Android, TOML, EditorConfig). *Terminal → Run Task* has tasks for building, installing and testing. Android Studio is still better for Compose previews and debugging.

## Architecture

```text
app/src/main/java/de/kampi/feierabend/
├── App.kt                 Application class and simple manual DI (Graph)
├── domain/                pure logic, no Android dependencies
│   ├── Holidays.kt        public holidays per federal state (Easter algorithm)
│   ├── TimeCalculator.kt  daily, balance and vacation calculations
│   ├── BreakPlacement.kt  where a break entered when clocking out goes
│   ├── WorkRules.kt       end-of-day forecast, legal limits, flextime limits
│   └── Model.kt           absence types, settings
├── data/                  Room database, DataStore settings, repositories
├── backup/                WebDAV client (OkHttp), JSON backup, WorkManager job
├── notify/                reminder notifications (WorkManager, every 15 minutes)
├── report/                monthly time sheet as PDF and CSV
├── tile/                  quick settings tile
├── widget/                Glance widget with Kommen/Pause/Gehen
└── ui/                    Jetpack Compose screens (today, month, absences, settings, backup, day)
```

- Kotlin, Jetpack Compose, Material 3, Room, DataStore, WorkManager, Glance, OkHttp, kotlinx.serialization
- minSdk 26 (Android 8.0), targetSdk 35

## Privacy and security

- The app contains no analytics or ad SDKs. It uses the *Internet* permission only for WebDAV, and the *notification* permission only for the reminders.
- The WebDAV password is encrypted with AES-256-GCM. The key is generated in the Android Keystore (hardware-backed where available) and cannot be exported. The password is never shown in the UI and is **not** included in backup files. After moving to a new device you have to enter it again. For Nextcloud, use an app password.
- If your server uses a private CA or a self-signed certificate, install the certificate in Android (*Settings → Security → Encryption & credentials → Install a certificate*). The app trusts user-installed CAs.
- Plain `http://` is allowed for home networks. The app shows a warning when you use it.
- Backups made with OpenStempel can still be imported and restored.

## Support

Feierabend is free and stays free. If it is useful to you, you can support its development through [GitHub Sponsors](https://github.com/sponsors/Kampi).

## License

[GNU General Public License v3.0](LICENSE) or later.
