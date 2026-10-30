# Verifikation — 28.–29. Oktober 2026

> Historischer Nachweis des ursprünglichen Prototyps. Der aktuelle Diagnosedarstellungs-Build, seine 26 Tests und sein neuer ZIP-Hash stehen in [CLI-konforme Diagnosedarstellung](cli-diagnostics.md).

## Umgebung und Referenz

PhpStorm 2026.2.3, Build 262.10968.76, lokaler JBR 25.0.4; PHP 8.5.4; Symfony FrameworkBundle 7.4 (exakte Version im Fixture-Lockfile); Core v0.2.0, Commit `cf2f4102ad7c15db30ad5c5af21852bc2aaec99a`. Core wurde unverändert als externe Abhängigkeit verwendet. Kein Commit, Push, Tag oder Release wurde erstellt.

Vor Umsetzung gelesen: `ArchitectureReport.php`, `Console/Application.php`, CLI-Referenz, Schema und Architektur-Referenz sowie Core-Reporting-Unit-/Integrationstests. Die JSON-Fixtures wurden mit echtem Core erzeugt, nicht manuell erfunden. Nur die absolute Fixture-Wurzel wurde durch `__PROJECT__` ersetzt.

Build: Kotlin 2.3.20, Gradle Wrapper 9.1.0, IntelliJ Platform Gradle Plugin 2.19.0, JDK 25, Ziel Buildlinie `262.*`. Java 25 erklärt die Wahl von Gradle 9.1.0. `com.jetbrains.php` ist als Build- und Runtime-Abhängigkeit deklariert.

## Tatsächlich ausgeführte Befehle

```bash
composer install --working-dir=integration/app --no-interaction --prefer-dist
python3 integration/verify.py
./gradlew test buildPlugin tasks --all -PlocalIde=/snap/phpstorm/709 --console=plain
./gradlew test buildPlugin -PlocalIde=/snap/phpstorm/709 --console=plain
```

In dieser Umgebung wurde `JAVA_HOME=/snap/phpstorm/709/jbr` und ein projektlokales, ignoriertes `GRADLE_USER_HOME` gesetzt. Der feste lokale Snap-Pfad ist nur ein Protokoll des Testsystems, keine Projektvorgabe. Ein Build ohne `localIde` bezieht die fest konfigurierte PhpStorm-Zielversion über Gradle.

Der erste Lauf meldete einen fehlerhaften Test: Der reale Zyklus besitzt eine Deskriptordatei, aber keine Zeile. Der Test für allgemeine Probleme verwendet inzwischen einen realen Konfigurationsfehler ohne Datei. Der erste Editor-Plattformtest verwendete ein virtuelles Dateisystem und wurde auf echte lokale Testdateien umgestellt. Eine weitere Test-Fixture-Korrektur verwendete `WriteCommandAction` für Dokumentänderungen. Diese fehlgeschlagenen Zwischenläufe sind keine Produktnachweise.

Die Gradle-Tasks `test`, `buildPlugin` und `runIde` wurden durch `tasks --all` tatsächlich aufgelistet. Ergebnisse des abschließenden Laufs werden unten festgehalten.

## Echte Core-Szenarien

`python3 integration/verify.py` führt neun isolierte CLI-Szenarien aus und stellt die Anwendung wieder her:

| Szenario | Exit | Tatsächliches Finding | Dauer des aufgezeichneten Laufs |
|---|---:|---|---:|
| Gültige Struktur | 0 | keines | 193,1 ms |
| Nicht deklarierte echte Klassenreferenz | 1 | `code.undeclared_dependency` | 172,4 ms |
| Korrekte Dependency deklariert | 0 | keines | 171,3 ms |
| Inaktives Ziel | 1 | `code.inactive` | 192,9 ms |
| Private Modulgrenze | 1 | `code.private` | 183,5 ms |
| Ungültige Konfiguration | 2 | `report.execution`, ohne Dateizuordnung | 136,7 ms |
| Unbekannte Anwendungsklasse | 1 | `code.unknown_class` | 182,0 ms |
| Dependency-Zyklus | 1 | `dependency.cycle` | 179,3 ms |
| Ungültige PHP-Syntax | 2 | `source.parse` | 167,3 ms |

Das sind einzelne lokale CLI-Messungen, keine allgemeine Performancegarantie. Dateiscan, IDE-Debounce und Highlighting-Latenz sind darin nicht enthalten. Aktuelle maschinenlesbare Messwerte: `integration/measurements.json`.

## Automatisierte Prüfungen

- `PipelineTest`: echte Reports/Exit-Codes, JSON-/Schemafehler, unterstützte tatsächliche Core-Installation, Pfade und Zeilen, Generationen und Ersetzen korrigierter Findings.
- `LocalProcessTest`: echter PHP-Prozess, Exit 1 mit getrenntem stdout/stderr, Startfehler, Timeout, Cancellation, echte Symfony/Core-Analyse und Erkennung.
- `AnnotatorTest`: Zuordnung des echten Core-Findings zur gemeldeten Zeile und leeres Ergebnis nach Korrektur; allgemeine Probleme ohne erfundene Editorposition.
- `EditorPlatformTest`: registrierter External Annotator durch den tatsächlichen PhpStorm-Highlighting-Daemon, Unterstreichungsbereich, Entfernen nach Korrektur und Ablehnung veränderter Dokumentinhalte.
- `CoordinatorPlatformTest`: echte lokale Symfony-Projektwurzel, tatsächliche IDE-Dokument-/Save-Ereignisse, echte PHP/Core-Prozesse, zehn schnelle Saves, Fehleranzeige, Dependency-Korrektur, Schreibpausen-Speicherung und Inaktivität ohne Core.

