# SurfSkin Case Opening, Inventory, Collection & QR Trading — Integration Plan

> **Scope:** Session 1 analysis and architecture plan for integrating the collectible case-opening, inventory, collection, and offline QR trading system described in [FEATURE_SPEC.md](FEATURE_SPEC.md) into the existing `IServPlan` (`com.monkee.iservplan`) Android app.  
> **Git baseline:** `main` at `160b94a` (*Add feature specification for SurfSkin app*).  
> **Recommended project branch:** `feat/case-system` branched from `main`.

---

## a) Current Architecture & Integration Points

### Navigation & Screen Flow
- **`MainActivity.kt` (`AppNavigation`):** Two-screen root switcher (`Screen.Setup` ↔ `Screen.Main`) backed by `PrefsManager.isSetupComplete` and `PrefsManager.courses`. `IServPlanTheme` applies `MaterialTheme` using `isSystemInDarkTheme()`.
- **`SetupScreen.kt`:** Course selection & autocomplete UI for IServ timetable filtering.
- **`MainScreen.kt`:** Single `Scaffold` host containing:
  - `TopAppBar` ("Mein Stundenplan", date/cancellation/change status pills, re-filter, reload, Settings trigger).
  - Active courses quick-strip (`FilterChip`s + "Verwalten").
  - `AppSegmentedSwitch` (`VIEW_MODE_NATIVE = 0` `"Plan"`, `VIEW_MODE_WEB = 1` `"IServ"`, `VIEW_MODE_FEED = 2` `"Feed"`), hidden on auth pages (`/login`, `/auth/auth`).
  - Content `Box` holding the persistent `WebView` (never unmounted so session cookies & scroll survive tab switches) overlaid by `DoomscrollFeed` or `NativeWeeklyPlanView` when active.
  - `SettingsSheet` (`ModalBottomSheet`) with sub-views (`inHolidayMenu`, `inDebugMenu` labeled **Developer Options**).
  - `originalIservMode`: When enabled in Developer Options, hides all custom UI (`TopAppBar`, courses strip, mode switch, `NativeWeeklyPlanView`, `DoomscrollFeed`) and shows pure IServ with one floating `"Mein Design"` button.

### State Handling & Persistence (`PrefsManager.kt`)
- `PrefsManager` wraps `SharedPreferences("iservplan_prefs", Context.MODE_PRIVATE)`.
- Stores: `courses`, `discoveredCourses`, `discoveredSuggestionsJson`, `isSetupComplete`, `darkModeSkin`, `hideNavigation`, `autoNavigateToPlan`, `iservBaseUrl`, `alarmEnabled`, `alarmLeadMinutes`, `alarmEveningNoticeEnabled`, `alarmEveningHour/Minute`, `breakNotificationsEnabled`, `lastBackgroundSyncMillis/Status`, `cachedWeeklyLessonsJson`, `cachedPlanDate`, `redditMemesEnabled`, `redditWordFilterEnabled`, `originalIservMode`, `memeSubreddits`, `wednesdayAbConfig`, `holidays`.
- `DoomscrollFeedState` and `LazyListState` are hoisted in `MainScreen` so tab switches preserve scroll position and loaded items.

### Theme & Design Tokens (`ui/theme/`)
- `Color.kt`: Cobalt/Slate light & dark palettes (`DarkBackground = #0B0F17`, `DarkSurface = #111827`, `DarkSurfaceElevated = #1E293B`, `DarkBorder = #334155`), plus semantic status colors.
- `DesignTokens.kt`: `AppSpacing` (`xxs` 4dp – `xxl` 24dp), `AppRadius` (`xs` 6dp – `full` 999dp), `AppSizes` (`maxContentWidth = 640.dp`), `AppAnim` (`fastMs = 150`, `mediumMs = 240`), `AppTypography`.
- `AppComponents.kt`: Reusable `AppStatusPill`, `AppSegmentedSwitch`, `AppStateCard`, `AppSkeletonSchedule`, `AppSettingsToggleRow`.

