# CLI-konforme Diagnosedarstellung — 29. Oktober 2026

> Plugin-Versionsangaben wurden auf 0.1.0 vereinheitlicht. Historische Prüfergebnisse, Größen, Hashes und Logauszüge beziehen sich weiterhin auf den damaligen Build, nicht auf das neu erzeugte Paket.

> Stand des Vorgänger-Builds 0.1.0. Die aktuelle erlaubte v0.2.0-Rückfalloberfläche in 0.1.0 ist in [readable-core-view.md](readable-core-view.md) beschrieben. Die Grenze einer semantischen nativen Gruppenzuordnung bleibt bestehen.

## Umsetzung

Die bestehende JSON-Prüfung, Projektkoordination, Core-Erkennung, Einstellungen und Editor-Pipeline bleiben erhalten. `Sillbeam Problems` besitzt jetzt zwei klar getrennte Ansichten:

1. **Core diagnoses (original CLI)** zeigt die unveränderte stdout-Ausgabe von `php bin/console sillbeam:architecture --all --no-ansi -v`. Core selbst bestimmt Gruppen, Reihenfolge, Nummern, Modulbezeichnungen, Problem-/Auswirkungstexte, Warnungen und nächste Schritte. Alle Gruppen sind aufgeklappt; Textsuche mit Enter/Previous/Next wechselt zwischen ihren Abschnitten, ohne weitere Prozesse zu starten. Der Text ist kopierbar, nicht editierbar, mit nativer Schrift/Farbgebung und Soft-Wrap.
2. **Findings / locations (JSON)** bietet eine kompakte native Fundstellenliste. Auswahl zeigt die exakte Originalmeldung und alle vorhandenen Kontextfelder, einschließlich Regel, Severity, Datei, Zeile, Modul, Ziel, Klasse und zukünftigen Schema-1-Kontextfeldern. Pfadbeschriftungen sind innerhalb der Projektwurzel relativ; technische Details behalten vollständige Pfade. Klick, Enter und „Open reported location“ verwenden nur eine tatsächlich vorhandene Datei mit gültiger gemeldeter Zeile. Allgemeine Findings bleiben ohne erfundene Navigation sichtbar.

Die kompakte Zusammenfassung zeigt den fachlichen Ergebniszustand, Finding-Anzahl, Fatal-Anzahl, Vollständigkeit und gemessene JSON-Analysedauer. Diagnoseanzahl und Gruppennummerierung stehen im **Originalheader von Core**. Sie werden im nativen Header nicht aus unzureichenden Daten errechnet.

Der Hover erklärt weiterhin den tatsächlich gemeldeten Verstoß mit Originalmeldung und Regelcode. Die generische JSON-`context.suggestion` wird vollständig als technisches Originalfeld behalten, aber nicht mehr automatisch als gruppenabhängige Empfehlung angehängt. Dadurch ersetzt ein generischer JSON-Hinweis nicht Cores differenzierte Warnung bei Zyklen, Privacy-Verstößen oder unvollständiger Evidenz. Fachliche Lösungsvorschläge kommen ausschließlich aus der originalen CLI-Präsentation.

## Verbindliche Core-Referenz

Unverändertes Paket `websign-dev/sillbeam-core` v0.2.0, Tag-Commit `cf2f4102ad7c15db30ad5c5af21852bc2aaec99a`. Verifiziert über das lokale Repository-Tag und das Composer-Lockfile; keine Änderungen an Core.

Geprüft wurden insbesondere:

- `src/Architecture/Diagnostic/DiagnosticCollection.php`, `DiagnosticContext.php`, `DiagnosticRuleCatalog.php`, `Diagnosis.php` und die zugehörigen Evidenz-/Resolution-Typen.
- `src/Architecture/Console/ArchitectureCommand.php`, `ArchitecturePresentation.php`, `ArchitectureRenderer.php`.
- `ArchitectureReport.php`, CLI- und Architektur-Referenz.
- Diagnosegruppierungs- und CLI-Golden-Tests aus dem Tag, insbesondere `DiagnosticCollectionTest.php` und `ArchitectureRendererTest.php`.

Schema 1 serialisiert ausdrücklich nur Findings und Katalogdaten, **nicht** `ArchitectureReport::presentation`. Die Präsentation benötigt den vollständigen Analyse-/Discovery-Kontext. Gleiche Regelcodes, Dateien oder nicht belegte Modulpaare reichen laut Core nicht zur Diagnosegruppierung. Auch Erklärungstexte und sichere nächste Schritte sind kontextabhängig. Deshalb wird weder die interne PHP-Engine in Kotlin nachgebaut noch die menschenlesbare CLI-Ausgabe in Diagnoseobjekte zurückgeparst.

