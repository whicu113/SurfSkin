# AGENTS.md — AI Agent Handoff Guide for IServPlan (`IservSkin`)

This file documents the architecture, implemented features, critical constraints, verification status, and known unverified edge cases for `IServPlan` (GitHub: `https://github.com/whicu113/IservSkin`). Read this before modifying code.

---

## 1. Project Overview & Tech Stack

- **Purpose:** Android app (`com.monkee.iservplan`) acting as a personalized timetable viewer, smart school alarm, break reminder, and optional Wikipedia feed around AMG Stuttgart's IServ portal (`https://amgsnet.de/iserv/`).
- **Language & UI:** Kotlin, Jetpack Compose (BOM `2024.09.03`, Material 3, `material-icons-extended`), `minSdk = 26`, `compileSdk = 35`, `targetSdk = 35`.
- **Key Dependencies (`app/build.gradle.kts`):** `androidx.webkit:webkit:1.12.0`, `androidx.work:work-runtime-ktx:2.9.1`, `junit:junit:4.13.2`, `org.json:json:20240303`. No image-loading library (feed thumbnails use `HttpURLConnection` + `LruCache`).
- **Git Branches:**
  - `main` (`370909b`): Core IServ filtering, UI design system, `Mein Plan`, start-time resolution, smart school alarm, 22:00 evening confirmation, break reminders, Settings + separate Debug menu, background `WorkManager` sync.
  - `feat/doomscroll-feed` (`869b21c`, current): Branched from `main` to add the 3rd tab (`Feed` / Wikipedia doomscroll) without modifying `main` yet.

---

## 2. File & Package Map

```text
app/src/main/
├── AndroidManifest.xml                  # Permissions + AlarmRingingActivity, AlarmService, SchoolAlarmReceiver
├── java/com/monkee/iservplan/
│   ├── MainActivity.kt                  # Single-activity entry; switches between SetupScreen & MainScreen
│   ├── model/Models.kt                  # Lesson, LessonStatus, UserCourse, CourseSuggestion
│   ├── data/
│   │   ├── JsInjector.kt                # CSP-safe CSS/JS injection, DOM filtering, extraction, AndroidBridge calls
│   │   ├── PlanParser.kt                # JSON parsing, autocomplete ranking, AMGS time lookup, alarm & break math
│   │   └── PrefsManager.kt              # SharedPreferences wrapper (courses, cached plan, alarm & break settings)
│   ├── alarm/
│   │   ├── SchoolAlarmScheduler.kt      # AlarmManager.setAlarmClock, evening/morning/break scheduling, notifications
│   │   ├── SchoolAlarmReceiver.kt       # BroadcastReceiver for triggers, evening/morning goAsync() sync, boot/time
│   │   ├── AlarmService.kt              # Foreground service (mediaPlayback) playing USAGE_ALARM audio + vibration
│   │   ├── AlarmRingingActivity.kt      # Lockscreen full-screen Compose ringing UI (Stop / Snooze 10m)
│   │   └── BackgroundPlanSyncWorker.kt  # WorkManager CoroutineWorker + HeadlessPlanFetcher (off-screen WebView)
│   └── ui/
│       ├── theme/{Color,DesignTokens,Theme}.kt  # Cobalt/Slate palette, AppSpacing/AppRadius/AppSizes/AppAnim
│       ├── components/AppComponents.kt  # AppStatusPill, AppSegmentedSwitch, AppStateCard, AppSkeletonSchedule, AppSettingsToggleRow
│       └── screens/
│           ├── SetupScreen.kt           # Course search, live autocomplete with teacher/room, LF vs BF badges
│           ├── MainScreen.kt            # 3-tab host (Mein Plan / IServ / Feed), WebView, SettingsSheet, Debug menu
│           └── DoomscrollFeed.kt        # Endless German Wikipedia summary feed + hoisted DoomscrollFeedState
└── test/java/com/monkee/iservplan/
    └── PlanParserAndInjectorTest.kt     # 11 JVM unit tests
```

---

## 3. How Core Systems Work (and Critical Gotchas)

