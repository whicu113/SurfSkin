# SurfSkin

Inoffizielle Android-App mit eigenem Design für Schulen, die IServ nutzen: persönlicher Stundenplan, Schulwecker, Pausen-Erinnerungen und ein optionaler Wikipedia-Feed.

> **Hobbyprojekt, kein offizielles Produkt.**
> SurfSkin ist ein unabhängiges Projekt einer Privatperson. Es steht in keiner Verbindung zur IServ GmbH und wird von ihr weder entwickelt, unterstützt, empfohlen noch gesponsert. „IServ“ ist eine Marke der IServ GmbH. Der Name wird hier nur genannt, um zu beschreiben, mit welcher Schulsoftware die App zusammenarbeitet. Alle weiteren Marken gehören ihren jeweiligen Inhabern.

*English summary: SurfSkin is an unofficial, independent hobby project. It is not affiliated with, endorsed by or sponsored by IServ GmbH. “IServ” is a trademark of IServ GmbH and is used only to describe compatibility. The app runs entirely on your device, has no server and no tracking, and is provided “as is” without warranty. Check whether your school allows its use.*

## Wichtige Hinweise vor der Nutzung

- **Schulregeln beachten:** Prüfe vor der Nutzung, ob die Nutzungsordnung deiner Schule die Verwendung von Zusatz-Apps für IServ erlaubt. Die Nutzung erfolgt auf eigene Verantwortung.
- **Keine Umgehung von Schutzmaßnahmen:** Die App meldet dich nur mit deinem eigenen Konto auf der normalen IServ-Webseite deiner Schule an und stellt Inhalte dar, die du dort ohnehin sehen darfst. Sie umgeht keine Anmeldung, keine Zugriffsbeschränkung und keine Abrechnung.
- **Keine Gewähr:** Die App wird „wie besehen“ bereitgestellt. Sie kann jederzeit nicht mehr funktionieren, zum Beispiel wenn IServ oder deine Schule etwas ändern. Angezeigte Stundenpläne können unvollständig oder veraltet sein. Maßgeblich sind immer die Angaben von IServ und deiner Schule.
- **Wecker und Erinnerungen:** Verlasse dich nicht allein auf den Schulwecker oder die Pausen-Erinnerungen. Energiesparfunktionen und Herstellereinstellungen deines Geräts können Alarme verzögern oder verhindern. Das Verhalten über Nacht ist noch nicht auf allen Geräten getestet.
- **Schulspezifisch:** Die App wurde für das Stundenplan-Layout einer einzelnen Schule entwickelt. An anderen Schulen ist sie nicht getestet und funktioniert möglicherweise nicht richtig.

## Funktionen

- **Mein Plan:** Native Material-3-Ansicht deines Stundenplans, gefiltert nach deinen Kursen (mit Unterscheidung von Leistungs- und Basisfach sowie Lehrkraft), mit Schulbeginn-Übersicht und Ausfall-Hinweisen.
- **IServ-WebView:** Die Stundenplan-Seite deiner Schule mit angepasstem Design. Die Anpassung nutzt `adoptedStyleSheets`, weil die Seite eine strenge Content-Security-Policy sendet.
- **Schulwecker und Pausen-Erinnerungen:** Wecker auf Basis deiner ersten tatsächlich stattfindenden Stunde, Abend-Bestätigung und optionale Pausen-Benachrichtigungen.
- **Feed:** Endlose Wikipedia-Zusammenfassungen. Optional (standardmäßig aus) können in den Entwickleroptionen Bilder aus Reddit-Communities eingeblendet werden.
- **Case Opening, Sammlung & QR-Tausch (lokal):** Rein lokales Sammel- und Tauschsystem (Inventar, Sammlung, lokales JSON-Backup und Offline-Tausch per QR-Code; siehe [docs/CASE_SYSTEM.md](docs/CASE_SYSTEM.md)).

## Datenschutz

