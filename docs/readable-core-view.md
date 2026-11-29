# Zentrale, lesbare Core-Diagnosen — Plugin 0.1.0

> Plugin-Versionsangaben wurden auf 0.1.0 vereinheitlicht. Historische Prüfergebnisse, Größen, Hashes und Logauszüge beziehen sich weiterhin auf den damaligen Build, nicht auf das neu erzeugte Paket.

Stand: 29. Oktober 2026. Arbeitsbranch: `prototyp`, Ausgangscommit `4592a47` (0.1.0). Änderungen bleiben lokal und uncommittet.

## Verifizierte Schnittstellengrundlage

Die veröffentlichten Core-Tags wurden mit `git ls-remote --tags https://github.com/WebSign-Dev/sillbeam-core.git` gelesen. Sie enden bei `v0.2.0` (`cf2f4102ad7c15db30ad5c5af21852bc2aaec99a`). Das installierte Testpaket und sein Lockfile verwenden genau diese Version. Es gibt dort keinen neueren veröffentlichten strukturierten Diagnoseexport.

Die tatsächlichen Implementierungen von `ArchitecturePresentation`, `ArchitectureRenderer`, `ArchitectureReport`, `DiagnosticCollection`, `Diagnosis` und `ArchitectureCommand` sind die Grundlage. Die komplette Plugin-Pipeline, Einstellungen, Ereignisse, Cache, Prozessrunner und die vorhandenen Tests wurden beibehalten. Core wurde nicht geändert.

## Neue Hauptansicht

Die frühere technische JSON-Finding-Liste ist nicht mehr die Hauptoberfläche. Beim Öffnen von **Sillbeam Problems** steht der tatsächliche Core-Diagnosetext im Mittelpunkt. Core selbst liefert darin Diagnosis Overview, run-lokale Nummern/Reihenfolge, Beziehungen, Anzahl und Erklärungen.

- Oben: kompakter nativer Status mit Finding-/Fatal-Anzahl, Vollständigkeit, gemessener JSON-Prüfdauer sowie vorhandenen Modul-/Project-Anzahlen aus den JSON-Arrays. Nicht verfügbare Anzahlen werden nicht geraten. Diagnoseanzahl bleibt im originalen Core-Header.
- Mitte: ein read-only IntelliJ-Editor-Viewer mit nativen Theme-Farben und IDE-Schrift, Soft-Wrap und hervorgehobenen vorhandenen Abschnittsüberschriften.
- Die Abschnitte `WHAT IS WRONG`, `! IMPORTANT CONTEXT` und `POSSIBLE NEXT STEPS` bleiben sichtbar. Nur `TECHNICAL DETAILS` und `ORIGINAL FINDINGS` werden standardmäßig gefaltet.
- **Find / Previous / Next** durchsucht den vorhandenen Text lokal. **Next section** springt zwischen den tatsächlich vorhandenen festen CLI-Abschnittsüberschriften. Es werden keine Diagnoseobjekte, Gruppenzuordnungen oder Titel aus formatiertem Text rekonstruiert.
- **Original Core Output** klappt denselben unveränderten Dokumenttext vollständig auf; es gibt keinen weiteren Core-Aufruf. Der komplette Text ist über die nativen Editor-Aktionen auswählbar und kopierbar.
- **Locations** öffnet die sekundäre Liste tatsächlicher JSON-Fundstellen. Breite Fenster zeigen sie standardmäßig rechts; schmale Fenster verbergen sie zunächst und ordnen sie beim Öffnen unterhalb an. Eine manuelle Sichtbarkeitswahl bleibt bei späterem Resize erhalten.
- **Technical details** ist in der Fundstellenansicht standardmäßig zugeklappt. Es erhält Originalmeldung, Rule, Severity, vollständige Pfade, Modul/Ziel/Klasse und kompletten JSON-Kontext.

Die Hauptansicht hat damit eine lesbare Core-Hierarchie statt einer Liste wiederholter technischer Meldungen. Die Rohdaten bleiben für Nachforschungen zugänglich.

## Exakte Textidentität statt neuer Diagnoselogik

Laufzeitquelle bleibt die vorhandene offizielle CLI:

```text
php bin/console sillbeam:architecture --all --no-ansi -v
```

Das Dokument erhält stdout unverändert. Die bekannten, im Renderer verifizierten festen Abschnittslabels werden ausschließlich typografisch markiert und für visuelle technische Faltungen verwendet. Es werden weder Nummern/Modulnamen/Regelcodes ausgewertet noch Finding-Gruppen aufgebaut. Bei unbekannter Formatierung bleibt der Text ohne diese Dekoration sichtbar. Die vollständige Originalansicht verwendet dasselbe Dokument; versteckte Inhalte werden nicht gekürzt oder ersetzt.

