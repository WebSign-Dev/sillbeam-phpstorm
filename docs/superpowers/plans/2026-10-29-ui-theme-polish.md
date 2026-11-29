# Native UI consistency and empty states (0.1.0)

> Plugin-Versionsangaben wurden auf 0.1.0 vereinheitlicht. Historische Prüfergebnisse, Größen, Hashes und Logauszüge beziehen sich weiterhin auf den damaligen Build, nicht auf das neu erzeugte Paket.

Evidence: user screenshot shows no installed Core, nevertheless a wide empty source list, tiny/mismatched buttons and search, contrasting content backgrounds. Current code mixes JPanel, editor-scheme and JBList defaults and displays controls without a usable result.

- Add regression for no-result/valid-empty states: no source pane, no inactive search/navigation or load button; clear central status.
- Use native UI fonts and DPI-scaled margins/control heights consistently. Split status title from secondary counts. Use one editor-scheme content surface for main, source list/viewport and technical area, with native selection colors; transparent text on UI header background.
- Central empty/loading/error cards. Search/reference controls only with current CLI output; source controls only with findings. Preserve explicit source-pane preference without displaying an empty pane.
- Theme/Font changes refresh local styles; do not change global IDE preferences. Main text uses local cloned console typography no smaller than UI font. Keep existing Core pipeline and original text.
- Real reference renderings at narrow/wide widths plus light/dark editor schemes, no-Core/valid-empty states. Full suite and buildPlugin, distinct ZIP 0.1.0. No commit/push.

Completed: regression first failed on the previous UI; all 35 tests pass, buildPlugin succeeds, ZIP manifest confirms 0.1.0. Wide/narrow and empty/result offscreen previews inspected. Full interactive third-party theme acceptance remains outside the headless test scope; see docs/ui-polish.md. No commit or push.