### A. IServ DOM Filtering & Strict CSP (`JsInjector.kt`)
- **Strict CSP:** `amgsnet.de` sends `Content-Security-Policy: default-src 'self' 'unsafe-eval'` on authenticated pages. Inline `<style>` tags (`document.createElement('style')`) are **blocked** by Chromium.
  - **Solution in place:** Always inject CSS via `doc.adoptedStyleSheets` (`new CSSStyleSheet()`) and hide/show nodes directly via `el.style.setProperty('display', 'none', 'important')` (`markHidden`) / `removeProperty('display')` (`markVisibleMatch`). **Never** revert to `<style>` injection.
- **Kotlin Raw String Escaping:** `JsInjector.kt` embeds JS inside Kotlin `"""..."""`. Any literal JS `$` (regex anchors, `$1`, etc.) **must** be written as `${'$'}` or Kotlin will interpolate/fail compilation.
- **Case-Strict Course Matching (`checkSubjectMatch`):**
  - On AMGS Stuttgart, **UPPERCASE** = Leistungsfach (`E1`, `M3`, `PH`, `EK`) and **lowercase** = Basisfach (`e 1`, `ph`, `d3`, `s3`, `mu2`). Never make subject matching case-insensitive!
  - Teacher disambiguation is supported (`s3 (Mr)` vs `s3 (Hr)`). `parseUserCourseEntry` splits subject vs teacher (`"s3 mr"` or `"s3 (Mr)"`), matching against `.teacher` / `.substitutionTeacher` / card tokens.
- **Left-Side Period + Time Columns (`buildCombinedPeriodLabel`):**
  - AMGS timetable tables have **3 left columns** (`Stunde | Beginn | Ende`) with `rowspan="2"` on `09:45`/`11:15` (periods 03–04) and `16:05`/`17:35` (periods 10–11).
  - `JsInjector.kt` tracks `activeSpanTexts` across `rowspan` rows and combines all left-column parts (e.g. `"01 07:55 08:40"`, `"3-4 09:45 11:15"`) instead of overwriting `rowPeriodLabel` with the last column (`Ende`).
- **Inactive Hidden Tabs:** IServ keeps inactive tab tables in the DOM (`offsetParent === null` / `display: none`). `JsInjector.kt` still filters hidden tables visually, but only counts visible tables in `total`/`cancelled`/`weeklyLessons` so totals aren't doubled.

### B. Native Schedule, AMGS Time Table & Day Selection (`PlanParser.kt`, `MainScreen.kt`)
- **Default Landing View:** `MainScreen` defaults to `VIEW_MODE_NATIVE` (`Plan`), except when `isAuthPage == true` (`/login` or `/auth/auth`), so the WebView login screen stays visible until signed in.
- **AMGS Period Lookup (`resolvePeriodTime`):** Extracts explicit `HH:MM` times from DOM `period` text and falls back to the school's official bell schedule (`01`: `07:55–08:40`, `02`: `08:45–09:30`, `03`: `09:45–10:30`, `04`: `10:30–11:15`, `05`: `11:30–12:15`, `06`: `12:20–13:05`, `07/Mittagspause`: `13:05–14:20`, `08`: `14:20–15:05`, `09`: `15:10–15:55`, `10`: `16:05–16:50`, `11`: `16:50–17:35`).
- **School Start Summary (`summarizeDayStart`):** Computes the earliest non-cancelled lesson on the selected day (`DayStartSummaryCard`) so cancelled morning classes immediately show the delayed arrival time.
- **Weekday Selection (`buildAvailableDays`, `resolvePreferredDay`):** Keeps all 5 core weekdays (`Montag`–`Freitag`) whenever standard weekdays exist, and auto-selects today (`LocalDate.now()`, weekend → `Montag`) until the user taps another day tab.

