# CI-Verifikation — 01.12.2026

Lokale Umgebung: JBR 25.0.4.1, PHP 8.5.4, Composer 2.9.5, Python 3.14.4,
Node 22.22.1; CI setzt die in `docs/ci.md` genannten Versionen ein.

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
Die Behebung benötigt eine gesonderte Produktcode-Änderung; gemäß Auftrag bleibt
sie außerhalb dieses CI-Patches. **Main ist deshalb aktuell nicht freigabefähig.**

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
