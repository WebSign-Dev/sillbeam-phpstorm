# Security and local data handling

Sillbeam for PhpStorm runs the **locally installed Core from your application**. Application bootstrap code, the selected PHP executable and installed Composer dependencies execute with your local user permissions and must be trusted.

The plugin sends no telemetry, makes no network requests and uploads no source code. Gradle, Composer, IDE plugin updates and CI dependency downloads are separate tooling activities and can use the network.

- JetBrains project trust gates PHP verification and each Core command. Revoking trust cancels work; the plugin does not grant trust itself.
- Commands use argument lists without a shell. Remote/Docker PHP interpreters are rejected. An explicit interpreter override must be an absolute local executable.
- Only saved files are analyzed. Automatic saving after a typing pause is off by default and requires separate opt-in for edited PHP documents of the active application. Manual checks do not save documents.
- Local snapshots hash relevant source/configuration files, including `.env` variants. Snapshot text retains PHP evidence, not environment values. Core output can contain private paths, class names and code context; redact reports and logs before sharing.
- Navigation checks application containment, current snapshot and actual file/line evidence. Stale results are revoked when sources, settings, applications or trust change.
- Graph output uses an owned system-cache directory, is bounded and validated against active/external XML content, and is cleaned up without following symlinks. Open graph/inspection views are read-only and invalidated with their application evidence.

See [architecture](docs/architecture.md) for implementation boundaries and [verification status](docs/verification.md) for known limits. Windows/macOS native acceptance remains outstanding, while the Graph renderer now passes the strict verifier gate locally using a public SDK API.

Report ordinary bugs through [GitHub issues](https://github.com/WebSign-Dev/sillbeam-phpstorm/issues). Do not put exploitable security details, secrets or proprietary source in a public issue; use the repository's private vulnerability-reporting option if it is enabled. No dedicated private contact or response-time commitment is currently documented.
