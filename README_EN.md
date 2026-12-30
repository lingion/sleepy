<p align="center">
  <img src="docs/logo.png" width="120">
</p>

<h1 align="center">Sleepy · Lightweight Timetable</h1>

<p align="center">
  Sleepy is a free, ad-free, open-source university timetable app with native Android and iOS versions.<br>
  You can view and edit timetables offline. School import connects to your school's system, and optional backup connects to a WebDAV server you choose. This repository contains the Android app, built with Kotlin + Jetpack Compose.
</p>

<p align="center">
  <a href="https://github.com/lingion/sleepy/releases"><img src="https://img.shields.io/github/v/release/lingion/sleepy?style=flat-square&label=version" alt="Latest Release"></a>
  <img src="https://img.shields.io/github/stars/lingion/sleepy?style=flat-square&logo=github" alt="Stars">
  <img src="https://img.shields.io/github/downloads/lingion/sleepy/total?style=flat-square" alt="Downloads">
  <img src="https://img.shields.io/badge/platform-Android-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android">
  <a href="https://apps.apple.com/cn/app/sleepy-%E8%AF%BE%E7%A8%8B%E8%A1%A8/id6827001840"><img src="https://img.shields.io/badge/platform-iOS-000000?style=flat-square&logo=apple&logoColor=white" alt="iOS"></a>
  <img src="https://img.shields.io/badge/lang-Kotlin-7F52FF?style=flat-square&logo=kotlin&logoColor=white" alt="Kotlin">
  <img src="https://img.shields.io/badge/UI-Jetpack%20Compose-4285F4?style=flat-square" alt="Compose">
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-GPL--3.0-blue?style=flat-square" alt="License"></a>
  <img src="https://img.shields.io/badge/minSDK-26_(Android_8.0)-green?style=flat-square" alt="Min SDK">
  <img src="https://img.shields.io/badge/QQ%20group-1063407652-12B7F5?style=flat-square&logo=tencentqq&logoColor=white" alt="QQ group">
</p>

<p align="center">
  <a href="README.md">中文</a> · <a href="https://sleepy.is-my.app">Website</a> · <a href="https://github.com/lingion/sleepy/wiki">Wiki</a> · <a href="https://github.com/lingion/sleepy/releases/latest#assets">Download</a> · <a href="docs/adapt-kit/README.md">Add your university</a> · <a href="https://sleepy.is-my.app/preview">Try Online</a> · <a href="sponsor.md">Sponsor</a>
</p>

---

## Screenshots

<p align="center">
  <img src="docs/screenshots/00-overview.png" alt="Overview of timetable views, home-screen widgets and main features">
</p>

<p align="center">
  Android 8.0+ · Release <code>com.lingion.sleepy</code> · Screenshots were taken with the debug build <code>com.lingion.sleepy.debug</code> on Pixel 6 and Pixel Tablet emulators, using demo data
</p>

---

## Features

- **Three views**: week view, grid view and the Today page. Swipe to change weeks. Tablets in landscape show two panes.
- **Connect to School**: sign in to your school's portal inside the app. The catalogue has 357 entries with import configured. You can also try a portal URL directly.
- **Many import formats**: WakeUp share codes and files, ICS, CSV, HTML and plain text. You preview everything before it is saved.
- **AI timetable conversion**: copy the prompt, give it to an AI of your choice with a photo or file of your timetable, and paste the reply.
- **Home-screen widgets**: 5 types with 15 variants. They refresh when classes start and end, and each one can show a different timetable.
- **Reminders**: daily summaries, before-class reminders, automatic Do Not Disturb, and Android 16 Live Updates.
- **Conflicts and undo**: courses at the same time all stay visible, and you can undo mistakes step by step.
- **Appearance**: light and dark modes, preset and custom themes, and two interface styles, Material Design and Liquid Glass.
- **Your data stays with you**: timetables are stored on the device. You can back up everything or upload a backup to your own WebDAV server.