### Where New Tabs & Entry Points Plug Into `MainScreen`
1. **Two New Tabs (`Inventory`, `Collection`):**
   - Extend `MainScreen` view modes: `VIEW_MODE_INVENTORY = 3` and `VIEW_MODE_COLLECTION = 4`.
   - Replace or adapt the 3-option `AppSegmentedSwitch` into a scrollable pill tab bar or compact 5-item `NavigationBar` / `AppSegmentedSwitch` (`Plan`, `IServ`, `Feed`, `Inventar`, `Sammlung`) so labels never clip on narrow screens.
   - Keep `originalIservMode` gating intact: when `originalIservMode == true`, all 5 tabs are hidden.
2. **Daily Case & Trading Entry Points:**
   - **Daily Case:** Prominent banner/card at the top of the `Inventar` tab (with live 24h countdown or `"OPEN CASE"` CTA) opening a full-screen `CaseOpeningModal` so the roulette animation has maximum screen real estate and 60 FPS isolation.
   - **Trading:** `"Tauschen"` (`TRADE`) action inside `Inventory` item detail sheet and a `"Trade / Scan"` header button in `Inventar` opening a dedicated `TradingSheet` / modal flow (`Create Trade`, `Scan QR`, `Incoming/Outgoing Offer`, `Review`, `History`).

---

## b) Local Storage Recommendation

| Criterion | Atomic JSON File (`filesDir`) | Room (SQLite) | Preferences DataStore |
| :--- | :--- | :--- | :--- |
| **New Dependencies** | **None** (uses built-in `org.json`) | 3+ deps (`room-runtime`, `room-ktx`, `ksp`) | 1 dep (`datastore-preferences`) |
| **Structured Lists & Nested Data** | Native (instances, history, trades) | Excellent (SQL tables & queries) | Poor (flat key-value only) |
| **Export / Import Backup** | **1:1 file copy / Share Sheet** | Requires separate JSON serializer | Requires separate JSON serializer |
| **Crash Safety** | High with `AtomicFile` (temp + rename) | High (SQLite WAL) | High (atomic proto/prefs) |
| **Performance (100–5,000 items)** | < 5 ms read/write in memory | < 5 ms indexed | Not suitable for large lists |

### Recommendation
- **Primary collectible/trade store ("Locker"):** **Versioned JSON file with atomic writes** (`CaseRepository` backed by a **single writer** using `androidx.core.util.AtomicFile` at `context.filesDir/surfskin_case_v1.json`, maintaining a `.bak` copy on every write).
  - Stores **locker data only**: `schemaVersion`, `playerId` (local UUID), `lastDailyClaimEpochMs`, `inventoryInstances` (each with unique `instanceId`, `itemId`, `acquiredAt`, `source`, `reservedByTradeId`), `openingHistory`, `pendingTrades`, `completedTrades`, `processedTradeIds`.
  - **Pure Kotlin core:** All locker, drop-table, daily-lock, and trade state logic lives in pure Kotlin (`org.json` + `java.time` + `SecureRandom`, with zero `android.*` imports) behind a small file-I/O interface so it is 100% testable via JVM unit tests.
  - **Zero new dependencies** (`org.json:json:20240303` is already in `testImplementation`), and makes local export/import trivial.
- **Settings:** Keep lightweight boolean/float preferences (`caseSoundEnabled`, `caseSoundVolume`, `caseReducedMotion`) in existing **`PrefsManager`** (`iservplan_prefs`).
- **Schema Versioning & Migration:**
  - Root JSON includes `"schemaVersion": 1`.
  - `CaseStoreMigrator.migrate(root: JSONObject)` runs sequential `when (version)` upgrades before deserializing; if a file is corrupted, fall back to `.bak` and surface a non-destructive warning instead of silently wiping inventory.