Die vorhandenen Optionen `--all` und `--issue=N` sind verifiziert. `--issue=N` wäre ein neuer vollständiger Analyselauf pro Auswahl; deshalb lädt das Plugin stattdessen einmal `--all` und sucht anschließend lokal im erhaltenen Text. `-v` ergänzt die originale technische Evidenz. `--no-ansi` ist die offizielle Option für die reine Textdarstellung.

## Vergleich mit der Core-CLI

| Bereich | Identität / bewusste Grenze |
|---|---|
| Gruppierung und Diagnoseanzahl | Unverändert durch die originale CLI-Ausgabe; keine native Gruppierungslogik. |
| Nummern und Reihenfolge | Core bestimmt sie für den zusätzlichen CLI-Lauf; keine stabilen IDs über Analyseläufe hinweg. |
| Problem, Auswirkung, wichtiger Kontext, nächste Schritte | Unveränderter Core-Text, einschließlich bedingter Domain-Optionen und Warnungen. |
| Vollständige Original-Findings | Originalansicht mit `--all -v`; native technische Detailansicht mit Originalmeldung und vollständigem JSON-Kontext. |
| Native Übersicht | Einzelne JSON-Findings/Fundstellen, ausdrücklich keine rekonstruierten Core-Diagnosegruppen. |
| Navigation | JSON-Datei/-Zeile, nicht aus formatierten CLI-Pfaden extrahiert. Ohne gültige Position kein Navigationsziel. |
| Schmale Fenster / Theme | Vertikaler Split, native Farben, Soft-Wrap statt horizontalem Textscrollen; keine ANSI-Farben im Originaltext. |
| Gruppenauswahl | Alle Diagnosen sind aufgeklappt, lokales Suchen statt nativer semantischer Gruppenauswahl oder `--issue`-Prozess pro Klick. |

## Prozessausführung, Cache und Aktualität

- Die automatische JSON-Prüfung startet weiterhin genau ihren bisherigen Analyseaufruf. Hover, Finding-Auswahl, Navigation, Suche und UI-Refresh starten keinen Core-Prozess.
- **Load original Core diagnoses** fordert maximal einen zusätzlichen CLI-Lauf für den aktuellen Ergebnis-Snapshot an. Mehrfachklicks/API-Anforderungen während Loading oder nach Ready werden zusammengefasst. Bei einem Ausführungsfehler kann explizit erneut geladen werden.
- Der zusätzliche Lauf verwendet denselben lokalen PHP-Interpreter, Projekt-Worker, Prozessrunner, Timeout und sichere Argumentliste. JSON- und Textanalyse laufen nie parallel pro Projekt.
- Vor und nach dem CLI-Lauf wird der gespeicherte Dateibestand mit dem JSON-Snapshot verglichen. Snapshot-Identität verhindert überholte Veröffentlichungen. Änderungen entfernen den bisherigen CLI-Text und brechen überholte Prozesse ab.
- Eine atomare bedingte Snapshot-Verwerfung verhindert, dass ein alter CLI-Dateivergleich eine währenddessen neu angeforderte JSON-Prüfung verwirft.
- Exit 0/1/2 muss zum zugehörigen JSON-Ergebnis passen. Abweichungen oder leere stdout-Ausgaben werden als Fehler gezeigt; es wird keine erfundene erfolgreiche Diagnose erzeugt. Exit 2 mit passendem unvollständigem Snapshot darf seine originalen verfügbaren Erklärungen anzeigen.
- Die CLI-Präsentation aktualisiert die Oberfläche, ohne den Editor-Daemon erneut zu starten oder den JSON-Snapshot zu ersetzen.

## Tests und echte Referenzen

`python3 integration/verify.py` erzeugt elf reale Core-Szenarien und stellt die isolierte Anwendung danach wieder her: gültig, Einzelverstoß, zwei zusammengehörige Referenzen, mehrere unabhängige Diagnosen, Korrektur, inaktives Ziel, private Grenze, allgemeiner Konfigurationsfehler, unbekannte Klasse, Zyklus und Parsefehler.

Reale Core-Ergebnisse bestätigen:

- Zwei Referenzen A → B ohne direkte Deklaration: **2 Findings, 1 Diagnose**.
- Dieselben Referenzen plus unabhängige unbekannte Klasse: **3 Findings, 2 Diagnosen**.
- Der Zyklus behält die Core-Warnung, dass Sillbeam die zu entfernende Abhängigkeit nicht für die Anwendung entscheidet.
- Bei Fatal-/Konfigurationsfehlern bleibt der Zustand unvollständig; allgemeine Findings erhalten keine künstliche Datei.

JSON-Referenzen liegen unter `src/test/resources/reports/`; portable Originaltext-Referenzen unter `src/test/resources/cli/`. Die portablen Text-Referenzen stammen aus `--all --no-ansi` beziehungsweise einmal `--issue=2 --no-ansi`; sie behalten die erklärenden Originaltexte ohne die maschinenabhängigen, umbrochenen Vollpfade von `-v`. Die Laufzeitansicht nutzt zusätzlich `-v`. Ihre **zeichengetreue Gleichheit mit einem direkten Core-Aufruf im selben temporären Projekt** prüft der Koordinator-Plattformtest separat, ohne Pfadumschreibung.

