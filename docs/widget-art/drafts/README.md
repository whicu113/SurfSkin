# Nächste Stunde Art – PNG-Entwürfe V1

Status: Entwürfe für die Stil-Auswahl. Kein App-Code geändert, keine Provider, keine Layouts.
Vergleichsstand „Klassisch“ bleibt `e3b9818`.

## Beispieldaten

- Fach: `Gemeinschaftskunde`, Kurs-Key `gemeinschaftskunde`
- Fachfarbe: Violett `#6A47FF` (Fachfarben-Index 2)
- Lehrkraft / Raum: `Hr · Raum 2.11`
- Zeit: `11:30–12:15`, laufend, Fortschritt `62 %`, Countdown `noch 17:06`
- Danach: `Mathematik · 12:20`

## Dateien

| Datei | Inhalt |
| --- | --- |
| `next_lesson_art_cover_large.png` | Cover, groß, 1200×800, generatives Cover |
| `next_lesson_art_cover_compact.png` | Cover, kompakt, 720×480 |
| `next_lesson_art_cover_large_lightphoto.png` | Cover, groß, mit hellem Foto; Akzentfarbe aus Bild abgeleitet |
| `next_lesson_art_poster_large.png` | Poster, groß, 1200×800 |
| `next_lesson_art_poster_compact.png` | Poster, kompakt, 720×480 |
| `next_lesson_art_editorial_large.png` | Editorial, groß, 1200×800 |
| `next_lesson_art_editorial_compact.png` | Editorial, kompakt, 720×480 |
| `next_lesson_art_preview_sheet.png` | Übersichtsblatt aller Entwürfe |

## Gestaltungsidee je Stil

- **Cover:** vollflächiges generatives Cover (Sonne, Ringe, Halbtonraster, Wellenbänder, Körnung), dunkler Verlauf unten. Fach als großer Songtitel, Lehrkraft/Raum als Interpretenzeile, Abspielbalken, Countdown. Mit eigenem Foto wird das Bild zur Fläche; Akzent und Scrim kommen aus dem Bild.
- **Poster:** flaches Violett, schwarzer Schweizer Rasteraufbau. Zweizeiliger übergroßer Fachname, harter Abspielbalken, große Weckzeit analoge Countdown-Typo. Keine Verläufe, nur Druckkörnung.
- **Editorial:** warmes Papier, Instrument Serif (Regular + Italic), viel Weißraum, gerahmte Cover-Abbildung wie eine Magazinseite, Haarlinien. „Cache alt“ steht als bernsteinfarbene Randnotiz.

## Selbstprüfung und Verbesserungen in V1

- **Poster kompakt:** „NOCH“ über der Countdown-Zahl war gedrängt und fast an `12:15` geklebt; Label entfernt, Countdown größer und mit Abstand gesetzt.
- **Poster groß:** `KUNDE` war nicht breit genug und der Fußbereich hing zu hoch; zweite Zeile auf volle Satzbreite vergrößert (349 px), Unterblock tiefer gesetzt, mehr Luft zu `NOCH`.
- **Cover mit hellem Foto:** oberer Scrim und Textdeckkraft erhöht, damit `11:30 – 12:15` und `LÄUFT` auch auf sehr hellem Bild in unter zwei Sekunden lesbar bleiben.
- **Lange Namen:** `Gemeinschaftskunde` bleibt in allen Stilen und Größen vollständig lesbar; keine Ellipse, kein Abschneiden.
- **Dateigrößen:** PNGs auf 256 Farben quantisiert (Körnung bleibt sichtbar), alle Einzelbilder unter 250 KB, Übersichtsblatt ca. 700 KB.

## Technische Hinweise für die spätere Umsetzung

- Schriften: Space Grotesk und Inter sind bereits im Projekt; Instrument Serif ist OFL 1.1 (Regular + Italic) und wird beim Bau mit Lizenztext eingebunden.
- Countdown wird natives `Chronometer`, Klickziele bleiben nativ, Grafik per Canvas-Bitmap mit `contentDescription`.
- „Cache alt“ ist in Editorial groß als Randnotiz gezeigt; in Cover und Poster ist dafür ein kleiner bernsteinfarbener Marker in der Meta-Zeile vorgesehen.
- Entwürfe zeigen nur „Nächste Stunde Art“; die anderen vier Art-Widgets folgen erst nach separatem Okay.

## Offen

Stil-Auswahl durch den Nutzer: **Cover**, **Poster**, **Editorial** oder alle drei als wählbare Stile.

## Weitere Entwurfsrunden

- [`schulwecker/`](schulwecker/README.md) – Schulwecker Art: Cover/Editorial und die Poster-Kandidaten in `poster_v2/` (gewählt: **A – Signal / Anton**, im App-Code umgesetzt); `archiv_doto/` ist verworfen.
- [`teil_b/`](teil_b/README.md) – Teil B: Heute, Pause und Woche in Cover / Poster / Editorial (noch nicht gebaut, wartet auf Freigabe).