- **Export / Import Backup:**
  - **Scope:** Backup/export contains **locker data only** (`surfskin_case_v1.json`), **never `iservplan_prefs`** (courses, IServ URL, alarms, and Developer Options stay untouched).
  - Export via Android SAF (`ActivityResultContracts.CreateDocument("application/json")`) + Share Sheet.
  - Import via `OpenDocument`, validating `schemaVersion`, item IDs, and instance uniqueness, with an **explicit confirmation dialog** warning that existing local locker data will be overwritten and reminding the user that local-only data is lost if the app is uninstalled.

---

## c) Spec Requirements Adapted for Native Android

| Spec Requirement | Why It Does Not Fit Directly | Proposed Adaptation |
| :--- | :--- | :--- |
| **"Android-/Web-App", "Desktop Darstellung"** | Project is a native Jetpack Compose Android app (`minSdk = 26`, `targetSdk = 35`) with no web or desktop build target. | Use responsive `BoxWithConstraints` + `AppSizes.maxContentWidth` (`640.dp`) / adaptive grid columns so layouts scale cleanly from compact phones to tablets/foldables. |
| **"Hover-Sounds / Hover-Effekte"** | Touchscreens have no pointer hover in normal mobile usage. | Trigger subtle press-scale (`graphicsLayer`), Material ripple, and optional tap/focus sound + haptic feedback; also support pointer hover (`Modifier.hoverable`) if a mouse/stylus is connected. |
| **3D Weapon Viewer & 128 3D Models + PBR** | Android Compose has no built-in 3D engine; Filament/SceneView adds ~15–30 MB native `.so` size and shader complexity. | Render crisp 2D weapon artwork/silhouettes with rarity-tinted skin overlays and an interactive **2.5D tilt/parallax card** (`graphicsLayer { rotationX; rotationY; cameraDistance }` on drag) in the item detail modal. |
| **Desktop-style wide roulette** | Phone portrait width (~360–412 dp) fits ~3–4 item tiles simultaneously. | Use fixed-width item tiles (`112.dp` + `8.dp` gap) clipped to container width with a crisp center indicator needle, scaling cleanly to wider screens. |

---

## d) Required New Dependencies (Smallest Free Options)

1. **QR Code Generation & Camera Scanning (100% Apache-2.0, offline, smallest footprint):**
   - `com.google.zxing:core:3.5.3` (**Apache-2.0**, ~550 KB, pure Java) — generates QR `BitMatrix` → `Bitmap` AND decodes `PlanarYUVLuminanceSource` frames from CameraX `ImageAnalysis` (avoids needing Play Services or ML Kit!).
   - `androidx.camera:camera-core:1.4.0`, `camera-camera2:1.4.0`, `camera-lifecycle:1.4.0`, `camera-view:1.4.0` (**Apache-2.0**) — lifecycle-aware camera preview + `ImageAnalysis` for in-app QR scanning (`CAMERA` permission in `AndroidManifest.xml`).
2. **Animation, Sound, Crypto, Compression:**
   - **No new dependencies:** Compose `Animatable` + `Canvas`, Android `SoundPool` + `AudioAttributes`, `java.security.SecureRandom`, `java.security.MessageDigest` (SHA-256), `java.util.zip.Deflater`/`Inflater`, and `org.json`.

---

## e) Animation & Sound Plan

### Case-Opening Animation (60 FPS, Fair & Deterministic)
1. **Pre-determination & Persist Before Animation:** On `OPEN CASE` tap (guarded by an `isOpening` mutex flag + 24h lock check), `CaseEngine.rollDailyCase()` uses `SecureRandom` + configurable `DropTable` weights to select the single winning `ItemDefinition`, and the **reward and `lastDailyClaimEpochMs` timestamp are persisted before the animation starts** via the single-writer `CaseRepository` (atomic write + `.bak` copy). An app crash or Skip mid-animation can never lose or re-roll the reward.
2. **Roulette Strip Construction:** Build a list of ~55 `ItemDefinition`s with the pre-determined winner placed at fixed index `48` and a small random sub-tile landing offset (`±28%` of tile width) so it never feels robotic.
3. **Single-Driver Motion:** Animate a single `Animatable<Float>` from `0f` to `targetOffsetPx` using `CubicBezierEasing(0.10f, 0.90f, 0.20f, 1.0f)` (~4.5s normal, ~6.0s for `Covert` / `Special`). Render visible tiles using `graphicsLayer { translationX = ... }` with pre-cached bitmaps/vector painters to guarantee 60 FPS and zero layout re-measures.
4. **Synchronized Ticks:** Whenever `floor(currentOffset / tilePitchPx)` advances, fire the tick sound (`SoundPool`) and a subtle center-needle kick.
5. **Rarity Reveal & Controls:** Upon stop, play rarity-specific reveal sound + glow/particle burst (`Consumer` subtle → `Special / Extraordinary` dramatic) and present the large item detail card for user acknowledgement. Include a **Skip** button (jumps to reveal) and **Reduced Motion** mode (short 350ms crossfade).

