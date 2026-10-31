# Finalize compact Tool Window

Spec: user correction brief “UI-Überarbeitung korrigieren und finalisieren”, 2026-10-30.
Work on current prototyp only, retain all current uncommitted work. No version/Core changes, commit, push, tag or release.

Root causes: terminal hard breaks survive soft wraps; 70/30 splitter activates too early; location detail is always allocated; grouping reorders original findings; equal-value selection cannot distinguish duplicates; hover foregrounds verbose context.

- [x] Reproduce order/selection loss and 1600x300 split, then fix native tabs and measured compact/expanded layout. Compact locations use list OR details, never a tiny permanent detail pane. Expanded minimum sizes derive from text/control metrics; retain divider proportions and avoid reparenting when mode is unchanged.
- [x] Preserve raw document/offsets and create reversible whitespace-only folds for wrapped prose in exact known presentation sections. Never join headings, blank lines, bullets, technical data or unknown sections. Highlight existing section labels; default to the first existing explanation/important-context section, keeping all earlier content reachable. Original Output expands every fold and starts at the original header.
- [x] Shorten file labels to basenames, show line/rule rows, preserve source ordering/identity and duplicates. Hover leads with the original message/hint; structured module identifiers get compact labels, technical data secondary and long tokens break visually.
- [x] Verify exact requested 1280x180/240, 1600x300/450 and 1920x600 matrix, actual 21-finding fixture, narrow/long/state cases, themes and DPI. Full tests/build, independent review, inspect native screenshots. Document limits of headless graphics and Core 0.3.0; no manual sandbox claim.

Final evidence: 58/58 tests, no errors/skips; full test/buildPlugin successful. Exact requested 21-finding render matrix inspected. Independent review's close-action and initialization-race findings reproduced RED and fixed GREEN; wrapped localized footer and same-size font changes likewise RED→GREEN. Swing HTML ignored zero-width word breaks for extreme identifiers (4802px popup); explicit visual HTML breaks now pass the native-size regression. No commits or remote writes. Full sandbox/Material-theme/physical-monitor acceptance remains manual, detailed in docs/compact-tool-window.md.
