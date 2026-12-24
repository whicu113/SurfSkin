# SurfSkin Launcher Widgets

Native Android App Widgets for the launcher. They are separate entries in **Long-press home screen → Widgets → SurfSkin**, work while SurfSkin is closed and do not change any existing SurfSkin screen.

## Widgets

| Widget | Picker label | Size | Content |
|---|---|---|---|
| Next lesson | `SurfSkin – Nächste Stunde` | 3×2 initial (min 180×120 dp), compact and expanded | Subject, teacher, room, start/end time, lesson state, live countdown, progress while in class.
| Today's timetable | `SurfSkin – Heutiger Stundenplan` | 4×3 initial (min 250×180 dp, resize min 220×110 dp), resizable | Current and upcoming lessons, free periods/lunch, cancellation and substitution badges, current-lesson highlight.
| Next break | `SurfSkin – Nächste Pause` | 3×2 initial (min 180×120 dp), compact and expanded | Regular break, lunch break or free period; start/end, duration, live remaining time, next lesson (subject and start time).
| School alarm | `SurfSkin – Schulwecker` | 3×2 initial (min 180×120 dp), compact and expanded | Next wake time, first actual lesson tomorrow, enabled/armed state, permission and scheduling problems.
| Next lesson Art | `SurfSkin – Nächste Stunde Art` | 3×2 initial (configurable minimum 180×120 dp), compact and expanded | Same next-lesson data as the classic widget, rendered per instance as **Cover**, **Poster** or **Editorial**; optional own photo for Cover/Editorial. See [Nächste Stunde Art](#nächste-stunde-art). |
| Weekly timetable | `SurfSkin – Wochenplan` | 4×4 initial (min 250×220 dp, resize min 220×220 dp), resizable | Monday–Friday, first lesson, daily lesson count (periods, double lessons count twice), cancellations/changes, current weekday; previews next week on weekends. |
| Today's timetable Art | `SurfSkin – Heutiger Stundenplan Art` | min 110×60 dp, target 3×2, resizable, optional photo | **Stundenblöcke** (Bauhaus): lessons as colour bars and status chips; 2×1 shows one large statement (current/next lesson) and `danach: …` in muted cream, no `+N`. See [Weitere Art-Widgets](#weitere-art-widgets-stundenblöcke-pausen-sonne-schulwecker-wochenfries). |
| Next break Art | `SurfSkin – Nächste Pause Art` | min 110×60 dp, target 3×2, resizable, optional photo | **Pausen-Sonne**: striped rising sun, Instrument Serif Italic; one large number (live native countdown, else the time), small labelled `DAUER` beside it. |
| School alarm Art | `SurfSkin – Schulwecker Art` | min 40×40 dp (1×1), target 2×2, resizable, optional photo | **Weckzeit in Cover, Poster oder Editorial**: large wake time is the focal point in every size; 1×1 shows only the time in the style font (Cover Unbounded, Poster Anton, Editorial Fraunces), larger cards add status and one subordinated footer line. OFF, holidays, weekend and no-school days are grey with the possible wake time (or `--:--`), problems stay grey with a small amber warning; Poster ignores photos. `contentDescription` 1×1 `Schulwecker an/aus/Problem`. |
| Weekly timetable Art | `SurfSkin – Wochenplan Art` | min 110×60 dp, target 4×3, resizable, optional photo | **Wochenfries**: ultramarine grid with five day tickets (today lime, change/cancellation coral, free/holiday hatched); 4×3 fills tickets with subject colour blocks (cancelled struck through), 2×1 shows only today with start–end and changes. |

No other widgets were added. "Tomorrow's first lesson" is already in the alarm widget; "countdown to school start" and "current free period" are in the next-lesson/next-break widgets; "school-day overview" is today's timetable. Adding them would duplicate information.

All widget instances are independent and use the same own-profile cache. No per-instance configuration screen is needed. Tapping refreshes reads the local cache again.

Compact widgets stay compact when they are wide but short (less than 160 dp high), because the expanded card needs that height for subject, time, countdown and progress. This prevents clipped layouts after resizing.

## Technical decision: RemoteViews instead of Jetpack Glance

Traditional `RemoteViews` and `AppWidgetProvider` were chosen:

- No new dependency is required. The existing project uses AGP 8.6.1, Kotlin 2.0.20 and Compose BOM 2024.09.03, but no Glance artifact. Adding Glance would add a new dependency family and Compose/Glance compatibility surface.
- `RemoteViews` supports the required native views directly: `TextView`, `LinearLayout`, `ProgressBar` and `Chronometer` (for live countdown without polling or per-second widget updates).
- `minSdk 26` and `targetSdk 35` are fully supported without a second widget runtime.
- Compact/expanded variants and row counts are selected from `AppWidgetManager` size options. This also works on Android versions below the API 31 `RemoteViews` size-mapping API.
- Previews use `previewLayout` (API 31+); older launchers use the label and app icon.
- API 31-only metadata (`previewLayout`, `targetCellWidth`, `targetCellHeight`) lives in `res/xml-v31/`; `res/xml/` contains the API 26-compatible base files. Lint no longer reports API-level attribute warnings, and the API 26 test inflates every widget.
- A Glance implementation would be more concise in Compose syntax, but would not improve reliability here and would enlarge the dependency and migration risk. Existing app Compose UI is not touched.
- `org.robolectric:robolectric:4.14.1` and `androidx.test:core:1.6.1` are **test-only** dependencies used to inflate real `RemoteViews`, test the manifest and exercise provider lifecycle. No production dependency was added.

## Architecture

New code lives in `app/src/main/java/com/monkee/iservplan/widget/`:

- `WidgetScheduleEngine.kt` — pure Kotlin calculations for all widget states. It reuses `PlanParser.resolvePeriodTime`, `PlanParser.mergeConsecutiveLessonsForDisplay`, `PlanParser.applyWednesdayAbFilter`, the new shared `PlanParser.lessonsForDate`, `PlanParser.calculateNextWakeAlarm`, `PlanParser.summarizeDayStart` and `AbWeekCalendar`. It does not implement a second timetable parser or alarm planner.
- `WidgetDataRepository.kt` — read-only snapshot from `PrefsManager`: cached weekly lessons, plan date, courses, A/B config, holidays, subject colours, and cache timestamp. It never starts a WebView, reads cookies, uses credentials or does network I/O.
- `WidgetRenderer.kt` — binds engine results to layouts and selects compact/expanded or row counts from widget options. It has an optional `now`/`zoneId` injection point for deterministic tests; production callers use the current clock.
- `WidgetProviders.kt` — five `AppWidgetProvider` subclasses sharing lifecycle handling (`onUpdate`, `onAppWidgetOptionsChanged`, `onEnabled`, `onDisabled`).
- `WidgetUpdate.kt` — refresh hub, event-driven transition scheduler and broadcast receiver.
- `WidgetNavigation.kt` — explicit `PendingIntent` deep links and refresh broadcasts.
- `widget/art/ArtSupport.kt`, `ArtVariantModels.kt`, `ArtVariantRenderSupport.kt`, `ArtVariantProviders.kt`, `ArtWidgetConfigure.kt` and the four `*ArtPainter.kt` / `*ArtRenderer.kt` pairs — shared drawing helpers (incl. optional photos), models/factories, providers and the shared configure screen for the four additional Art variants. `ArtCanvasPainter` and `NextLessonArt*` only carry the requested typography/bar refinements; the classic widgets are unchanged.

Shared changes are limited to infrastructure and navigation:

- `PlanParser`: shared `lessonsForDate` and `germanDayName` helpers.
- `PrefsManager`: saves the cache timestamp and requests a widget refresh after a successful weekly-plan save.
- `SchoolAlarmScheduler` / `SchoolAlarmReceiver`: refresh widgets after alarm sync and on existing boot/time/timezone broadcasts.
- `MainActivity` / `MainScreen` / `TagesbandPlanScreen`: optional deep-link extras for the timetable day and alarm settings. Saved user settings and existing layouts are unchanged. The day deep link waits for the weekday tabs to exist, so a cold start does not drop it.
- `AndroidManifest.xml`: ten widget receivers (five classic, five Art) and one refresh receiver, all `exported="false"` because launchers and the Android system deliver the explicit/system broadcasts.
- `res/layout/widget_*`, `res/xml/widget_*_info.xml`, `res/xml-v31/widget_*_info.xml`, `res/values/widget_colors.xml`, `res/values-night/widget_colors.xml`, `res/drawable/widget_*`, and widget strings in `res/values/strings.xml`.

## Data freshness and updates

Widgets show the last valid local cache while offline and when the app is closed.

Updates happen on:

1. Successful timetable save (`PrefsManager.saveWeeklyPlan`, including foreground and `HeadlessPlanFetcher` background sync).
2. Alarm scheduling changes (`SchoolAlarmScheduler.syncAlarm`).
3. App startup (`MainActivity.onCreate`).
4. Widget refresh tap or resize/add (`onUpdate`, `onAppWidgetOptionsChanged`, `onEnabled`).
5. Reboot, app update, date change, time change and timezone change (`WidgetUpdateReceiver` and existing `SchoolAlarmReceiver`).
6. One inexpensive alarm at the next lesson/break boundary, scheduled by `WidgetUpdateScheduler`. It uses exact alarms only when SurfSkin already has exact-alarm permission; otherwise it uses an inexact idle-safe alarm.
7. Android's 30-minute periodic widget update as a fallback.

No network fetch is started for a widget refresh. No per-second refresh or polling is used. `Chronometer` keeps the remaining time live inside the launcher process; start/end clock times are always shown as the reliable fallback. Progress is updated on events/30-minute updates; it is not self-ticking.

A cache older than 24 hours is marked visibly with `Cache alt` (or an `ALT` badge on the two larger widgets). Cache age comes from the saved timestamp, falling back to the existing background-sync timestamp. If cached lessons exist but no timestamp is known, the cache is also marked stale instead of pretending it is fresh.

Removing all instances of one widget type calls `onDisabled`. It refreshes the shared schedule instead of blindly cancelling the transition alarm, so widgets of other types still receive event-driven updates. The alarm is cancelled only when the last widget is gone.

## Interactions and deep links

- Next lesson, today's timetable rows, next break and weekly day rows open the corresponding weekday in the existing native timetable (`TagesbandPlanScreen`). The widget link selects the own profile and the native plan without changing the saved IServ mode.
- School alarm opens the existing settings sheet, where the alarm controls live.
- Today's timetable and weekly timetable have a refresh button that re-reads the cache.
- The whole widget is also tappable; no dead buttons are used.
- PendingIntents are explicit `MainActivity` intents or refresh broadcasts and work from a cold start or while SurfSkin is running. All use `FLAG_IMMUTABLE` and `FLAG_UPDATE_CURRENT`; refresh requests use a per-widget data URI and the receiver is not exported.

## Visual implementation and resource checks

- No production code uses `android.view.View` in a widget layout (replaced with RemoteViews-safe `ImageView` accents/spacers).
- All text sizes are at least 11sp. Small pill/header labels were raised to 11sp; headers and the weekly header height were adjusted so content still fits.
- All text placeholders live in string resources (`widget_ph_*`) and refresh buttons use `@string/widget_refresh_content_description`. No hardcoded widget text remains.
- All horizontal `LinearLayout` rows set `baselineAligned="false"`. Paddings use start/end for RTL support. Decorative bars/spacers are hidden from accessibility; refresh buttons have a content description.
- Minimum sizes and resize bounds match the real compact/expanded content. Robolectric measures layouts at their declared minimum sizes and checks that no visible root child extends past the bottom edge.
- Light and night colour resources (`values/widget_colors.xml`, `values-night/widget_colors.xml`) are both covered by Robolectric inflation tests.

## Edge cases covered by the engine/tests

No courses/no cache; empty weekday; weekend; public/school holiday and holiday names; cancelled next lesson with following real lesson; cancelled first period followed by a real lesson (shown as a break, not "before school"); substitutions, room changes, EVA, shifted lessons; double lessons/consecutive lessons (double lessons count as two periods in today and weekly headers); missing teacher/room; school finished with next school day; free period versus regular break versus lunch; cancelled lessons inside a break window; active free period; alarm disabled, no upcoming lesson, missing exact-alarm permission, unarmed alarm, full-screen warning, lead minutes, weekend before Monday, holiday label for tomorrow; stale cache including unknown cache age; next transition calculation; explicit date resolution (including wake-alarm calculation), holiday filtering, long holiday gaps (up to 60 days), and Wednesday A/B filtering.

A cancelled lesson is never shown as an active break or counted as an attended lesson. A free period longer than 20 minutes and outside lunch is labelled `Freistunde`, not `Pause`. Break/next-lesson `nextText` shows the next subject and its start time.

## Real-device QA (Nothing A142, Android 17 / API 37, Nothing Launcher)

Device: Nothing A142 (PacmanEEA), Android 17, build `C5.0-261203-1127`, 1084×2412 px, 420 dpi (~413×919 dp), **Nothing Launcher** (`com.nothing.launcher/com.android.searchlauncher.SearchLauncher`). This was the only available device and launcher.

Verified on the launcher (screenshots are kept outside the repository in `C:\Users\minec\AppData\Local\Temp\surfskin_widget_qa`, not committed):

- All five widgets were added through the Nothing Launcher picker (search `SurfSkin` → `IServ Plan`), inspected and removed again. Picker previews, labels and sizes are correct.
- Dark and light system themes: both palettes are readable on a red/grey photo wallpaper. Light cards use warm paper surfaces, dark text and the deep orange accent; dark cards use charcoal surfaces, warm ink and bright orange.
- States driven with controlled local-cache fixtures (original prefs restored afterwards): before school, in class (progress bar + live `Chronometer`), regular break, cancelled lesson, free period, lunch, double lesson, after school, next day, weekend, partial holiday week, empty timetable, missing teacher/room, long subject `Gemeinschaftskunde`, A/B week, school alarm disabled/scheduled, holiday at the next school day, and alarm ringing UI.
- NextLesson tap from a cold start opened the requested weekday (Dienstag). NextLesson/SchoolAlarm/Weekly taps and the alarm deep link opened the right destinations. Weekly refresh button sent the refresh broadcast.
- Two NextLesson instances updated together; removing the duplicate left the remaining widgets updating. Removing all widgets cancelled the pending widget REFRESH alarm; the classic widgets were added again and rendered from the real cache.
- `dumpsys alarm` showed the SchoolAlarm exact alarm, the single widget `REFRESH` alarm and the existing break reminder alarm. A background transition alarm was re-armed for the next boundary while the screen was off; a scheduled periodic sync also fetched real IServ data and replaced fixture data.
- Large font scale (150%): times, subjects and states stay readable; secondary labels such as `NÄCHSTE STUNDE` and long detail lines truncate with ellipsis. No critical action or time is lost.
- Reboot: the phone was rebooted after restoring prefs and `auto_time=1`. Wireless ADB did not reconnect within 135 seconds, so post-reboot widget recovery was not inspected in this pass.

Fixes made during real-device QA:

- Neutral SurfSkin palette in both `widget_colors.xml` files; colored subject bar on NextLesson.
- Today's timetable rows share the available card height on Android 12+ (fixed rows below API 31), so sparse days and single afternoon lessons do not leave dead space.
- NextBreak uses shorter titles (`Keine Pause`, `Schulschluss`, `Kein Plan`) and smaller title/time sizes so 3×2 cards do not truncate.
- Weekly rows fill the card height on Android 12+; A/B filtering is labelled in the header (`WOCHE · A` / `WOCHE · B`).
- NextLesson subject names step down in size (for example `Gemeinschaftskunde`) instead of being cut off; cancelled-lesson footer keeps the time and full subject.
- SchoolAlarm shows `MORGEN` rather than `1. STUNDE MORGEN` when tomorrow is a weekend, holiday or free day.
- Cold-start deep-link weekday fix in `TagesbandScreen.kt`; `MainScreen` is unchanged.
- Widget render failures are logged through `Log.w`; temporary debug logging was removed.

Known QA limitations:

- Only Android 17 on Nothing Launcher was tested. Android 8–16, other launchers, other grid sizes and other display densities were not tested on hardware.
- Compact layouts are not reachable on Nothing Launcher's grid (the minimum 3×2 cell gives at least 160 dp height); they are covered by Robolectric inflation and sizing tests only.
- The alarm permission-missing state could not be produced through ADB on Nothing OS 17 (`SCHEDULE_EXACT_ALARM` app-op changes did not make `canScheduleExactAlarms()` false); it is covered by engine/Robolectric tests only.
- Display-size scaling, forced RTL and timezone switching were not verified on the device in this pass.
- The mode was restored before the commit: original SharedPreferences backup, `auto_time=1`, `Europe/Berlin`, default font scale, night mode, `SCHEDULE_EXACT_ALARM` allow, no QA widgets left. The school alarm pref is off with 100 minutes lead time, as in the backup.

## Nächste Stunde Art

`SurfSkin – Nächste Stunde Art` is an additional, independent widget. The five classic widgets and their engine results are unchanged. Each instance stores its own style and optional photo; all instances read the same local cache and engine result as the classic next-lesson widget.

### Styles (selected per instance)

| Style | Look | Photo | Countdown anchor |
|---|---|---|---|
| Cover | Edge-to-edge generative cover (or own photo) with a dark scrim, large subject block and high-contrast text. Without a photo, a subject-colour generative cover is drawn. | Optional; palette colours are derived from the photo. | Bottom left |
| Poster | Swiss-style typography on a hard subject-colour field with an ink block and strict grid. | Ignored; stays a colour field. | Bottom right |
| Editorial | Light paper background, Instrument Serif display type, whitespace and small typographic details. | Optional; palette accent when a photo is set. | Bottom right |

All three styles use large, readable subject names (for example `Gemeinschaftskunde` is wrapped or scaled instead of clipped), a dedicated visual focus, no `NÄCHSTE STUNDE` heading and no default pill shapes. Long-press drag resize and compact height (<160 dp) select a compact composition. Stale cache stays visible in every style with stronger contrast and larger type (`Cache alt` on Cover, hard `CACHE ALT` badge on Poster, note under the kicker or margin note on Editorial). Cover darkens its top scrim further over photos so status, time and stale labels stay readable on bright images. Poster reserves width for the hour field of the native countdown (`0:00:00`), and Editorial on narrow-tall widgets places the stale note under the kicker and omits the decorative caption column so full-width artist/footer lines cannot collide with it.

### Configuration and photos

- Adding the widget opens `NextLessonArtWidgetConfigureActivity` (Compose, edge-to-edge). The user picks Cover, Poster or Editorial, sees the widget preview and a preview of the selected photo, and can optionally pick a photo or remove an existing one. **Fertig** saves; Back/cancel leaves the stored configuration untouched. While **Fertig** is saving, system Back is ignored so the save is not cancelled mid-way.
- Photos use the system Android Photo Picker (`ActivityResultContracts.PickVisualMedia`, `PickVisualMediaRequest`). No storage permission is requested and no gallery or media permission is added to the manifest. No external covers, music or notification access are used.
- The picked image is only read for the preview. On **Fertig**, `ArtPhotoStore` copies a downscaled version (max 1024 px edge, JPEG quality 88) to app-private `filesDir/widget_art/art_<widgetId>.jpg` using a temporary file and atomic replace. On API 26/27 the legacy decoder applies the EXIF orientation before saving; API 28+ uses `ImageDecoder`, which handles orientation itself. If an import fails, the previous photo stays intact. Palette colours are extracted from the copied bitmap and stored with the config. No original full-size image is kept.
- Per-instance config lives in a separate preferences file `surfskin_widget_art_config`. Removing a widget instance deletes its config and photo in `onDeleted`.

### Rendering and native views

- `ArtCanvasPainter` draws the artwork, typography and decorative type into one ARGB bitmap in dp coordinates and scales it to the widget size. Bitmap rendering is capped at `MAX_BITMAP_PIXELS = 300_000` and `MAX_BITMAP_DIMENSION = 1024` (about 1.2 MB at the cap) to avoid oversized launcher allocations. The bitmap has a generated `contentDescription` covering style (`Stil Cover/Poster/Editorial`), optional own photo (`mit eigenem Foto` for Cover/Editorial), state, subject, time, room, next lesson and cache age.
- Each RemoteViews layout contains only the artwork `ImageView` and a native `Chronometer` at the style-specific anchor. The countdown is live inside the launcher; no per-second polling is used. Cover and Editorial, and compact Poster, use the format `noch %s`; large Poster uses `%s` with a painted `NOCH`/`VOR SCHULE` label above the native digits. The `Chronometer` is hidden when no upcoming target exists.
- The whole widget taps through an explicit, immutable `PendingIntent` to the matching weekday in the native timetable (request codes `20100 + (widgetId & 0x1FFF)`, outside the classic weekday range; the explicit data URI still distinguishes every weekday and widget).
- Fonts: Space Grotesk (existing app font) and Instrument Serif (SIL OFL, licence under `app/src/main/assets/licenses/InstrumentSerif-OFL.txt`).
- Picker previews are static PNGs in `res/drawable-nodpi/widget_art_*`; widget metadata follows the same API 26 base + API 31 (`previewLayout`, cell sizes) split as the classic widgets.

### Verification for the Art widget

- Design drafts are under `docs/widget-art/drafts/` (Cover, Poster, Editorial in compact and large, plus the light-photo Cover and overview sheet). The drafts were committed separately in `b99fb8b`.
- `ArtModelAndTypographyTest` covers style parsing, config defaults, colour/luminance fallbacks, typography splits (including `Gemeinschaftskunde`), stale label selection and content description content.
- `ArtWidgetRobolectricTest` covers real `RemoteViews` inflation and rendering for all three styles (large and compact, with and without photo), hour-long countdown and narrow-tall Editorial cases, bitmap pixel/dimension limits, native `Chronometer` visibility/format/width, generated `contentDescription` (including style and photo state), real Photo Picker `importFromUri` through a content provider on API 26 (including preserved previous photo after a failed import), config/photo storage, palette extraction, manifest receiver/config activity attributes, API 26 inflation and provider lifecycle/cleanup.
- Rendered previews of Cover, Poster and Editorial (large, compact, with and without photo, plus narrow-tall Editorial and hour-long Poster/Editorial/Cover states) were rendered with Robolectric native graphics and visually inspected during implementation, including after the audit fixes.
- **Real-device QA (A142, Android 17, Nothing Launcher):** On the unlocked device the latest debug APK was installed with `adb install -r` (app data kept). The Art widget was already on the launcher next to the classic next-lesson, next-break and school-alarm widgets. In the current `FEIERABEND` state (`EK`, `2.11`, `Morgen · 07:55`), Cover (generative), Poster and Editorial were each rendered on the device and looked correct: status, time, subject, room and footer stayed readable in these inspected states and nothing was clipped there. Changing the style in the configuration activity updated the launcher widget immediately. The configuration screen was inspected in dark theme: style cards and descriptions showed; saving with **Fertig** worked; **Abbrechen** was visible but not tapped (system Back/Home were used and left the configuration unchanged).
- **Photo Picker on A142:** `Bild wählen` opened the Android Photo Picker. A gallery photo already on the device was imported, resized to 576×1024 px (max edge 1024) and stored in app-private `files/widget_art/art_54.jpg`; palette keys were saved and the widget description contained `mit eigenem Foto`. That imported photo was then removed with `Entfernen`, which deleted the stored image and cleared the image and palette keys. A separate pushed test image (`SurfSkinArtTest.jpg`) was never selected and was also deleted from the gallery. The widget was restored to its original Poster-without-photo configuration. Tapping the widget opened SurfSkin on `Dienstag` (the next school day) and Back returned to the launcher. `dumpsys appwidget` reported `views_bitmap_memory=1191152` bytes (~1.19 MB), within the bitmap cap.
- **Still unverified on A142:** adding a new Art instance through the Nothing Launcher picker and the configure-on-add path (the widget was already placed), live `Chronometer` placement and format, `Cache alt` on hardware (the cache was fresh), Cover over a bright photo (the photo import worked, but the palette colour effect was not visually inspected on the device and no light test photo was rendered on hardware), long subject names other than `EK` on hardware, compact layout (Nothing Launcher's grid does not expose it), resize, reboot recovery, large font scale, RTL and the light-theme configuration screen. The real timetable cache and device clock were not changed; final state: Poster without photo, no test image in the gallery.

## Weitere Art-Widgets: Stundenblöcke, Pausen-Sonne, Schulwecker, Wochenfries

Four additional Art widgets sit next to `Nächste Stunde Art`. They are independent entries in the picker (`… Art`), each has its own configure activity with an optional photo (Android Photo Picker, stored per instance in `ArtConfigStore`; without a photo the design works unchanged), use the same read-only cache and `WidgetScheduleEngine`, and draw each instance as a Canvas bitmap in its own fixed visual language. Today/Break/Week can be resized down to **110×60 dp**; **Schulwecker Art** can be shrunk to **40×40 dp (1×1)** (`minWidth/minHeight/minResizeWidth/minResizeHeight` 40dp) and keeps 2×2 as target cells. `ArtCanvasTier`: `MICRO` (<100 dp height), `COMPACT` (100–159 dp), `LARGE` (≥160 dp); alarm widths below 100 dp use the 1×1 time-only layout.

| Widget | Look | Target cells (API 31+) | Key details |
|---|---|---|---|
| `SurfSkin – Heutiger Stundenplan Art` | **Stundenblöcke** (Bauhaus) | 3×2 | Cool paper, hard black rules, subject colour bars, status chips. 2×1 shows exactly one large statement (running lesson, else next) with at most one short label (`danach: …` / `ab …`) on slightly muted cream; no header, no badge, no `+N`. Optional photo sits under a paper scrim. |
| `SurfSkin – Nächste Pause Art` | **Pausen-Sonne** | 3×2 | Deep teal, striped rising sun at bottom right, Instrument Serif Italic, butter countdown. A native `Chronometer` (`art_countdown`, `countDown=true`, format `%s`) sits at bottom left under a painted `IN`/`NOCH` label and is `GONE` without a target. Only ONE large number: the countdown while running, else the next break time; duration is small and labelled `DAUER` beside it, plus `BIS`/`BEGINN` time. Optional photo under a teal scrim. |
| `SurfSkin – Schulwecker Art` | **Weckzeit: Cover, Poster oder Editorial** | 2×2 | Three selectable styles per instance, all focused on the wake time: **Cover** (night-blue dawn sky or photo, Unbounded Extrabold, dawn disc), **Poster** (signal yellow, Anton, black footer band, never a photo) and **Editorial** (warm paper, Fraunces Black Soft, mounted framed photo or sunrise print). 1×1 shows only the time, huge and centred, in the chosen style font, with `contentDescription` `Schulwecker an/aus/Problem`; 2×1 and larger cards add a small status row and subordinated lesson/lead footer. Colour logic follows whether the alarm really rings: ON = coloured next wake time; OFF (switch off, holidays, weekend, no school today) = completely grey with the time it would ring if calculable (else `--:--`); enabled but missing exact-alarm permission or unarmed = grey with a small amber warning triangle and never coloured. No `Cache alt` appears in any size or description. Photo support: Cover and Editorial use it (full-bleed in Cover, framed in Editorial, greyscale when off/problem); Poster ignores it in every size. Configure optionally keeps the stored photo when the style changes. |
| `SurfSkin – Wochenplan Art` | **Wochenfries** | 4×3 | Ultramarine grid with five cream day tickets; lime for today, coral for change/cancellation, hatching for free/holiday. 4×3 and large cards use columns whose free space is filled by one colour block per lesson of the day (cancelled = light coral, struck through; change = dot). Smaller sizes switch to list rows; 2×2 uses a five-column count grid; 2×1 shows ONLY today: day, start–end, and changes. Optional photo under a royal-blue scrim. |

Technical notes:

- Request codes: today `21100 + (id & 0x1FFF)`, break `21200 + (id & 0x1FFF)`, week `21300 + (id & 0x1FFF)`; the alarm widget uses the existing `WidgetNavigation.alarmSettingsPendingIntent`. `Nächste Stunde Art` keeps `20100 + …`.
- `segmentLines` keeps ` · ` separators attached to their segment (no dangling separators at line edges). `isNaturalBreak` avoids splits before vowels/digraphs and raw consonant heaps such as `-tskunde`; `fitParagraphBlock`/`paragraphLines` keep every letter and keep lines inside the column.
- Bitmap limits (`300_000` px, `1024` px edge), corner clipping, accessibility `contentDescription` (including state, full subject names, stale cache as `Cache alt` for Today/Break/Week), explicit immutable `PendingIntent`s and the native break `Chronometer` match the Art rules above. Schulwecker Art deliberately never shows or announces `Cache alt`. No new dependencies were added; the three Schulwecker fonts (**Unbounded**, **Anton**, **Fraunces**, all SIL OFL 1.1) live as static instances in `res/font/` with license texts in `assets/licenses/` (`Unbounded-OFL.txt`, `Anton-OFL.txt`, `Fraunces-OFL.txt`).
- Resources: `widget_{today,break,alarm,week}_art.xml`, `widget_preview_{today,break,alarm,week}_art.xml`, static PNGs in `res/drawable-nodpi/widget_{today,break,alarm,week}_art_preview.png` plus the three style picker previews `widget_alarm_style_{cover,poster,editorial}.png`, base `res/xml/widget_*_art_info.xml` and API 31 `res/xml-v31/` metadata with `previewLayout` and target cells. `WidgetUpdate.refreshAll` refreshes all four variants together with the other widgets; classic widget behavior is unchanged.
- Rendered previews, size contact sheets (eight footprints from 110×60 to 320×220 dp) and state sheets (free/holiday/after school/no plan/stale, break phases, alarm phases, holiday/next week) are under `docs/widget-art/variants/` with a README.
- Widget deep links for the alarm (classic and Art) open the settings, scroll the alarm switch to the vertical middle, highlight it for 1.6 s (`AlarmSettingsFocus`, pure scroll-target helper) and switch nothing; normal openings leave `alarmFocusRequest` at 0 and show neither scroll nor highlight. Repeated taps re-trigger the focus.
- Photos: `BaseArtWidgetConfigureActivity` + shared `ArtConfigScreen` serve all four variants (and NextLesson); `ArtConfigStore.remove` runs in `onDeleted`. `android:configure` is set in base and v31 metadata, v31 adds `widgetFeatures="reconfigurable"`.
- Tests: `ArtVariantModelTest`, `ArtVariantRobolectricTest`, `AlarmSettingsFocusTest` and the env-gated `ArtQaGalleryTest` cover tiers/viewports, models and descriptions, alarm styles (distinct 1×1/large designs, style fonts, Poster ignoring photos in every size, style switch keeping the photo), alarm colour/grey/problem saturation, holidays/weekend/no-lesson grey states and possible wake times, warning labels, no `Cache alt`, 1×1 content descriptions, 2×1 and large footprints, optional photos (including grey off photos), week lesson blocks/2×1 today content, poster typography (`GEMEINSCHAFTS-` / `KUNDE`), bitmap limits, `Chronometer`, manifest/metadata/configure activities, API 26 inflation, provider lifecycle incl. config cleanup, and typography helpers.
- **Hardware status (Nothing A142, Android 17, Nothing Launcher, unlocked):** an earlier debug APK was installed with `adb install -r` (no prefs or clock changed) and all five Art providers (NextLesson plus the four new ones) were registered. In the launcher widget picker (`SurfSkin → IServ Plan`) the entries and previews appeared, including `SurfSkin – Schulwecker Art` (2×2), `SurfSkin – Heutiger Stundenplan Art` (3×2) and the top of `SurfSkin – Nächste Pause Art`. At that time `Schulwecker Art` still used the old Nachtuhr design; it was added, checked (`AUS` state with moon) and removed again, restoring the previous launcher state (one existing NextLesson Art widget). The new Cover/Poster/Editorial Schulwecker build has **not yet been placed on A142**; it is covered by Robolectric and rendered QA sheets until the device check after Teil B.
- **Still unverified on hardware:** the new Cover/Poster/Editorial Schulwecker (all footprints, photo on/off, style switch, 1×1 warning badge); placing `Heutiger Stundenplan Art`, `Nächste Pause Art` and `Wochenplan Art`; live break `Chronometer`; resize behaviour; long subject names; light theme; large font scale; RTL; reboot. These remain covered by Robolectric NATIVE rendering and image inspection only.

## Verification

- `testDebugUnitTest`: **403 tests, 0 failures, 0 errors, 0 skipped** (52 classes). This includes 29 `WidgetScheduleEngineTest` cases, 20 `WidgetRobolectricTest` cases, 20 older Art cases (`ArtModelAndTypographyTest`: 10, `ArtWidgetRobolectricTest`: 10) and 26 variant cases (`ArtVariantModelTest`: 8, `ArtVariantRobolectricTest`: 18).
- `WidgetRobolectricTest` runs on Robolectric 4.14.1 with real Android resources. It covers deterministic rendering of all five widgets (compact and expanded, in-class progress, weekend/holiday/empty/no-cache states, stale badges, night colours), alarm permission/unarmed states, real `RemoteViews` and preview layout inflation on API 34 and API 26, layout truncation attributes, minimum-size measurement without vertical clipping, explicit/immutable/unique PendingIntents, provider lifecycle (`onUpdate`, resize, disable one widget type while others remain), single transition alarm scheduling and cancellation, refresh receiver actions, manifest receiver registration, and API 31 vs API 26 provider metadata (including `res/xml-v31` attributes).
- `assembleDebug`: **BUILD SUCCESSFUL**, APK at `app/build/outputs/apk/debug/app-debug.apk`.
- `assembleRelease`: **BUILD SUCCESSFUL** with R8 minification and release lint-vital checks, unsigned APK at `app/build/outputs/apk/release/app-release-unsigned.apk`. It must be signed with the release key before distribution.
- `lintDebug`: **0 errors, 30 issues (27 warnings, 3 informational); 0 findings in widget code or widget resources.** The remaining items are pre-existing project-wide issues (dependency versions, existing manifest attributes, `BatteryLife`, `CustomX509TrustManager`, `ObsoleteSdkInt`, `MonochromeLauncherIcon`). The break Art layout uses `tools:ignore="RtlHardcoded"` only on the `Chronometer` because its root explicitly forces LTR to match the Canvas anchors, and `ArtPhotoStore` suppresses the framework `ExifInterface` lint hint for the API 26/27 fallback to avoid adding a new dependency.
- Dev environment note: builds used JDK 17; `gradle/gradle-daemon-jvm.properties` was moved aside only during Gradle runs and restored afterwards (as required by `AGENTS.md`).