SurfSkin hat keinen eigenen Server, kein Tracking, keine Analyse-Dienste und keine Werbung. Der Entwickler erhält keine Daten von dir.

**Anmeldung:** Du meldest dich in der IServ-Webseite deiner Schule an. Die App speichert dein Passwort nicht. Die Sitzung wird über die normalen WebView-Cookies auf deinem Gerät gehalten.

**Lokal auf dem Gerät gespeichert:** ausgewählte Kurse/Profile, zwischengespeicherter Stundenplan, App-Einstellungen sowie lokale Inventar-/Sammlungsdaten. Du löschst alles über „App-Daten löschen“ in den Android-Einstellungen oder durch Deinstallieren.

**Netzwerkverbindungen:**

| Ziel | Wann | Zweck |
| --- | --- | --- |
| IServ-Server deiner Schule | bei Nutzung der App und beim Hintergrund-Abgleich | Stundenplan abrufen |
| `de.wikipedia.org` (inkl. `upload.wikimedia.org` für Vorschaubilder) | wenn du den Feed nutzt | Zusammenfassungen und Bilder laden |
| `old.reddit.com`, `meme-api.com` (sowie verlinkte Bild-Hosts wie `i.redd.it`) | nur wenn du es in den Entwickleroptionen einschaltest | Bilder für den Feed laden |

Bei diesen Anbietern können technische Daten wie deine IP-Adresse anfallen. Es gelten deren Datenschutzbestimmungen. Inhalte aus Drittquellen werden nur grob gefiltert und stehen nicht unter meiner Kontrolle.

## Berechtigungen

| Berechtigung | Wofür |
| --- | --- |
| Exakte Alarme | Schulwecker zur berechneten Zeit |
| Benachrichtigungen | Wecker-, Abend- und Pausen-Benachrichtigungen |
| Vollbild-Benachrichtigung | Weckanzeige auf dem Sperrbildschirm |
| Akku-Optimierung ignorieren (optional) | zuverlässigere Alarme und Hintergrund-Abgleich |
| Kamera (optional) | QR-Codes für den lokalen Item-Tausch scannen |
| Internet & Netzwerkstatus | Abruf von IServ und Feed |

## Geplant: Druckfunktion (noch nicht umgesetzt)

Falls eine Druckfunktion kommt, gelten diese Grundsätze:

- Druck an IServ-Drucker nur über den regulären IServ-Weg mit deiner Anmeldung. Abrechnung, Guthaben und Kontingente deiner Schule bleiben unverändert wirksam.
- Kein Druckauftrag ohne ausdrückliche Bestätigung durch dich.
- Direktdruck an Netzwerkdrucker nur für Drucker, die du selbst auswählst, und nur wenn deine Schule das erlaubt.
- Keine Speicherung von Passwörtern, Dokumenten oder Druckaufträgen über die Dauer des Auftrags hinaus.

## Build und Test (Windows PowerShell)

Öffne das Projekt in Android Studio oder baue und teste über die Kommandozeile:

```powershell
# JVM-Unit-Tests ausführen und Debug-APK auf ein per ADB verbundenes Gerät installieren
.\gradlew.bat testDebugUnitTest installDebug --console=plain
```

## Für Entwickler und KI-Agenten

Lies vor Änderungen am Code die Datei [AGENTS.md](AGENTS.md). Sie beschreibt Architektur, CSP- und DOM-Einschränkungen, Alarm-Berechnung, Feed-Aufbau und den Teststand.

## Lizenz

Veröffentlicht unter der MIT-Lizenz, siehe [LICENSE](LICENSE). Die Software wird ohne jede Gewährleistung bereitgestellt. Die Haftung der Autoren ist im Rahmen der Lizenz ausgeschlossen.

## Bedenken melden

Wenn du Rechteinhaber, Vertreter einer Schule oder der IServ GmbH bist oder sonst Bedenken zu diesem Projekt hast, öffne bitte ein Issue in diesem Repository. Berechtigte Anliegen werden zeitnah geprüft.
