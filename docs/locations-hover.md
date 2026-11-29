# Locations and editor explanations — 0.1.0

> Plugin-Versionsangaben wurden auf 0.1.0 vereinheitlicht. Historische Prüfergebnisse, Größen, Hashes und Logauszüge beziehen sich weiterhin auf den damaligen Build, nicht auf das neu erzeugte Paket.

## Reported problems and evidence

The user reported a Locations pane stuck at the right edge and unhelpful editor error hovers. A native panel regression reproduced the splitter problem at 3440px: after layout, EditorImpl caused the left container minimum width to grow from 443px to its allocated 2403px. Changing the proportion from 0.7 to 0.55 left the right pane at 1030px. The pre-fix test failed. The missing Core hint and hidden selected explanation were independently reproduced by failing tests, including a real IDE AnnotationHolder.

## Changes

- Explicit, DPI-scaled pane minimum sizes prevent native editor document geometry from locking the divider. A native eight-pixel drag area and theme border identify the split. Wide and narrow layouts retain separate user proportions; updates and hiding/showing Locations preserve sizing. List and selected explanation have their own native vertical splitter.
- Selected locations show the individual finding explanation immediately: original Core message, supplied module/class/project/target fields, and the supplied Core hint. Technical details switches that same area to the full raw finding and JSON context.
- Editor markers keep the exact reported line and existing snapshot/content checks. The IDE problem description starts with `Sillbeam:` and the message rather than a rule identifier. The HTML hover groups the message, supplied context, explicitly attributed individual-finding Core hint and technical rule/severity. Content is HTML-escaped; line breaks are preserved.
- Only an exact `file:line: ` prefix matching the same finding's metadata is removed from the readable message. The complete untouched message remains in technical evidence. Context labels use neutral `Module` and `Class`, because Core can supply those fields for different roles.
- No invented diagnosis groups, inferred advice, automatic fixes, Core changes, or extra processes on hover/selection/drag. Main CLI text remains verbatim.

## Verification

- Regression tests first failed for splitter sizing, missing hint, raw annotation description, and hidden selected explanation.
- Panel tests exercise actual native divider mouse events, wide/narrow restoration, updates and hide/show. Native AnnotationHolder tests verify the actual tooltip/message, markup escaping and invalidation of stale results. Missing fields/unknown rules do not acquire invented hints; only matching location prefixes are shortened.
- Existing integration test exercises a real Core check, IDE highlighting including its hint, correction/removal and process coalescing.
- Theme tests render wide/narrow result/empty panels plus the same generated tooltip HTML through Swing. These are offscreen test renderings, not screenshots of the user's Material Theme popup. The headless theme limitations documented in ui-polish.md still apply.
- Independent read-only review found no actionable critical or important issues.

Complete verification command: `JAVA_HOME=/snap/phpstorm/709/jbr GRADLE_USER_HOME=$PWD/.gradle-home ./gradlew test buildPlugin -PlocalIde=/snap/phpstorm/709 --console=plain`. All 40 tests pass, none skipped. `git diff --check` passes. Build log: `build/logs/locations-hover-final.log`.

ZIP: `build/distributions/sillbeam-phpstorm-0.1.0.zip`, 385273 bytes, embedded plugin version verified as 0.1.0.
SHA-256: `575655e0a977a928edfaf600c08a9584b46b12b7049f0ec4ed7683c4808d57f0`.

Inspected offscreen artifacts: `build/screenshots/polished-dark-core-1400.png`, `polished-dark-core-520.png`, `hover-dark.png`, and the corresponding light renders. The earlier tooltip bitmap was narrower than Swing's preferred HTML width; the final renderer uses Swing's measured width to avoid a clipped preview.

No commit or push.
