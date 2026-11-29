# Native Core tools

> Plugin-Versionsangaben wurden auf 0.1.0 vereinheitlicht. Historische Prüfergebnisse, Größen, Hashes und Logauszüge beziehen sich weiterhin auf den damaligen Build, nicht auf das neu erzeugte Paket.

The functional reference is VS Code's `src/extension.ts`, `src/views/GraphView.ts` and `docs/reference/doctor-report.schema.json`. Core remains the only authority for checks, module output, graph layout and exit verdicts. Core and VS Code are unchanged.

- Doctor runs `sillbeam:doctor --format=json`, validates the identical official `doctor-report.schema.json`, checks process/report exit agreement and displays every summary count, check, repeated check identity, multiline detail and error. Loading, error and cancellation are independent of Graph and inspection.
- Module selection uses the current architecture snapshot's modules, displaying id, full descriptor class, scope and project. Both `sillbeam:inspect:module <full class>` and its `-v` variant preserve original stdout in a native read-only editor; exits 0–2 are supported.
- Graph runs `sillbeam:graph --format=svg --output=<owned file>` with optional `--module=<full class>`. Exits 0–2 remain usable graphs; exits 3 and 4 identify usage/selection and rendering/output failures. Failed/cancelled regeneration retains the previous usable graph for the same application. The native editor uses the IDE SVG renderer, fit-width 100%, 75%/200% zoom and scrolling.
- The default-enabled native status widget shows architecture state, application/error details in its tooltip, and runs the architecture check on click. Partial path exports show the last-check verdict.

## Ownership and safety

Every operation captures active application identity, analysis revision and its own request generation; module actions additionally capture the exact snapshot. Execution reuses existing local PHP interpreter selection, timeout, project trust and cancellable CLI process handling. Application/source/settings/trust invalidation revokes all operations synchronously and closes old auxiliary editor documents. Starting a new architecture check also invalidates auxiliary evidence, matching VS Code. Cancelling one auxiliary operation leaves the others running. Document ownership retains the captured request revision across deferred EDT publication and cleanup.

Graph output lives in an owned IDE system-cache directory outside application sources. Reading rejects symlinks, nonregular files and files over 16 MiB. The request directory is removed in `finally`, including success, failure and cancellation; successful editor content is memory-backed. Cleanup does not follow symlinks. XML processing forbids external entities/DTDs, processing instructions, active content and external references, including decoded attribute values. Explicit absolute root dimensions are bounded to 16 megapixels and 16384 pixels per side before native raster allocation; CSS size overrides, comments and escapes are rejected. Core's actual static SVG fixture remains accepted. These are transport/rendering bounds, not graph semantics.

## Verification

Regression coverage includes official Doctor schema/exit invariants and repeated checks; real Core SVG rendering; malformed/active/external/oversized SVG and CSS/viewBox allocation bypasses; symlink-safe cleanup; exact descriptor arguments and both inspection modes; actual child-process cancellation; concurrent Doctor/Graph state; source/application invalidation and readonly document closure; Doctor navigation; graph zoom/scroll; status-widget click/state. Platform tests launch fake CLI processes using identical Core report/SVG fixtures.

Run `test buildPlugin` with the existing local PhpStorm 2026.2.3 SDK and JBR. Final logs are stored in `build/logs/tools-final.log`. Native popup placement, an installed status bar, live theme switching and monitor-specific HiDPI behavior still require an interactive IDE smoke test; headless tests do not establish those results.

Validation on 2026-11-27: `test buildPlugin` succeeded, **119 tests**, zero failures/errors/skips. `git diff --check` passed. The plugin ZIP contains the native editor provider, status widget and official Doctor schema. A read-only review identified SVG dimension bypasses and a deferred document-ownership race; both were corrected before the successful final run. Artifact: `build/distributions/sillbeam-phpstorm-0.1.0.zip`. No commit or push.