Das ist die im Auftrag erlaubte v0.2.0-Rückfalllösung. Eine native semantische Gruppenliste, Auswahl einer Gruppe mit exakt zugeordneten Finding-Links und gruppenbezogene Hover sind damit weiterhin **nicht** behauptet. Die tatsächlichen Core-Gruppen und Erklärungstexte sind in der zentralen Ansicht lesbar; die separate Fundstellenliste gilt für alle JSON-Findings und ist entsprechend beschriftet.

## Navigation und Hover

Jede vorhandene Datei mit gültiger gemeldeter Zeile ist aus Locations einzeln navigierbar. Dateiprüfung und VFS-Auffrischung finden im Hintergrund statt, das Öffnen des Editors auf dem UI-Thread. Fehlende Dateien, fehlende/ungültige Zeilen und allgemeine Findings bekommen kein erfundenes Navigationsziel.

Die vorhandenen Editor-Unterstreichungen bleiben erhalten. Hover behalten gemäß dem Auftrag die korrekte Original-Finding-Meldung mit Regelcode. Eine entsprechende Core-Diagnose samt ihren gruppenabhängigen Lösungen wird nicht aus Text oder Modulnamen erraten. Dafür fehlt in Schema 1 die offizielle Finding-zu-Diagnose-Zuordnung.

## Performance und Lebenszyklus

Das Tool Window fordert den gecachten Core-Text einmal pro sichtbarem Snapshot an. Wiederholte UI-Aktualisierungen und Sichtbarkeitsereignisse laden ihn nicht erneut. Bei geschlossenem Fenster läuft nur die bisherige JSON-Live-Prüfung. Ein neuer Snapshot benötigt bei sichtbarer Hauptansicht einen kontrollierten zusätzlichen CLI-Lauf; dieser unvermeidbare v0.2.0-Aufwand wird nicht als inkrementelle Analyse bezeichnet.

Die bestehende Single-Worker-Pipeline serialisiert JSON- und Textprozesse und behält Debounce, Timeout, Cancellation und die atomare Snapshot-Verwerfung. Überholter Text wird bei Änderungen entfernt. Auswahl, Hover, Navigation, Suchen, Falten, Resize und Originalansicht-Umschalten starten keine Analyse.

Textlayout und Dokumenterstellung laufen auf einem Hintergrundexecutor. Native Hervorhebungen und Faltungen werden in Blöcken von höchstens 64 Abschnitten auf die Oberfläche übertragen. Auch umfangreiches Auf-/Zuklappen wird gebündelt. Textsuche läuft im Hintergrund und verwirft überholte Suchanfragen. Eine eigene Präsentationsgeneration verhindert, dass ein altes Dokument nach einem neuen Ergebnis oder Disposal wieder erscheint. Native Viewer und Listener werden mit dem Tool-Window-Content freigegeben.

## Verifikation

Verwendet werden weiterhin elf echte Core-Szenarien: gültig, einzelner Verstoß, mehrere zusammengehörige Findings, mehrere unabhängige Diagnosen, Korrektur, inaktives Ziel, Privacy-Verstoß, unbekannte Klasse, Zyklus, allgemeiner Ausführungsfehler und Parsefehler. Die vorhandenen Referenzen sind keine erfundenen CLI-Texte.

Neue beziehungsweise erweiterte Tests prüfen:

- Unveränderten Core-Dokumenttext für alle vorhandenen Referenzfälle, Reihenfolge und vorhandene Abschnitte.
- Exakte Warnungsüberschrift `! IMPORTANT CONTEXT`; Warnungen und nächste Schritte werden nie als technische Evidenz verborgen.
- Standardfaltung und vollständig aufgeklappte Originalansicht mit identischen Dokumentzeichen.
- Sichtbarkeitsgebundenes einmaliges Laden, lokale Suche und Abschnittsnavigation, stale Dokumente und Editor-Disposal.
- Sekundäre Fundstellen, standardmäßig geschlossene technische Details und vertikale/horizontale Anordnung.
- Native Editor-Farben mit tatsächlich verfügbaren hellen und dunklen IDE-Editor-Schemes. Das ist keine vollständige manuelle Abnahme aller IDE-Themes.
- Große Präsentationen aus wiederholten echten Core-Texten für gestaffelte Faltungen und schnelle Suchfolgen. Dieser Performance-Test ersetzt nicht die vorhandenen realen Core-/Prozessintegrationstests.
- Den bestehenden vollständigen Core-/Save-/Editor-/Cache-/Cancellation-Ablauf; auch der wirklich ausgeführte verbose CLI-Text erhält nur technische Faltungen.