### Sound Plan (`SoundPool`, Local Assets Only)
- Manage via a singleton `CaseSoundEngine(context, prefsManager)` using `SoundPool` (`maxStreams = 8`, `USAGE_GAME`, `CONTENT_TYPE_SONIFICATION`).
- Preload 10 local `.ogg` or `.wav` files in `app/src/main/res/raw/` — either **generated/synthesized** or **CC0-licensed**, with **all sound licenses and sources recorded** in `docs/LICENSES.md` (no Valve/CS audio):
  1. `sfx_click` (button click)
  2. `sfx_chest_appear` (chest focus/anticipation)
  3. `sfx_chest_open` (mechanical latch + lid open)
  4. `sfx_roulette_start` (whoosh/start)
  5. `sfx_tick_fast` / `sfx_tick_slow` (or pitch-modulated `sfx_tick` based on velocity)
  6. `sfx_stop` (final lock-in)
  7. `sfx_reveal_common` / `sfx_reveal_rare` / `sfx_reveal_legendary` (rarity-tiered reveals)
  8. `sfx_hover` (subtle focus/card tap)
- Respect `caseSoundEnabled` and `caseSoundVolume` (`0f..1f`) stored in `PrefsManager`.

---

## f) Asset Plan

- **RETROFLESHED Arsenal – 128 FREE 3D Guns License Gate:**
  - Only a third-party web search summary has been seen so far (reporting free commercial/personal use, modification inside built apps, no asset-pack redistribution, and CC0 SFX); the **actual license file from the RETROFLESHED distribution has not yet been read directly**.
  - **Strict Rule:** **No RETROFLESHED assets will be imported until its actual license file is read and quoted verbatim in this plan.**
- **Baseline Art Plan:**
  - Start with **original 2D stylized weapon silhouettes & Compose-drawn/vector skin cards** (`WeaponArtwork` + pattern overlays + distinct SurfSkin visual identity, zero Valve/CS logos or designs), keeping APK size small and avoiding any 3D engine bloat.
  - Structure `ItemCatalog` cleanly so pre-rendered 2D art (or verified RETROFLESHED renders if/when its license file is read and quoted) can be plugged in later without changing data models.

---

## g) QR Trading Protocol & Honest Security Limits

### Compact Versioned Payload (`v = 1`, Deflate + Base64url + 8-Byte SHA-256)
```json
{
  "v": 1,
  "t": "OFFER",
  "tid": "uuid-v4",
  "sid": "player-uuid",
  "it": [{"i": "inst-uuid", "d": "wk_slate_01"}],
  "cit": [{"i": "inst-uuid-2", "d": "wk_cobalt_09"}],
  "ca": 1796600000000,
  "ea": 1796600900000,
  "ph": "sha256-base64url-of-prev-msg"
}
```
- **Wire encoding:** Compact UTF-8 JSON compressed with `Deflate`, suffixed with the first **8 bytes of SHA-256** of the compressed payload, and encoded as **Base64url** (no padding). Target size is well under ~1500 bytes even for 5-vs-5 trades.
- **Message types (`t`) & Modes (`m`):**
  - `SECURE` (4 Scans, default when `m` is omitted): `OFFER` (Step 1, A→B) → `COUNTER` (Step 2, B→A) → `ACCEPT` (Step 3, A→B) → `RECEIPT` (Step 4→5, B→A).
  - `QUICK` (Schnelltausch, 2 Scans, `m = "QUICK"`): `OFFER` with `w` (`wants`: `[{"d": itemId, "q": quantity}]`, max 5 items total) (Scan 1, A→B) → `RECEIPT` with B's delivered `cit` instances (Scan 2, B→A). B must fulfill `wants` using unreserved, non-`ItemSource.DEBUG` instances (oldest first) and applies the swap immediately at Scan 1; A verifies `prevHash` + exact `wants` match at Scan 2.