Die reinen Annotator-Tests verwenden echte Core-Reports mit auf die temporäre Testdatei abgebildetem Pfad. Der Koordinator-Test führt dagegen die CLI in seiner tatsächlichen temporären Symfony-Projektwurzel aus; dort ist keine Report-Pfadumschreibung erforderlich.

## Abschlussstatus

Am 29. Oktober erneut vollständig ausgeführt:

```bash
JAVA_HOME=/snap/phpstorm/709/jbr GRADLE_USER_HOME="$PWD/.gradle-home" \
  ./gradlew test buildPlugin -PlocalIde=/snap/phpstorm/709 --rerun-tasks --console=plain
```

**Ergebnis: BUILD SUCCESSFUL, 19 Tasks tatsächlich ausgeführt, 15 Tests, 0 Fehler, 0 übersprungene Tests.** Protokoll: `build/logs/resume-verification.log`; JUnit-Ergebnisse: `build/test-results/test/`.

Der vollständige Koordinator-Test bestätigt echte CLI-Ausführung, Datei und Editorzeile, Entfernen der Markierung nach Dependency-Korrektur, beide Betriebsarten, Cancellation bei Änderungen während eines laufenden Prozesses sowie Inaktivität ohne Core. Zehn aufeinanderfolgende IDE-Saves benötigten **530 ms** und wurden mit **800 ms Debounce zu genau einem Core-Architekturaufruf** zusammengefasst. Die Prozessaufrufe zählt ein lokaler Test-Proxy, der anschließend das echte PHP ausführt. Es werden keine Analyseergebnisse simuliert.

Die unabhängige Code-Prüfung fand einen Konflikt zwischen ausstehendem Autosave und manueller Prüfung. Der Regressionstest schlug zunächst reproduzierbar fehl; nach Trennung der Speicher- und Analysetimer besteht er. Der Test umfasst zwei geänderte Dateien, manuellen Save und manuellen Analyseaufruf während eines ausstehenden Autosaves. Auch die Symlink-Zuordnung wurde mit einem zunächst fehlschlagenden Test korrigiert. Ein während der Analyse geänderter Dateibestand erhält jetzt einen ausdrücklichen Verwerfungsstatus statt eines dauerhaft laufenden Status.

Erzeugtes Artefakt:

`build/distributions/sillbeam-phpstorm-0.1.0.zip`

SHA-256: `d976ea9cc03e36ee87f02957d7baf5c0063f1a6dbc5eeb8f4f67e5940edfccf5`

Zusätzlich ausgeführt:

```bash
JAVA_HOME=/snap/phpstorm/709/jbr GRADLE_USER_HOME="$PWD/.gradle-home" \
  timeout --signal=TERM --kill-after=10s 45s \
  ./gradlew runIde -PlocalIde=/snap/phpstorm/709 --console=plain
```

Die separate Sandbox erreicht den PhpStorm-Willkommensbildschirm. Ihr Protokoll bestätigt `Loaded custom plugins: Sillbeam for PhpStorm (0.1.0)`. Der Starttest ist auf 45 Sekunden begrenzt; Exit 124 durch `timeout` ist keine abgeschlossene normale IDE-Sitzung. Startprotokoll: `build/logs/runIde.log`; IDE-Protokoll: `.intellijPlatform/sandbox/sillbeam-phpstorm/PS-2026.2.3/log_runIde/idea.log`. Im grafischen Startprotokoll steht eine Wayland-Fokusmeldung des JBR (`Unexpected focus owner ... FlatWelcomeFrame`) sowie Warnungen mitgelieferter JetBrains-Komponenten. Daraus wird keine fehlerfreie interaktive GUI-Sitzung abgeleitet.

**Abnahmegrenze:** Der Kernablauf ist mit realem Core und dem realen PhpStorm-Highlighting-Daemon automatisiert nachgewiesen. Installation und vollständige manuelle Bedienung über „Install Plugin from Disk“, Hover, Tool-Window-Navigation und sichtbare Editorinteraktion wurden in dieser Sitzung nicht interaktiv geprüft. Die native IDE-Oberfläche steht den verfügbaren Browser-Automatisierungswerkzeugen nicht zur Bedienung offen. Deshalb bleibt die vollständige grafische Abnahme ausdrücklich **nicht vollständig verifiziert**. Anleitung zur Nachprüfung: README.

Weitere Grenzen: keine verifizierte IDE-Buildlinie außerhalb `262.*`, keine Windows-/macOS-Laufzeitprüfung, kein Remote-PHP, keine Monorepo-Erkennung. Die lokale Composer-Integration und die Plattformtests wurden auf Linux mit PHP 8.5/Symfony 7.4 durchgeführt. Offene Produktfunktionen für eine spätere Version stehen in README; es wurden keine zusätzlichen Funktionen außerhalb des Scopes implementiert.

## Core-Mindestversion 0.3.0 (30.10.2026)

Die Installationserkennung akzeptiert jetzt Core ab 0.3.0 statt ausschließlich 0.2.0.
Der Vergleich erfolgt numerisch; `v`-Präfixe und Build-Metadaten sind zulässig.
0.2.x, Vorabversionen von 0.3.0 und unbekannte Versionsangaben werden abgelehnt.
Die Integrationstest-Fixture ist über Composer auf v0.3.0 fixiert (Anforderung `>=0.3.0`).
Neuere Core-Versionen müssen weiterhin die verwendete CLI und JSON-Schema 1 bereitstellen.

Der Regressionstest schlug zunächst mit der bisherigen Erkennung für v0.3.0 fehl.
Nach der Änderung: 40 Tests, keine Fehler und keine übersprungenen Tests,
mit echter Core-v0.3.0-Installation in der Fixture.
