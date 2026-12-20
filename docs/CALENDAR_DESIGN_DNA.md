# Calendar 2.0 – SurfSkin Design DNA

Reference: dark Tagesband ("Plan") captured on A142 on 20.12.2026 (system screenshot, not committed)
and tokens in `ui/theme/Color.kt`, `ui/theme/DesignTokens.kt`, `ui/screens/TagesbandScreen.kt`.

## Look and feel

Almost-black canvas, large bold Space Grotesk headings, horizontal weekday/date selector with rounded
dark tiles, white outline on the selected date, bright neon lime/pink subject cards with dark ink text,
large rounded rectangular cards, a thin vertical rail with start times on the left, generous spacing,
minimal decoration.

## Palette (dark Tagesband, mirrored as CSS custom properties)

| CSS variable | Color.kt token | Hex |
| --- | --- | --- |
| `--cal-bg` | `TagesbandBgDark` | `#0E0F12` |
| `--cal-ink` | `TagesbandInkDark` | `#F2F2EE` |
| `--cal-text-secondary` | `TagesbandTextSecondaryDark` | `#9BA0AA` |
| `--cal-text-subtitle` | `TagesbandTextSubtitleDark` | `#C4C8D0` |
| `--cal-rail` | `TagesbandRailDark` | `#2C3038` |
| `--cal-tab-bar` | `TagesbandTabBarDark` | `#17191D` |
| `--cal-border` | `TagesbandTabBorderDark` | `#262930` |
| `--cal-day-inactive` | `TagesbandDayInactiveDark` | `#22252C` |
| `--cal-cancel-stripe-bg` | `TagesbandCancelStripeBgDark` | `#1E2026` |
| `--cal-cancel-stripe-fg` | `TagesbandCancelStripeFgDark` | `#2D313B` |
| `--cal-cancel-text` | `TagesbandCancelTextDark` | `#9BA0AA` |
| `--cal-pause-border` | `TagesbandPauseBorderDark` | `#4A4E58` |
| `--cal-friend-lesson` | `TagesbandFriendLessonDark` | `#D8DADF` |
| `--cal-white` | selected outline (Compose `Color.White`) | `#FFFFFF` |
| `--cal-green` | `SubjectGreen` | `#1FBF75` |
| `--cal-orange` | `SubjectOrange` / `BrandPrimaryDark` | `#FF7A1A` |
| `--cal-violet` | `SubjectViolet` | `#6A47FF` |
| `--cal-pink` | `SubjectPink` | `#FF4D8D` |
| `--cal-blue` | `SubjectBlue` | `#2D8CFF` |
| `--cal-cyan` | `SubjectCyan` | `#00B8D9` |
| `--cal-lime` | `SubjectLime` | `#A3D900` |

Event card colors rotate deterministically over `lime, pink, blue, violet, orange, green, cyan`.
Text on cards follows the Tagesband contrast rule (verified in `TagesbandLayoutTest`): violet gets
white text, every other subject color gets ink `#111111` (contrast >= 4.5:1). Cancelled events use the
dark diagonal-stripe surface with an "ABGESAGT" pill; do not use those stripes for normal cards.

`CalendarSkinStyleTest` checks every CSS variable against the compiled Compose color constants, so
the stylesheet cannot drift from `Color.kt`.

## Typography

- Display day heading: Space Grotesk bold, phone ~38–44 px, tight tracking (`-0.02em`), ink.
- View/month title: Space Grotesk bold 22–24 px.
- Card title: Space Grotesk bold 22–24 px (day), compact 10.5–13 px in week/month blocks.
- Meta (time, room, category): Inter 12–14 px, on bright cards ink at 75–85% opacity.
- Section labels: Inter 11–12 px, uppercase, letter spacing 0.08em, secondary color.
- Supporting text: Inter 13–15 px / 1.4 line height, subtitle color.

## Shape, spacing, proportions

- Radii: day tiles 14 px, event cards 18 px, large panels/sheets 24 px, inputs/buttons 12–14 px,
  pills 999 px. Cards on the timeline start at 72 px from the left (46 px time axis + rail + gap).
- Side padding 20 px; date tile height 60 px, gap 6 px; day-bar→title 18 px; subtitle→timeline 30 px.
- Timeline: 1.25 px per minute reference; minimum block height 44 px; card padding 16 px / 12 px.
- Day cards show: large title, room/location top-right, category/label bottom-left, time range
  bottom-right (mirrors Tagesband `s3 / Raum SH1 / Sport / 07:55–08:40`).
- Week view: 7 equal day columns with a 34–38 px hour gutter, hour rows 54–60 px; event blocks are
  positioned by start/end minutes and split into lanes on overlap. Not a shrunk desktop grid.
- Month view: weekday header + 5–6 week grid; rounded day tiles with day number top-left, up to three
  colored event bars/pills, "+N" overflow; today accent, selected day white outline.
- Touch targets >= 44 px; bottom padding includes `env(safe-area-inset-bottom)`.
- Sheets/modals: dark `#17191D` surface, 24 px top radius, drag handle, backdrop `rgba(0,0,0,.6)`.

## Motion & states

- Fast 150 ms / medium 240 ms cubic-bezier(0.2, 0, 0, 1); only fades and short translate/slide on
  overlays, view change and toast. Respect `prefers-reduced-motion` and disable transitions when
  reduced motion is set. No decorative loops.
- Loading: skeleton cards in Tagesband shapes (subtle pulse only if motion allowed).
- Empty: large friendly icon/title/explanation plus "Neuer Termin" action.
- Error: card with message, "Erneut versuchen" and "Original IServ anzeigen" fallback.
- Copy: German, short, direct, informal only where existing screens use "du" (we use neutral
  "Termin"/"Termine", actions "Erstellen", "Speichern", "Löschen", "Abbrechen").