**Contents**: [Download](#download) · [Overview](#overview) · [Timetable views](#three-views) · [Import](#academic-system-import) · [Course editing](#course-editing) · [Conflicts and undo](#course-conflicts-and-undo) · [Widgets](#home-screen-widgets-5-types-15-variants) · [Reminders](#notifications-and-reminders) · [Holidays](#holidays-and-makeup-classes) · [Timetables and bell schedules](#timetables-and-bell-schedules) · [Appearance](#themes-and-appearance) · [Export](#export-and-system-calendar) · [Backup](#backup-and-migration) · [Developer guide](#developer-guide)

## Download

| Platform | Channel |
|---|---|
| Android | [Website download page](https://sleepy.is-my.app/en/download/) (project mirror or GitHub) · [GitHub Releases](https://github.com/lingion/sleepy/releases/latest#assets) (with checksum files) |
| iOS | [App Store, mainland China](https://apps.apple.com/cn/app/sleepy-%E8%AF%BE%E7%A8%8B%E8%A1%A8/id6827001840) · [App Store, other regions](https://apps.apple.com/app/id6827001840) |

The iOS app is a [separate native project](https://github.com/lingion/sleepy-ios). Its features may differ from the Android app.

## Overview

| Item | Value |
|---|---|
| Package | `com.lingion.sleepy` |
| Min SDK | `26` (Android 8.0) |
| Target SDK | `37` |
| ABIs | arm64-v8a / armeabi-v7a / x86_64 |
| Languages | 简体中文 · 繁体中文 · English · 日本語 · Español |

**When the app uses the network**: school import visits your school's site. For Tsinghua University, it also reads the academic calendar from `schedule-data.netlify.app`. WakeUp share-code import calls the WakeUp service, and holiday refresh and update checks go online. WebDAV backup connects only to the server you enter. The app checks for updates on startup by default. You can turn this off under About on the Me tab. A new version is downloaded only after you confirm. The project includes no third-party analytics SDK such as Firebase, Crashlytics, Sentry or Bugsnag.

**When the app asks for permissions**: viewing and editing timetables needs no optional permission. Tapping Locate to find schools in your city requests foreground location. Coordinates are not saved or sent to third parties. Adding courses to the system calendar requests calendar read and write access. Enabling reminders requests notification permission, and the Reminders page guides you to allow exact alarms and ignore battery optimization when needed. Class-time Do Not Disturb needs Do Not Disturb access. Installing an update downloaded in the app needs permission to install unknown apps.

---

## Three views

<table>
  <tr>
    <td align="center" valign="top"><img src="docs/screenshots/01-schedule-week.png" width="250" alt="Week view"><br><sub>Week view: courses listed by day</sub></td>
    <td align="center" valign="top"><img src="docs/screenshots/02-schedule-grid.png" width="250" alt="Grid view"><br><sub>Grid view: laid out by period</sub></td>
    <td align="center" valign="top"><img src="docs/screenshots/03-today.png" width="250" alt="Today page"><br><sub>Today: the day's classes</sub></td>
  </tr>
</table>

- Courses are filtered by week range, odd or even weeks and specific weeks. Swipe left or right to change weeks.
- Tap a course card for details. Tap an empty grid slot to add a course on that day and period.
- The Today page tells apart a day with no classes, a term that has not started and a term that has ended.

On tablets and other wide screens in landscape, the timetable stays on the left while Today, Manage and Me open on the right. Portrait uses a single pane.

<p align="left">
  <img src="docs/screenshots/33-tablet.png" width="800" alt="Two-pane layout on a tablet in landscape">
</p>

## Academic system import

Open the Manage tab and tap Add Timetable. Every import waits for your confirmation and never overwrites an existing timetable.

<table>
  <tr>
    <td align="center" valign="top"><img src="docs/screenshots/20-add-table.png" width="250" alt="Ways to add a timetable"><br><sub>Choose how to import</sub></td>
    <td align="center" valign="top"><img src="docs/screenshots/25-schools.png" width="250" alt="School selection page"><br><sub>Pick a school or enter a portal URL</sub></td>
    <td align="center" valign="top"><img src="docs/screenshots/26-import-preview.png" width="250" alt="Import preview"><br><sub>Check courses and conflicts, then choose how to save</sub></td>
  </tr>
</table>

| Entry | Flow |
|---|---|
| **Connect to School** | Pick a school or enter a portal URL, sign in on the web page inside the app, and the timetable is fetched automatically |
| **Paste Text** | Paste text in any supported format. The format is detected automatically |
| **AI timetable conversion** | Copy the prompt for an AI, then paste its reply |
| **Import from File** | Pick a `.json`, `.ics`, `.csv` or `.html` file |

**Add Timetable** creates a new timetable. In **Add Course**, select the courses to append. By default, Sleepy backs up the current timetable and skips conflicts. When importing from text, a file or another timetable, you can also choose **Replace current timetable**. Review the name, start date and period times before saving.

If you leave after **Connect to School** has fetched your courses, choose **Keep draft**. To resume, open **Add Timetable** or **Add Course** and tap **Import drafts** at the top right. Sleepy clears the draft after saving the courses.

### School support

The school catalogue marks entries as Supported or Unverified. A listing does not guarantee that import works. See the [school catalogue](docs/schools-list.md) (Chinese) for each school's status and portal URL. If it differs from what the app shows, trust the app.

If your school is not listed, enter the portal URL in the search field and Sleepy will try to detect the system type. If that fails, [open an adaptation request](https://github.com/lingion/sleepy/issues/new?template=school_adaptation.yml) and attach page data as described in the [collection guide](docs/adapt-kit/README.md) (Chinese). Never post accounts, passwords or verification codes in an issue.

<details>
<summary><b>Supported academic system types</b></summary>

The repository maintains more than 180 protocol identifiers and more than 100 parsers. The table lists only the main families. See the [protocol mapping](docs/catalog/PROTOCOL_MAPPING.md) (Chinese) for per-entry decisions and the [evidence generation report](docs/catalog/EVIDENCE_GENERATION_REPORT.md) (Chinese) for sources.

| Protocol family | Notes |
|---|---|
| Wisedu | Direct JSON API access and classic EAMS page parsing |
| Qiangzhi | 5 main variants, plus single-node and school-specific variants |
| Zhengfang | Including the new Zhengfang |
| URP | Including the new URP |
| Kingo, ChaoXing | Including the new Kingo and ChaoXing academic systems |
| Banner and Stud.IP | Banner reads the Student Detail Schedule page. Stud.IP imports a typical week for the selected semester. The four newly listed universities still need verification. See the [FAQ](FAQ.md#banner-和-studip-支持哪些学校) (Chinese). |
| School-built | One parser per school, such as Zhejiang University, USTC and Peking University |

</details>

### AI timetable conversion

Use this when all you have is a photo, PDF or Excel file of your timetable:

1. Tap Add Timetable, then AI timetable conversion. The prompt is copied to the clipboard.
2. Send the prompt and your timetable to an AI of your choice, such as Doubao or ChatGPT. For images, pick an AI that can read them.
3. Paste the reply (its first line is `#sleepy-v1`) under Paste Text, check the preview and import.

Sleepy does not upload your timetable or call any AI service. AI can misread content, so check courses, weeks and periods before importing.

<details>
<summary><b>Supported text formats</b></summary>

| Format | How it is recognized |
|---|---|
| **WakeUp share text** | Starts with `【来自WakeUp课程表】` |
| **WakeUp share code** | The code is recognized and the timetable is fetched from the WakeUp service |
| **WakeUp JSON** | A `.json` file exported by Sleepy or WakeUp |
| **ICS calendar** | Standard iCalendar |
| **CSV** | Comma separated, with a header row |
| **HTML table** | `<table>` markup, parsed row by row after the header |
| **Plain text (sleepy-v1)** | First line is `#sleepy-v1`, one course per line, columns separated by pipes. See the [format specification](docs/sleepy-v1.md) (Chinese). The older tab-separated format still imports |

</details>

## Course editing

<table>
  <tr>
    <td align="center" valign="top"><img src="docs/screenshots/08-course-detail.png" width="180" alt="Course details"><br><sub>Tap a course for details</sub></td>
    <td align="center" valign="top"><img src="docs/screenshots/39-edit-course.png" width="180" alt="Several time slots for one course"><br><sub>One course can have several time slots</sub></td>
    <td align="center" valign="top"><img src="docs/screenshots/18-add-course.png" width="180" alt="Adding a course manually"><br><sub>Add a course manually</sub></td>
    <td align="center" valign="top"><img src="docs/screenshots/24-course-list.png" width="180" alt="Course list"><br><sub>Course list</sub></td>
  </tr>
</table>

- **Time Slots**: each slot has its own teacher, room, note, weekday, periods, weeks and odd or even setting. Apply to all slots copies the week settings in one tap.
- **Aliases**: give a long course name an alias. Week view, grid view and each widget decide separately whether to use it.
- **One-off changes**: move or delete the class on a single date without touching other weeks.
- **Drag to edit**: long-press a course in the grid to move it or resize its periods. Drag to a screen edge to change weeks. Changes are saved after you confirm.

Tap the course count at the top of the Me tab to open the Course list. It groups the locations and times of each course.

## Course conflicts and undo

When several courses share a time, the grid view never silently drops one. Tap the covered part to rotate through them. There are three styles, set under Timetable settings on the Me tab:

<table>
  <tr>
    <td align="center" valign="top"><img src="docs/screenshots/31-conflict-rail.png" width="250" alt="Side rail"><br><sub>Side rail (default)</sub></td>
    <td align="center" valign="top"><img src="docs/screenshots/31-conflict-stack.png" width="250" alt="Stacked offset"><br><sub>Stacked offset</sub></td>
    <td align="center" valign="top"><img src="docs/screenshots/31-conflict-fold.png" width="250" alt="Folded corner"><br><sub>Folded corner</sub></td>
  </tr>
</table>

If a course you add or edit conflicts with another, Sleepy lists the conflicting course, weekday, periods and overlapping weeks, and saves only after you confirm.

The top bar supports multiple levels of Undo and Redo. It keeps 5 steps by default, and you can change the depth or turn it off under General on the Me tab. History lives in memory and is cleared when the app exits.

## Home-screen widgets (5 types, 15 variants)

<table>
  <tr>
    <td align="center" valign="top" width="33%" rowspan="2"><img src="docs/screenshots/widget-weekgrid.png" alt="This Week (Grid) widget"><br><sub>This Week (Grid): Large, Small, Vertical 7 days, Horizontal 3 days</sub></td>
    <td align="center" valign="top" width="33%"><img src="docs/screenshots/widget-weekview.png" alt="This Week (View) widget"><br><sub>This Week (View): Large, Small</sub></td>
    <td align="center" valign="top" width="33%"><img src="docs/screenshots/widget-weeklist.png" alt="This Week (List) widget"><br><sub>This Week (List): Large, Medium, Small</sub></td>
  </tr>
  <tr>
    <td align="center" valign="top"><img src="docs/screenshots/widget-today.png" alt="Today's Classes widget"><br><sub>Today's Classes: Large, Medium, Small</sub></td>
    <td align="center" valign="top"><img src="docs/screenshots/widget-twoday.png" alt="Next Two Days widget"><br><sub>Next Two Days: Large, Medium, Small</sub></td>
  </tr>
</table>

The images come straight from the app's widget renderer at common phone sizes. The actual size on your home screen depends on the launcher and the variant.

- Add and manage widgets under Widgets on the Me tab. Each widget can follow the current timetable or show a specific one and has its own background color and opacity. The choice between original course names and aliases applies to all widgets.
- They refresh when classes start and end, and follow the app's theme and light or dark mode.
- On days without classes, they can skip ahead to the next day with classes.
- Small list and week-view widgets switch to a 3-day window at their narrowest. You choose whether today comes first or second.
- Some variants support experimental scrolling for long lists.

<p align="left">
  <img src="docs/screenshots/32-widget-settings.png" width="250" alt="Widget settings">
</p>

## Notifications and reminders

<p align="left">
  <img src="docs/screenshots/22-reminder.png" width="200" alt="Reminder settings">
</p>

Reminders are off by default. Turn them on under Reminders on the Me tab.

| Feature | Description |
|---|---|
| **Today summary** | Lists the day's courses at a time you set, and tells you when there are none |
| **Tomorrow preview** | Shows tomorrow's courses, at its own time |
| **Before-class Reminder** | Sent 1 to 999 minutes before class; type any value in that range |
| **Class-time Do Not Disturb** | Turns Do Not Disturb on during class and restores it afterwards. Needs Do Not Disturb access |

- Summaries and before-class reminders can be switched per timetable. Automatic Do Not Disturb follows only the current timetable. Public holidays, moved days off, makeup workdays and ordinary weekends have separate settings.
- Reminders are restored after a reboot or app update. The Reminders page checks settings that affect delivery, such as notifications, exact alarms and battery optimization.

### Fluid Cloud

Before-class reminders can appear as a Banner or as Fluid Cloud. Fluid Cloud uses Android 16 Live Updates to show live progress until class starts. The capsule can show the course name, time, location or a countdown. The Reminders page offers a 2-minute test.

This feature is still experimental. Whether a capsule appears depends on the device, system version and permissions. If the requirements are not met, you get an ordinary progress notification instead. Some Xiaomi, vivo, Samsung and Meizu models also try to show a live course card. OPPO's dedicated Pantanal / Seedling channel is not integrated yet. See the [integration status](docs/vendors/oppo-coloros-fluid-cloud.md) (Chinese) for limits and what has been verified.

## Holidays and makeup classes

<p align="left">
  <img src="docs/screenshots/28-holiday.png" width="200" alt="Holiday and makeup class settings">
</p>

- Refresh Chinese public holidays by year. Days off are grayed out in the timetable, and you can add your own date ranges.
- For each timetable, you can make one date follow another date's classes, even in a different week. The classes move to the new date, leaving the original date free.
- These changes also apply to the Today page, widgets, reminders, automatic Do Not Disturb and calendar export.

## Timetables and bell schedules

You can manage several timetables, each with its own name, start date, maximum week count and bell schedule. Bell schedules are saved separately, so several timetables can share one.

<table>
  <tr>
    <td align="center" valign="top"><img src="docs/screenshots/09-manage.png" width="250" alt="Timetable management"><br><sub>Timetable management</sub></td>
    <td align="center" valign="top"><img src="docs/screenshots/05-all-tables.png" width="250" alt="All timetables"><br><sub>All timetables</sub></td>
    <td align="center" valign="top"><img src="docs/screenshots/23-period-tables.png" width="250" alt="Bell schedule list"><br><sub>Bell schedules</sub></td>
  </tr>
</table>

There are two ways to fill in a bell schedule. In Manual mode you set the start and end of every period. In Auto mode you enter the period length, number of periods, first start time and breaks, and the whole day is calculated. You can assign long and short periods and breaks individually.

<table>
  <tr>
    <td align="center" valign="top"><img src="docs/screenshots/06-edit-table-manual.png" width="200" alt="Manual mode"><br><sub>Manual mode</sub></td>
    <td align="center" valign="top"><img src="docs/screenshots/07-edit-table-auto.png" width="200" alt="Auto mode"><br><sub>Auto mode</sub></td>
  </tr>
</table>

## Themes and appearance

<table>
  <tr>
    <td align="center" valign="top"><img src="docs/screenshots/11-theme.png" width="200" alt="Appearance &amp; theme"><br><sub>Appearance &amp; theme</sub></td>
    <td align="center" valign="top"><img src="docs/screenshots/30-custom-theme.png" width="200" alt="New theme"><br><sub>Custom theme</sub></td>
    <td align="center" valign="top"><img src="docs/screenshots/36-dark.png" width="200" alt="Dark mode"><br><sub>Dark mode</sub></td>
  </tr>
</table>

- **Themes**: five presets (Lilac, Spring, Ocean, Peach and Slate), plus Follow System colors on Android 12 and later. Light or dark mode is set separately.
- **Custom themes**: Randomize, Build from a primary color, or set each color yourself, with a live preview.
- **Interface style**: Material Design or Liquid Glass (experimental). The refraction effect needs Android 13 or later. Older systems use a compatible rendering.
- **Course colors**: a separate color per course, one uniform color, colors that follow the theme, or a base hue you pick.

Under **Me → Timetable settings**, open **Card text** to adjust the font size, line limit and position of course names and secondary details separately. **Period headers** lets you adjust the font size and column width independently. Set the app language and bottom bar style (Docked or Floating) under General on the Me tab.

<table>
  <tr>
    <td align="center" valign="top"><img src="docs/screenshots/35-schedule-settings.png" width="200" alt="Timetable settings"><br><sub>Timetable settings</sub></td>
    <td align="center" valign="top"><img src="docs/screenshots/27-general.png" width="200" alt="General settings"><br><sub>General</sub></td>
  </tr>
</table>

## Export and system calendar

<p align="left">
  <img src="docs/screenshots/19-export.png" width="250" alt="Export a timetable or bell schedule">
</p>

| Method | Use |
|---|---|
| **WakeUp-compatible JSON** | Import into WakeUp and similar apps |
| **Share as Text** | Paste into a chat app. The recipient can copy and import it |
| **ICS Calendar** | Import into Apple, Google, Outlook and other calendars |
| **sleepy-v1** | Sharing in Sleepy’s native format creates a `.sleepy` file you can edit or import again. See the [format specification](docs/sleepy-v1.md) (Chinese). |
| **Share Web Preview Link** | Creates an encrypted link that opens the timetable in [Sleepy Web](https://sleepy.is-my.app/preview) |
| **XiaoAI Schedule** | Hands the timetable to the XiaoAI app for preview. You confirm the import there |
| **Add to system calendar** | Writes to the phone's calendar: Next 7 days, Next month or Rest of this semester |

Bell schedules can be exported on their own as JSON or sleepy-v1. On Android 10 and later, exported files are saved in `Download/Sleepy/`.

<details>
<summary><b>XiaoAI Schedule and system calendar limits</b></summary>

- XiaoAI Schedule supports weeks 1 to 30. Periods must be numbered consecutively from 1, in time order and without overlap. It takes 1 to 10 morning periods and 0 to 10 each for afternoon and evening, so afternoon-only or evening-only bell schedules are not supported yet. Courses with custom times are snapped to periods.
- Sleepy shows a preview before writing to the system calendar, where you can apply schedule transfers and set reminders. If the device has no writable calendar account, Sleepy creates a local calendar.

</details>

## Backup and migration

<p align="left">
  <img src="docs/screenshots/29-backup.png" width="250" alt="Backup and restore">
</p>

**Backup and restore** on the Me tab packs all timetables, bell schedules, preferences, custom themes and widget settings into one `.sleepybackup` file. When restoring, you can merge the backup with your existing data or overwrite it.

You can also enter your own WebDAV server to upload a backup or restore from the server. Only HTTPS addresses are accepted. Each upload creates a new file, and nothing syncs in the background.

> A backup is an unencrypted ZIP file. Anyone with access to the server folder may be able to read it, so upload only to a server you trust. The WebDAV password is encrypted on the device with Android Keystore and is not included in backups.

---

## Developer guide

### Build and install

You need JDK 25 and Android SDK Platform 37.2. The bundled Wrapper downloads Gradle. Release and benchmark builds also use Python 3 to trim the icon archive.

```bash
git clone https://github.com/lingion/sleepy.git
cd sleepy
./gradlew assembleDebug
adb install app/build/outputs/apk/debug/app-arm64-v8a-debug.apk
```

On an x86_64 emulator, use `app-x86_64-debug.apk`. The debug build uses `com.lingion.sleepy.debug` and keeps its data apart from the release app. For Windows steps, JDK version management and SDK warnings, see the [contributing guide](CONTRIBUTING.md#构建环境) (Chinese). If you prefer not to build locally, use [cloud builds](docs/ci-automation.md) (Chinese).

### Tech stack

| Category | Technology and version |
|---|---|
| Language | Kotlin 2.5.0; Java / Kotlin JVM target 17 |
| UI | Jetpack Compose (BOM 2026.12.00) + Material 3 1.5.0, with Expressive components and motion |
| Liquid Glass and colors | Glasmio 0.1.7 (floating dock and top bar controls), local modules `:kyant-backdrop` and `:liquid-glass-runtime`, Kyant Shapes 1.2.1, Material Color Utilities 1.10.0 |
| Navigation | Navigation 3 1.2.2; Lifecycle ViewModel Navigation 3 2.11.1 |
| Storage | Room 2.8.5 with KSP 2.3.16 for code generation |
| Preferences | SharedPreferences (`AppPrefs`); DataStore Preferences 1.3.0 is declared but not used yet |
| Coroutines | kotlinx-coroutines 1.11.0 |
| Serialization | kotlinx-serialization-json 1.13.0 |
| Network transport | OkHttp 5.5.1 (WebDAV backup and restore) |
| HTML parsing | jsoup 1.24.1 |
| Home-screen widgets | RemoteViews + Canvas, synchronous rendering |
| Background tasks | WorkManager 2.12.0 |
| Splash screen | Core Splash Screen 1.2.0 |
| Local debug console | NanoHTTPD 2.3.1, listening on `127.0.0.1:3737` |
| Android libraries | AndroidX Core 1.20.0, Activity Compose 1.13.1, Lifecycle 2.11.1 |
| Build | JDK 25 + AGP 9.5.3 + Gradle 9.8.2 with Kotlin DSL; the app uses AGP's built-in Kotlin support |
| Android SDK | `minSdk=26`; `compileSdk=37.2`; `targetSdk=37` |

The [version catalog](gradle/libs.versions.toml), [app build configuration](app/build.gradle.kts) and [Gradle Wrapper configuration](gradle/wrapper/gradle-wrapper.properties) are the source of truth for versions. The [module notes](third-party/kyant-backdrop/README.md) record the source baseline of the Liquid Glass module.

### Project structure

| Path | Contents |
|---|---|
| `app/src/main/java/com/lingion/sleepy/data/` | Room database, academic protocols and parsers, import and export, backup, undo |
| `app/src/main/java/com/lingion/sleepy/ui/` | Compose screens, navigation, themes and Liquid Glass components |
| `app/src/main/java/com/lingion/sleepy/widget/` | Widget rendering and refresh. `notification/` holds reminders, Do Not Disturb and Fluid Cloud |
| `app/src/main/java/com/lingion/sleepy/console/` | Local debug console |
| `app/src/main/assets/` | Bundled data such as the school catalogue and city index |
| `docs/` | Adaptation guide, protocol mapping, architecture and format documents |
| `scripts/` | School catalogue generation and validation, screenshot and version scripts |
| `tools/sleepy-collector/` | Academic system data collector written in Go |
| `libraries/liquid-glass/runtime/` | Liquid Glass rendering module |
| `third-party/kyant-backdrop/` | Source and local changes of the Liquid Glass backdrop module |

The [Wiki](https://github.com/lingion/sleepy/wiki/Codebase-Map) has a fuller code map.

## Community

Bug reports and new-school adaptation requests belong in [Issues](https://github.com/lingion/sleepy/issues). To chat, suggest features or hear about new releases first, join the QQ group:

**QQ group: `1063407652`** (search the number in QQ and request to join)

Prefer to stay on GitHub? [Discussions](https://github.com/lingion/sleepy/discussions) get the same attention.

## Documentation

- **[FAQ](FAQ.md)** (Chinese): network and privacy, import and export, backup and restore, reminder and widget troubleshooting. AI tools can read [`llms.txt`](llms.txt)
- **[Official website](https://sleepy.is-my.app)**: features, school catalogue, downloads and FAQ
- **[Official user guides](https://sleepy.is-my.app/en/guides/)**: WakeUp migration, backup and restore, and manual WebDAV. Each guide states the release and source it was checked against
- **[Try online](https://sleepy.is-my.app/preview)**: the web timetable runs in the browser with nothing to install. It imports WakeUp share text, ICS, CSV and Excel, and keeps data on your device
- **[iOS repository](https://github.com/lingion/sleepy-ios)**: the separate native iOS app built with SwiftUI + WidgetKit. Install it from the App Store; see the store page for system requirements and features
- **[Wiki](https://github.com/lingion/sleepy/wiki)**: screen guides, import and export formats, widget types, reminder internals, architecture and code map, linked from the sidebar
- **[User manual](https://blog.qdp.qzz.io/docs/sleepy/overview)**: step-by-step help with installation, import, widgets, themes and troubleshooting
- **[Technical write-up](https://blog.qdp.qzz.io/sleepy-material-you-schedule)**: the timetable parser, golden-angle HSL colors, the Wisedu protocol and the widget rendering pipeline

---

## License

[GPL-3.0](LICENSE)

Sleepy's own code is released under GPL-3.0. Third-party material keeps its own licenses and notices. [Sources and acknowledgements](ACKNOWLEDGEMENTS.md) (Chinese) lists source ports, dependencies, data, design references, research repositories and contributors. In the app, **Me → About → Open Source License** links to the [full notices on the website](https://sleepy.is-my.app/en/licenses/), including every entry and license text.

Liquid Glass in this project comes from three source chains:

- The backdrop source module (`:kyant-backdrop`) is modified from [SleepDown Schedule](https://github.com/xiaomanjun233/SleepDown-Schedule) by **xiaomanjun233**. SleepDown's own content uses its source-available non-commercial license 1.1. The original Kyant code (2.0.0 baseline `bebb11a9`) stays under Apache-2.0. Local changes include Android build wiring and Compose version adaptation.
- The production rendering runtime (`:liquid-glass-runtime`) ports the shaders, optics, geometry and dock interaction of FLClash. The Kotlin and AGSL ports stay under GPL-3.0, and the port of Flutter's superellipse algorithm stays under BSD-3-Clause.
- Since December 2026, the floating dock, top bar and glass controls have run on [NEORUAA/Glasmio](https://github.com/NEORUAA/Glasmio) 0.1.7 (Apache-2.0). Glasmio is integrated through GlasmioChromeBridge and still uses the backdrop module and runtime described above.

The [original notices and source scope](ACKNOWLEDGEMENTS.md#源码来源声明) ship with the repository and the app.

---

<p align="center">
  <sub>No shell. No bloat. Just a timetable.</sub>
</p>
