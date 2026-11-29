# Locations resizing and editor explanation repair

> Plugin-Versionsangaben wurden auf 0.1.0 vereinheitlicht. Historische Prüfergebnisse, Größen, Hashes und Logauszüge beziehen sich weiterhin auf den damaligen Build, nicht auf das neu erzeugte Paket.

Goal: fix the reported unusable source splitter and communicate individual Core findings clearly in editor hovers and source selection.

Scope: existing native Kotlin UI. Keep Core verbatim report, rule authority, snapshot checks and process coordination. No guessed diagnosis grouping or new architecture advice. Preserve existing uncommitted 0.1.0 changes. No commit/push.

- [x] Reproduce long-content splitter constraints with real panel layout and verify changing proportions changes pane geometry; narrow/wide and hide/show must retain user sizing.
- [x] Make both panes scroll/soft-wrap within bounded minimum sizes and give divider a visible, draggable native hit area.
- [x] Test hover with actual Core fixtures, absent fields, HTML-special characters and unknown rules. Show original message, supplied context, explicitly attributed single-finding Core hint and technical rule separately. No path/message rewriting or fabricated fixes.
- [x] Wire structured escaped HTML tooltip and meaningful plain annotation message, keep freshness and exact reported line behavior. Show selected finding explanation without requiring technical evidence expansion.
- [x] Full suite, native preview inspection, versioned ZIP 0.1.0 and documentation with test limitations.

Completed: 40 tests, no failures/skips, buildPlugin succeeds. Reproduced the 2403px editor minimum and verified real native divider mouse dragging after bounding panes. Real AnnotationHolder and PHP daemon confirm supplied Core hints, escaping, readable message and stale result removal. Review found no critical/important issues. See docs/locations-hover.md for evidence and headless-render limitations.
