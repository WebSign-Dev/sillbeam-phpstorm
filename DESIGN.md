# Sillbeam Problems UI contract

Native JetBrains tool window for developers; English UI follows existing plugin and Core CLI. Authoritative content is Core v0.2.0. No marketing or custom visual identity.

- Use JetBrains/Swing theme colors and fonts; no fixed dark/light palette.
- Compact, wrapping summary; vertical list/detail split accommodates narrow windows.
- Original Core CLI document remains plain selectable text, monospace, soft wrap, searchable. Never parse it into fabricated diagnosis objects or inject recommendations.
- JSON view represents individual findings/locations, not diagnosis groups. Preserve selection for identical finding on presentation refresh. Detailed original message and complete context stay accessible.
- Only valid reported file+line supports line navigation. No guessed location for general findings.
- Live analysis remains unchanged. CLI presentation is a snapshot-bound, explicitly requested second execution. Loading/error/stale/unavailable states are visible; stale text is removed immediately on edit.
- Native summary owns only reliable JSON counts/completeness and measured duration. Diagnosis count, ordering and numbers are Core's original header/content. No inferred count.
- Buttons and search have labels, keyboard focus, Enter navigation, no hover/click subprocesses. Search changes caret only. No horizontal scrolling for long text.
