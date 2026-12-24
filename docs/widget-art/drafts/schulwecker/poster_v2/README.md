# Schulwecker Art – Poster V2 (ohne Punktraster)

Status: Entwürfe zur Auswahl (historisch). Gewählt wurde **Kandidat A – Signal (Anton)**; der Poster-Stil ist im App-Code umgesetzt (siehe [`docs/WIDGETS.md`](../../../../WIDGETS.md)). Cover und Editorial bleiben unverändert. Der bisherige Poster-Entwurf mit Doto (Punktraster) hat dir für die große Ansicht nicht gefallen; die alten Dateien liegen nur noch als Referenz in [`../archiv_doto/`](../archiv_doto/README.md).

## Übersichten

| Datei | Inhalt |
| --- | --- |
| `poster_v2_gross_entwuerfe.png` | Große Ansicht: drei neue Poster-Kandidaten (A, B, C), jeweils AN, AUS und WARNUNG |
| `poster_v2_1x1_entwuerfe.png` | Passende 1×1-Ansicht für jeden Kandidaten, jeweils AN, AUS und WARNUNG |

Einzelkarten (jeweils 1200×800 groß und 720×720 als 1×1):

- `poster_a_signal_anton_{an,aus,warnung,kein_termin}.png`
- `poster_a_signal_anton_1x1_{an,aus,warnung,kein_termin}.png`
- `poster_b_raster_archivo_{an,aus,warnung,kein_termin}.png`
- `poster_b_raster_archivo_1x1_{an,aus,warnung,kein_termin}.png`
- `poster_c_koralle_bricolage_{an,aus,warnung,kein_termin}.png`
- `poster_c_koralle_bricolage_1x1_{an,aus,warnung,kein_termin}.png`

## Die drei Kandidaten

Alle drei sind solide Schriften ohne Punktraster, neu und unter **SIL Open Font License 1.1** lizenziert. Die Lizenztexte liegen unter `licenses/`.

| Kandidat | Schrift | Großer Look | Wirkung |
| --- | --- | --- | --- |
| **A – Signal** | **Anton** | Flaches Signalgelb, riesige kondensierte Zeit, schwarzer Fußbalken mit den Details | Am stärksten auf die Zeit konzentriert: Die hohe Schrift füllt die Fläche fast vollständig, unten trägt ein schwarzer Balken die Nebeninfos. |
| **B – Raster** | **Archivo Black** | Flaches Signalgelb, Schweizer Raster mit harten Regeln, breite schwere Zeit | Am nächsten am bisherigen Poster und an „Nächste Stunde Art“: gleiche Rasterlogik, aber solide Schrift statt Punkte. |
| **C – Koralle** | **Bricolage Grotesque ExtraBold** | Flaches Korallrot, schwere charaktervolle Grotesk, Dreispalten-Fuß mit kleinen Überschriften | Eigenständiger, wärmerer Poster-Look mit mehr Charakter in der Schrift; die Zeit bleibt trotzdem der Blickfang. |

Alle drei Layouts haben viel Luft um die Zeit. Die Nebeninformationen sind untergeordnet und groß genug für echte Widget-Größen (Status 30 px, Details 28–30 px, kleine Überschriften 22 px).

## Regeln in allen Kandidaten

- **1×1:** nur die Weckzeit, groß, mittig, viel Ruhe. Kein Label, keine Uhr, keine Zusatztexte; bei Warnung nur das kleine Warnzeichen oben rechts.
- **AN:** farbig (Gelb bei A/B, Koralle bei C), Zeit `07:25` = nächste echte Weckzeit.
- **AUS / Ferien / kein Unterricht:** komplett grau, Zeit `07:25` = würde sonst wecken. Ohne berechenbaren Termin steht `--:--`, mittig in derselben Schriftgröße wie die Zeit.
- **WARNUNG:** grau mit kleinem gelbem Warnzeichen samt dunkler Kontur; die Zeit bleibt als mögliche Weckzeit stehen.
- **Kein Foto:** Poster bleibt wie bei „Nächste Stunde Art“ ohne Foto.
- **Kein „Cache alt“** in keiner Größe und keinem Zustand.
- **Beispieldaten:** Weckzeit `07:25`, 1. Stunde `07:55`, Mathematik, Raum `2.10`, 30 Minuten Vorlauf.

## Auswahl (entschieden)

Gewählt: **A – Signal (Anton)**. Anton läuft auch im 1×1, Poster bleibt in jeder Größe ohne Foto.
