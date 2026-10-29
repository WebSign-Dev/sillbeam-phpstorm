# CLI-conformant diagnostics implementation plan

Goal: preserve live JSON/editor pipeline and show Core v0.2.0's actual grouped explanations without duplicating its internal Diagnostic Engine.
Spec: user attachment CLI-konforme Diagnosedarstellung, sections 1–9.

Approach: native JSON evidence list/detail plus verbatim `sillbeam:architecture --all --no-ansi -v` loaded on demand. No text parsing, invented groups, labels or domain recommendations. Native summary counts findings/fatals/completeness/duration; group count and ordering remain in the original CLI header because JSON does not expose them. All groups are expanded in the CLI document; native text search moves between sections without subprocesses.

- [x] Extend tests first: retain full JSON context, duration metadata, snapshot-bound CLI cache (single request, invalidation, failure/retry), relative labels and strict line navigation.
- [x] Add one on-demand CLI task to existing project worker. Check file snapshot before/after, serialize with live analysis, cancel stale tasks, retain stdout verbatim, validate matching exit status without parsing text. No automatic double analysis.
- [x] Replace flat tool window with summary, original CLI view/search, native compact findings and selected original/technical detail. Native colors, soft wrap, vertical split for narrow windows, keyboard navigation and accessible labels. No native diagnostic-group reconstruction. Hover keeps original violation, no unconditional JSON suggestion as grouped advice.
- [x] Capture real CLI reference outputs for single/multiple/related/cycle/incomplete/general/valid/corrected scenarios. Verify original bytes and actual Core grouping in fixture tests only.
- [x] Platform tests: UI summary, selection, locations, verbatim output, caching, invalidation, correction, no extra process on clicks/hover. Run whole suite and buildPlugin, document precise parity boundary.

Constraints: unchanged Core v0.2.0; existing plugin architecture; no commits/pushes/tags/publication; no doctor/graph/module management. Direct implementation per user's execution request and prior autonomy instruction.


Verification: eleven actual Core CLI reference scenarios successful; final test/build command in docs/cli-diagnostics.md, 26 tests, zero failures/skips. Independent review's important stale-scan invalidation race reproduced by a RED token-transition regression and fixed atomically; whole suite GREEN. Compact equal-location rows and potentially expensive layout of unusually large text are documented UI limits. No commits or remote writes. No additional Core API introduced.
