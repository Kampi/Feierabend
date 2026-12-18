# Feierabend – Zeiterfassung & Gleitzeit

[![Android](https://github.com/Kampi/Feierabend/actions/workflows/app-android.yaml/badge.svg)](https://github.com/Kampi/Feierabend/actions/workflows/app-android.yaml)
[![Release](https://img.shields.io/github/v/release/Kampi/Feierabend?sort=semver)](https://github.com/Kampi/Feierabend/releases/latest)
[![F-Droid](https://img.shields.io/f-droid/v/de.kampi.feierabend)](https://f-droid.org/packages/de.kampi.feierabend/)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)

Free and open-source time tracking for **a single person** on Android. Clock in, clock out and take breaks, with a flextime balance, a vacation account and public holidays for each German federal state. There are no ads, no tracking and no account. Your data stays on the device or on your own WebDAV server.

The app is available in German and English. It follows German working-time rules (public holidays, Gleitzeit, ArbZG).

> Feierabend is an independent project. Its feature set follows classic "Stempeluhr" (time clock) apps, but it contains no third-party code and is not affiliated with any other vendor.

## Install

[<img src="https://f-droid.org/badge/get-it-on.png" alt="Get it on F-Droid" height="80">](https://f-droid.org/packages/de.kampi.feierabend/)
[<img src="https://raw.githubusercontent.com/Kunzisoft/Github-badge/main/get-it-on-github.png" alt="Get it on GitHub" height="80">](https://github.com/Kampi/Feierabend/releases/latest)

Android 8.0 or newer. The APK on GitHub and the F-Droid build are signed with different keys, so switching between them needs a reinstall (export a backup first).

## Screenshots

<p>
<img src="docs/screenshots/en/1_today.png" alt="Today" width="160">
<img src="docs/screenshots/en/2_clock_out.png" alt="Clock out" width="160">
<img src="docs/screenshots/en/3_month.png" alt="Month" width="160">
<img src="docs/screenshots/en/4_absences.png" alt="Absences" width="160">
<img src="docs/screenshots/en/5_settings.png" alt="Settings" width="160">
<img src="docs/screenshots/en/6_flextime.png" alt="Flextime balance" width="160">
<img src="docs/screenshots/en/7_calendar.png" alt="Calendar" width="160">
</p>

The screenshots show demo data. German versions are in [docs/screenshots/de](docs/screenshots/de).

## Features

| Area | What it does |
| --- | --- |
| Time stamps | Clock in, clock out, break. Each day's entries can be edited afterwards, including entries that cross midnight. Stamping on a full vacation or flex day removes that day off |
| End of day | Shows when you reach today's target ("Feierabend um 16:12"), including the legal break, in the app and the widget |
| Widget | Home-screen widget with **Kommen / Pause / Gehen** buttons, current status, today's time and balance. The time keeps running every minute while you are clocked in |
| Quick settings tile | Clock in from the status bar. While clocked in, the tile opens the clock-out dialog |
| Reminders | Notifications when a break is due after 6 hours, shortly before the 10-hour limit, and when you are still clocked in at 8 pm. Optional (off by default): "Feierabend!" as soon as today's target is reached, and a warning when the flextime balance hits its upper limit. Each can be switched off |
| Legal checks | Warns about less than 11 hours of rest between two working days (ArbZG §5) and about more than 10 hours of work (ArbZG §3) |
| Breaks | The break button works as a stopwatch. When clocking out, a dialog summarizes the day and lets you add a forgotten break from up to three presets (default 15/30/45 min). Breaks can be deducted automatically, either a fixed amount or the legal minimum (ArbZG §4) |
| Absences | Vacation (full or half day), sick leave, **flex day** (full or half), business trip, other paid absence. Date ranges skip weekends and public holidays automatically |
| Public holidays | Computed offline for all 16 federal states. Christmas Eve and New Year's Eve count as half days by default. Optional regional holidays (Assumption Day in Bavaria, Corpus Christi in Saxony/Thuringia, Augsburg Peace Festival) |
| Accounts | Flextime balance with a starting carry-over and optional upper and lower limits. Hours above the upper limit can be cut off at the end of each month, as many employers do. Vacation account that carries remaining days into the next year |
| Employers | List of your employers with their first day. At a new employer the balance and vacation start over, with pro-rata vacation in the first year. The employer is shown in the month view and the monthly report |
| Working-time model | One daily target (net, without breaks) for Monday to Friday, or a separate target for each weekday for part time |
| Month view | Target vs. worked time, flex days, balance, and the vacation account: days taken this month, total for the year, days left. Exports a time sheet as PDF or CSV |
| Office / home office | Mark each worked day as office or home office, with fixed home-office weekdays as default. Counts the days per year and exports them as CSV for the tax return. Can be switched off |
| Calendar | Vacation, flex days and sick days (you choose which) go into a CalDAV calendar such as Nextcloud or Synology, one all-day entry per period. The server address is enough: the app finds the calendars of your account and lets you pick one. An optional name in front of each entry ("Max: Vacation") helps in shared calendars. One way only: every change in the app is synced automatically, and the app only touches entries it wrote itself |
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

You need Android Studio (Meerkat or newer), or JDK 17/21 with Android SDK 36.

```bash
./gradlew assembleDebug          # APK in app/build/outputs/apk/debug/
./gradlew installDebug           # install on a connected device or emulator
./gradlew testDebugUnitTest      # unit tests for the calculation logic
```

> Gradle 8.11 does not run on JDK 25. Use the JDK bundled with Android Studio, or point `JAVA_HOME` to JDK 17 or 21.

### Releasing

Releases are automated by [.github/workflows/app-release.yaml](.github/workflows/app-release.yaml):

1. Develop on a branch named after the next version, e.g. `1.1.0_Dev`, and note changes under `## [Unreleased]` in [CHANGELOG.md](CHANGELOG.md) (`**Added:**`, `**Changed:**`, `**Fixed:**`, `**Removed:**`).
2. Merge the branch into `main` with a pull request (or start the workflow by hand with a version: *Actions → App / Release → Run workflow*). The workflow then
   - moves the changelog entries into a `[1.1.0]` section,
   - sets `versionName = "1.1.0"` and `versionCode = 10100` in `app/build.gradle.kts`,
   - writes the store release notes to `fastlane/metadata/android/*/changelogs/10100.txt`,
   - builds and signs the APK and App Bundle, tags `1.1.0` and creates a GitHub release with the APK,
   - uploads the App Bundle to the internal track of Google Play (only when `PLAY_SERVICE_ACCOUNT_JSON` is set).
3. F-Droid picks up the new tag by itself and builds the app from source. Store texts, icon, feature graphic and screenshots live in [fastlane/metadata/android](fastlane/metadata/android).

To get the app into F-Droid the first time, copy [fdroid/de.kampi.feierabend.yml](fdroid/de.kampi.feierabend.yml) to `metadata/` in a fork of [fdroiddata](https://gitlab.com/fdroid/fdroiddata) and open a merge request. After that, `UpdateCheckMode: Tags` makes F-Droid build every new version tag without further steps.

Repository secrets: `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD` and optionally `PLAY_SERVICE_ACCOUNT_JSON`.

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
├── calendar/              one-way CalDAV sync of absences (iCalendar entries, WorkManager job)
├── notify/                reminder notifications (WorkManager: every 15 minutes, plus a job at the exact time the target or limit is reached)
├── report/                monthly time sheet as PDF and CSV, work places as CSV
├── tile/                  quick settings tile
├── widget/                Glance widget with Kommen/Pause/Gehen
└── ui/                    Jetpack Compose screens (today, month, absences, settings, backup, day)
    ├── Previews.kt        Compose previews of all screens in German and English
    └── PreviewData.kt     made-up data for the previews
```

There are no XML layouts: every screen is a composable. Each screen is split into `XxxScreen(vm)`, which reads the view model, and a stateless `XxxContent(state, actions)`. The previews use the stateless part with demo data. Open [Previews.kt](app/src/main/java/de/kampi/feierabend/ui/Previews.kt) or [WidgetPreview.kt](app/src/main/java/de/kampi/feierabend/widget/WidgetPreview.kt) in Android Studio (split or design view) to see the screens and the widget without an emulator.

- Kotlin, Jetpack Compose, Material 3, Room, DataStore, WorkManager, Glance, OkHttp, kotlinx.serialization
- minSdk 26 (Android 8.0), targetSdk 36

## Privacy and security

- The app contains no analytics or ad SDKs. It uses the *Internet* permission only for WebDAV and CalDAV, and the *notification* permission only for the reminders.
- The WebDAV and CalDAV passwords are encrypted with AES-256-GCM. The key is generated in the Android Keystore (hardware-backed where available) and cannot be exported. A stored password is never loaded back into the UI (the eye button only reveals what you are typing) and is **not** included in backup files. After moving to a new device you have to enter them again. For Nextcloud, use an app password.
- If your server uses a private CA or a self-signed certificate, install the certificate in Android (*Settings → Security → Encryption & credentials → Install a certificate*). The app trusts user-installed CAs.
- Plain `http://` is allowed for home networks. The app shows a warning when you use it.

## Support

Feierabend is free and stays free. If it is useful to you, you can support its development through [GitHub Sponsors](https://github.com/sponsors/Kampi).

## License

[GNU General Public License v3.0](LICENSE) or later.
