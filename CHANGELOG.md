# Changelog

## 0.1.3 — release candidate

- Link directly to the [Sillbeam for PhpStorm website](https://www.sillbeam.dev/en/phpstorm/) from the plugin metadata and use the canonical WWW host in the documentation.

## 0.1.2 — release candidate

### Fixes

- Limit opt-in autosave to edited PHP files in the active, trusted application. YAML, root environment files such as `.env.local.php`, and files in separately installed nested applications stay unsaved. If an eligible PHP file cannot be saved, the automatic check waits for you to save it and retry.
- Make application selection available from the tool window and its **More** menu. Switching applications or revoking trust cancels pending work and prevents stale results from being published.
- Validate the resolved local PHP executable before starting a Core process and report invalid, unavailable or remote interpreters in the IDE.
- Show when a Live report has partial evidence, even if Core returned an architecture verdict. Keep available findings visible, including findings without a diagnosis, and reject contradictory verdicts, counts and diagnostic links. Doctor validates its summary and exit codes against every reported check.

### Compatibility and packaging

- Migrate deprecated JetBrains APIs used for virtual editor navigation, project-model reads, localization and IDE UI integration. The minimum PhpStorm build remains 262. The stable Core 0.3.0 and 0.4.0 fixtures cover the legacy and Live integrations.
- Use the canonical [Sillbeam website](https://sillbeam.dev/en/phpstorm/) and document Marketplace and ZIP installation.
- Update the verified Gradle wrapper to 9.9.4. CI checks the same ZIP in the Verifier and installation jobs and provides the AT-SPI accessibility bus to Linux test hosts.

## 0.1.1 — Marketplace candidate

- Package the existing public graph-rendering fix under a new version for Marketplace review.
- Preserve the Marketplace description on upload and include the plugin website and update notes.
- Include the WebSign MIT license and the separate Sillbeam Core schema notice in the plugin JAR.

## 0.1.0 — initial development version

This describes the implemented plugin, not a published Marketplace release.

- Local Symfony architecture checks through installed Core 0.3.x or Core Data Live v1, with automatic/manual checks, cancellation and saved-snapshot validation.
- Native solution-first Live diagnoses, original legacy CLI explanations, verified source navigation, PHP annotations and Core hover context.
- Nested/multiple application discovery, local PHP interpreter selection, project trust and independent English/German Core language selection.
- Adaptive left sidebar with collapsible Reported Locations, Doctor, Core SVG graphs, module inspection and a status-bar widget.
- Locked real Core fixtures, platform/regression tests and dev/main CI with a shared ZIP candidate, package checks and isolated installation tests.

Other changes following the initial submission:

- Correct native CI test fixtures for canonical temporary paths, cached project VFS roots, Windows PHP argument forwarding and exact CLI newlines; yield the IDE write-intent lock during asynchronous UI waits.
- Replace the internal Graph SVG renderer with the public uncached IconLoader API; the strict local Plugin Verifier check now passes.

- Refresh GitHub release download redirects and retry expired JWT responses when installing the pinned Actionlint binary, while retaining checksum verification.
- Align the English and German READMEs with Sillbeam for VS Code, using the original logo and a JetBrains Marketplace placeholder.
- Consolidate user/developer documentation and retain current compatibility, security and verification limits.
- Remove superseded implementation plans, incremental audits and generated timing output from the repository.

See [verification status](docs/verification.md).