Neue Tests prüfen Kontext-/Dauer-Erhalt, Zusammenfassung, vollständigen Originaltext für alle elf Szenarien, mehrere Fundstellen, fehlende/ungültige Zeilen, native Auswahl/Enter-Navigation, lokale Suche, Cache-Wiederverwendung, Fehler/Retry, veraltete Ergebnisse und Snapshot-Token-Übergabe. Der reale Koordinator-Test lädt die Originalansicht fünfmal an und bestätigt nur einen zusätzlichen Prozess; spätere wiederholte Anforderungen erzeugen keinen weiteren. Er prüft außerdem Cancellation eines laufenden Original-CLI-Prozesses bei Bearbeitung und das Entfernen des alten Textes nach Korrektur.

Abschließend tatsächlich ausgeführt:

```bash
python3 integration/verify.py
JAVA_HOME=/snap/phpstorm/709/jbr GRADLE_USER_HOME="$PWD/.gradle-home" \
  ./gradlew test buildPlugin -PlocalIde=/snap/phpstorm/709 --console=plain
```

**Ergebnis: BUILD SUCCESSFUL, 26 Tests, 0 Fehler, 0 übersprungene Tests.** Die elf realen Referenzszenarien waren ebenfalls erfolgreich. Protokolle: `build/logs/cli-core-reference.log`, `build/logs/cli-diagnostics-final.log`; Testberichte: `build/test-results/test/` und `build/reports/tests/test/index.html`.

Die unabhängige Prüfung fand den beschriebenen Fall einer neuen Analyseanforderung während eines alten CLI-Dateivergleichs. Der gezielte Token-Übergabetest reproduzierte den Fehler (RED); die atomare bedingte Verwerfung besteht anschließend zusammen mit der Gesamtsuite (GREEN). Er simuliert deterministisch den Token-Wechsel während der Scan-Phase; der echte Koordinator-Test deckt zusätzlich Bearbeitung und Prozessabbruch während der laufenden Original-CLI-Ausführung ab.

Aktualisierte lokal installierbare ZIP: `build/distributions/sillbeam-phpstorm-0.1.0.zip`.

SHA-256: `ef60907d68aa7ad4781889279cafaa5885d5e3e8c3297c4cda2dc7e694e22489`.

Der lokale IDE-Pfad gehört ausschließlich zur verifizierten Testumgebung und ist keine fest kodierte Projektvorgabe. Die normale Build-Konfiguration verwendet weiterhin PhpStorm 2026.2.3 / Buildlinie 262, Kotlin 2.3.20, Gradle 9.1.0 und JDK 25.

## Verbleibende Grenzen / spätere Core-Schnittstelle

Eine native 1:1-Gruppenliste mit Auswahl, Diagnoseanzahl außerhalb des Originaltexts und direkten Links von jeder CLI-Gruppe zu ihren JSON-Findings ist mit Schema 1 nicht zuverlässig möglich. Dafür wäre eine **offizielle versionierte strukturierte Diagnostic-API** nötig: Gruppenreihenfolge/run-lokale IDs, Original-Finding-Zuordnung, Titel/Relationen, Problem-/Auswirkungs-/Caution-Texte und kontextgeprüfte nächste Schritte aus demselben Analyse-Snapshot. Sie wurde hier weder eingeführt noch durch interne Core-Klassen im Plugin umgangen.

JSON und CLI sind zwei getrennte Core-Ausführungen auf demselben überprüften Dateistand. Dynamische PHP-Konfiguration, externe Zustände oder andere nicht dateibasierte Einflüsse können theoretisch zwischen ihnen variieren; der Dateivergleich macht daraus keine atomare gemeinsame Core-Ausführung. Eine spätere Core-API sollte beide Darstellungen aus einer einzigen Analyse liefern.

Native Finding-Zeilen bleiben bewusst knapp; mehrere Findings mit identischer Position/Regel unterscheiden sich erst in der ausgewählten Originalmeldung. Sehr große Originaltexte unterliegen dem vorhandenen 16-MiB-Prozesslimit; das Einsetzen und Soft-Wrap-Layout des nativen Textbereichs kann bei ungewöhnlich großen Reports merklich dauern. Es werden keine Inhalte still gekürzt oder Empfehlungen zusammengefasst.

Die automatisierten Tests decken reale Core-/IDE-Highlighting- und native Panel-Interaktionen ab. Eine vollständige interaktive Sichtprüfung aller Themes, schmaler Fenster und Maus-/Hover-Interaktionen bleibt wie beim bisherigen Prototyp offen. Keine Commits, Pushes, Tags oder Veröffentlichungen.
