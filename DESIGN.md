# Sillbeam UI contract

Native JetBrains product tool window for developers; Sillbeam Core >=0.3.0 owns all architecture meaning. Plugin controls are English by default with a German resource bundle. Core text is never translated or summarized by Kotlin.

## Primary workflow

Understand Core explanation → inspect original locations → optionally reveal technical evidence.

- Compact 180–300 logical px height is the primary surface. One header line: status, direct JSON metrics, duration, Run, actual-process Cancel and overflow. Fit metrics against measured space; do not invent diagnosis counts.
- Native view navigation: Diagnoses / Locations (n), standard keyboard focus and arrow navigation. Shared body, default Diagnoses, no location view without findings. Compact locations show list OR selected explanation, never a permanent squeezed detail split.
- Expanded document/sidebar layout only when both measured minimum widths and heights fit. Native text/control metrics and DPI feed the minima. Default 58/42; preserve user proportions. Sidebar close hides it; overflow can restore it. Reparent components only when arrangement changes. Footer wraps with a matching measured height.
- Original Core document is the authoritative main content. Native read-only IDE viewer, clone native theme scheme, UI body font for presentation and console font for Original Output. Soft wrapping uses available width.
- Exact known Core prose-section labels permit reversible whitespace-only folds joining terminal continuations. Preserve every raw character and offset. Never join headings, blank lines, separate bullets, technical/code boundaries or unknown sections. No semantic parsing, inferred groups or new advice. Original Output expands all folds. Technical evidence folds by default; warnings remain available. Initial presentation opens the first existing explanation; explicit navigation wins over pending initialization.
- File headings/counts are visual only. Preserve Core finding order, references, identity and every duplicate. Interleaved files can repeat headings; count is total for that file. Basenames first, full paths available on demand. Single click selects; Enter/double-click/Open navigates real metadata.
- Hover stays a native annotation: source, original message, short explicitly supplied module/target identifiers, actual Core hint, secondary rule/severity. Long text wraps; full class/context evidence belongs in details. No inferred roles absent from schema.

## Canonical owners and tokens

`SillbeamUi` adapts native IDE colors/fonts/spacing and compact controls; no custom fixed dark palette. `SillbeamBundle` owns plugin copy. `ArchitecturePresentation` owns UI state labels. `ProblemsPanel` owns shared navigation/adaptive placement/actions. `NativeCliView`/`CliTextLayout` own presentation of the opaque Core document, never architecture logic. Existing settings/coordinator/editor annotator remain canonical.

No extra Core processes from UI-only interactions; demand cached original text once per current visible snapshot. Preserve snapshot invalidation, cancellation, save modes, current editor annotations and stale result handling. Prepare text asynchronously; batch native folding and reject stale presentation callbacks. Dispose editor resources.

Branding: supplied original Sillbeam mark; tool-window name Sillbeam, internal ID Sillbeam Problems unchanged. Existing light/dark icons remain. No decorative dashboards, shadows or animations. No placeholder Doctor/Graph tabs or speculative Core 0.4 schema.

## Verification

Native layout matrix: 1280×180/240, 1600×300/450, 1920×600; additional narrow/long/state and 150% cases. Use the real 21-finding Portrait/Statistics Core 0.3.0 fixture. Inspect rendered native PNGs as well as tests. Full IDE theme/monitor/popup acceptance remains manual when only headless rendering is available; never claim it was performed. See docs/compact-tool-window.md for actual evidence and limits.
