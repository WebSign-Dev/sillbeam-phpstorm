# Plugin architecture

[Documentation](README.md) · [Core integration](reference/core-integration.md) · [UI contract](../DESIGN.md)

## Responsibilities

Core owns architecture rules, verdicts, grouping, classifications, translations, graph layout and repair advice. Kotlin validates transport and presents verified evidence using native JetBrains controls. It does not infer diagnosis groups or implement PHP architecture rules.

| Owner | Responsibility |
| --- | --- |
| `Applications`, `CoreDetector` | Bounded local application discovery and actual Composer-installation validation |
| `AnalysisService` | Project lifecycle, selected application, settings, trust, debounce, one serialized analysis worker and snapshot publication |
| `SourceFiles`, `Fingerprint` | Shared source relevance policy and saved-byte evidence |
| `CoreCliClient`, `LocalProcess` | Trusted local executable invocation, byte limits, timeout and cancellation |
| `Report`, `CoreData`, `CoreModels`, `CoreSchema` | Legacy/Live transport validation, exact associations and snapshot data |
| `OriginalDiagnostics` | Snapshot-bound cache for the legacy Core CLI document |
| `EditorIntegration` | Save/VFS events, PHP annotations, hover and the manual check action |
| `ProblemsWindow`, `ArchitecturePresentation` | Shared tool-window shell, application choice, status, metrics and location navigation |
| `CoreDiagnosisPresentation`, `LiveDiagnosisView` | Display-only Core Live cards and disclosures |
| `NativeCliView`, `CliTextLayout` | Read-only legacy document, reversible typography, folds and local search |
| `CoreToolsService`, `CoreToolActions`, `DoctorReport`, `DoctorPanel`, `GraphSvg`, `GraphEditor` | Doctor, module output and bounded read-only graph rendering |
| `SillbeamSettings`, `SillbeamBundle`, `SillbeamUi`, `SillbeamStatusWidget` | Project settings, UI localization, native theme adaptation and status-bar entry point |

## Discovery, trust and source evidence

Discovery considers the project base and all local JetBrains content roots, de-duplicates real paths and skips directory symlinks, vendor/generated trees. Bounds are depth 8 and 5,000 directories. Console entry points must resolve inside their application. Optional search roots remain inside a content root. Custom Composer vendor paths, canonical/configured vendor paths and actual installed package files are tracked.

`TrustedProjects` gates activation and every CLI boundary, including PHP verification and legacy text loading. Trust revocation immediately invalidates snapshots and cancellation tokens. A trust grant reloads discovery; the plugin does not grant trust. Explicit PHP executables override the local PhpStorm interpreter; remote interpreters are rejected.

Source relevance covers PHP, YAML/YML, XML, JSON, lock files, console files and root `.env` variants. Excluded trees include vendor directories, `var`, `node_modules`, `.git`, `.idea`, `dist` and `build`. Fingerprints hash original saved bytes and framed relative paths, bounded to 10,000 directories and 100,000 files. Symlinked files/directories are skipped. Only normalized PHP text is retained for editor evidence; environment values are not stored in snapshot contents. Timestamps alone cannot preserve stale evidence.

## Snapshot and process lifecycle

Each production snapshot captures application identity, source fingerprint/directories and interpreter. Processes capture application and generation. Source, application, settings or trust changes revoke obsolete work immediately. The serialized worker prevents overlapping architecture/legacy-text calls. Autosave captures application identity too, so switching cannot save pending documents from the previous application.

Before publishing analysis or explanation results, the service rechecks source evidence. Editor annotations and navigation require the current snapshot and actual saved/document content. Paths must resolve inside the captured application; no missing file/line is invented. Root-model changes, directory imports/moves/deletions and Composer metadata changes participate in discovery/invalidation. Watches cover inactive candidates and both logical and canonical vendor paths, and are released on switching/disposal.

## Native presentation

The stable tool-window ID remains **Sillbeam Problems** to retain saved IDE state; its visible name is **Sillbeam**. Default placement is left. Left/right anchors use a vertical diagnosis/locations split at all widths; top/bottom anchors retain the compact horizontal presentation. Initial vertical sizing follows wrapped content and reserves at least six lines/120 logical pixels plus controls for a long locations list. Explicit splitter choices take precedence. Shared side insets are 12 logical pixels.

Live cards preserve Core order, IDs, severity, module identities and finding indexes. Resolution selection uses the first nonblank resolution in the exported locale, retaining all steps and cautions. Ambiguous module IDs retain full identities. General Core translations may fall back to English; resolution selection requires the exported locale. Missing/partial states are explicit. Live view interactions never request the legacy CLI document.

Legacy output remains an opaque original Core document. Only known prose-section labels allow reversible whitespace-only folds joining terminal continuations. Raw characters/offsets remain intact; unknown, code and technical boundaries are not joined. Original Output expands all folds. Search, hover, selection and folding are local. Demand loading runs once per current visible legacy snapshot, on the existing worker. Text preparation and file eligibility checks run off the EDT, and stale deferred callbacks are rejected.

Reported Locations preserves original finding order, identity and duplicates; interleaved file headings are visual only. Native Problems integration comes through PHP annotations, not a second publisher. IDE colors/fonts, JBUI scaling, keyboard-accessible disclosures and editor disposal remain authoritative. See [DESIGN.md](../DESIGN.md) for the complete UI contract.

## Auxiliary tools

Doctor, Graph and inspection capture application identity, analysis revision and their own request generation; module actions also capture the exact snapshot. Invalidation closes old auxiliary documents. Cancelling one auxiliary operation leaves the others independent. Failed/cancelled graph regeneration retains a previous usable graph for the same application.

Graph output uses an owned IDE system-cache directory outside sources. Reads reject symlinks, nonregular files and files over 16 MiB. Cleanup runs in `finally` and does not follow symlinks; successful editor content is memory-backed. XML processing rejects external entities/DTDs, processing instructions, active content and external references. Root raster dimensions are bounded to 16 megapixels and 16,384 pixels per side; CSS overrides/escapes/comments cannot bypass allocation limits. The graph editor loads the validated SVG through the public `IconLoader` API without caching its URL, paints a read-only raster and removes its temporary SVG in `finally`. See [verification status](verification.md).

## Branding and resources

The original Sillbeam mark is preserved. `docs/assets/sillbeam.png` is the same 128 px presentation asset as the VS Code extension; runtime SVGs retain the original light/dark path geometry and brand colors.

- `META-INF/pluginIcon.svg` and `_dark.svg`: 40×40 plugin-manager icons with padding.
- `icons/sillbeam.svg` and `_dark.svg`: 16×16 action icons.
- `icons/toolWindowSillbeam.svg` and `_dark.svg`: 13×13 legacy stripe icons.
- `icons/expui/toolWindowSillbeam*.svg`: 16×16 and 20×20 New UI variants, including dark versions.
- `SillbeamIconMappings.json`: maps legacy tool-window resources to the New UI variants.

These variants are intentional runtime inputs, not redundant exports. Platform tests load/render all ten variants. The plugin descriptor and English/German resource bundles preserve action IDs and persisted settings.
