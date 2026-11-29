# Befund: Warum die aktuelle Oberfläche das CLI-Ziel verfehlt

> Plugin-Versionsangaben wurden auf 0.1.0 vereinheitlicht. Historische Prüfergebnisse, Größen, Hashes und Logauszüge beziehen sich weiterhin auf den damaligen Build, nicht auf das neu erzeugte Paket.

> Stand des Vorgänger-Builds 0.1.0. Die aktuelle erlaubte v0.2.0-Rückfalloberfläche in 0.1.0 ist in [readable-core-view.md](readable-core-view.md) beschrieben. Die Grenze einer semantischen nativen Gruppenzuordnung bleibt bestehen.

Stand: 29. Oktober 2026. Grundlage: Nutzer-Screenshot und unveränderter Core-Tag v0.2.0, Commit cf2f4102ad7c15db30ad5c5af21852bc2aaec99a.

## Tatsächlicher Fehler im Plugin

Die Ansicht „Findings / locations (JSON)“ zeigt einzelne technische Findings mit JSON-Kontext. Sie ist keine Diagnoseübersicht wie die Core-CLI. Der zusätzliche Textreiter löst die semantische Gruppierung und Auswahl in dieser Ansicht nicht. Der Hover verwendet weiterhin nur Finding.description (Regelcode und Originalmeldung). Eine neue Versionsnummer behebt diese inhaltlichen Unterschiede nicht.

## Verifizierte Datenlage in Core

- `ArchitectureReport::fromAnalysis()` erzeugt bereits beide Datenbereiche: `data` (Schema-1-Findings) und `presentation` (Core-CLI-Präsentation).
- `ArchitectureReport::toJson()` serialisiert nur `data`. `presentation` wird laut Quellcode-Kommentar ausdrücklich nicht serialisiert.
- `ArchitectureCommand::render()` gibt bei JSON nur `toJson()` aus. Text verwendet dagegen `ArchitectureRenderer` mit der vollständigen `presentation`.
- `ArchitecturePresentation::fromAnalysis()` erzeugt die tatsächlichen CLI-Issues mit `title`, `category`, `relation`, `summary`, `problem`, `impact`, `caution`, `steps`, `references`, `rule`, `detail`, `originals`.
- `DiagnosticCollection` besitzt die tatsächliche Gruppenreihenfolge und `assignments`; `Diagnosis` besitzt `findingIndexes`, `findings`, `modules`, `descriptors`, `resolutions`, `details`. Diese Typen sind als intern dokumentiert.
- Die interne Engine prüft die Evidenz und den Sicherheitskontext. Ein Plugin kann diese Ergebnisse nicht aus gleichen Regelcodes oder Modulnamen zuverlässig rekonstruieren.

## Kleinster benötigter Core-Vertrag für das gewünschte Plugin

Ein offizieller, versionierter maschinenlesbarer Export aus EINEM vorhandenen Analyse-Snapshot muss bereitstellen:

1. Bestehende Status-/Vollständigkeitsinformationen und alle Original-Findings.
2. Die von Core bereits berechnete geordnete Diagnosepräsentation einschließlich aller unveränderten Texte und Warnungen.
3. Eine eindeutige Zuordnung der Original-Finding-Indizes zu diesen Diagnosen, aus den bereits vorhandenen assignments/findingIndexes.
4. Tatsächlich vorhandene Fundstellen und run-lokale Diagnoseidentitäten; keine über Läufe hinweg versprochene Stabilität.

Dies ist ein benötigter zukünftiger Vertrag, KEIN bereits existierender Core-Befehl oder bereits verfügbares JSON-Schema. Der Export muss die vorhandene Core-Engine verwenden; keine zusätzlichen Regeln und keine Gruppierungsheuristik im Plugin. Das bestehende Schema 1 soll dabei kompatibel bleiben. Der konkrete öffentliche Einstieg und seine Versionierung müssen im Core-Projekt festgelegt und getestet werden.

Damit kann das Plugin eine echte Übersicht mit einer Zeile pro Core-Diagnose, ausgewähltem Original-Erklärungstext und zugehörigen anklickbaren Fundstellen bauen. Derselbe exportierte Diagnoseinhalt kann über die Finding-Zuordnung im Hover erscheinen. Technische Originalfelder gehören in einen eingeklappten Detailbereich, nicht in den primären Lesefluss.

## Scope-Grenze

Der bisherige Auftrag verbietet Änderungen an Sillbeam Core ausdrücklich. Core wurde nicht geändert. Die Ergänzung dieses Vertrags benötigt einen gesondert freigegebenen Core-Arbeitsschritt. Bis dahin ist die gewünschte strukturierte 1:1-Diagnosedarstellung einschließlich gruppenbezogener Hovers nicht umgesetzt; die Textansicht ist nur ein Teilnachweis, kein Ersatz dafür.