Automatisierte Offscreen-Renderings realer Core-Referenzen entstehen unter `build/screenshots/core-main-520.png` und `core-main-1400.png`. Sie wurden visuell kontrolliert. Sie zeigen das Test-Look-and-Feel der isolierten IDE-Tests und sind keine Screenshots der persönlichen PhpStorm-Installation.

Tatsächlich abschließend ausgeführt:

```bash
JAVA_HOME=/snap/phpstorm/709/jbr GRADLE_USER_HOME="$PWD/.gradle-home" \
  ./gradlew test buildPlugin -PlocalIde=/snap/phpstorm/709 --console=plain
```

**BUILD SUCCESSFUL; 32 Tests, 0 Fehler, 0 übersprungene Tests.** Der letzte Durchlauf einschließlich der expliziten Resize-/Renderprüfung steht in `build/logs/readable-acceptance.log`; JUnit-Ergebnisse in `build/test-results/test/`. Die zusätzlichen großen Fold-/Suchtests und die unabhängige Code-Prüfung wurden vor diesem letzten Lauf berücksichtigt. Die Prüfung fand keine wesentlichen offenen Probleme; ihre Hinweise zu veralteten Suchtreffern, großen Faltvorgängen und einem irreführenden Status wurden korrigiert.

Erzeugte und auf Manifest-Version **0.1.0** geprüfte ZIP:

`build/distributions/sillbeam-phpstorm-0.1.0.zip`

SHA-256: `8681dab5fac8b30f2b9854c049e9e89dbdc9ef2fd95a8d7b2aeae873eccaedc1`.

Die Entwicklungsumgebung bleibt PhpStorm 2026.2.3 / Buildlinie 262, JBR/JDK 25, Kotlin 2.3.20 und Gradle 9.1.0. Der lokale Snap-Pfad ist lediglich der protokollierte Entwicklungsrechner; ohne `localIde` nutzt der Build weiterhin die fest konfigurierte Zielversion.

Zusätzlicher Sandbox-Starttest:

```bash
JAVA_HOME=/snap/phpstorm/709/jbr GRADLE_USER_HOME="$PWD/.gradle-home" \
  timeout --signal=TERM --kill-after=10s 45s \
  ./gradlew runIde -PlocalIde=/snap/phpstorm/709 --console=plain
```

Die separate Sandbox lädt nachweislich `Sillbeam for PhpStorm (0.1.0)` und erreicht die IDE-Oberfläche. Protokoll: `build/logs/readable-sandbox.log`, IDE-Log unter `.intellijPlatform/sandbox/sillbeam-phpstorm/PS-2026.2.3/log_runIde/idea.log`. Der Befehl war auf 45 Sekunden begrenzt und endete regulär mit Exit 0 / `BUILD SUCCESSFUL in 42s`; dies ist kein Nachweis einer vollständig manuell geprüften IDE-Sitzung. Die neue Oberfläche wurde zusätzlich in den automatisierten Plattformtests gerendert und die erzeugten Bilder tatsächlich visuell geprüft. Unterschiedliche Editor-Schemes sind getestet, die vollständige manuelle Theme-/Hover-/Mausabnahme bleibt offen.

## Grenze und Core v0.3.0

Ein minimaler späterer Vertrag ist in [diagnostic-api-gap.md](diagnostic-api-gap.md) beschrieben: dieselbe vollständige Core-Analyse muss sowohl Original-Findings als auch die geordnete originale Diagnosepräsentation und eindeutige `findingIndexes`-/`assignments`-Zuordnungen versioniert exportieren. Damit kann das Plugin eine echte native Diagnoseauswahl und dieselben Core-Erklärungen im Hover anbieten. Das wurde nicht durch interne Core-Aufrufe oder eine Kotlin-Nachbildung umgangen.

JSON und lesbarer CLI-Text sind bei v0.2.0 weiterhin getrennte Core-Läufe auf demselben überprüften Dateistand. Dynamische externe Zustände sind dadurch nicht atomar eingefroren. Ungewöhnlich große native Dokumente können trotz Hintergrundaufbereitung UI-Layoutkosten verursachen; eine allgemeine Reaktionszeitgarantie wird nicht behauptet. Eine vollständige interaktive Prüfung in der nativen PhpStorm-Oberfläche bleibt zusätzlich zur automatisierten Plattform-/Renderprüfung offen.
