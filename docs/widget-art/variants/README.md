# Weitere Art-Widgets – Bilder und Prüfstände

Vier zusätzliche Art-Widgets neben **Nächste Stunde Art**. Jedes hat eine eigene, feste Bildsprache und bleibt bewusst kleiner als die bisherigen 3×2-Karten: Heute/Pause/Woche sind ab **110×60 dp** nutzbar, **Schulwecker Art** lässt sich bis **40×40 dp (1×1)** verkleinern. Alle vier sind frei in der Größe veränderbar und haben eine eigene Konfiguration für ein optionales Foto (ohne Foto funktioniert das Design unverändert).

| Widget | Picker-Name | Bildsprache | Zielzellen (API 31+) | Vorschau |
| --- | --- | --- | --- | --- |
| Heutiger Stundenplan Art | `SurfSkin – Heutiger Stundenplan Art` | **Stundenblöcke** (Bauhaus) | 3×2 | `preview_today.png` |
| Nächste Pause Art | `SurfSkin – Nächste Pause Art` | **Pausen-Sonne** | 3×2 | `preview_break.png` |
| Schulwecker Art | `SurfSkin – Schulwecker Art` | **Weckzeit in Cover, Poster oder Editorial** | 2×2 | `preview_alarm.png` |
| Wochenplan Art | `SurfSkin – Wochenplan Art` | **Wochenfries** | 4×3 | `preview_week.png` |

Die Vorschauen sind echte Robolectric-NATIVE-Renderings derselben Painter, die auch auf dem Gerät zeichnen. Sie liegen zusätzlich als statische Picker-PNGs unter `app/src/main/res/drawable-nodpi/widget_*_art_preview.png`.

## Dateien

- `preview_{today,break,alarm,week}.png` – Picker-Vorschauen (480×320, 480×320, 320×320, 640×480 px; @2x).
- `sheet_{today,break,alarm,week}.png` – Größentests in acht Formaten: 110×60, 180×60, 110×120, 180×120, 160×160, 250×150, 250×180, 320×220 dp. Zeigt Mikro-, Kompakt- und Groß-Layout (Tier-Grenzen bei 100 dp und 160 dp Höhe).
- `states_{today,break,alarm,week}.png` – Zustände: freier Tag/Feiertag/Feierabend/kein Plan/„Cache alt“, Pausenphasen (vor der Pause, Pause, Schulschluss, Wochenende), Wecker (aktiv/geplant, aus, Berechtigung fehlt, nicht scharf, kein Termin, „Cache alt“), Wochenplan (Ferien, kein Plan, nächste Woche, „Cache alt“).

## Gestaltung

- **Heutiger Stundenplan – Stundenblöcke:** kühles Papier, harte schwarze Regeln, Fachfarben-Balken, Status-Chips. 2×1 zeigt genau EINE große Aussage (laufende Stunde, sonst nächste) und höchstens ein kurzes Label („danach: …“ / „ab …“) auf gedämpftem Creme – kein Header, kein Badge, kein „+N“. Eigenes Foto unter Papier-Schleier.
- **Nächste Pause – Pausen-Sonne:** tiefes Teal, gestreifte aufgehende Sonne unten rechts, Instrument Serif Italic. Nur EINE große Zahl: der native Countdown unten links (Label `IN`/`NOCH`, Format `%s`) bzw. ohne Countdown die nächste Pausenzeit; Dauer klein daneben (`DAUER 125 MIN.`), dazu `BIS`/`BEGINN` als kleines Label. Eigenes Foto unter Teal-Schleier.
- **Schulwecker – Weckzeit (Cover, Poster, Editorial):** Drei pro Instanz wählbare Stile, alle mit der Weckzeit als Blickfang. **Cover:** Nachtblauer Dämmerungshimmel (oder eigenes Foto vollflächig unter kräftigem Schleier), Unbounded Extrabold, Dämmerungsscheibe mit Ringen. **Poster:** Signalgelb, Anton, schwarzer Fußbalken, bleibt in jeder Größe ohne Foto. **Editorial:** Warmes Papier, Fraunces Black Soft in Ultramarin, gerahmtes Bild (eigenes Foto oder generative Sonnenaufgangsgrafik). 1×1 zeigt nur die Zeit, groß und mittig, in der Stil-Schrift (Unbounded, Anton oder Fraunces), bei Problem nur das kleine gelbe Warnzeichen oben rechts; `contentDescription` „Schulwecker an/aus/Problem“. 2×1 und größere Karten ergänzen eine kleine Statuszeile und eine untergeordnete Fußzeile mit 1. Stunde/Zeit/Fach/Raum und Vorlauf. Farblogik nach echtem Klingeln: AN = farbig mit nächster echter Weckzeit; AUS (Wecker aus, Ferien, Wochenende, kein Unterricht heute) = komplett grau mit möglicher Weckzeit, sonst `--:--`; Problem (Berechtigung fehlt / nicht gestellt) = grau mit kleinem Warnzeichen, nie farbig. Kein „Cache alt“ in keiner Größe. Fotos: Cover/Editorial nutzen sie (graustufig bei aus/Problem), Poster ignoriert sie; beim Stilwechsel bleibt das gespeicherte Foto erhalten. Schriften: Unbounded, Anton, Fraunces (SIL OFL 1.1, Lizenzen unter `app/src/main/assets/licenses/`).
- **Wochenplan – Wochenfries:** Ultramarin-Raster, fünf cremefarbene Tages-Tickets, Lime für heute, Koralle für Änderung/Entfall, Schraffur für frei/Ferien. 4×3 füllt die Ticket-Leerflächen mit einem Farbblock pro Fach des Tages (Entfall hellkorall und durchgestrichen, Änderung als Punkt), kleinere Größen Listenzeilen; 2×1 zeigt nur den heutigen Tag (Start–Ende, Änderungen). Eigenes Foto unter Royal-Blau-Schleier.