- **Limits & expiry:** Max **5 items per side**, default **15-minute** expiry (`ea = ca + 900_000 ms`), `ph` links each reply via SHA-256 hash to the immediately preceding message, and `decode` enforces a hard payload size cap (`4096` encoded bytes / `16_384` decompressed bytes).
- **File Fallback:** Exact same JSON/payload schema can be exported/shared via Android Share Sheet & `OpenDocument` file picker if needed.

### Local Trade State Machine (`PlayerData` Schema 4)
- **Reserved Items (`reservedByTradeId`):** Items offered in `OFFER` or `COUNTER` are locked (`reservedByTradeId = tid`) so a single instance can only be reserved in one open trade at a time.
- **Receipt & Replay Prevention:** Finalization on B (`ACCEPT`→`RECEIPT` in `SECURE`, or `OFFER`→`RECEIPT` in `QUICK`) and on A (`RECEIPT`) records `tid` in `processedTradeIds` (bounded set) and appends a `TradeHistoryRecord` (storing `mode`, `wants`, and `receiptPayload` so `RECEIPT` can be re-displayed).
- **Cancelation & Expiry Cleanup:** Canceling an open trade before finalization or running `cleanupExpired(now)` releases `reservedByTradeId` locks back to `null`.

### Honest Security Limitations (To Document in UI & Docs)
- Because SurfSkin has **no central server** and **no backend**, **the protocol is NOT atomic** and **is NOT as secure as server-authoritative trading**:
  - **Non-atomic finalization (`SECURE` Step 4/5 & `QUICK` Scan 1/2):** In both modes, Responder B applies the swap locally and generates a `RECEIPT` QR before Initiator A scans it. In `QUICK` mode, B swaps immediately at Scan 1; if that `RECEIPT` never reaches A, B already possesses A's items while A's items unlock again after expiry — creating a **duplicate of A's items** across the two devices. Only trade with trusted friends.
  - **Checksum limits:** The appended 8-byte SHA-256 checksum detects transmission errors and naive payload corruption/tampering, **but does NOT prove that offered items actually exist on the sender's device or that the sender is honest**.
  - **Backup/client tampering:** A modified client, restored `.json` backup, or parallel trade on a cloned device can also duplicate items locally.

---

## h) Phased Implementation Task List (One Session per Step)

1. **Item & Rarity System:** Define `ItemRarity`, `ItemCategory`, `ItemDefinition`, `ItemInstance`, `DropTable`, and `ItemCatalog` (with transparent drop weights).  
   *Done when:* JVM unit tests verify drop-weight sum, `SecureRandom` distribution sanity, and catalog ID uniqueness.
2. **Local Atomic Storage & Migrations:** Implement pure-Kotlin `CaseRepository` with a single writer (`AtomicFile` at `context.filesDir/surfskin_case_v1.json` + `.bak`), `schemaVersion = 1`, `processedTradeIds`, and `PrefsManager` settings (`caseSoundEnabled`, `caseSoundVolume`, `caseReducedMotion`).  
   *Done when:* JVM unit tests verify save/reload persistence, migration path, and corrupt-file `.bak` fallback.
