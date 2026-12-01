# CI-Umsetzung

Vorgabe: Referenz `WebSign-Dev/sillbeam-vscode` (`release-check.yml`,
`check-release-evidence.mjs`, `release-policy.mjs`), ausschließlich lokale Änderungen.

1. Unveränderte Evidence-Policy übernehmen und mit Positiv-/Negativfällen prüfen.
2. Getrennte Composer-Locks für Core 0.3.0 und den Referenzcommit
   522511fc4e68a6f163cca72a53c47f35cf3a493c verwenden; gemeinsame unveränderte
   Symfony-Testanwendung außerhalb der bestehenden Arbeitskopie installieren.
3. Vollständige Linux-Tests, Konfigurationsprüfung und echte Legacy-/Live-Core-
   Plattformintegration auf dev. Main wiederholt diese und prüft Windows/macOS,
   Layout, ein gemeinsames ZIP, dessen SHA-256 und Plugin Verifier.
4. Separates Installations-Testprojekt lädt nur das Kandidaten-ZIP, prüft die
   registrierte Plugin-Klasse und echte Core-Analyse im IDE-Host.
5. Fehlende Voraussetzungen und übersprungene Tests führen zu Fehlern.
   Windows-Proxies und Prozessfixtures nur im Testcode portabel machen.
6. Skripte und Gradle-Prüfungen lokal ausführen; Branchschutz, Statuschecks,
   lokale Prüfergebnisse und Grenzen dokumentieren. Keine Remote-Schreibaktionen.
