# Sidebar- und Editor-Audit vom 29.11.2026

> Plugin-Versionsangaben wurden auf 0.1.0 vereinheitlicht. Historische Prüfergebnisse, Größen, Hashes und Logauszüge beziehen sich weiterhin auf den damaligen Build, nicht auf das neu erzeugte Paket.

Gezielte Nachprüfung auf Branch `prototyp` mit tatsächlich geöffnetem PhpStorm PS-263.7307.352 und Sillbeam für VS Code 0.1.0. Bedienung und Screenshots erfolgten mit Java Robot auf einem isolierten X11-Display (1600×1000). Die Symfony-Testkopien verwenden den vorhandenen Core dev-v0.4.x und denselben echten `code.undeclared_dependency`-Verstoß zwischen zwei Modulen. Für die Koexistenzprüfung erhielt die PhpStorm-Kopie zusätzlich eine falsche PHP-Rückgabe; diese erzeugt ausschließlich einen nativen PHP-Hinweis. Core, VS Code und API-Verträge wurden nicht verändert.

## Vergleich und Korrekturen

| Bereich | Ergebnis |
| --- | --- |
| Standardposition | `anchor="left"`; die Tool-Window-ID bleibt unverändert. Ein Projekt ohne gespeicherte Position öffnete links. Die gespeicherte untere Position des bestehenden Auditprojekts blieb erhalten. Keine erzwungene Positionsänderung zur Laufzeit. |
| Schmale Sidebar | Status, Anwendung/Reload und Aktionen stehen untereinander. Die native Navigation bricht um; die Anwendungsauswahl bleibt sichtbar. Bei etwa 320 Pixeln Breite praktisch geprüft, 280/320/420/520 Pixel zusätzlich automatisiert. |
| Horizontale Fläche | Die bisherige kompakte Kopfzeile und die optionale breite Aufteilung bleiben erhalten. Der Layouttest prüft auch den Wechsel von schmal zurück zu breit. |
| Solution-first | In beiden IDEs: Core-Titel, Kategorie/Module, erste verwendbare Resolution mit unveränderten Schritten, Dateien und aufklappbare Details. PhpStorm nutzt native Swing-Komponenten und eine begrenzte Lesebreite. In der schmalen Fläche bleiben Schritte umbrochen. |
| Dateilinks | Dateiname zuerst, anschließend Verzeichnis; vollständiger Pfad als Tooltip. Der Klick auf `AModule.php` öffnete den richtigen Descriptor. Pfad- und Snapshot-Prüfungen bleiben erhalten. |
| Markierungen/Fehlerindikator | Rote Core-Markierung an Zeile 4 und ein Core-Fehler im Editorindikator bestätigt. Die Annotation ist asynchron; unmittelbar nach dem Check kann zunächst nur die aktualisierte Tool-Window-Ansicht sichtbar sein. |
| Native Problems | `Problems → File` zeigt genau den echten Core-Befund neben den nativen PHP-Inspektionen. VS Code zeigt denselben Core-Befund in Problems. Alle Core-Fundstellen bleiben zusätzlich in der Sillbeam-Ansicht verfügbar. |
| Hover und Core-Lösung | Hover zeigt Core-Meldung, Modulzuordnung, individuellen Core-Hinweis und Regel. „Show Core solution“ wechselte praktisch von Fundstellen zur zugehörigen Diagnose. Keine zusätzlichen Findings und keine Quellcodeänderung. |

Ein zusätzlicher Fehlerpfad wurde korrigiert: Die Standardimplementierung von `ExternalAnnotator.collectInformation(file, editor, hasErrors)` unterdrückt Annotatoren bei bereits vorhandenen IDE-Fehlern. Sillbeam übernimmt jetzt explizit denselben Einstieg wie ohne diesen Flag, da ausschließlich bereits von Core geprüfte gespeicherte Snapshots dargestellt werden. Die Regression prüft `hasErrors=true` und die fortbestehende Ablehnung ungespeicherter Texte. Die zunächst beobachtete verzögerte Annotation lässt sich damit nicht eindeutig erklären: Auch vor dieser Änderung erschien die Annotation später. Es wurde kein zusätzlicher Analyseprozess oder eigener Problems-Publisher eingeführt. Referenz: [öffentliche JetBrains-Implementierung](https://github.com/JetBrains/intellij-community/blob/master/platform/analysis-api/src/com/intellij/lang/annotation/ExternalAnnotator.java).

## Nachweise

Screenshots unter `build/sidebar-audit/`:

- `02-existing-bottom.png`: gespeicherte untere Position mit neuem Deskriptor.
- `08-left-default.png`, `09-narrow-320.png`: linke Standardposition und praktisch verkleinerte Sidebar.
- `23-file-link.png`: geöffneter Moduldescriptor nach Klick auf die betroffene Datei.
- `24-reopened-hover.png`: endgültiges Plugin, Core-Markierung/Hover und vier native Problems-Einträge (ein Core-Befund, drei PHP-Hinweise).
- `31-locations-editor-hover.png`, `32-solution-navigation.png`: Navigation aus dem Editor von Fundstellen zur Core-Lösung.
- `29-vscode-solution.png`, `30-vscode-resolution.png`: laufende VS-Code-Referenz mit demselben Core-Verstoß und Lösungstext.

129 Tests, keine Fehler oder Skips; `test buildPlugin` erfolgreich. Protokoll: `build/logs/sidebar-editor-verified.log`. Der vorhandene Einstellungs-Suchindex wurde wiederverwendet (`-x buildSearchableOptions`); es wurden keine Einstellungen ergänzt. Paket: `build/distributions/sillbeam-phpstorm-0.1.0.zip`.

Plugin Verifier 1.411: **Compatible** für PS-262.10968.76 und PS-263.7307.352. Weiterhin 8/10 deprecated, jeweils 6 experimental und 2 internal API-Verwendungen. Protokoll: `build/logs/sidebar-ux-verifier.log`, Details: `build/reports/sidebar-ux-verifier/`.

## Verbleibende Grenzen

Praktische Bedienprüfung mit dunklem Theme und englischer Oberfläche auf virtuellem Linux-Display. Deutsch/Englisch, helle/dunkle Darstellung, kompakte Höhen und 150%-Skalierung sind durch die Tests abgedeckt; reale HiDPI-Monitore, macOS und Windows wurden hier nicht interaktiv geprüft. Native Problems-Integration betrifft die geöffnete Datei, keine separate projektweite Sillbeam-Quelle. Lange absolute Pfade innerhalb des unveränderten Core-Lösungstextes benötigen in schmalen Sidebars mehrere Zeilen. Die IDE-Meldung zur unbekannten Updatequelle einer manuell installierten ZIP ist unabhängig von der Diagnoseoberfläche weiterhin sichtbar. Dieser gezielte UX-Lauf ersetzt keine Freigabe eines stabilen Core-0.4.0-Releases.

Keine Versionsänderung, kein Commit, Push oder Release.