### C. Smart School Alarm, Evening Check, Morning Sync & Break Reminders (`alarm/`)
- **Why `AlarmManager.setAlarmClock` instead of System Clock Intent:** Android's `AlarmClock.ACTION_SET_ALARM` cannot modify or delete existing alarms in the system Clock app without creating duplicates on every schedule change. `SchoolAlarmScheduler` manages a single exact `setAlarmClock` alarm (with an optional *"In System-Uhr anlegen"* shortcut).
- **Alarm Lifecycle:**
  - `calculateNextWakeAlarm`: Finds the next future wake time (`firstActiveStart - alarmLeadMinutes`, default `90` min) across `0..7` days, skipping fully cancelled days and weekends.
  - `AlarmService` runs as a `mediaPlayback` foreground service using `AudioAttributes.USAGE_ALARM` + `VibrationEffect` + `FullScreenIntent` (`AlarmRingingActivity` over lockscreen). Stopping an alarm automatically triggers `syncAlarm` for the next school day.
  - **22:00 Evening Check (`ACTION_EVENING_CHECK`):** Configurable (`20:00`–`23:00`, default `22:00`). Uses `goAsync()` + partial `WakeLock` + `HeadlessPlanFetcher` (10s timeout) to refresh IServ, re-sync the alarm, verify `isAlarmArmedInSystem`, and post a `VISIBILITY_PUBLIC` confirmation notification with tomorrow's wake time, school start, and first subject.
  - **Pre-Alarm Morning Sync (`ACTION_MORNING_SYNC`):** Scheduled 40 minutes before `wakeEpochMillis` so overnight cancellations can still postpone the alarm before it rings.
  - **Periodic Background Sync (`BackgroundPlanSyncWorker`):** `WorkManager` periodic job every 4 hours (`NetworkType.CONNECTED`) only when `alarmEnabled || breakNotificationsEnabled`, running an off-screen `WebView` (`HeadlessPlanFetcher`, `loadsImagesAutomatically = false`) that reuses persisted WebView cookies and destroys itself in `finally`.
- **Break Reminders (`calculateNextBreakNotification`):**
  - Opt-in toggle (`breakNotificationsEnabled`) in `SettingsSheet`.
  - Fires **only** when at least one active (`!= CANCELLED`) lesson occurred earlier that same day (`i >= 1` in sorted active lessons).
  - Skips `0`-minute back-to-back Doppelstunden (`gapMinutes <= 0`). For `1..20` min breaks, notifies at `prevLesson.endTime`; for longer gaps (`Mittagspause` / `Freistunde`), notifies `15 min` before `nextLesson.startTime`.
  - Auto-deletes **5 minutes after `nextStartTime`** via both `NotificationCompat.Builder.setTimeoutAfter(...)` and a backup `ACTION_BREAK_EXPIRE` alarm, while chaining the next break immediately on fire.
