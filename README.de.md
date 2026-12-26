<a id="readme-top"></a>

<p align="center">
  <a href="https://sillbeam.dev/"><img src="docs/assets/sillbeam.png" width="128" height="128" alt="Sillbeam-Logo"></a>
</p>

<div align="center">

# Sillbeam for PhpStorm

[![Marketplace][marketplace-shield]][marketplace-url]
[![CI][ci-shield]][ci-url]
[![PhpStorm][phpstorm-shield]](#voraussetzungen)
[![PHP][php-shield]](#voraussetzungen)

**Die Symfony-Architektur verstehen, direkt im Editor.**

[**JetBrains Marketplace**][marketplace-url] · [English](README.md) · [Dokumentation](docs/README.md) · [Sillbeam](https://sillbeam.dev/) · [Fehler melden][issues-url]

</div>

Sillbeam bringt lokale Architekturprüfungen, konkrete Core-Erklärungen und Quellnavigation in PhpStorm. Das Plugin nutzt **Sillbeam Core aus deiner Anwendung**. Dein Quellcode bleibt auf deinem Rechner.

## PhpStorm-Demo

In diesem Symfony-Beispiel nutzt **Billing** Bestelldaten aus **Orders**. Die Abhängigkeit fehlt im Moduldeskriptor. Der Clip zeigt, wie du dem Lösungsvorschlag zu `BillingModule.php` folgst, die Abhängigkeit deklarierst und bei der erneuten Prüfung siehst, dass keine Findings mehr vorliegen.

![PhpStorm zeigt die fehlende Abhängigkeit von Billing zu Orders, öffnet BillingModule.php und meldet nach der Korrektur null Findings.](docs/media/sillbeam-phpstorm-demo.gif)

[Beispiel mit dem Schnellstart des Sillbeam Core Playgrounds ausprobieren](https://github.com/WebSign-Dev/sillbeam-core-playground#schnellstart).

## Funktionen

- **Architektur beim Entwickeln prüfen.** Manuelle oder automatische Prüfungen nach dem Speichern, mit Debouncing und Abbruch.
- **Mit dem Lösungsweg beginnen.** Schritte und Warnhinweise von Core lesen; Problemkontext und Findings bei Bedarf aufklappen. Core 0.3.x verwendet weiterhin die ursprüngliche CLI-Erklärungsansicht.
- **Zur Fundstelle springen.** Findings im Editor und unter Fundstellen ansehen, verifizierte Quellpositionen öffnen und Core-Kontext im Hover lesen.
- **Module erkunden.** Doctor ausführen, SVG-Graphen von Core öffnen und ursprüngliche Modulausgaben inspizieren.
- **Mehrere Anwendungen nutzen.** Verschachtelte Symfony-Projekte und zusätzliche JetBrains Content Roots erkennen und die aktive Anwendung auswählen.
- **Deutsch oder Englisch verwenden.** Die Oberfläche folgt der IDE; die Sprache der Core-Live-Diagnosen lässt sich unabhängig einstellen.

Core liefert die Architekturregeln und Erklärungen. Das Plugin stellt sie mit nativen JetBrains-Komponenten dar und erzeugt keine eigenen Reparaturvorschläge oder automatischen Fixes.

## Installation

### JetBrains Marketplace

Version **0.1.1** ist im [JetBrains Marketplace][marketplace-url] verfügbar. In PhpStorm **Settings → Plugins → Marketplace** öffnen, nach **Sillbeam** suchen und **Install** wählen.

### Aus der GitHub-Release-ZIP

1. `sillbeam-phpstorm-0.1.1.zip` aus dem [GitHub-Release v0.1.1](https://github.com/WebSign-Dev/sillbeam-phpstorm/releases/tag/v0.1.1) herunterladen. Dort steht auch die SHA-256-Prüfsumme.
2. **Settings → Plugins → ⚙ → Install Plugin from Disk…** öffnen und die heruntergeladene ZIP auswählen.
3. PhpStorm bei Aufforderung neu starten.

Version **0.1.2** ist in Vorbereitung. Die [Entwicklungsanleitung](docs/development.md) zeigt, wie du den Kandidaten lokal baust und prüfst. Die Änderungen seit 0.1.1 stehen im [Changelog](CHANGELOG.md).

### Voraussetzungen

- **PhpStorm 2026.2.3** ist die Compile- und Testbasis; die minimale IDE-Buildlinie ist **262**, ohne feste obere Grenze. Neuere Builds benötigen eine eigene Prüfung.
- **PHP 8.4+** und eine Symfony-Anwendung mit über Composer installiertem [Sillbeam Core](https://github.com/WebSign-Dev/sillbeam-core).
- Ein vertrauenswürdiges lokales JetBrains-Projekt. PHP und Anwendung müssen im lokalen Dateisystem erreichbar sein; Remote- und Docker-PHP-Interpreter werden nicht unterstützt.

Core v0.3.x verwendet Architektur-JSON und ursprüngliche CLI-Erklärungen. Die Core-v0.4.x-Linie liefert strukturierte **Core-Data-Live-v1**-Diagnosen. Prüfstände sind die stabilen Core-Releases v0.3.0 und v0.4.0. [Core-Kompatibilität und genaue Verträge](docs/reference/core-integration.md).

## Schnellstart

1. Symfony-Projekt mit installiertem Core öffnen und als vertrauenswürdig einstufen.
2. Einen lokalen PHP-Interpreter in PhpStorm wählen oder unter **Settings → Sillbeam** ein absolutes Executable angeben.
3. **View → Tool Windows → Sillbeam** öffnen und bei mehreren gefundenen Anwendungen **Anwendung auswählen…** verwenden. Zum Wechseln die Anwendungsauswahl oder **Weitere Aktionen → Anwendung auswählen…** öffnen.
4. **Architektur prüfen** wählen, Core-Erklärungen lesen und eine verifizierte Fundstelle öffnen.
5. Änderungen speichern, um mit den Standardeinstellungen erneut zu prüfen.

Das Tool Window öffnet standardmäßig links und respektiert bereits gespeicherte Positionen. Core liest **ausschließlich gespeicherte Dateien**. Bearbeitungen entwerten bisherige Editordiagnosen; eine manuelle Prüfung speichert keine Dokumente. [Benutzerhandbuch und Fehlerbehebung](docs/user-guide.md).

## Einstellungen

Die folgenden Einstellungen beschreiben den Kandidaten 0.1.2. Die Projekteinstellungen stehen unter **Settings → Sillbeam** und werden in `.idea/sillbeam.xml` gespeichert.

| Einstellung | Standard | Bedeutung |
| --- | --- | --- |
| Core-Ausgabesprache | Automatisch | IDE-Sprache übernehmen oder Deutsch bzw. Englisch für Core-Live-Diagnosen anfordern. |
| Aktive Anwendung | Automatisch bei einem Treffer | Eine der erkannten Symfony-Anwendungen auswählen. |
| Anwendungssuchwurzel | Leer | Optionale Wurzel innerhalb der Content Roots; relative Pfade werden gegen diese aufgelöst. |
| Automatische Prüfungen | An | Initiale und ereignisgesteuerte Prüfungen. Manuelle Prüfungen bleiben verfügbar. |
| Prüfung nach Speichern | An | Bei aktivierter Automatik relevante gespeicherte Dokumente prüfen. |
| Live-Modus | Aus | Nach einer Schreibpause prüfen; Core liest weiterhin gespeicherte Dateien. |
| Speichern nach Schreibpause | Aus | Im Live-Modus bearbeitete PHP-Dateien der aktiven vertrauenswürdigen Anwendung speichern. Bei einem Speicherfehler die Datei speichern und die Prüfung erneut starten. |
| Debounce | 800 ms | Änderungen zusammenfassen; einstellbar von 100 bis 10.000 ms. |
| Prozess-Timeout | 60 s | Zeitlimit je Core-Prozess; einstellbar von 1 bis 600 s. |
| PHP-Executable | Leer | Den lokalen PhpStorm-Interpreter verwenden oder den absoluten Pfad zu einer lokalen ausführbaren Datei angeben. |

Die Oberfläche folgt der IDE-Sprache. Die Core-Sprachwahl übersetzt keine älteren CLI-Texte. Für ausschließlich manuelle Prüfungen die Automatik deaktivieren; Prüfung nach Speichern allein schaltet externe Dateiänderungen nicht ab. [Ereignisse und Sprachverhalten](docs/user-guide.md).

## Datenschutz und Grenzen

Das Plugin sendet keine Telemetrie, stellt keine Netzwerkanfragen und lädt keinen Quellcode hoch. Es führt die lokale Symfony-Console samt installierten Abhängigkeiten aus; Anwendung und Abhängigkeiten müssen vertrauenswürdig sein. Es gibt keine Core-Autoinstallation und keinen Hintergrundserver. Speichern nach einer Schreibpause muss ausdrücklich aktiviert werden. [Sicherheit und Datenverarbeitung](SECURITY.md).

- Ungespeicherte Puffer werden nicht analysiert. Findings ohne verifizierte Datei und Zeile bleiben unter Fundstellen sichtbar.
- Nicht vertrauenswürdige Projekte dürfen Core nicht ausführen. Remote-PHP-Interpreter werden abgelehnt.
- Die Anwendungssuche reicht bis Tiefe 8 und höchstens 5.000 Verzeichnisse. Für tiefere Anwendungen die Suchwurzel setzen.
- Die GitHub-ZIP v0.1.1 hat die Installationstests unter Linux, Windows und macOS bestanden. Die Prüfung auf physischen HiDPI-Monitoren steht aus. Siehe [Prüfverlauf](docs/verification.md).

## Dokumentation und Support

Benutzerhandbuch, Entwicklungsanleitung und technische Referenz sind auf Englisch; CI und Prüfstatus sind auf Deutsch.

| Für Anwender | Für Mitwirkende |
| --- | --- |
| [Benutzerhandbuch und Fehlerbehebung](docs/user-guide.md) | [Entwicklung, Tests und Paketierung](docs/development.md) |
| [Core-Dokumentation](https://docs.sillbeam.dev/) | [Plugin-Architektur](docs/architecture.md) |
| [Changelog](CHANGELOG.md) | [Core-Integration und Schemas](docs/reference/core-integration.md) |
| [Fehler melden][issues-url] | [Mitwirkung](CONTRIBUTING.md) · [CI](docs/ci.md) · [Prüfstatus](docs/verification.md) |

---

## Lizenz

WebSign stellt Sillbeam für PhpStorm unter der [MIT-Lizenz](LICENSE) bereit. Für die mitgelieferten Core-Schemas gelten die [Lizenzhinweise zu Drittanbietern](THIRD_PARTY_NOTICES.md).

<div align="center">

[Dokumentation](docs/README.md) · [Changelog](CHANGELOG.md) · [Fehler melden][issues-url] · [Nach oben](#readme-top)

</div>

[marketplace-url]: https://plugins.jetbrains.com/plugin/36639-sillbeam
[issues-url]: https://github.com/WebSign-Dev/sillbeam-phpstorm/issues
[ci-url]: https://github.com/WebSign-Dev/sillbeam-phpstorm/actions/workflows/release-check.yml

<!-- Keine veröffentlichte Version oder Installationszahl vor Veröffentlichung behaupten. -->
[marketplace-shield]: https://img.shields.io/badge/Marketplace-JetBrains-ff4b0b
[ci-shield]: https://github.com/WebSign-Dev/sillbeam-phpstorm/actions/workflows/release-check.yml/badge.svg?branch=main
[phpstorm-shield]: https://img.shields.io/badge/PhpStorm-2026.2%2B-7651cb
[php-shield]: https://img.shields.io/badge/PHP-%E2%89%A5%208.4-777bb4?logo=php&logoColor=white
