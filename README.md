# Sillbeam for PhpStorm 0.1.0

Standardposition ist die linke Sidebar. Bereits gespeicherte Fensterpositionen bleiben erhalten. Status, Metriken, Aktionen, Diagnosen und einklappbare „Reported Locations“ stehen dort untereinander, auch bei 250 Pixeln Breite. Graph ist direkt erreichbar. Manuell nach unten verschobene Fenster behalten ihre horizontale Darstellung. Siehe [Sidebar-Prüfung](docs/vertical-sidebar-layout.md).

Aktueller lokaler UI-Stand: [Kompaktes adaptives Tool Window](docs/compact-tool-window.md) mit kompakter Navigation „Diagnosen | Fundstellen“, visuell umfließendem Originaltext, expliziter Detailansicht sowie deutscher/englischer Bedienoberfläche. Core-Diagnosetext bleibt unverändert.

**0.1.0: Linke Standard-Sidebar, adaptives schmales Layout und abgesicherte Editor-Integration.**
[Locations und Hover: Änderungen und Prüfung](docs/locations-hover.md). Enthält außerdem die bestehenden Theme-, Schrift- und Control-Anpassungen.

[UI-Anpassungen und Prüfgrenzen](docs/ui-polish.md). Das [Branding](docs/branding.md) bleibt erhalten: Das Tool Window heißt „Sillbeam“ und verwendet das originale Logo. Nach Installation PhpStorm neu starten.

Aktuelle UI-Struktur, Core-Vergleich und Prüfgrenzen: [Zentrale lesbare Core-Ansicht](docs/readable-core-view.md). Frühere technische Umsetzung: [CLI-Diagnosen](docs/cli-diagnostics.md).

