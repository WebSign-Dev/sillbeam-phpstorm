# CI und Übernahme nach main

Referenz: [VS-Code-Workflow](https://github.com/WebSign-Dev/sillbeam-vscode/blob/main/.github/workflows/release-check.yml),
[Evidence-Prüfung](https://github.com/WebSign-Dev/sillbeam-vscode/blob/main/scripts/check-release-evidence.mjs)
und [Policy](https://github.com/WebSign-Dev/sillbeam-vscode/blob/main/scripts/release-policy.mjs),
am 01.12.2026 über GitHub abgeglichen. Die beiden Evidence-Skripte sind unverändert übernommen.

## Prüfstufen

| Ziel (Push oder PR) | Pflichtprüfungen |
| --- | --- |
| dev | Workflow-Lint, CI-Skripttests, Wrapper-Prüfsumme, Kotlin-/Testkompilierung, `verifyPluginProjectConfiguration`, vollständige Tests auf Linux einschließlich Layout und echter Core-Integration |
| main | Alle dev-Prüfungen erneut auf Linux, zusätzlich vollständige native Windows-/macOS-Suiten; ZIP-Bau, Paketvalidierung, SHA-256, Plugin Verifier und JetBrains-Strukturprüfung; Installation des gemeinsamen ZIPs in separaten PhpStorm-Testhosts auf allen drei Plattformen |

JDK 25 (Temurin), Gradle Wrapper 9.9.4, Kotlin 2.3.20,
IntelliJ Platform Gradle Plugin 2.19.0, PhpStorm 2026.2.3 (Build 262.10968.76),
PHP 8.5 und Composer 2.11.2. Node 22.23.5 führt die Referenzpolicy aus;
Python 3.13 die Fixture-/Paketprüfungen. Action-Revisionen und Actionlint 1.7.8
sind über Commit bzw. SHA-256 fixiert. Plugin Verifier ist auf 1.411 fixiert. Der Wrapper prüft auch den Distributionshash.

Der Actionlint-Download fordert für jeden Versuch eine frische GitHub-Release-
Weiterleitung an. Bei `HTTP 618: jwt:expired` folgen höchstens zwei Wiederholungen;
andere HTTP-Fehler und eine falsche SHA-256 lassen die Prüfung weiterhin scheitern.

`ci/fixture-template` ist die unveränderte minimale Symfony-Anwendung.
`ci/fixtures/{legacy,live}/composer.lock` fixieren alle Composer-Abhängigkeiten:

- Core 0.3.0: `5a6694c5a06fb78adc08ab61215922e953a9368d`.
- Core 0.4.x: `522511fc4e68a6f163cca72a53c47f35cf3a493c` (Referenzstand).

Installation erfolgt ausschließlich per `composer install` nach `build/ci-fixtures`.
Lock und installierte Metadaten müssen Version und Commit bestätigen;
`composer validate --strict` und `check-platform-reqs` sind Pflicht.
Die bestehende lokale Anwendung `integration/app` wird dabei nicht verändert.
`CoreCompatibilityPlatformTest` betreibt für beide Stände den echten
`AnalysisService`: gültige Anwendung, tatsächliche Dependency-Verletzung,
Navigation und Core-Diagnosen; für 0.4.x zusätzlich echte Live-API-Diagnosen.
`integration/verify.py` prüft zusätzlich sämtliche 11 Legacy-CLI-Szenarien
(JSON und Originaltext) in der isolierten Fixture und schreibt nur nach
`build/core-roundtrip`. Die übrigen Tests einschließlich Prozess-, Editor-, Lifecycle-, Theme-, HiDPI-
und Layoutprüfungen bleiben vollständig aktiv.

Linux verwendet Xvfb. Die nativen macOS-Suiten laufen auf `macos-26` (ARM64). Windows bekommt native Teststarter für die Python-Proxies
und prüft Symlink-Rechte ausdrücklich. PHP wird mit nativem Dateinamen aufgelöst;
Git-Fixtures bleiben LF und JSON-Pfade gültig. Fehlende Voraussetzungen,
fehlende Testergebnisse und jeder übersprungene Test lassen die CI scheitern.
Keine Filter schließen Tests aus der vollständigen Plugin-Suite aus.

## Ein Paket, dieselbe Identität

Nur `Build shared ZIP` baut das Kandidaten-ZIP. Die Paketprüfung kontrolliert
ZIP-Pfade, Duplikate, CRC, JAR-Deskriptor, Plugin-ID, Version und PHP-Abhängigkeit.
Der SHA-256 steht sowohl im Job-Output als auch in der Sidecar-Datei.
Alle Verbraucher gleichen beide gegen die tatsächlichen ZIP-Bytes ab.
Verifier und Strukturprüfung erhalten ausdrücklich diesen Kandidaten;
ihr Taskgraph enthält keinen Plugin-Neubau.

`ci/installed` ist ein getrenntes Testprojekt ohne Plugin-Quellen. Gradle
installiert das Kandidaten-ZIP als Plugin-Abhängigkeit in die IDE-Sandbox.
Der Test prüft Registrierung, Klassenherkunft und die JAR-Bytes gegen das ZIP
und betreibt beide echten Core-Fixtures mit dem installierten Plugin.
Das ist eine automatisierte Testhost-Installation, keine manuelle GUI-Abnahme
von „Install Plugin from Disk“. Das Kandidaten-ZIP wird danach erneut gehasht.

Nur ein erfolgreicher Push auf main darf das bereits geprüfte ZIP samt Hash
als `main-zip-<commit>` für **90 Tage** aufbewahren. Kandidaten und Diagnoseberichte
bleiben 7 Tage. Davor verlangt die unveränderte Referenzpolicy einen erfolgreichen
Push-Lauf von `release-check.yml` auf dev im selben Repository: für genau den
Main-Commit (Fast-forward) oder den zweiten Elterncommit eines normalen Merges.
Ein älterer Main-Elterncommit, Fork, PR-Lauf, Squash-/Rebase-Ersatzcommit oder
fehlgeschlagener Lauf genügt nicht. Kein Workflow erzeugt Releases, Tags,
Remote-Branches oder Veröffentlichungen; Berechtigungen bleiben lesend.

## Branchschutz (durch Repository-Administratoren einzurichten)

- dev: PR-Pflicht, aktueller Zielbranch, erforderlicher Statuscheck **Dev CI**.
- main: PR-Pflicht, aktueller Zielbranch, erforderliche Statuschecks **Dev CI**
  und **Main CI**. Diese Sammelchecks laufen auch nach Fehlern und verlangen
  ausdrücklich erfolgreiche abhängige Jobs; übersprungene Jobs genügen nicht.
- Direkte Pushes und Schutz-Bypasses beschränken, Force-Push und Löschen sperren;
  erforderliche Reviews nach Repository-Regel. Workflow-/Policy-Änderungen reviewen.
- dev nach main ausschließlich mit erhaltener getesteter SHA übernehmen
  (normaler Merge oder Fast-forward); Squash/Rebase für diesen Weg deaktivieren.
- **Preserve verified main artifact** ist ein zusätzlicher Push-Gate nach der
  Übernahme, kein PR-Statuscheck. Ohne dev-Nachweis entsteht kein 90-Tage-Artefakt.

Diese Regeln sind dokumentiert, nicht per API aktiviert. Die Workflow-Trigger
gelten bewusst nur für dev/main. Ein lokaler Testlauf ersetzt keinen
erfolgreichen GitHub-dev-Lauf für den konkreten Commit.

## Lokale Prüfung

```bash
python3 scripts/ci/fixtures.py
python3 integration/verify.py --app build/ci-fixtures/legacy --output build/core-roundtrip
node --test scripts/ci/test/*.test.mjs
python3 -m unittest discover -s scripts/ci/test -p 'test_*.py'
python3 scripts/ci/check-workflow.py
./gradlew compileKotlin compileTestKotlin verifyPluginProjectConfiguration test \
  -PintegrationRoot="$PWD/build/ci-fixtures/legacy"
./gradlew buildPlugin
python3 scripts/ci/package.py record build/distributions/sillbeam-phpstorm-0.1.2.zip
./gradlew verifyPlugin verifyPluginStructure \
  -PcandidateZip="$PWD/build/distributions/sillbeam-phpstorm-0.1.2.zip"
./gradlew -p ci/installed test \
  -PcandidateZip="$PWD/build/distributions/sillbeam-phpstorm-0.1.2.zip" \
  -PintegrationRoot="$PWD/build/ci-fixtures/legacy" \
  -PliveIntegrationRoot="$PWD/build/ci-fixtures/live"
```

Unter Linux ohne Display die IDE-Tests mit `xvfb-run -a dbus-run-session --` starten. Der
Release-Workflow installiert dafür `at-spi2-core` und `dbus-daemon` aus den Ubuntu-Paketquellen.
Unter Windows vor der vollständigen Suite `scripts/ci/windows-launcher.ps1` ausführen.
Lokale Ergebnisse und bekannte Abnahmegrenzen: [Prüfstatus und Freigabegrenzen](verification.md).
