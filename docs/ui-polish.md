# Native UI-Konsistenz — 0.1.0

> Plugin-Versionsangaben wurden auf 0.1.0 vereinheitlicht. Historische Prüfergebnisse, Größen, Hashes und Logauszüge beziehen sich weiterhin auf den damaligen Build, nicht auf das neu erzeugte Paket.

Anlass: Der Nutzer-Screenshot zeigt kleine/uneinheitliche Schriften und Controls, abweichende Inhaltsfarben rechts sowie eine leere, breite Fundstellenliste bei nicht installiertem Core.

## Änderungen

- Gemeinsame dynamische Inhaltsfarben aus dem aktiven Editor-Farbschema für Hauptansicht, Leerzustand, Fundstellenliste inklusive Viewport und technische Details. Die Kopf-/Suchleisten verwenden die native UI-Panel-Farbe. Keine feste Plugin-Palette und keine Änderung globaler IDE-Einstellungen.
- Status als eigener hervorgehobener Titel; Zähler und Dauer als ruhige sekundäre Zeile statt einer komplett rot gefärbten Textfläche. Textflächen in der Kopfzeile sind transparent.
- Gemeinsame native UI-Schrift ohne Verkleinerung, mindestens 13 logische Punkte; größere IDE-UI-Schriften bleiben erhalten. Buttons erhalten DPI-skalierte Abstände und mindestens 30 logische Pixel Höhe. Dynamische Beschriftungen werden neu vermessen.
- Native SearchTextField mit sinnvoller Breite und einer an die Schrift angepassten Höhe; keine winzigen Suchfelder. Such-/Navigationscontrols erscheinen erst bei tatsächlich verfügbarem Core-Text.
- CLI-Dokument verwendet eine lokale Kopie der Konsolenschrift, nicht kleiner als die UI-Schrift. Die globale Editor-/Konsolenkonfiguration wird nicht verändert. Core-Text, Faltungen, Suche und Diagnoseinformationen bleiben unverändert.
- Eigene Leer-/Lade-/Fehlerdarstellung. Ohne Ergebnis/Core keine leere rechte Liste, keine unbrauchbare Suche, kein toter Load-Button. Cancel erscheint nur bei laufender Prüfung; die manuelle Prüfung bleibt verfügbar.
- Fundstellen erscheinen erst bei vorhandenen Findings. Automatische breite/schmale Anordnung und explizite Benutzerwahl bleiben erhalten. Native Selection-Farben bleiben bestehen; normale Zeilen übernehmen die gemeinsame Inhaltsfarbe und lesbare Abstände.
- Theme-Wechsel aktualisieren auch die zeitweise aus dem Split entfernte Seitenleiste. Das behebt die beobachtete Kombination aus neuen dunklen Hauptbuttons und alten hellen Buttons rechts. Beim Wiederöffnen wird die UI erneut an das aktuelle Look-and-Feel angepasst.

## Prüfung

Der neue Leerzustands-Regressionstest wurde zunächst mit der alten UI ausgeführt und schlug fehl. Anschließend bestehen die nativen Panel-/Viewer-Tests.

Zusätzliche Prüfung: tatsächliche helle und dunkle Editor-Farbschemata, gemeinsame RGB-Werte aller Inhaltsflächen, native Button-UI-Delegates links/rechts, Schrift-/Mindesthöhen, Suchfeldbreite, veränderte Retry-Beschriftung sowie leere, gültige und fehlerhafte Ergebniszustände.

Wichtig zur Testgrenze: Der Plattformtest verwendet `HeadlessLafManagerImpl`, der keine vollständigen auswählbaren IDE-Themes bereitstellt. Ein Versuch, die vollständige native Theme-Auswahl zu verwenden, wurde deshalb ausdrücklich nicht als bestandene Prüfung ausgegeben. Die erfolgreichen Prüfungen verwenden reale Editor-Schemes und die nativen IntelliJ-/Darcula-Swing-Delegates. Sie belegen Farb-/Schriftkonsistenz, sind aber keine vollständige manuelle Abnahme eines Drittanbieter-Themes wie Material Theme UI.

Die erzeugten Offscreen-Bilder wurden tatsächlich angesehen:

- `build/screenshots/polished-dark-empty-1400.png`
- `build/screenshots/polished-dark-core-1400.png`
- `build/screenshots/polished-dark-core-520.png`
- Entsprechende `polished-light-*` und gültige Ergebnisansichten.

Die `light`/`dark`-Dateinamen bezeichnen insbesondere die geprüften Inhalts-Farbschemata; die Testumgebung kann unabhängig davon UI-Farben aus ihrem aktiven Theme behalten. Sie sind keine Screenshots der persönlichen PhpStorm-Installation.

Die unabhängige Prüfung fand keine wesentlichen offenen Laufzeit-/Lebenszyklusprobleme. Ihre Hinweise auf gecachte Button-Breiten und Suchfeldhöhen bei größerer Schrift wurden berücksichtigt.

Gesamtlauf: `test buildPlugin -PlocalIde=/snap/phpstorm/709` mit JBR 25 und lokalem PhpStorm 2026.2.3 erfolgreich (`build/logs/ui-polish-final.log`). 35 Tests, keine Fehler und keine übersprungenen Tests. `git diff --check` erfolgreich.

Installationsdatei: `build/distributions/sillbeam-phpstorm-0.1.0.zip`, enthaltene Plugin-Version 0.1.0, 381661 Bytes.
SHA-256: `787cfee89bdd014e00005c64bbf487eb645510674d96b3c75ab3e870697e0403`.
 Keine Änderungen an Core, Analysekoordination oder Architekturregeln. Keine Commits oder Pushes.
