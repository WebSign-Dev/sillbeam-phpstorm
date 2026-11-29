# Core API integration

> Plugin-Versionsangaben wurden auf 0.1.0 vereinheitlicht. Historische Prüfergebnisse, Größen, Hashes und Logauszüge beziehen sich weiterhin auf den damaligen Build, nicht auf das neu erzeugte Paket.

The Kotlin adapter follows `sillbeam-for-vs-code`'s `CoreData.ts`, `CoreCliClient.ts` and `ReportParser.ts`. Core owns architecture verdicts, classifications, associations, translations and resolution steps. The plugin validates transport contracts and maps verified locations into existing editor findings.

Core 0.3.x runs `sillbeam:architecture --format=json` directly, without probing an unknown Symfony command. Stable newer versions and the designated `dev-v0.4.x` / `dev-dev-v0.4.x` branch require `sillbeam:api:capabilities --format=json`, then `sillbeam:api --profile=live --locale=… --schema-version=1`. Capabilities or API failures stop the run; there is no legacy fallback. Console calls are noninteractive and colorless. stdout and stderr share a 16 MiB byte budget.

Settings → Sillbeam selects `auto`, `de` or `en`. Auto follows the IDE language. Capabilities select an advertised exact locale, its base language, then Core's advertised default. Response locale, summary counts, finding positions and diagnosis/detail associations must agree. Core translations may supply English fallbacks.

`Report.complete` remains the architecture verdict's completeness. `coreData.exportState` and `coreData.completeness` separately preserve complete/partial/unavailable exports and complete/partial/unavailable/not_collected domains. Exit 3 can therefore carry a complete architecture verdict with a partial export. Typed models retain modules, projects, diagnoses, details, resolutions, reference evidence, metadata and errors. `coreDocument` preserves the validated JSON. Legacy field names are adapted without inventing missing Live state.

The official architecture, capabilities, common and Live schemas are bundled unchanged in `src/main/resources/schemas`. `CoreSchema` evaluates the vocabulary used by these schemas offline; it is deliberately not a general JSON Schema implementation. Unknown schema keywords fail closed. Wire integers outside Kotlin Long range are rejected before model deserialization. No network schema resolution or additional runtime dependencies are needed.

Live diagnosis requests render Core's existing prose from the current snapshot on the existing worker. They never run the legacy text command. Original diagnostics cache ownership, cancellation, source-change checks, save behavior and editor annotations retain their existing lifecycle. Only legacy snapshots can request the on-demand CLI document.

Regression fixtures in `src/test/resources/core-data` are byte-identical to Core's official examples and VS Code's fixtures. Tests cover schema rejection outside the editor projection, exits 0–3, partial exports, locales, routing without fallback, duplicate finding identities, exact associations, cancellation between commands and recorded real subprocess calls. The existing platform tests retain real Core 0.3.x, snapshot, cancellation and editor coverage.

Verification: `./gradlew test buildPlugin` with JDK 25 and PhpStorm 2026.2.3 (or the equivalent `-PlocalIde=...`). Live v1 regression tests use official recorded responses through a test executable; an interactive Live v1 IDE smoke test is separate from these automated checks.

Validated on 2026-11-27: 82 tests, zero failures, errors or skips; `test buildPlugin` succeeded with cached PhpStorm 2026.2.3 and JBR 25. Build log: `build/logs/core-api-final.log` (ignored build output). Plugin archive: `build/distributions/sillbeam-phpstorm-0.1.0.zip`. `git diff --check` passed; independent read-only code review found no actionable correctness issues.
