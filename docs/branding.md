# Sillbeam branding — 0.1.0

> Plugin-Versionsangaben wurden auf 0.1.0 vereinheitlicht. Historische Prüfergebnisse, Größen, Hashes und Logauszüge beziehen sich weiterhin auf den damaligen Build, nicht auf das neu erzeugte Paket.

Tool-window display name: **Sillbeam**. It describes valid architecture as well as diagnoses, so the old Problems suffix is removed from the visible name. The internal ID `Sillbeam Problems` and plugin ID remain stable to preserve saved IDE state. A resource-bundle stripe title and the native tool-window title supply the new visible name.

The user's `sillbeam-logo-final.zip` supplies `logo-icon-light.svg` and `logo-icon-dark.svg`. Their three path geometries and brand colors are retained. Only SVG metadata, explicit native dimensions and plugin-logo padding are adapted; no logo is redrawn and no raster-to-vector conversion is performed.

Resources:

- `META-INF/pluginIcon.svg` / `pluginIcon_dark.svg`: 40×40 plugin-manager logo, with additional transparent perimeter padding.
- `icons/sillbeam.svg` / `_dark.svg`: 16×16 Run Sillbeam Architecture Check action icon.
- `icons/toolWindowSillbeam.svg` / `_dark.svg`: 13×13 legacy stripe icon.
- `icons/expui/toolWindowSillbeam.svg` / `_dark.svg`: 16×16 compact New UI icon.
- `icons/expui/toolWindowSillbeam@20x20.svg` / `_dark.svg`: 20×20 New UI icon.
- `SillbeamIconMappings.json`: official IntelliJ icon-mapper registration from the legacy resource to its New UI variants.

This replaces both missing plugin-manager branding and the tool-window fallback/question-mark icon. It does not alter unrelated PhpStorm help or diagnostic icons.

The supplied SVG geometry is relatively large (approximately 115 kB per icon). It is deliberately preserved rather than approximated to meet a suggested size target. SVG assets are compressed inside the plugin archive.

Validation: native IconLoader/SVG rendering for all ten variants and expected sizes, light/dark preview at `build/screenshots/sillbeam-brand-icons.png`, full existing tests and plugin build. Final result: `BUILD SUCCESSFUL`, 33 tests, zero failures/errors/skips. The native ten-icon preview was actually inspected. Command: `./gradlew test buildPlugin -PlocalIde=/snap/phpstorm/709 --console=plain`, with JBR 25 in JAVA_HOME and the existing local Gradle cache. Log: `build/logs/branding-build.log`.

The generated JAR was inspected and contains all ten SVG variants, the tool-window display-label bundle and the New UI mapping. ZIP: `build/distributions/sillbeam-phpstorm-0.1.0.zip`; SHA-256 `2339a9305fe2912aebfefaec19895b0e79737f21405f3ac8239faf50cd135b88`. The plugin manifest version is 0.1.0. No commits or pushes.

Official SDK references: [Plugin Logo](https://plugins.jetbrains.com/docs/intellij/plugin-icon-file.html), [Working with Icons / New UI](https://plugins.jetbrains.com/docs/intellij/icons.html), [Tool Windows](https://plugins.jetbrains.com/docs/intellij/tool-windows.html).
