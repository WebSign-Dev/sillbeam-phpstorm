# Native solution-first implementation plan

Goal: implement CoreDiagnosisPresentation.ts and ArchitectureViewProvider.ts behavior as native Swing/JetBrains UI. Core and VS Code remain read-only; no Doctor/Graph/module inspection, commits or pushes.

- [x] Port the pure presentation projection with regression tests: locale, exact links/indexes, unique module names, first resolution with steps in exported locale, all steps, Core cautions/detail deduplication and metadata/files.
- [x] Add native LiveDiagnosisView cards using SillbeamUi and SillbeamBundle. Preserve full Core text, three keyboard disclosures, partial/unavailable exports, absent resolutions and verified snapshot-owned file/finding actions.
- [x] Integrate into ProblemsPanel without loading Live CLI text; retain legacy NativeCliView and existing location/hover consumers. Add application selection, reload and state/action gating using the existing AnalysisService lifecycle.
- [x] Test interactions, stale callbacks, safe navigation, localization, light/dark native themes, compact/narrow/expanded layouts and 150% scale; render and inspect PNGs.
- [x] Run the full suite and buildPlugin for PhpStorm 2026.2.3; review changes and document results.

Canonical owners: CoreDiagnosisPresentation for display-only mapping; LiveDiagnosisView for cards/disclosures; ProblemsPanel for view/layout/actions; SillbeamUi for native tokens; SillbeamBundle for UI language; AnalysisService/settings for selected application and Core language; Snapshot/Locations for navigation ownership and path verification.

Design evolution requested by user: Live v1 replaces the opaque text-first document with solution-first cards. Core 0.3.x retains the existing document contract. Default compact height remains 180–300px; cards use full-width vertical scrolling, optional Locations sidebar only when native metrics permit. No new fixed palette, webview or domain advice.

Validation: 106 tests, zero failures/errors/skips; full test/buildPlugin successful against PhpStorm 2026.2.3. Native PNGs inspected; read-only code review found no actionable correctness issues. No commit or push.
