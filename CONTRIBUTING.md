# Contributing

Read the [development guide](docs/development.md), [architecture](docs/architecture.md), [Core contract](docs/reference/core-integration.md) and [native UI contract](DESIGN.md) before changing plugin behavior.

- Keep Core authoritative for rules, diagnosis grouping, text and repair advice. Preserve original evidence and verified source navigation.
- Reuse the application/trust/snapshot/process lifecycle. UI-only interactions must not create additional analyses or save unrelated documents.
- Keep UI text in the English/German resource bundles and use native IDE theme, font and scaling APIs.
- Keep changes focused. Retain the Gradle wrapper, pinned Composer fixtures, tests, schemas and required icon variants. Generated output belongs in ignored build directories.
- Run the existing checks appropriate to the change, review `git diff --check`, and state which platforms/manual cases remain unverified. For product behavior changes, add a meaningful regression test.

The [CI policy](docs/ci.md) distinguishes dev and main checks. Passing tests alone is not release approval: consult [known verification blockers](docs/verification.md). The repository currently has no project `LICENSE` file; the Core schema license in [third-party notices](THIRD_PARTY_NOTICES.md) is not a license grant for the entire plugin.

For bug reports, include reproducible steps, IDE/plugin/Core/PHP versions and redacted relevant output. Do not publish credentials or private application data. See [security and data handling](SECURITY.md).
