# Teil B – PNG-Entwürfe: Heute, Pause, Woche und Wecker in Cover / Poster / Editorial

Status: Entwürfe für die Stil-Auswahl. Kein App-Code, keine Provider und keine Ressourcen geändert. Der Wecker ist mit dem neuen Design aus Teil A bereits gebaut und erscheint hier als echte App-Renderings.

## Übersichtsblätter

| Datei | Inhalt |
| --- | --- |
| `teil_b_uebersicht.png` | Alle vier Widgets × drei Stile in der Zielgröße: Heute 3×2, Pause 3×2, Woche 4×3, Wecker 4×2 (bereits gebaut) |
| `teil_b_kompakt.png` | 2×1-Kompaktansichten von Heute, Pause und Woche in allen drei Stilen plus Wecker 1×1 (bereits gebaut) |
| `teil_b_foto.png` | Eigenes Foto in Cover (vollflächig) und Editorial (gerahmtes Bildfeld) für Heute, Pause und Woche |

## Einzelbilder

- **Heute:** `cover_heute.png`, `poster_heute.png`, `editorial_heute.png`; kompakt: `*_heute_kompakt.png`; Foto: `cover_heute_foto.png`, `editorial_heute_foto.png`
- **Pause:** `cover_pause.png`, `poster_pause.png`, `editorial_pause.png`; kompakt: `*_pause_kompakt.png`; Foto: `cover_pause_foto.png`, `editorial_pause_foto.png`
- **Woche:** `cover_woche.png`, `poster_woche.png`, `editorial_woche.png`; kompakt: `*_woche_kompakt.png`; Foto: `cover_woche_foto.png`, `editorial_woche_foto.png`
- **Wecker (Teil A, bereits gebaut):** `wecker_cover.png`, `wecker_poster.png`, `wecker_editorial.png` (4×2) und `wecker_*_1x1.png` (1×1)

## Beispieldaten

Aus dem Demo-Modus (`WidgetDemoMode`): Mittwoch, 16.12.2026, 11:35 Uhr.

- **Heute:** 5. Stunde `Gemeinschaftskunde` läuft (11:30–12:15, Raum 2.11), davor Mathematik, Englisch, Physik, Deutsch; danach Biologie (14:20) und Geschichte (15:10, Entfall).
- **Pause:** Nächste Pause ist die Mittagspause 12:15–14:20, Dauer 2 Std. 5 Min., noch 40 Minuten.
- **Woche:** KW 51, 14.–18. Dezember, 24 Stunden, 1 Vertretung (Chemie), 1 Entfall (Geschichte), Mittwoch ist heute.
- **Wecker:** echte QA-Renderings aus Teil A mit `07:25`, `1. Stunde · 07:55`, `Deutsch · Raum 1.29`.

## Gestaltungsidee je Stil

- **Cover:** Nachtblauer Himmel mit Dämmerungsscheibe und Ringen, Unbounded Extrabold, Butter als Akzent.
  - Heute: laufendes Fach als großer Titel, Fortschrittsbalken, „Danach“-Zeile, Tageszusammenfassung.
  - Pause: die nächste Pausenzeit als eine große Zahl, Dauer/Beginn darunter, Countdown „noch 40:00“.
  - Woche: Datumstitel oben, fünf Glas-Tageskarten; heute als Butter-Karte, Fächer mit Fachfarb-Punkt, Status auf der Zeitzeile.
  - Foto: vollflächig unter indigoblauem Schleier, weicher Schatten unter der Schrift.
- **Poster:** Signalgelb, Anton, schwarze Regeln und schwarzes Fußband, Schweizer Raster, kein Foto.
  - Heute: übergroßer Fachname, darunter zweispaltige typografische Tagesliste („Vorbei“ / „Danach“) mit Fachfarb-Balken, Status im Fußband.
  - Pause: übergroße Anton-Zahl, harter Fortschrittsbalken, schwarzes Fußband mit Beginn/Ende, Dauer und Countdown.
  - Woche: fünf Spalten mit großen Tageszahlen, Mittwoch als schwarzer Kopf, Fächerlisten mit Status, schwarzes Fußband mit Wochensumme.
- **Editorial:** Warmes Papier mit Körnung, Ultramarin, Fraunces Black Soft für die Headline, Instrument Serif Italic für Zwischentexte, Haarlinien, kleines gerahmtes Bild (Sonnenaufgangsgrafik oder eigenes Foto).
  - Heute: „Gemeinschafts-“ in Fraunces, „kunde“ kursiv in Ultramarin, Bild oben rechts, darunter ein luftiger Ausblick auf „Weiter heute“ und „Vorbei“.
  - Pause: große Pausenzeit in Ultramarin, kursiver Countdown, wenige Zeilen, viel Weißraum.
  - Woche: Datumstitel, darunter ein feines Fünf-Spalten-Ledger mit Tageszahlen, Fachlisten und kursiven Statusnotizen.

## Fotos

- **Cover:** Foto füllt die ganze Karte, indigoblauer Schleier und weicher Schatten halten die Schrift lesbar.
- **Editorial:** Foto sitzt im gerahmten Bildfeld oben rechts (wie bei „Nächste Stunde Art“).
- **Poster:** bleibt in jeder Größe ohne Foto.
- Kompaktansichten bleiben wie bei „Nächste Stunde Art“ lesbar; Cover legt das Foto auch dort hinter die Schrift, Editorial zeigt den kleinen Rahmen.

## Technische Hinweise für die spätere Umsetzung

- Die drei Stile sind pro Widget-Instanz in den Einstellungen wählbar und nachträglich änderbar (`SCHOOL_ALARM_STYLE_OPTIONS`-Muster); ein Stilwechsel behält das gespeicherte Foto.
- Bereits platzierte Widgets behalten ihr Foto und funktionieren weiter; `ArtConfigStore` bleibt unverändert kompatibel.
- Alle Gestaltungselemente werden pro Stil und Größe als Canvas-Bitmap gezeichnet (Tier-Dispatch wie bei Wecker/NextLesson), Texte mit `contentDescription`; keine neuen Schriften oder Abhängigkeiten nötig (Unbounded, Anton, Fraunces, Inter und Instrument Serif sind bereits im Projekt, Lizenzen unter `app/src/main/assets/licenses/`).
- „Cache alt“ bleibt bei Heute/Pause/Woche wie bisher als bernsteinfarbene Randnotiz bzw. Marker erhalten; der Wecker zeigt es weiterhin nie.

## Offen

Freigabe der Entwürfe durch den Nutzer: alle drei Stile wie gezeigt umsetzen, oder Anpassungen an einzelnen Layouts/Details?
