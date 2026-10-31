# Compact Sillbeam Tool Window Implementation Plan

Goal: implement the supplied UI/UX brief using native JetBrains components and Core >=0.3.0.
Spec: user-supplied “Sillbeam for PhpStorm – vollständige UI-/UX-Überarbeitung des Prototyps”, 2026-10-30; screenshot is visual guidance only.

Architecture: retain the process coordinator, snapshot ownership, native read-only Core document and annotation API. Separate presentation state, localized chrome and file-based visual locations from document rendering. No diagnosis reconstruction, no new Core integration, no remote writes or commits.

Design: one compact header with status, optional inline counts, Run, actual-process Cancel, Locations and overflow. Search is disclosed on demand. At >=1000 logical px width and >=300 logical px height, locations use the resizable right pane; otherwise toggling locations switches the main body, leaving Core reachable with the same toggle. Preserve independent splitter sizing. File headings are visual only and retain every original finding. Single click selects/explains; double click/Enter/Open navigate. Native hover leads with the verbatim Core message; metadata follows. Resource bundles own plugin text; Core text is never translated.

Alternatives considered: stacked split wastes low window height; custom diagnosis cards require structured data unavailable in Core 0.3.0. Retain one native document layout, including Core hard line breaks rather than reconstruct paragraphs.

## Tasks
- [x] 1. Add regression coverage for duplicate preservation, compact 180–230px layouts, 21 findings, selection/navigation, search disclosure, states and locale fallback. Verify failures against the existing implementation.
- [x] 2. Introduce resource bundles and presentation state. Preserve stale/cancel/unavailable distinctions without replacing process coordination. Remove JSON finding deduplication.
- [x] 3. Refactor header/actions, file-grouped location presentation, responsive body and native hover. Preserve Core text, folding, warnings and cached loading.
- [x] 4. Extend native light/dark render coverage at compact, normal, enlarged and maximized dimensions, long content and DPI. Run full tests and buildPlugin, inspect screenshots, document actual coverage and limitations.

Review focus: hidden controls at narrow sizes; stale successful result after edits; duplicate/lost findings; extra Core runs from UI; localized long labels and native theme/DPI geometry.

Execution: local inline implementation. User explicitly requested implementation of the supplied design. No branch switch, commit, tag, release or push.

Verification: regression tests RED before corrections; full suite 48/48 GREEN, buildPlugin successful, static audit clean, git diff --check clean. Native offscreen light/dark/150% renders inspected. Final read-only subagent review found menu synchronization, inactive-state preservation and low-height locations issues; all three reproduced RED and corrected GREEN. No commits were created (explicit task constraint). Full graphical IDE acceptance remains manual as documented in docs/compact-tool-window.md.