3. **Daily Case Engine & 24h Lock:** Implement pure-Kotlin `DailyCaseManager` (24h local cooldown, single-roll guard, countdown math, opening history, persisting reward + timestamp before animation). Explicitly document local-clock limitation.  
   *Done when:* JVM unit tests verify 24h lock, double-claim rejection, pre-animation persistence, and countdown formatting.
4. **Case-Opening Roulette Animation:** Build `CaseOpeningModal` (chest anticipation → lid open → 60 FPS `Animatable` roulette strip → pre-determined landing → rarity reveal + Skip + Reduced Motion).  
   *Done when:* Manual device test confirms 60 FPS scroll, exact center landing on pre-rolled item, and no duplicate grant on rapid taps.
5. **Sound Design (`SoundPool`):** Generate or bundle 10 local CC0 `.ogg`/`.wav` assets in `res/raw/` with all licenses recorded in `docs/LICENSES.md`, implement `CaseSoundEngine`, sync ticks & reveals with animation, and add Settings controls.  
   *Done when:* Sounds fire in sync during opening on device and respect mute/volume prefs.
6. **Inventory Tab & 2.5D Detail View:** Add `Inventar` tab to `MainScreen`, category/rarity/name/duplicate filters, item count badges, and interactive 2.5D tilt item detail sheet.  
   *Done when:* Inventory persists across app restarts and filters/sorts accurately in unit & device tests.
7. **Collection Tab & Progress Tracking:** Add `Sammlung` tab showing owned vs. dimmed missing items, overall `X / N` progress, and per-type/per-rarity completion bars.  
   *Done when:* Progress counters update immediately after opening a Daily Case.
8. **QR Generation & CameraX/ZXing Scanner:** Add `zxing:core` + CameraX dependencies, `QrCodeGenerator`, and `QrScannerSheet` with `CAMERA` permission handling and payload size cap.  
   *Done when:* Device A generates a QR code and Device B (or test image) decodes it cleanly.
9. **QR Trade Offer / Counter-Offer Flow:** Implement `TradePayload` serialization, SHA-256 checksum, expiry, item reservation (`reservedByTradeId`), and all required Trade UI views (`Create`, `Scan`, `Incoming`, `Outgoing`, `Review`, `Expired`, `Invalid`).  
   *Done when:* JVM unit tests cover expiry, malformed payloads, checksum mismatch, and reserved-item rejection.
10. **Local Trade Finalization, Receipt QR & File Share Fallback:** Complete 5-step confirmation commit with `"receipt"` QR, `processedTradeIds` replay guard, `Trade History` view, and JSON export/Share Sheet/file import fallback.  
    *Done when:* Full two-device QR trade + aborted trade + replay rejection pass end-to-end.
11. **Locker Export/Import Backup & Final QA:** Add locker-only (`surfskin_case_v1.json`, never `iservplan_prefs`) backup export/import with overwrite warning, regression-test all existing IServ/Plan/Alarm/Feed features, and update docs.  
    *Done when:* Existing 13 unit tests + new case/trade tests pass and export → wipe → import restores exact locker without touching `iservplan_prefs`.

---

## i) Risks to Existing App & Mitigations

| Risk | Mitigation |
| :--- | :--- |
| **Tab bar overflow on narrow phones** (`Plan`, `IServ`, `Feed`, `Inventar`, `Sammlung`) | Use compact icon+label tabs or scrollable pill strip / `NavigationBar` with `maxLines = 1`; test on 360dp width. |
| **Breaking `WebView` session or `Mein Plan` / `Alarm` logic** | Keep `WebView` mounted in `MainScreen`; isolate all case/trade state in `CaseRepository` separate from `PlanParser`/`SchoolAlarmScheduler`. |
| **Breaking `originalIservMode`** | Gate all new tabs/modals behind `!originalIservMode` so pure IServ mode remains clean. |
| **APK bloat & OOM on weaker devices** | Avoid 3D engine & raw 3D assets; use lightweight 2D vector/WebP art and `SoundPool` instead of `MediaPlayer`. |
| **Corrupting existing `PrefsManager` data** | Only add new preference keys; never alter existing timetable/alarm/feed keys. |