## Technische Hinweise

- Eigene Configure-Activities je Widget (`BaseArtWidgetConfigureActivity` + gemeinsamer `ArtConfigScreen`, Android Photo Picker); `onDeleted` räumt die Konfiguration auf. Schulwecker Art bietet im Configure-Screen die drei Stile Cover/Poster/Editorial mit eigenen Vorschauen; ein Stilwechsel behält das gespeicherte Foto. Keine neuen Abhängigkeiten; die drei neuen Schriften sind statische OFL-Instanzen in `res/font/`.
- Gemeinsame Datenlogik bleibt `WidgetScheduleEngine` (Datenmodell der klassischen Widgets unverändert; der Wochenplan liefert zusätzlich Fachlisten für die 4×3-Blöcke); die vier Varianten nutzen eigene Provider, Modelle, Painter und Renderer.
- Canvas-Bitmaps bleiben unter ~300.000 px und 1024 px Kantenlänge; jede Bitmap hat eine vollständige `contentDescription`; Tap-Ziele sind explizite, immutable `PendingIntent`s.
- Request-Codes: Heute `21100 + (id & 0x1FFF)`, Pause `21200 + …`, Woche `21300 + …`, Schulwecker nutzt das bestehende Alarm-Einstellungs-Intent. „Nächste Stunde Art“ bleibt unverändert.
- Tests: `ArtVariantModelTest`, `ArtVariantRobolectricTest`, `AlarmSettingsFocusTest` und `ArtQaGalleryTest` decken Modelle, alle Größen und Zustände, Wecker-Stile (unterschiedliche 1×1-/Groß-Layouts, Stil-Schriften, Poster ignoriert Fotos, Stilwechsel behält Foto), Farbe/Grau/Problem-Sättigung, Ferien/Wochenende/kein-Unterricht-grau mit möglicher Weckzeit, Warnbeschriftungen, kein „Cache alt“, 1×1-`contentDescription`, 2×1-Aussagen, Fotos inkl. grauem Wecker-1×1, Wochen-Farbblöcke, Poster-Typografie, Bitmap-Limits, `Chronometer`, Metadaten/Configure-Activities, API 26, Provider-Lifecycle inkl. Konfigurations-Cleanup, Trennlogik sowie die Fokus-Berechnung für die Wecker-Einstellungen ab.

## Prüfstatus

- Vollständige Unit-/Robolectric-Suite, Lint, Debug- und Release-Build sind grün (siehe `docs/WIDGETS.md`).
- Alle Größen und Zustände wurden als NATIVE-Renderings visuell geprüft.
- **Auf dem Nothing A142 (Android 17, Nothing Launcher) geprüft:** Debug-APK mit `adb install -r` installiert (Prefs und Uhr unverändert). Alle fünf Art-Provider sind registriert. Im Picker erschienen die neuen Einträge mit Vorschau und Beschreibung (`Schulwecker Art` 2×2, `Heutiger Stundenplan Art` 3×2, Anfang von `Nächste Pause Art`). `Schulwecker Art` wurde per **Add widget** hinzugefügt, auf dem Homescreen im Zustand `AUS` korrekt gerendert (Mond, `AUS`, `WECKER AUS`, Zeile für morgen `Weihnachtsferien`, `In SurfSkin aktivieren`); langes Drücken zeigte **Remove** und **Resize**. Danach wieder entfernt; der vorherige Launcher-Zustand ist wiederhergestellt.
- **Noch nicht auf Hardware geprüft:** Platzieren von `Heutiger Stundenplan Art`, `Nächste Pause Art` und `Wochenplan Art`, Live-`Chronometer`, Resize, lange Fachnamen, helles Thema, große Schriftgrößen, RTL und Neustart. Dafür gelten nur die Robolectric- und Bildprüfungen.
