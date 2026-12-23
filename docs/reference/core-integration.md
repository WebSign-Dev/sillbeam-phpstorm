# Core integration and schema reference

[Documentation](../README.md) · [Architecture](../architecture.md) · [CI fixtures](../ci.md)

## Compatibility baselines

| Core line | Transport | Locked test baseline |
| --- | --- | --- |
| 0.3.x | Architecture JSON schema 1 plus original CLI explanation text | v0.3.0, `5a6694c5a06fb78adc08ab61215922e953a9368d` |
| 0.4.x | Capabilities and Core Data Live v1 | v0.4.0, `d6682ed0d5b867ea923eef14320d2a3bf6bc26fa` |

Actual versions/commits are pinned in `ci/fixtures/{legacy,live}/composer.lock`. The editable `integration/app` has its own legacy lockfile. Accepted newer versions must still satisfy the supported CLI and schema contracts; acceptance by version detection is not a blanket compatibility guarantee. The designated `dev-v0.4.x` / `dev-dev-v0.4.x` development names are recognized explicitly. Core 0.2.x and unknown version strings are unsupported.

## CLI boundary

All commands run in the captured application's directory through the verified local PHP executable. Arguments are passed directly without a shell. `CoreCliClient` adds `--no-ansi --no-interaction`; project trust is rechecked at each boundary. PHP verification requires `PHP_VERSION_ID >= 80400`. stdout and stderr share a 16 MiB byte budget, and commands use the configured timeout/cancellation policy.

| Operation | Core command |
| --- | --- |
| Legacy architecture | `sillbeam:architecture --format=json` |
| Legacy explanation | `sillbeam:architecture --all --no-ansi -v` |
| Live capabilities | `sillbeam:api:capabilities --format=json` |
| Live architecture | `sillbeam:api --profile=live --locale=<advertised locale> --schema-version=1` |
| Doctor | `sillbeam:doctor --format=json` |
| Module inspection | `sillbeam:inspect:module <full descriptor class>` with optional `-v` |
| Graph | `sillbeam:graph --format=svg --output=<owned file>` with optional `--module=<full descriptor class>` |

Core 0.3.x runs the legacy command directly without probing unknown Symfony commands. Newer supported Core uses capabilities followed by Live export. Capabilities/API failure stops the run; there is no silent legacy fallback.

Legacy exit 1 is an ordinary architecture result; exit 2 preserves available findings and marks incomplete execution. Live exit 3 can carry a complete architecture verdict with a partial export. The IDE displays incomplete evidence in this case, and exit 2 takes precedence when analysis is unavailable. Doctor counts every observation, including repeated IDs, and validates the aggregate status and both exit codes. A command error can return no checks. Module output accepts exits 0–2. Graph exits 0–2 can supply usable graphs; 3/4 represent usage/selection and rendering/output failures. All report/exit combinations are validated rather than assuming every nonzero exit is a process crash.

## Data ownership and validation

Core owns verdicts, classifications, diagnosis associations, prose, translations and resolutions. Models retain modules, projects, diagnoses, details, references, metadata and errors. The validated JSON is preserved in `coreDocument`; adapting legacy field names does not invent Live state.

`Report.complete` describes architecture completeness. `coreData.exportState` and per-domain completeness separately retain complete/partial/unavailable/not_collected information. Locale, summary counts, positions and reciprocal diagnosis/detail/finding associations must agree. Complete diagnostics assign each finding exactly once. A diagnosis containing a fatal finding must be fatal. The IDE still lists unassigned findings from partial diagnostics under Reported Locations. A complete architecture verdict cannot contain a fatal finding, and a violation verdict with complete diagnostics must contain at least one finding.

Locale selection tries an advertised exact locale, its base language and then Core's advertised default. UI labels follow the IDE independently. Live resolutions retain their actual exported-locale steps; legacy CLI text is not translated.

## Bundled schemas and provenance

Runtime schemas live in [src/main/resources/schemas](../../src/main/resources/schemas). Do not duplicate them in documentation or fetch them over the network.

| File | Contract |
| --- | --- |
| [architecture-report.schema.json](../../src/main/resources/schemas/architecture-report.schema.json) | Legacy architecture report v1 |
| [core-data-capabilities.v1.schema.json](../../src/main/resources/schemas/core-data-capabilities.v1.schema.json) | Supported profiles, locales and schema versions |
| [core-data-common.v1.schema.json](../../src/main/resources/schemas/core-data-common.v1.schema.json) | Shared Core Data definitions |
| [core-data-live.v1.schema.json](../../src/main/resources/schemas/core-data-live.v1.schema.json) | Live profile v1 |
| [doctor-report.schema.json](../../src/main/resources/schemas/doctor-report.schema.json) | Installation Doctor report v1 |

The schemas are copied unchanged from Sillbeam Core; Core is copyright 2026 Benjamin Oeffinger under MIT. The [third-party notice](../../THIRD_PARTY_NOTICES.md) retains that license. The pinned Live Core fixture supplies the same schema bytes, and the recorded capabilities/Live examples in `src/test/resources/core-data` match the official examples used by VS Code.

`CoreSchema` evaluates only the vocabulary used by these bundled contracts. It is not a general JSON Schema implementation. Unknown keywords fail closed, wire integers outside Kotlin `Long` range are rejected before deserialization, and schema resolution stays offline. Architecture logic is never derived from schema validation.

## Regression evidence

The [shared Core cases](../../src/test/resources/core-data/contracts/manifest.json) come from Core revision `50d9f9be2508db6bb05dd65e619e241e2c08fc0f`. Tests check the manifest and all 22 file hashes before replaying the recorded exit codes. Additional tests cover schema rejection beyond the editor projection, exits 0–3, partial exports, locale selection, exact identities/associations, no fallback after Live failure and cancellation between commands. Platform tests retain saved-snapshot/editor/trust checks and exercise both real locked Core baselines. Doctor/Graph/inspection tests cover their separate transport and rendering boundaries. See [development](../development.md) for commands and [verification](../verification.md) for actual results and limits.