- **Settings vs Developer Options Separation:** All user-facing alarm/break toggles and missing-permission prompts (`SCHEDULE_EXACT_ALARM`, `USE_FULL_SCREEN_INTENT` on API 34+, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`) live in `SettingsSheet`; **Developer Options** (formerly `Debug-Menü`) inside `SettingsSheet` holds the `FEED & REDDIT MEMES` controls (`redditMemesEnabled` toggle, removable subreddit `InputChip`s, custom subreddit input), live diagnostics, and test triggers (*5s Test-Wecker*, *Abend-Bestätigung testen*, *Pausen-Erinnerung testen*, *Hintergrund-Plan-Sync jetzt starten*).

### D. Doomscroll Feed (`DoomscrollFeed.kt`)
- **Default Behavior (Wikipedia-only):** Fetches random German Wikipedia summaries via a single MediaWiki Action API batch request (`WIKI_BATCH_URL`, `grnlimit=15`), avoiding HTTP 429 rate limits; filters out disambiguations, invalid `pageid <= 0`, and short stubs (`extract.length < 70`).
- **Opt-in Reddit Memes (`PrefsManager.redditMemesEnabled`, `PrefsManager.memeSubreddits`):** Disabled by default (`false`). When enabled in **Developer Options**, interleaves static image memes (`.jpg`/`.jpeg`/`.png`, no NSFW/spoiler/stickied/quarantine, `BLOCKED_WORDS` title filter) from configured subreddits (default `wholesomememes`, `memes`, plus any user-added subreddits).
  - Tries `https://old.reddit.com/r/<sub >/hot.json?limit=30&raw_json=1` first and automatically falls back to `https://meme-api.com/gimme/<sub>/15` when Reddit returns non-200 (e.g., 403/404 on mobile/unauthenticated requests).
  - Memes render uncropped (`ContentScale.FillWidth`) once loaded, while Wikipedia thumbnails use a fixed `180.dp` `ContentScale.Crop` container. `imageCache` is memory-sized (`1/8` max heap in KB) with `RGB_565` decoding.
- **State Hoisting:** `DoomscrollFeedState` and `LazyListState` are hoisted in `MainScreen` so switching tabs (`Plan` ↔ `IServ` ↔ `Feed`) preserves loaded cards and scroll offset; `updateFeedConfig` refreshes the feed when Developer Options change.
- **Security:** `AndroidManifest.xml` sets `usesCleartextTraffic="false"`; `ensureHttpsUrl` upgrades any `http://`/`//` URLs to `https://`.

---

## 4. Verification Status

### Confirmed Working (Verified After Final Edits)
1. **Unit Tests (`.\gradlew.bat testDebugUnitTest`):** `11/11` passing (`0` failures, `0` skipped) in `PlanParserAndInjectorTest.kt`, covering JS script escaping, JSON parsing, autocomplete ranking, AMGS `resolvePeriodTime`, `summarizeDayStart`, `buildAvailableDays`/`resolvePreferredDay`, `calculateNextWakeAlarm`, `calculateNextEveningCheckEpochMillis`, and `calculateNextBreakNotification`.
2. **Android Build & APK Install (`.\gradlew.bat installDebug`):** Clean Kotlin compile (`0` errors, `0` warnings) and installed on `A142` (Android API 35).
3. **Live Device UI (`adb` + `uiautomator dump` on `A142`):**
   - Verified 3-tab bar (`Plan (32)`, `IServ`, `Feed`) renders without text clipping.
   - Verified `Mein Plan` renders real AMGS lessons with `Schulbeginn`, start/end times (`07:55 bis 08:40`, etc.), and cancellation badges.
   - Verified `SettingsSheet` renders `WECKER & ERINNERUNGEN` and `Developer Options` (with `FEED & REDDIT MEMES`, subreddit chips/input, `LIVE-DIAGNOSE`, and `TEST-AUSLÖSER`).
   - Verified `Feed` tab loads Wikipedia-only by default, and loads interleaved Wikipedia + Reddit memes (`wholesomememes`, `memes`, and custom `programmerhumor` via `meme-api.com` fallback) when enabled in Developer Options.
4. **Headless Chromium CSP/DOM Suite (`test_iserv_dom.mjs` in conversation scratch):** Verified `adoptedStyleSheets`, case separation (`E1` vs `e 1`, `ph` vs `PH`), teacher disambiguation (`s3 (Mr)` vs `s3 (Hr)`), and 3-column `Stunde | Beginn | Ende` rowspan extraction (`exit 0`, last run before `DoomscrollFeed.kt` addition; `JsInjector.kt` was not modified afterwards).

### Branch- und Statusdokumentation

- Aktuelle Branch-Inventur, Archiv-Tags und Merge-Entscheidung: [docs/BRANCHES.md](docs/BRANCHES.md).
- Ehrliche Feature-Matrix mit Retest-Rezepten und offenen Punkten: [docs/STATUS.md](docs/STATUS.md).

### Not Yet End-to-End Verified (Needs Real-World / Manual Testing)
1. **Overnight / Doze Real-Time Execution on Device:**
   - Real timed firing of `AlarmManager.setAlarmClock` after hours of deep Doze with the screen locked and app swiped from Recents has **not** been waited out in real time (only calculation unit tests + 5s test-alarm plumbing were built).
   - `ACTION_EVENING_CHECK` (22:00), `ACTION_MORNING_SYNC` (`wake - 40m`), and `BackgroundPlanSyncWorker` (`4h` WorkManager periodic run) while the app is killed & screen off have **not** been end-to-end verified on device; in particular, `HeadlessPlanFetcher` assumes IServ WebView session cookies are still valid and `/iserv/timetable` finishes AJAX within `10–14s`.
   - `BreakReminder` real-time 5-minute `setTimeoutAfter` + `ACTION_BREAK_EXPIRE` auto-dismissal on lockscreen has only been unit-tested (`calculateNextBreakNotification`), not waited out in real time on device.
2. **Doomscroll Offline / Error UI Live Check:**
   - Offline error `AppStateCard` and retry footer in `DoomscrollFeed.kt` were audited in code, not tested live on `A142` in Airplane Mode.
3. **Branch Merge:**
   - `feat/doomscroll-feed` has **not** yet been merged into `main`.

---

## 5. Build, Test & Deploy Commands (Windows PowerShell)

```powershell
# Run unit tests + build & install debug APK on connected ADB device
.\gradlew.bat testDebugUnitTest installDebug --console=plain

# ADB binary location on this workstation
& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" devices -l
```

- Always keep `usesCleartextTraffic="false"` and CSP-safe `adoptedStyleSheets` in `JsInjector.kt`.
- When editing `MainScreen.kt` or `PlanParser.kt`, re-run `.\gradlew.bat testDebugUnitTest` to keep all parser/alarm/break tests green.

---

## 6. Implemented Case Opening, Inventory, Collection, QR Trading & Backup System
- See [docs/CASE_SYSTEM.md](docs/CASE_SYSTEM.md) for the complete architecture, Schema 1–4 migrations (`filesDir/surfskin_case_v1.json` + `.bak` + `filesDir/locker_backups/`), `SECURE` (4-scan) and `QUICK` (2-scan) QR trading protocols, backup/restore merge rules, and honest security limitations.
- See [docs/CASE_SYSTEM_PLAN.md](docs/CASE_SYSTEM_PLAN.md) for the original phased integration plan (`feat/case-system`).

---

## 7. Lesson History, Wrapped Recap & UI Cleanup (`feat/rueckblick`, `feat/ui-aufraeumen`)
- **Lesson History (`LessonHistory.kt`):** Persisted locally in `filesDir/lesson_history_v1.json` (+ `.bak`) using `LessonHistoryStore`. Records 1 entry per `(date, period)` (expanding double periods, excluding period `7` Mittagspause), applying `applyWednesdayAbFilter`, never overwriting past dates (`< today`), and skipping weekends/holidays/missing column dates.
  - **Backup/Restore:** Separate from locker backup (`surfskin_verlauf_YYYY-MM-DD.json` via `CreateDocument`/`OpenDocument` in Settings → `SICHERUNG`). Restore merges only missing dates under the same `LOCK` as `recordLessons` and rejects malformed or `> 2 MB` files.
- **Wrapped Recap (`RecapCalculator.kt`, `RecapScreen.kt`):** Monthly recaps unlock on the 1st of the following month; school-year recaps unlock at Sommerferien start. Counts only entries `< today`. Features story controls (`9.5s` auto-advance, long-press pause, left-tap back, `ANIMATOR_DURATION_SCALE == 0` instant mode), custom Compose `Canvas` motifs, 3D-flip Schultyp card, and privacy-safe `1080×1350` PNG summary export via `FileProvider` (no names, teachers, or rooms).
- **Navigation & IServ Tab (`MainScreen.kt`, `JsInjector.kt`):** Bottom Material 3 `NavigationBar` (`Plan`, `IServ`, `Feed`, `Inventar`, `Sammlung`); `"Meine Kurse verwalten (N)"` at the top of `SettingsSheet`; `SetupScreen` supports system Back (`onCancel`) after initial setup; `TopAppBar` shows week date range (`formatWeekDateRange`). On `/iserv/timetable` (skinned mode only), `#topbar`, `#sidebar-wrapper`, and `.breadcrumb` are hidden via CSS, `#timetable-filters` is a single compact row, and `#isp-banner` appears only on `"Keine Treffer"`.
- **Plan Display & Animations (`PlanParser.kt`, `MainScreen.kt`):** `mergeConsecutiveLessonsForDisplay` merges consecutive periods with identical course/room/status/info for display only (without altering alarms, breaks, or history); `isRedundantLessonInfo` hides course/room-only `info` lines; `AnimatedContent` handles tab fades (excluding `WebView`), day slide + horizontal swipe, and staggered card reveals (`<= 250 ms`, disabled when `ANIMATOR_DURATION_SCALE == 0`).
