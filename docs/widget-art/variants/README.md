# Weitere Art-Widgets – Bilder und Prüfstände

Vier zusätzliche Art-Widgets neben **Nächste Stunde Art**. Jedes hat eine eigene, feste Bildsprache und bleibt bewusst kleiner als die bisherigen 3×2-Karten: Alle vier sind ab **110×60 dp** nutzbar und frei in der Größe veränderbar (Mindestgröße 110×60 dp).

| Widget | Picker-Name | Bildsprache | Zielzellen (API 31+) | Vorschau |
| --- | --- | --- | --- | --- |
| Heutiger Stundenplan Art | `SurfSkin – Heutiger Stundenplan Art` | **Stundenblöcke** (Bauhaus) | 3×2 | `preview_today.png` |
| Nächste Pause Art | `SurfSkin – Nächste Pause Art` | **Pausen-Sonne** | 3×2 | `preview_break.png` |
| Schulwecker Art | `SurfSkin – Schulwecker Art` | **Nachtuhr** | 2×2 | `preview_alarm.png` |
| Wochenplan Art | `SurfSkin – Wochenplan Art` | **Wochenfries** | 4×3 | `preview_week.png` |

Die Vorschauen sind echte Robolectric-NATIVE-Renderings derselben Painter, die auch auf dem Gerät zeichnen. Sie liegen zusätzlich als statische Picker-PNGs unter `app/src/main/res/drawable-nodpi/widget_*_art_preview.png`.

## Dateien

- `preview_{today,break,alarm,week}.png` – Picker-Vorschauen (480×320, 480×320, 320×320, 640×480 px; @2x).
- `sheet_{today,break,alarm,week}.png` – Größentests in acht Formaten: 110×60, 180×60, 110×120, 180×120, 160×160, 250×150, 250×180, 320×220 dp. Zeigt Mikro-, Kompakt- und Groß-Layout (Tier-Grenzen bei 100 dp und 160 dp Höhe).
- `states_{today,break,alarm,week}.png` – Zustände: freier Tag/Feiertag/Feierabend/kein Plan/„Cache alt“, Pausenphasen (vor der Pause, Pause, Schulschluss, Wochenende), Wecker (aktiv/geplant, aus, Berechtigung fehlt, nicht scharf, kein Termin, „Cache alt“), Wochenplan (Ferien, kein Plan, nächste Woche, „Cache alt“).

## Gestaltung

- **Heutiger Stundenplan – Stundenblöcke:** kühles Papier, harte schwarze Regeln, Fachfarben-Balken, Status-Chips, großer Fokusblock bei 2×1 mit blauem „+N“-Tag. Lange Fächer wie `Gemeinschaftskunde` werden einzeilig verkleinert oder sauber getrennt, nie abgeschnitten.
- **Nächste Pause – Pausen-Sonne:** tiefes Teal, gestreifte aufgehende Sonne unten rechts, Instrument Serif Italic, Butter-Countdown. Der Countdown ist ein natives `Chronometer` unten links mit gemaltem `IN`/`NOCH`-Label (Format `%s`).
- **Schulwecker – Nachtuhr:** Indigo-Nachthimmel mit Sternen, große analoge Alarmuhr mit Zeigern auf der echten Weckzeit, Glocke und Beine; bei „AUS“ ein Mond. Breite Karten zeigen die Uhr links, schmale oben zentriert. `NÄCHSTER SCHULTAG` bzw. `MORGEN` ersetzt das irreführende Engine-Label an Wochenenden und Ferien.
- **Wochenplan – Wochenfries:** Ultramarin-Raster, fünf cremefarbene Tages-Tickets, Lime für heute, Koralle für Änderung/Entfall, Schraffur für frei/Ferien. 4×3 zeigt Spalten mit vollständigem Fach, kleinere Größen Listenzeilen; 2×2 ein 5-Spalten-Zählerraster, 2×1 ein Wochenstreifen.

## Technische Hinweise

- Keine Konfigurations-Activity, keine Fotos, keine neuen Abhängigkeiten oder Schriften (Space Grotesk, Inter, Instrument Serif/Italic sind bereits eingebunden).
- Gemeinsame Datenlogik bleibt `WidgetScheduleEngine` (unverändert); die vier Varianten nutzen eigene Provider, Modelle, Painter und Renderer.
- Canvas-Bitmaps bleiben unter ~300.000 px und 1024 px Kantenlänge; jede Bitmap hat eine vollständige `contentDescription`; Tap-Ziele sind explizite, immutable `PendingIntent`s.
- Request-Codes: Heute `21100 + (id & 0x1FFF)`, Pause `21200 + …`, Woche `21300 + …`, Schulwecker nutzt das bestehende Alarm-Einstellungs-Intent. „Nächste Stunde Art“ bleibt unverändert.
- Tests: `ArtVariantModelTest` (7) und `ArtVariantRobolectricTest` (11) decken Modelle, alle Größen und Zustände, Bitmap-Limits, `Chronometer`, Beschreibungen, Metadaten, API 26, Provider-Lifecycle, Trennlogik und die Text-/Badge-Grenzen des 110×60-Headers im Heute-Widget ab.

## Prüfstatus

- Vollständige Unit-/Robolectric-Suite, Lint, Debug- und Release-Build sind grün (siehe `docs/WIDGETS.md`).
- Alle Größen und Zustände wurden als NATIVE-Renderings visuell geprüft.
- **Auf dem Nothing A142 (Android 17, Nothing Launcher) geprüft:** Debug-APK mit `adb install -r` installiert (Prefs und Uhr unverändert). Alle fünf Art-Provider sind registriert. Im Picker erschienen die neuen Einträge mit Vorschau und Beschreibung (`Schulwecker Art` 2×2, `Heutiger Stundenplan Art` 3×2, Anfang von `Nächste Pause Art`). `Schulwecker Art` wurde per **Add widget** hinzugefügt, auf dem Homescreen im Zustand `AUS` korrekt gerendert (Mond, `AUS`, `WECKER AUS`, Zeile für morgen `Weihnachtsferien`, `In SurfSkin aktivieren`); langes Drücken zeigte **Remove** und **Resize**. Danach wieder entfernt; der vorherige Launcher-Zustand ist wiederhergestellt.
- **Noch nicht auf Hardware geprüft:** Platzieren von `Heutiger Stundenplan Art`, `Nächste Pause Art` und `Wochenplan Art`, Live-`Chronometer`, Resize, lange Fachnamen, helles Thema, große Schriftgrößen, RTL und Neustart. Dafür gelten nur die Robolectric- und Bildprüfungen.
