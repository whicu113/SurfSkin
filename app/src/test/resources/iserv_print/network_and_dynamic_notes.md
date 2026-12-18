# Netzwerk-, CSS- und Dynamik-Notizen (IServ-Druckseite)

## 1. Nachgewiesene CSS-Ursache der versteckten Druckerzeilen

Die ausschließlich lesende Untersuchung der geladenen Stylesheets, `document.adoptedStyleSheets`, der berechneten `display`-Werte und der jQuery-Event-Handler ergab eindeutig:

1. **IServ-eigene CSS-Regel (`/iserv/assets/print/css/print.9f884694.css`):**
   ```css
   .print-job tr.other-room { display: none; }
   ```
   Diese Regel besitzt **kein** `!important`.

2. **IServ-JavaScript-Funktion `o()` (Click-Handler auf `#print_actions_allprinters`):**
   ```js
   function o(){$(".other-room").show(),n.hide()}
   ```
   - `o()` setzt auf allen 32 Elementen mit `.other-room` (8 Raumzeilen `tr.printerchoice-room.other-room` + 24 Druckerzeilen `tr.printerchoice-printer.other-room`) das Inline-Attribut `style="display: table-row"` und blendet `#print_actions_allprinters` aus (`n.hide()` → `display: none`).
   - Es werden **keine** Netzwerkrequests ausgelöst.

3. **Blockierende CSS-Regel `.isp-hide` (`document.adoptedStyleSheets[0]`):**
   ```css
   .isp-hide { display: none !important; }
   ```
   - Diese Regel stammt **nicht** aus IServ selbst, sondern aus dem von SurfSkin injizierten `adoptedStyleSheet`.
   - Alle 24 Druckerzeilen trugen die Klassen `printerchoice-printer other-room isp-hide`, die 8 Raumüberschriften hingegen nur `printerchoice-room other-room` (ohne `isp-hide`).

4. **Berechneter `display`-Zustand vor und nach `o()`:**
   - **Vor `o()` (initialer IServ-Zustand ohne `.same-room`-Treffer):** `.other-room`-Zeilen sind durch `.print-job tr.other-room { display: none; }` verborgen (`computed: none`), `#print_actions_allprinters` ist sichtbar.
   - **Nach `o()` (mit aktiver SurfSkin-Klasse `.isp-hide`):**
     - `tr.printerchoice-room.other-room` (8 Zeilen): `inline: table-row`, `computed: table-row` → **sichtbar**.
     - `tr.printerchoice-printer.other-room.isp-hide` (24 Zeilen): `inline: table-row`, **`computed: none`** → **trotz sichtbarem `.other-room`-Container durch `.isp-hide { display: none !important; }` verborgen**.
     - `#print_actions_allprinters`: `inline: none`, `computed: none`.

---

## 2. Dynamische Daten & Event-Handler

- **Druckerliste:** Vollständig serverseitig im initialen HTML (`table.printerchoice`) gerendert. Keine XHR-/Fetch-Nachladung beim Einblenden oder Auswählen.
- **Formular-Endpunkt:** `POST /iserv/job/JOB_TOKEN_PLACEHOLDER` (`form[name="print"]`, `class="form-horizontal"`).
- **Radio-Buttons (`input[name="print[printerchoice]"]`):** Keine angehängten jQuery-Event-Handler.
- **Kopienfeld (`#print_copies`, `name="print[copies]"`):**
  - jQuery-Handler für `keypress`, `keyup`, `keydown`, `change`, `input`:
    - Berechnet lokal anhand von `data-costs` (auf `td.costs`) und `data-credit` (auf `.credit`) die Gesamtkosten, formatiert über `Util.formatCurrency(i)` und setzt ggf. `.too-expensive`.
    - Aktualisiert lokal `#form_help_print_copies` über `__("{0} pages will be printed.", e * i)`.
  - Keine Netzwerkrequests durch Eingabeänderungen.

---

## 3. Tatsächlich vorhandene vs. fehlende Druckoptionen

### Im untersuchten DOM vorhanden
- **Druckerauswahl:** 24 Radio-Buttons (`name="print[printerchoice]"`, `required="required"`, alle `disabled=false`).
- **Kopienanzahl:** `<input type="number" id="print_copies" name="print[copies]" required="required" min="1" max="100" value="1">`.
- **Seitenzahl (Metadaten):** `<div id="job-data" data-pages="5" data-unknown="1">` sowie Hinweistext `Es werden 5 Seiten gedruckt.` in `#form_help_print_copies`.
- **Auftragsname:** Editierbarer Link `#jobname` (`data-url="/iserv/job/JOB_TOKEN_PLACEHOLDER/rename"`).
- **PDF-Download:** `<a id="download-btn" href="/iserv/job/JOB_TOKEN_PLACEHOLDER/download">Dokument als PDF herunterladen</a>`.
- **Aktionen & Token:** `#print_actions_print` (`type="submit"`, „Drucken“), `#print_actions_allprinters` (`type="button"`, „Alle Drucker anzeigen“), `#print__token` (`type="hidden"`, CSRF-Platzhalter).

### Im untersuchten DOM nicht vorhanden
- Separate Formularfelder für **Papierformat** (z. B. A4/A3) — im untersuchten DOM nicht vorhanden (nur im Profilnamen kodiert, z. B. `A3`).
- Separate Formularfelder für **Duplex / einseitig / doppelseitig** — im untersuchten DOM nicht vorhanden (nur im Profilnamen kodiert).
- Separate Formularfelder für **Farbe / Schwarzweiß** — im untersuchten DOM nicht vorhanden.
- Separate Formularfelder für **Heften / Lochen / Finishing** — im untersuchten DOM nicht vorhanden.
- **Einzug / Fach-Auswahl** — im untersuchten DOM nicht vorhanden (nur im Profilnamen kodiert, z. B. `MP-Fach`, `EinzugVorne`).
- **Dateiupload** — auf dieser `/iserv/job/...`-Seite im untersuchten DOM nicht vorhanden (Dokument liegt bereits als Druckauftrag vor).
- **Kosten- und Guthabenzellen (`td.costs`, `th.costs`, `.credit`, `.too-expensive`)** — im untersuchten DOM nicht vorhanden.

---

## 4. Kosten, Guthaben und Externe-IP-Warnung

- **Kosten & Guthaben:** Sowohl `td.costs`/`th.costs` (`data-costs`) als auch `.credit` (`data-credit`) fehlen in diesem gerenderten DOM vollständig.
- **Externe-IP-Warnung:** Im DOM existiert `<tr class="warning">` mit dem Text:
  > „Sie benutzen eine externe IP. Nur Drucker ohne Raum- oder Netzwerkbeschränkung sind verfügbar.“
- **Hinweis:** Die Meldung enthält keine reale IP-Adresse. Es wurden keine Netzwerk- oder Serverzustände verändert, um Kosten- oder Guthabenwerte sichtbar zu machen.
