# Schulwecker Art – PNG-Entwürfe

Status: Entwürfe zur Auswahl (historisch). Gewählt wurde **Poster A – Signal mit Anton**; Cover, Poster und Editorial des Schulweckers sind im App-Code umgesetzt (siehe [`docs/WIDGETS.md`](../../../WIDGETS.md)). Der bisherige Poster-Entwurf mit Doto (Punktraster) ist verworfen; die Poster-Kandidaten ohne Punktraster liegen in [`poster_v2/`](poster_v2/README.md).

## Freigegeben: Cover und Editorial

| Datei | Inhalt |
| --- | --- |
| `alarm_1x1_foto_entwuerfe.png` | 1×1 mit eigenem Foto (Cover/Editorial), AN farbig und AUS grau |
| `alarm_gross_foto_entwuerfe.png` | Große Ansicht mit eigenem Foto (Cover vollflächig, Editorial gerahmt), AN und AUS |
| `alarm_foto_hell_entwuerfe.png` | Foto-Stresstest mit fast weißem Bild (Mittelwert 248/255): 1×1 Cover/Editorial und großes Cover, jeweils AN/AUS |

Einzelkarten:

- `alarm_1x1_{cover,editorial}_{an,aus,warnung}.png` (720×720)
- `alarm_1x1_{cover,editorial}_foto_{an,aus}.png` (720×720)
- `alarm_1x1_{cover,editorial}_foto_hell_{an,aus}.png` (720×720, Stressfoto)
- `alarm_1x1_{cover,editorial}_kein_termin.png` (720×720, `--:--`)
- `alarm_gross_{cover,editorial}_{an,aus,warnung}.png` (1200×800)
- `alarm_gross_{cover,editorial}_foto_{an,aus}.png` (1200×800)
- `alarm_gross_cover_foto_hell_{an,aus}.png` (1200×800, Stressfoto)
- `alarm_gross_{cover,editorial}_kein_termin.png` (1200×800, `--:--`)

Schriften (beide SIL OFL 1.1, Lizenztexte unter `licenses/`):

- **Cover – Unbounded Extrabold:** Nachtblau, Butterzeit, Dämmerungsscheibe; Foto vollflächig hinter der Zeit.
- **Editorial – Fraunces Black Soft:** warmes Papier, Ultramarin, Haarlinie, gerahmtes Bild; Foto im Rahmen.

## Poster (gewählt: A – Signal / Anton)

Die drei neuen Poster-Kandidaten ohne Punktraster liegen in [`poster_v2/`](poster_v2/README.md): **A Signal (Anton)**, **B Raster (Archivo Black)** und **C Koralle (Bricolage Grotesque ExtraBold)**. Dort stehen die Übersichten, Einzelkarten, Lizenztexte und alle Regeln.

## Regeln

- **1×1:** nur die Weckzeit, groß, mittig, viel Ruhe. Kein Label, kein „Morgen“, keine Uhr, keine Zusatztexte. Bei Warnung kommt nur das kleine Warnzeichen dazu.
- **AN:** farbig; die Zeit ist die nächste echte Weckzeit (Beispiel `07:25`).
- **AUS / Ferien / kein Unterricht:** komplett grau; gezeigt wird die mögliche Weckzeit (Beispiel `07:25`). Ist keine Zeit berechenbar, steht `--:--`. Ferien und kein Unterricht mit berechenbarer Zeit nutzen denselben grauen Zustand wie AUS.
- **WARNUNG:** Berechtigung fehlt; grau mit kleinem gelbem Warnzeichen samt dunkler Kontur. Die Zeit bleibt als mögliche Weckzeit stehen.
- **Eigenes Foto:** wie bei „Nächste Stunde Art“ für Cover und Editorial; Poster bleibt ohne Foto. In 1×1 liegt das Foto vollflächig hinter der Zeit, mit Schleier und weichem Schatten. Der Stresstest mit fast weißem Foto zeigt, dass die Zeit auch im hellsten Fall lesbar bleibt.
- **„Cache alt“** wird in keiner Größe und keinem Zustand angezeigt.
- **Beispieldaten:** Weckzeit `07:25`, 1. Stunde `07:55`, Mathematik, Raum `2.10`, 30 Minuten Vorlauf.
- Kompakt-/2×1-Ansichten sind im App-Code umgesetzt.

## Archiv: Poster V1 mit Doto

Der verworfene Poster-Entwurf mit Doto (Punktraster) liegt in [`archiv_doto/`](archiv_doto/README.md). Diese Dateien sind nur Referenz und nicht für den Bau bestimmt.

## Auswahl (entschieden)

1. Poster-Kandidat: **A (Signal / Anton)**.
2. Die Poster-Schrift **Anton** läuft auch im 1×1.
3. **Poster** ignoriert das Foto in jeder Größe (wie bei „Nächste Stunde Art“).
