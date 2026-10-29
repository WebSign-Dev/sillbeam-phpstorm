# Sillbeam v0.1.0 implementation plan

Goal: locally installable PhpStorm integration for unchanged Core v0.2.0.
Architecture: one project service coordinates debounced saves, cancellable CLI runs and immutable snapshots; external annotator only reads snapshots.
Tech stack: Kotlin 2.3.20, Gradle 9.1, Platform Gradle Plugin 2.19, local PhpStorm 2026.2.3 / JBR 25.
Spec: user-provided Functional Prototype v0.1.0 (all 16 sections).

Constraints: no Core changes, no commits/pushes/releases, no simulated diagnostics; normal local Composer projects; Core exactly 0.2.0; CLI JSON schema 1 only.

Review focus: stale results during edits; cancellation vs publication race; invalid/missing paths and lines; exit 2 preserves findings without validity; autosave touches only changed documents.

1. Build configuration, wrapper and tests for JSON, detection, paths and process outcomes. Verify failing tests, implement pure pipeline, rerun.
2. Isolated Symfony fixture pinned to Core v0.2.0; capture real reports for valid/violations/incomplete/cycle and verify genuine class references, correction and durations.
3. Project settings, coordinator, save/document events, timeout/cancellation, external annotator and problems tool window. No independent Core logic.
4. Build test suite and plugin ZIP; run platform integration tests and attempt sandbox. Record exact evidence and limitations in README and verification report.

Execution: directly in the empty dedicated plugin repository, per user's autonomous implementation instruction. No git operations that alter history or remote state. Native JetBrains Swing UI only.

## Execution record

- Implemented all four work packages locally; no commits or remote writes.
- Real Core CLI scenarios: valid, undeclared dependency, corrected, inactive, private, unknown class, cycle, parse failure, unavailable configuration.
- Independent review found a pending-autosave cancellation bug. The coordinator test reproduced it (RED); separate analysis/save timers resolved it (GREEN).
- Symlink mapping regression reproduced (RED) and corrected off the UI thread (GREEN). Source changes during a run now leave an explicit discarded-result status.
- Actual process cancellation during a slow run, ten-save coalescing, save-only mode, pause autosave, competing manual checks, correction removal and missing-Core inactivity exercised by the platform coordinator test.
- Author's resumed verification reruns the entire suite and builds the ZIP. Detailed evidence and remaining graphical verification boundary: docs/verification.md.
