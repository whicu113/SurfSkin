## Disclaimer

This is an independent, community-developed hobby project.

This project is not affiliated with, endorsed by, sponsored by, or associated with IServ GmbH in any way.

IServ is a registered trademark of IServ GmbH. All trademarks and other third-party rights belong to their respective owners.


# IservSkin (`IServPlan`)

Android app (`com.monkee.iservplan`) providing a personalized timetable viewer, smart school alarm, break reminders, and an optional Wikipedia/Reddit doomscroll feed around AMG Stuttgart's IServ portal.

> **For AI Agents:** Read [AGENTS.md](AGENTS.md) before modifying code — it documents the architecture, CSP/DOM constraints, alarm math, feed internals, and verification status.

## Features

- **Mein Plan:** Native Material 3 timetable view filtered to your selected courses (case-strict for Leistungsfach vs. Basisfach, with teacher disambiguation), plus `Schulbeginn` summary and cancellation badges.
- **IServ WebView:** Skinned live IServ timetable using CSP-safe `adoptedStyleSheets` injection.
- **Smart School Alarm & Break Reminders:** Exact `AlarmManager.setAlarmClock` wake-up alarms based on your actual first non-cancelled lesson, 22:00 evening confirmation, pre-alarm morning sync, and opt-in break notifications.
- **Feed (`DoomscrollFeed`):** Endless German Wikipedia summary feed (`MediaWiki Action API` batch requests).
- **SurfSkin Case Opening, Inventory, Collection, QR Trading & Backup:** Local-only collectible system (`Inventar` & `Sammlung` tabs) with 24h Daily Case, synthesized WAV sound effects, offline QR trading (`SECURE` 4-scan & `QUICK` 2-scan), and locker-only JSON backup/restore. See [docs/CASE_SYSTEM.md](docs/CASE_SYSTEM.md) for details and honest limitations.
- **Developer Options:** Accessible via Settings (`Einstellungen` → `Developer Options`):
  - Toggle **Reddit-Memes im Feed** (off by default on fresh installs).
  - Add/remove custom subreddits (pre-selected defaults: `r/wholesomememes`, `r/memes`). Uses `old.reddit.com` with automatic fallback to `meme-api.com`.
  - Live system diagnostics and test triggers for alarms, evening confirmation, break reminders, and background sync.

## Build & Test (Windows PowerShell)

Open the project in Android Studio, or build/test/install from the command line:

```powershell
# Run JVM unit tests and install debug APK on connected ADB device
.\gradlew.bat testDebugUnitTest installDebug --console=plain
```
