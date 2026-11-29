# Sillbeam UI contract

Native JetBrains product tool window for developers; Sillbeam Core >=0.3.0 owns all architecture meaning. Plugin controls are English by default with a German resource bundle. Core text is never translated or summarized by Kotlin.

## Primary workflow

Read the Core resolution → expand problem context or original findings → inspect technical evidence.

- The left tool window is the primary layout. Use the actual anchor, never width alone, to choose sidebar placement (right also vertical). Keep the stable ID and persisted user position. Status, full wrapping Core metrics, application/Reload, compact actions, diagnoses and Reported Locations run vertically at 250/300/400/600 logical pixels. Native IDE fonts, colors and spacing remain authoritative; VS Code 0.1.0 is the visual and functional reference.
- Reported Locations is an independent native disclosure below the diagnosis document, initially expanded. Its count/header stays present even when empty or collapsed. A vertical native splitter preserves adjustable space for both sections; never enforce a horizontal split inside a sidebar. The locations list keeps all original Findings, and Enter/double-click/Open navigates real metadata. Finding details remain available in the section without replacing the diagnosis document.
- Doctor retains its independent view and operation states. Graph has a direct action (generate when absent, open when ready); secondary operations remain in overflow. Existing coordinator/services own all processes.
- Manual top/bottom placement retains the compact 180–300 logical px presentation and optional measured horizontal split. Preserve user proportions across sidebar/horizontal changes. View navigation and controls remain keyboard accessible.
- Live v1 uses Core-owned structured diagnosis cards, projected by `CoreDiagnosisPresentation`: title/category/modules, first resolution with nonblank steps in the exported locale, all steps and cautions, verified files, then collapsible context/findings/technical evidence. Incomplete exports and missing resolutions are explicit. `LiveDiagnosisView` owns native disclosures and wrapping; it never synthesizes advice. Core 0.3.x retains the original document as authoritative main content. Native read-only IDE viewer, clone native theme scheme, UI body font for presentation and console font for Original Output. Soft wrapping uses available width.
- Exact known Core prose-section labels permit reversible whitespace-only folds joining terminal continuations. Preserve every raw character and offset. Never join headings, blank lines, separate bullets, technical/code boundaries or unknown sections. No semantic parsing, inferred groups or new advice. Original Output expands all folds. Technical evidence folds by default; warnings remain available. Initial presentation opens the first existing explanation; explicit navigation wins over pending initialization.
- File headings/counts are visual only. Preserve Core finding order, references, identity and every duplicate. Interleaved files can repeat headings; count is total for that file. Basenames first, full paths available on demand. Single click selects; Enter/double-click/Open navigates real metadata.
- Hover stays a native annotation: source, original message, short explicitly supplied module/target identifiers, actual Core hint, secondary rule/severity. Long text wraps; full class/context evidence belongs in details. No inferred roles absent from schema.

## Canonical owners and tokens

`SillbeamUi` adapts native IDE colors/fonts/spacing and compact controls; no custom fixed dark palette. `SillbeamBundle` owns plugin copy. `ArchitecturePresentation` owns UI state labels. `ProblemsPanel` owns shared navigation/adaptive placement/actions including the native application chooser and Reload. `LiveDiagnosisView` owns structured cards; `CoreDiagnosisPresentation` follows the VS Code mapping exactly. `NativeCliView`/`CliTextLayout` own presentation of the opaque Core document, never architecture logic. Existing settings/coordinator/editor annotator remain canonical.

No extra Core processes from UI-only interactions; demand cached original text once per current visible legacy snapshot; Live cards never load the CLI document. Preserve snapshot invalidation, cancellation, save modes, current editor annotations and stale result handling. Prepare text asynchronously; batch native folding and reject stale presentation callbacks. Dispose editor resources.

Branding: supplied original Sillbeam mark; tool-window name Sillbeam, internal ID Sillbeam Problems unchanged. Existing light/dark icons remain. No decorative dashboards, shadows or animations. Doctor uses the official Core JSON schema; Graph and module inspection are secondary Core actions. Graph opens in its own native read-only editor with zoom/scroll; module output remains original read-only text. No plugin-owned graph engine or speculative schema.

## Verification

Native layout matrix: 1280×180/240, 1600×300/450, 1920×600; additional narrow/long/state and 150% cases. Use both the identical official Core Live fixture and the real 21-finding Portrait/Statistics Core 0.3.0 fixture. Inspect rendered native PNGs as well as tests. Full IDE theme/monitor/popup acceptance remains manual when only headless rendering is available; never claim it was performed. See docs/compact-tool-window.md for actual evidence and limits.

## Requested contract evolution

The solution-first task replaces the previous text-first main surface for Live v1 only. The subsequent Core-tools task adds Doctor, Graph, module inspection and the native status widget, following VS Code command and lifecycle semantics. Native theme tokens, compact layout thresholds, legacy text behavior, source ownership and cancellation remain canonical. UI labels follow the IDE language; Core prose follows its separately selected exported locale. See docs/core-tools.md for ownership, safety and verification.
