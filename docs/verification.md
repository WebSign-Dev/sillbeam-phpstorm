# Prüfstatus und Freigabegrenzen

## Marketplace-Kandidat 0.1.1 vom 03.12.2026

Das bei [JetBrains eingereichte Update 0.1.0](https://plugins.jetbrains.com/plugin/36639-sillbeam/update/1230697) enthält im Graph-Editor noch `SVGLoader.load`. Der Verifier zählt die interne Klasse und ihre Methode als zwei Verwendungen. Der [spätere Main-Prüflauf](https://github.com/WebSign-Dev/sillbeam-phpstorm/actions/runs/46704713541) für den Quellstand mit öffentlichem `IconLoader` war erfolgreich.

Der lokale Nachfolgekandidat `sillbeam-phpstorm-0.1.1.zip` hat SHA-256 `25ea6386a50ebaeca9cdc36248d768512dbf242d87f511d446f1295cead434df`. Plugin Verifier 1.411 prüfte dieselben ZIP-Bytes auf beiden Installationen.

| PhpStorm | Ergebnis | Interne API | Veraltete API | Experimentelle API |
| --- | --- | ---: | ---: | ---: |
| 2026.2.3 / PS-262.10968.76 | Compatible | 0 | 8 | 6 |
| 2026.3.0.1 / PS-263.7307.352 | Compatible | 0 | 10 | 6 |

Die Hinweise betreffen `ReadAction.compute`, Statusleiste und Toolfenster. Auf der 263er-Linie kommen der Konstruktor von `DynamicBundle` und `FileEditorManager.openFile` hinzu. Die experimentellen Verwendungen gehören zum `ToolWindowFactory`-Vertrag.

Unter Linux bestanden 137 Plugin-Tests, die Paket- und Strukturprüfung sowie drei Installationstests im separaten PhpStorm-Testhost mit den beiden Core-Fixtures. Kein Test wurde übersprungen. Die Prüfung im JAR bestätigte die Marketplace-Beschreibung, beide Lizenztexte und den öffentlichen Renderer. Für diesen Kandidaten stehen die nativen Windows-/macOS-Läufe und eine neue Prüfung durch JetBrains aus.

## Plattformkorrekturen und Graph-Verifier vom 01.12.2026

Der [Main-Lauf für cac90d0](https://github.com/WebSign-Dev/sillbeam-phpstorm/actions/runs/46633990656)
bestand Tooling und Linux, scheiterte aber an sechs Windows- und elf macOS-Tests.
Die lokalen Korrekturen beheben folgende Ursachen, ohne Tests auszuschließen:

- Temporäre Testpfade werden vor Vergleichen mit kanonischen Anwendungspfaden
  kanonisiert (macOS `/var`/`/private/var`, Windows-Schreibweise).
- Wiederverwendete Light-Testprojekte erhalten ihre eigene temporäre Wurzel zurück;
  ausschließlich deren kanonischer Pfad wird für den Test im VFS freigegeben.
- Windows-Python-Proxies geben PHP-Argumente über `subprocess.run` weiter;
  exakte Text-Fixtures deaktivieren Windows-Zeilenumwandlung auf stdout.
- Zwei UI-Tests warten mit der JetBrains-Ereignisschleife, die den Write-Intent-Lock
  zwischenzeitlich freigibt. Die macOS-Berichte zeigten zuvor blockierte Hintergrund-
  Schreibaktionen; es wurden keine Timeouts verlängert oder Assertions entfernt.
- Graph lädt validiertes SVG über den öffentlichen, ungecachten `IconLoader`,
  erzeugt daraus ein Raster und entfernt die temporäre Datei in `finally`.
  Die internen `SVGLoader`-Aufrufe sind entfernt. Die explizite Identitätsskalierung
  erhält das bisherige Pixelbudget auch bei HiDPI. Der neue Test
  `testGraphRasterKeepsValidatedPixelDimensionsAtDoubleUiScale` schlug vor der
  Korrektur mit 40 statt 20 Pixeln fehl und besteht danach in der vollständigen Suite.

Frisch lokal geprüft: **137 Tests, keine Fehler/Skips**, Plugin-ZIP gebaut und
**Plugin Verifier 1.411 erfolgreich** gegen PS-262.10968.76. Der Verifier meldet
`Compatible`, acht Deprecated- und sechs Experimental-Verwendungen, keine internen
API-Verwendungen. Failure-Level und Prüfregeln bleiben unverändert.

ZIP-SHA-256: `fcbd0217e574440eb2e3098cba4d6fd98204aac87ec6e561932a8ae1506216f2`.
Zusätzlich besteht die Strukturprüfung des endgültigen ZIPs und dessen Installation
im separaten PhpStorm-Testhost mit **3 Tests ohne Fehler/Skips**. Alle Prüfungen
verwenden dieselbe oben genannte ZIP-Identität.

Protokolle: `build/cross-platform-final.log`, `build/cross-platform-structure.log`,
`build/cross-platform-installed.log` (ignorierte lokale Ausgaben).
Ein nativer Windows-/macOS-Lauf dieses korrigierten Standes ist noch **nicht**
nachgewiesen. Die unten aufgeführten älteren Graph-Verifier-Fehler beschreiben
historische Builds und sind durch diesen lokalen Prüflauf abgelöst.

## Actionlint-Downloadkorrektur vom 01.12.2026

Der [dev-Lauf für b53ef50](https://github.com/WebSign-Dev/sillbeam-phpstorm/actions/runs/46630594649)
scheiterte nach bestandenen Node-/Python-Tests beim Actionlint-Download mit
`HTTP 618: jwt:expired`. Die Plugin-Jobs wurden deshalb übersprungen; Dev CI
meldete den vorgelagerten Fehler korrekt weiter. Das war kein Plugin-Testfehler.

Der Download fordert jetzt pro Versuch eine frische Release-Weiterleitung an
und wiederholt ausschließlich HTTP 618 höchstens zweimal. SHA-256-Prüfung und
Fehlerweitergabe bleiben unverändert. Drei neue Regressionstests prüfen einen
abgelaufenen Redirect mit anschließender Prüfsummenablehnung, das Versuchslimit
und die unmittelbare Ablehnung von HTTP 403. Vor der Korrektur scheiterten die
beiden Retry-Tests; danach bestehen alle sechs Python-Tests und beide Node-
Testdateien. Auch der echte Download mit Prüfsummenprüfung und Actionlint 1.7.7
gegen den Workflow war lokal erfolgreich. Ein neuer GitHub-Lauf der Korrektur
ist damit noch nicht nachgewiesen; der separate Graph-Verifier-Blocker bleibt.

## Repository-Bereinigung vom 01.12.2026

Die Bereinigung betrifft README, Dokumentation und Ignore-Regeln. Produktquellen,
Tests, Gradle-Konfiguration, CI-Skripte, Wrapper, Schemas und Composer-Fixtures
bleiben unverändert. Entfernt wurden 12 alte Arbeitspläne, 16 zusammengefasste
Audit-/Umsetzungstexte und eine generierte Messdatei. Wesentliche Verträge und
Abnahmegrenzen stehen jetzt in Benutzerhandbuch, Architektur, Core-Referenz und
diesem Prüfstatus. Der Marketplace-Link ist ein lokaler Platzhalter in beiden
READMEs; eine veröffentlichte Plugin-ID oder Installationszahl wird nicht erfunden.

Aktuell ausgeführte Prüfungen:

- 14 Markdown-Dateien geparst; 108 lokale Links, Anker und Bildverweise gültig.
- Originales README-Logo bytegleich zur VS-Code-Vorlage; fünf Runtime-Schemas und
  beide Core-Data-Beispiele bytegleich zur festgelegten Live-Core-Fixture.
- `node --test scripts/ci/test/*.test.mjs`: 2 Testdateien erfolgreich, keine Skips.
- `python3 -m unittest discover -s scripts/ci/test -p 'test_*.py'`: 3 Tests erfolgreich.
- `./gradlew test buildPlugin --offline --console=plain` mit beiden isolierten
  Core-Fixtures: `BUILD SUCCESSFUL`; Test- und Paket-Tasks waren `UP-TO-DATE`.
  Vorhandene JUnit-Berichte enthalten 136 Tests ohne Fehler/Skips. Das ist kein
  erneut erzwungener Lauf dieser 136 Tests.
- Erzeugtes bzw. wiederverwendetes ZIP mit `scripts/ci/package.py validate` geprüft;
  `git diff --check` erfolgreich.

Der erste Gradle-Start scheiterte in der Sandbox an der lokalen IP-/Lock-Initialisierung.
Der freigegebene Lauf außerhalb der Sandbox war erfolgreich. Eine lokale
`file://`-Browser-Vorschau wurde von der Browser-Richtlinie blockiert; geprüft
wurden Markdown-Struktur, Verweise und das Logo, keine Browser-Sichtprüfung.
Plugin Verifier, separater Installationstesthost und interaktive IDE-Abnahme
wurden für diese reine Dokumentationsänderung nicht erneut ausgeführt.

## Aufgezeichnete CI-Prüfung vom 01.12.2026

Dieser Abschnitt übernimmt die Ergebnisse des vorangegangenen CI-Patches. Er ist kein neuer Testlauf der Dokumentationsbereinigung.

Lokale Umgebung: JBR 25.0.4.1, PHP 8.5.4, Composer 2.9.5, Python 3.14.4,
Node 22.22.1; CI setzt die in [CI-Dokumentation](ci.md) genannten Versionen ein.

Die Änderung wurde lokal auf `v0.1.x` geprüft. Keine Remote-Aktion, kein Push, Merge, Branch, Tag oder Release wurde erzeugt. Vorhandene Änderungen an
`integration/app` blieben erhalten. Plugin-Produktionsquellen wurden nicht geändert.

| Prüfung | Tatsächliches Ergebnis |
| --- | --- |
| Beide Composer-Fixtures | `validate --strict`, Installation aus Lock und Plattformanforderungen erfolgreich; exakte Core-Versionen und Commits bestätigt |
| Legacy-Core-CLI-Roundtrip | 11 Szenarien erfolgreich, einschließlich Korrektur, inaktiver/privater Grenze, Konfigurationsfehler, Zyklus und Syntaxfehler; JSON und Originaltext geprüft |
| Referenzpolicy und Eintrittsbedingungen | 3 Node-Tests erfolgreich; falscher Branch/Event/Commit/Repository und fehlende bzw. fremde dev-Evidence werden abgelehnt |
| Paket-/Report-Gates | 3 Python-Tests erfolgreich; manipulierte ZIP-/Sidecar-Identität, unsichere Paketinhalte, fehlende/fehlgeschlagene/übersprungene Tests werden abgelehnt |
| Actionlint 1.7.7 | Workflow erfolgreich validiert |
| Kompilierung, Projektkonfiguration, vollständige Tests | `BUILD SUCCESSFUL`; **136 Tests**, 0 Fehler, 0 übersprungene Tests |
| ZIP-Bau und Paketvalidierung | erfolgreich; ZIP-Deskriptor und SHA-256 geprüft |
| Kandidaten-Strukturprüfung | `verifyPluginStructure`: erfolgreich; ausschließlich `unpackCandidate` und Strukturprüfung ausgeführt |
| Installation in separatem PhpStorm-Testhost | `BUILD SUCCESSFUL`; **3 Tests**, 0 Fehler/Skips: JAR-Herkunft/Byteidentität und echte Service-Integration mit beiden Core-Ständen |
| Plugin Verifier 1.411 gegen PS-262.10968.76 | **fehlgeschlagen** wegen zwei bestehenden internen API-Verwendungen |

Kandidat: `build/distributions/sillbeam-phpstorm-0.1.0.zip`.
SHA-256: `691482f6bee6fdd2a4e6762db33b037358c8cbd4e8ca7e4ab340afab2fb5ff0b`.
Alle Installationstests und Verifier-Prüfungen verwendeten diese ZIP-Identität.

Der Verifier meldet `Compatible`, aber zusätzlich 8 Deprecated-, 6 Experimental-
und 2 Internal-API-Verwendungen. Das voreingestellte harte Gate
`INTERNAL_API_USAGES` schlägt für `SillbeamGraphEditor` fehl:
`com.intellij.util.SVGLoader` und `SVGLoader.load(InputStream, float)`.
Keine Ignorierliste, kein abgeschwächtes Failure-Level, keine Fehlerunterdrückung.
Die Behebung benötigt eine gesonderte Produktcode-Änderung und war nicht Teil
des damaligen CI-Patches. **Main ist deshalb aktuell nicht freigabefähig.**

Lokale Protokolle (ignorierte Build-Ausgaben):
`build/ci-dev-local.log`, `build/ci-installed-local.log`,
`build/ci-verifier-local.log`, `build/ci-structure-local.log`;
JUnit unter `build/test-results/test` und `ci/installed/build/test-results/test`.
Verifier-Details unter `build/reports/pluginVerifier/PS-262.10968.76`.
Der zunächst isolierte Offline-Lauf verwendete die bereits vorhandene
PhpStorm-2026.2.3-Distribution über `-PlocalIde`. Anschließend wurde auch die
reguläre Gradle-IDE-Auflösung ohne lokalen Pfad erfolgreich geprüft; sie
verwendet dieselbe feste IDE-Version und dieselben Testeingaben.

Noch nicht nachgewiesen: Ausführung auf echten GitHub-Windows-/macOS-Runnern,
manuelle GUI-Installation und ein erfolgreicher GitHub-dev-Lauf dieses neuen
Standes. Ohne Push darf kein solcher Nachweis behauptet werden. Die CI erzwingt
den dev-Nachweis vor der 90-Tage-Aufbewahrung auf main. Branchschutz ist dokumentiert,
aber wurde nicht am Repository verändert.

## Frühere gezielte UI-Prüfungen

Die folgenden Ergebnisse stammen aus den inzwischen zusammengefassten Sidebar-/Editor-Audits vom 28.–30.11.2026; sie sind historische Nachweise und keine erneute Abnahme dieses Standes:

- Geöffnete PhpStorm-Sandbox PS-263.7307.352 auf einem isolierten Linux-X11-Display, dunkles Theme und englische Plugin-Oberfläche, mit echtem Core-dev-v0.4.x-Verstoß. Keine Bedienung der persönlichen IDE-Sitzung.
- Standardposition links bei neuen Projekten, gespeicherte untere Position bei bestehenden Projekten; echte Sidebar-Breiten 250/300/400/600 Pixel und Rückwechsel zur horizontalen Darstellung.
- Core-Lösungstext, aufklappbarer Kontext, unabhängige Fundstellen, Dateilinks, Graph-Aktion und manuelle Splitterquote über Breitenänderungen hinweg geprüft.
- Editor-Markierung und Hover, Fundstellennavigation zur Core-Lösung sowie ein Core-Finding neben nativen PHP-Inspektionen in Problems → File beobachtet.
- Die damaligen Verifier-Läufe meldeten für PS-262.10968.76 und PS-263.7307.352 „Compatible“, aber weiterhin zwei interne API-Verwendungen. Das ist keine bestandene strenge Freigabeprüfung.

Die zugehörigen lokalen, ignorierten Ausgaben lagen unter `build/sidebar-audit/`, `build/vertical-sidebar-audit/`, `build/sidebar-spacing-audit/` und `build/logs/`. Solche Dateien sind keine dauerhaft verfügbaren Repository-Artefakte. Automatisierte Layout-/Theme-/Sprachtests ersetzen keine manuelle Prüfung auf physischen Monitoren. Eine vollständige manuelle Installation über „Install Plugin from Disk“ und native Windows-/macOS-Abnahme bleiben offen.
