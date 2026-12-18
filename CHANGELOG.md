# CHANGELOG

## [Unreleased]

## [0.2.0] - 2026-12-18

**Added:**

- Calendar sync: vacation, flex days and sick days go into a CalDAV calendar (e.g. Nextcloud), one entry per period, updated automatically
- English translation; the app follows the phone's language
- Employers with their first day: at a new employer the flextime balance and vacation start over, with pro-rata vacation in the first year
- Option to cut off flextime above the upper limit at the end of each month
- Separate target time for each weekday (part time)
- Widget time keeps running every minute while clocked in
- Screenshots and feature graphic for F-Droid, F-Droid build recipe
- Compose previews of all screens and the widget, with demo data
- Calendar search: the server address is enough, the app lists the calendars of the account to pick from (e.g. Synology)
- Optional name in front of calendar entries ("Max: Vacation") for shared calendars
- Optional "Feierabend!" notification when today's target is reached (off by default)
- Optional notification when the flextime balance reaches its upper limit (off by default)
- Office or home office per worked day, with home-office weekdays as default, a yearly count and a CSV export for the tax return
- Month report shows the work place per day and the number of office and home-office days
- Show/hide button on all password fields

**Changed:**

- Vacation on Christmas Eve and New Year's Eve always covers the remaining half day
- Clearer wording for reminders

## [0.1.3] - 2026-12-18

**Changed:**

- Widget: smaller buttons, Kommen green and Gehen red, unavailable buttons grey
- Widget: shorter texts so both lines fit next to the buttons

## [0.1.2] - 2026-12-18

**Fixed:**

- Widget buttons: the widget now follows the data and updates right after a click

## [0.1.1] - 2026-12-18

**Changed:**

- Compact widget: one row with round icon buttons, fits a single row of the home screen
- Bottom navigation labels stay on one line with a larger display size
- Release workflow can also be started by hand with a version

## [0.1.0] - 2026-12-18

**Added:**

- Clock in, break and clock out with a home screen widget and a quick settings tile
- Clock-out dialog with a day summary and break presets (15/30/45 min, configurable)
- "Feierabend um" forecast, including the legal minimum break
- Flextime account with optional upper and lower limits
- Vacation, flex days, sick days and public holidays for all German states
- Christmas Eve and New Year's Eve as half days (default on)
- Reminders for breaks, the 10-hour limit and forgotten clock-outs
- Rest-time check (11 hours between two working days)
- Monthly report as PDF or CSV
- Backup via WebDAV and as a local file
- Release workflow for GitHub, Google Play and F-Droid
- New app icon: briefcase with clock ("work_history" from Material Icons)
- "Über Feierabend" screen with version, license text, used libraries and links to the repository

**Changed:**

- Target Android 16 (API 36), required by Google Play for new apps

[0.1.0]: https://github.com/Kampi/Feierabend/releases/tag/0.1.0
[0.1.1]: https://github.com/Kampi/Feierabend/compare/0.1.0...0.1.1
[0.1.2]: https://github.com/Kampi/Feierabend/compare/0.1.1...0.1.2
[0.1.3]: https://github.com/Kampi/Feierabend/compare/0.1.2...0.1.3

[Unreleased]: https://github.com/Kampi/Feierabend/compare/0.2.0...HEAD
[0.2.0]: https://github.com/Kampi/Feierabend/releases/tag/0.2.0
