# Sillbeam UI contract

Native JetBrains tool window for developers. Core v0.2.0 is the sole authority for diagnosis content. English UI follows Core's original headings.

- Primary surface is the actual Core diagnosis document, automatically requested once per snapshot while the tool window is visible. Never show the technical JSON list as the default main view.
- No diagnosis/group reconstruction from text, rules, module pairs or filenames. Published tags checked 2026-10-29 end at v0.2.0; no structured group contract is available.
- Use a native IDE editor viewer with theme colors/fonts, soft wrap, local search and existing-section navigation. Preserve every original output character in its document.
- Visual typography recognizes only Core's exact fixed section labels. Only TECHNICAL DETAILS and ORIGINAL FINDINGS fold by default; WHAT IS WRONG, IMPORTANT CONTEXT and POSSIBLE NEXT STEPS remain visible. Unknown formatting is plain text.
- Original Core Output expands the same document without rerunning Core. No process on search, fold toggles, reference toggle, location selection or hover.
- Reported locations are secondary, relative in labels and individually navigable using real file/line metadata. Wide windows show them beside Core text by default; narrow windows keep them collapsed and use vertical expansion. This list has no invented diagnosis-to-finding assignment.
- Selected JSON context and raw technical evidence remain available behind an initially unchecked Technical details control.
- Native summary counts findings, fatals, modules/projects directly from JSON; timing comes from the snapshot. Diagnosis count/order remain in Core's original header. Do not infer missing counts.
- Prepare document and layout off EDT; batch decorations, search and large folding work. Reject stale background presentation and release native editor resources with content disposal.
- Keep existing project coordinator, cancellation, save modes and editor highlighting. Hover retains the correct original finding until an official Core group/finding mapping exists; no invented grouped advice.

Branding: supplied original Sillbeam mark; visible tool-window name Sillbeam, internal ID Sillbeam Problems unchanged. Native 40px plugin logo, 13/16/20px tool-window variants and 16px action icon include light/dark assets. No modification of IDE help/diagnostic icons.