Lokales Kotlin-Plugin für **Sillbeam Core ab v0.3.0** (`websign-dev/sillbeam-core`, Namespace `Sillbeam\Core\`). Das Plugin installiert oder verändert Core nicht. Die Integrationstest-Fixture verwendet Core v0.3.0; neuere Versionen werden zugelassen, solange sie die verwendete CLI und JSON-Schema 1 bereitstellen. Status und Nachweise stehen in [docs/verification.md](docs/verification.md).

## Funktionen

- Erkennt tatsächliche Composer-Installationen über `vendor/composer/installed.json`, einschließlich Composer-2-`install-path`, Symlinks/Pfadinstallationen und konfiguriertem `vendor-dir`. Ein Eintrag allein in `composer.json` genügt nicht.
- Prüft `bin/console`, lokale PHP-Ausführbarkeit, PHP 8.4+ und die unterstützte Core-Version. Ohne Core läuft kein PHP-Prozess und kein periodischer Poller.
- Projektbezogene Einstellungen unter **Settings → Sillbeam**, persistent in `.idea/sillbeam.xml`.
- **Core-Ausgabesprache** steht oben in den Sillbeam-Einstellungen: **Automatisch (IDE-Sprache)**, **Deutsch** oder **English**. Die Auswahl steuert Core-Diagnosen und Lösungshinweise unabhängig von der Sprache der IDE-Oberfläche.
- Standard: automatische vollständige Analyse nach Speichern einer PHP-Datei, 800 ms Debounce. Alternativ ausdrücklich beschriftetes **automatisches Speichern nach Schreibpause**: nur die tatsächlich geänderten PHP-Dokumente dieses Projekts werden über `FileDocumentManager.saveDocument` gespeichert. Beide Betriebsarten sind abschaltbar. Kein `saveAllDocuments`.
- Pro Projekt ein Worker und maximal ein Analyseprozess. Neue Änderungen machen alte Ergebnisse ungültig, laufende Prozesse werden kontrolliert beendet. Prozessargumente werden ohne Shell übergeben. Timeout standardmäßig 60 Sekunden, konfigurierbar.
- Ausführung: `php bin/console sillbeam:architecture --format=json` mit Projektwurzel als Arbeitsverzeichnis. Alle Regelcodes werden generisch verarbeitet. Exit 1 ist ein gewöhnliches Ergebnis; Exit 2 wird sichtbar als unvollständig ausgewiesen und behält verfügbare Findings.
- External Annotator markiert die gemeldete Zeile mit verständlicher Sillbeam-Meldung und gegliedertem Hover: Originalmeldung, gelieferter Kontext, ausdrücklich gekennzeichneter Core-Hinweis zum einzelnen Finding und technischer Regelcode. Die ausführlichen gruppierten Diagnosen bleiben in der Core-Originalansicht. Ohne Datei/Zeile wird keine Position erfunden. Versionsabgleich erfolgt über Snapshot-Identität und tatsächlichen Datei-/Dokumentinhalt.
- **Sillbeam** stellt die echten Core-Diagnosen zentral in einem nativen, umbrochenen IDE-Textviewer dar. Vorhandene Abschnittsüberschriften werden betont; technische Abschnitte und Original-Findings sind zunächst eingeklappt. Wichtige Warnungen und nächste Schritte bleiben sichtbar.
- Der sichtbare Diagnosebereich lädt `sillbeam:architecture --all --no-ansi -v` einmal pro Snapshot über denselben Worker und Cache. Bei verborgenem Tool Window läuft kein zusätzlicher Textaufruf. Core selbst liefert Gruppen, Reihenfolge, Anzahl und Erklärungstexte. Das Plugin baut daraus keine vermeintlich echten Diagnoseobjekte.
- **Original Core Output** klappt denselben vollständigen Dokumenttext auf. **Find**, **Previous**, **Next** und **Next section** navigieren lokal. Kein Core-Prozess durch Auswahl, Suche, Hover, Falten oder Umschalten.
- **Locations** zeigt die sekundären Fundstellen neben der Hauptansicht bei breiten Fenstern beziehungsweise darunter bei schmalen. **Technical details** bleibt standardmäßig geschlossen. Datei- und Zeilennavigation verwendet ausschließlich tatsächlich vorhandene Angaben.
- **Run check**, **Cancel** und **Tools → Run Sillbeam Architecture Check** behalten dieselbe bestehende Analysepipeline.

Core ab v0.3.0 analysiert stets die gesamte gespeicherte Architektur. Ungespeicherte Dokumente werden nicht an Core übergeben. Eine manuelle Prüfung speichert keine Dokumente.

## Build

Verifiziertes Entwicklungsziel: **PhpStorm 2026.2.3 / Build 262.10968.76**, **JBR/JDK 25**, **Kotlin 2.3.20**, **Gradle 9.1.0**, **IntelliJ Platform Gradle Plugin 2.19.0**. Die Mindestversion ist Build `262`. Eine feste obere Buildgrenze wird nicht gesetzt. Neuere IDE-Versionen werden zusätzlich mit dem offiziellen Plugin Verifier gegen das erzeugte ZIP geprüft. Das aktuelle Paket ist binärkompatibel mit PS-262.10968.76 und PS-263.7307.352 (PhpStorm 2026.3.0.1). PHP-Plugin-Abhängigkeit: `com.jetbrains.php`.

Mit einem JDK 25 im `JAVA_HOME`:

```bash
composer install --working-dir=integration/app --no-interaction --prefer-dist
python3 integration/verify.py
./gradlew test
./gradlew buildPlugin
./gradlew runIde
```

Optional kann statt des Downloads der Ziel-IDE eine lokal installierte **passende PhpStorm-Version** verwendet werden:

```bash
./gradlew test buildPlugin -PlocalIde=/absolute/path/to/phpstorm
./gradlew runIde -PlocalIde=/absolute/path/to/phpstorm
```

`localIde` ist eine Build-Option und kein fester benutzerspezifischer Pfad. Die Tests benötigen lokales PHP 8.4+ im PATH und die Composer-Fixture. Der normale Plugin-Betrieb verwendet bevorzugt den in PhpStorm gewählten **lokalen** PHP-Interpreter; ein absolutes Executable in Settings → Sillbeam überschreibt ihn ausdrücklich. Remote-/Docker-Interpreter werden nicht ausgeführt.

Die ZIP entsteht unter `build/distributions/sillbeam-phpstorm-0.1.0.zip`. `runIde` startet eine separate Sandbox. Der Wrapper mit Unix- und Windows-Startskripten und Wrapper-JAR ist enthalten.

## Installation

1. PhpStorm 2026.2 öffnen.
2. **Settings → Plugins → Zahnrad → Install Plugin from Disk**.
3. `build/distributions/sillbeam-phpstorm-0.1.0.zip` auswählen und gegebenenfalls IDE neu starten.
4. Ein lokales Symfony-Projekt mit installiertem Core v0.3.0 oder höher öffnen.
5. Lokalen PHP-Interpreter konfigurieren oder in **Settings → Sillbeam** ein PHP-Executable angeben.
6. **View → Tool Windows → Sillbeam** öffnen.

## Testen mit echter Anwendung

Die mitgelieferte isolierte Anwendung unter `integration/app` verwendet einen unveränderten Core aus Composer und den offiziellen Console-Adapter. `composer.lock` pinnt die tatsächlich getesteten Versionen.

```bash
composer install --working-dir=integration/app
python3 integration/verify.py
```

Das Skript prüft elf Szenarien: gültige Architektur, reale undeclared/private/inactive/unknown-Klassenreferenzen, zusammengehörige und unabhängige Diagnosen, eine Korrektur, einen Zyklus, einen Parsefehler sowie einen allgemeinen Konfigurationsfehler. Es erzeugt echte Core-Reports in `src/test/resources/reports`, ersetzt darin lediglich die projektabhängige Wurzel durch `__PROJECT__` und originale Text-Referenzen unter `src/test/resources/cli`; es stellt die Testanwendung anschließend wieder her. Die Messwerte stehen in `integration/measurements.json`.

Für einen interaktiven Test `integration/app` als eigenes Projekt in der Sandbox öffnen. In `src/Module/A/Consumer.php` die Klasse beispielsweise so bearbeiten:

```php
<?php
namespace App\Module\A;
final class Consumer {
    public function make(): \App\Module\B\Target { return new \App\Module\B\Target(); }
}
```

Nach Save oder aktivierter Schreibpausen-Speicherung muss `code.undeclared_dependency` an Zeile 4 erscheinen. In `AModule.php` danach die vorhandene Attributzeile ändern:

```php
#[\Sillbeam\Core\Module\Attribute\SillbeamModule(dependencies: [\App\Module\B\BModule::class])]
```

Nach erneutem Speichern und Analyse verschwindet das Finding. Ein unbenutztes `use` allein ist ausdrücklich kein solcher Test. `python3 integration/verify.py` ist für den unveränderten Ausgangszustand gedacht.

Für allgemeine Probleme `config/packages/sillbeam.yaml` vorübergehend mit `sillbeam: {unknown_option: true}` anlegen und manuell prüfen. Es muss ein unvollständiges Ergebnis mit `report.execution` in der Übersicht erscheinen. Datei anschließend entfernen.

## Diagnose bei nicht bootfähigem Symfony-Container

Der normale Symfony-Console-Einstieg kann vor der JSON-Ausgabe scheitern. Die Fehlermeldung weist dann auf den Adapter hin. In der Anwendung wird manuell die vorhandene Console-Application durch den offiziellen Adapter ersetzt:

```php
use Sillbeam\Core\Console\Application;
```

Kernel und sonstiger Bootstrap bleiben in Verantwortung der Anwendung. Das Plugin ändert `bin/console` niemals. Ungültiges JSON, fremde Schema-Versionen, widersprüchliche Exit-Codes, fehlende Interpreter, Timeouts und Ausführungsfehler werden als Diagnose gezeigt. Alte Editor-Findings werden bei neuer Anforderung entfernt und nicht als aktuelle Fehler weiterverwendet.

## Struktur

```text
build.gradle.kts / settings.gradle.kts / gradlew / gradle/wrapper/
src/main/kotlin/dev/websign/sillbeam/
  CoreDetector.kt          Composer-Erkennung
  Report.kt                Schema, vollständiger Kontext, Pfade, Snapshots
  OriginalDiagnostics.kt   Snapshot-gebundener Cache für Originaltext
  DiagnosticsPresentation.kt  Native Zusammenfassung und technische Details
  LocalProcess.kt          Prozess, Timeout, Cancellation
  AnalysisService.kt       Projektkoordination, Debounce, Cache
  SillbeamSettings.kt      Persistenz und Einstellungen
  EditorIntegration.kt     Ereignisse, Annotator, Aktion
  ProblemsWindow.kt        Zentrale Core-Ansicht und sekundäre Navigation
  NativeCliView.kt          Nativer IDE-Viewer, asynchrone Darstellung/Suche
  CliTextLayout.kt          Ausschließlich typografische CLI-Abschnittsmetadaten
src/main/resources/META-INF/plugin.xml
src/test/kotlin/dev/websign/sillbeam/
src/test/resources/reports/
integration/app/           isolierte Symfony-Anwendung
integration/verify.py      reale Core-Szenarien
docs/verification.md       tatsächliche Nachweise und Grenzen
```

## Grenzen und nächste Version

Lokale Composer-Anwendungen mit Core ab 0.3.0 und PHP 8.4+, auch verschachtelt in Monorepos und zusätzlichen JetBrains Content Roots. Die aktive Anwendung wird in Settings → Sillbeam ausgewählt und projektbezogen gespeichert. Vor jeder CLI-Ausführung muss dem JetBrains-Projekt vertraut werden. Keine Remote-Interpreter, keine inkrementelle Core-Analyse, keine Regeln in Kotlin, keine Quick Fixes, Telemetrie oder Netzwerkdienste. Findings außerhalb der aktiven Anwendungswurzel bleiben in der Übersicht und werden nicht als Editor-Diagnosen zugeordnet. Quellen in `vendor` (auch benutzerdefinierten Vendor-Verzeichnissen), `var`, `node_modules`, `.git`, `.idea`, `dist` und `build` werden beim Source-Fingerprint ausgeschlossen. Quellen-/Konfigurationsänderungen einschließlich `.env`-Varianten, XML, JSON und Lockdateien machen Ergebnisse ungültig. Details: [Anwendungserkennung und Lifecycle](docs/application-lifecycle.md).

Einzelne Dateiinhalte werden vor/nach der CLI-Prüfung verglichen. Gleichzeitige externe Änderungen können ein Ergebnis verwerfen; danach erneut speichern oder manuell prüfen. Umbenennungen, Änderungen in YAML und Composer-Metadaten lösen ebenfalls Anforderungen aus. Andere Konfigurationsformate erfordern gegebenenfalls einen manuellen Lauf.

Für 0.2.0: weitere IDE-Buildlinien mit Plugin Verifier testen, weitere Composer-Strukturen prüfen und gegebenenfalls eine unveränderte zukünftige Core-Schnittstelle für inkrementelle bzw. Buffer-Analyse nutzen. Diese Funktionen sind nicht Bestandteil von 0.1.0.

## Offizielle Referenzen

- [Core v0.3.0](https://github.com/WebSign-Dev/sillbeam-core/tree/v0.3.0), Commit `5a6694c5a06fb78adc08ab61215922e953a9368d`.
- [IntelliJ Platform Gradle Plugin](https://plugins.jetbrains.com/docs/intellij/tools-intellij-platform-gradle-plugin.html) und [IDE-/Plugin-Abhängigkeiten](https://plugins.jetbrains.com/docs/intellij/tools-intellij-platform-gradle-plugin-dependencies-extension.html).
- [External Annotator und Editor-Diagnosen](https://plugins.jetbrains.com/docs/intellij/syntax-highlighting-and-error-highlighting.html), [Project Services](https://plugins.jetbrains.com/docs/intellij/plugin-services.html), [Hintergrundverarbeitung](https://plugins.jetbrains.com/docs/intellij/background-processes.html).

## Native Live-Diagnoseansicht

Core Live v1 wird als native Solution-first-Diagnosekarten dargestellt; Core 0.3.x behält den vorhandenen CLI-Viewer. Anwendungsauswahl, Reload, Fundstellen und Editor-Hover verwenden den bestehenden anwendungsgebundenen Lifecycle. Details und Prüfnachweise: [Native Solution-first-Oberfläche](docs/native-solution-first.md).

CI-Prüfstufen, Paketidentität und erforderlicher Branchschutz: [CI](docs/ci.md).
