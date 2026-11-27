# Application discovery and lifecycle implementation plan

Goal: port VS Code discovery, SourceFiles and Fingerprint behavior into the existing PhpStorm service, preserving Core as sole domain authority. No redesign, Doctor, Graph, Core/VS Code writes, commits or pushes.

Architecture: canonical CoreApplication(root/version/vendor) is captured by every scheduled analysis and snapshot. One existing serialized worker owns discovery/analysis/diagnostic work; generation and application identity reject late completions. Selection is stored in SillbeamSettings. IDE trust is checked at each CLI boundary. Source fingerprints hash saved relevant bytes separately from PHP editor text evidence.

- [x] Tests first: complete diagnostics require reciprocal membership of every finding; fatal members require fatal diagnoses.
- [x] Test and implement bounded canonical discovery across project/content roots, custom vendor exclusions, explicit application root and persisted selection.
- [x] Test and implement shared source relevance, streaming content fingerprints, symlink exclusion, cancellation, directory deletion evidence and environment/configuration changes.
- [x] Integrate active application selection, project trust, PHP interpreter preference, application-bound snapshots and immediate process cancellation on switching/reloading.
- [x] Reuse existing editor/navigation/diagnosis components with snapshot application roots; minimal settings selection only.
- [x] Add platform regressions for selection/switching during analysis and diagnosis loading, untrusted projects, stale editor results and content roots. Run full tests/buildPlugin and review.

Review focus: metadata/version/vendor changes; deleted/renamed directory events after removal; saved config/env changes with identical timestamps; untrusted-to-trusted transitions; switching A→B→A during running work. Discovery depth 8 / 5000 directories; fingerprint bounds 10000 directories / 100000 files, matching the reference. Existing explicit PHP executable remains an override; otherwise use the configured local PhpStorm interpreter.

Validation completed: 95 tests, zero failures/errors/skips; `test buildPlugin` successful against PhpStorm 2026.2.3. Review findings for directory imports/moves and installation/canonical-vendor metadata watches were reproduced with failing regressions and corrected. No commit or push.
