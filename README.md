<a id="readme-top"></a>

<p align="center">
  <a href="https://sillbeam.dev/"><img src="docs/assets/sillbeam.png" width="128" height="128" alt="Sillbeam logo"></a>
</p>

<div align="center">

# Sillbeam for PhpStorm

[![Marketplace][marketplace-shield]][marketplace-url]
[![CI][ci-shield]][ci-url]
[![PhpStorm][phpstorm-shield]](#requirements)
[![PHP][php-shield]](#requirements)

**Understand your Symfony architecture without leaving the editor.**

[**JetBrains Marketplace**][marketplace-url] · [Deutsch](README.de.md) · [Documentation](docs/README.md) · [Sillbeam](https://sillbeam.dev/) · [Report an issue][issues-url]

</div>

Sillbeam brings local architecture checks, actionable Core explanations and source navigation into PhpStorm. It uses the **Sillbeam Core already installed in your application** and keeps your source code on your machine.

## PhpStorm demo

In this Symfony example, **Billing** uses order data from **Orders** without declaring the dependency. The clip shows how to follow the suggested fix to `BillingModule.php`, declare the dependency and run the check again to confirm there are no findings.

![PhpStorm shows the missing Billing-to-Orders dependency, opens BillingModule.php, then reports zero findings after the fix.](docs/media/sillbeam-phpstorm-demo.gif)

[Try the example with the Sillbeam Core Playground quick start](https://github.com/WebSign-Dev/sillbeam-core-playground#quick-start).

## What you can do

- **Check architecture as you work.** Run checks manually or automatically after saving, with debounce and cancellation.
- **Start with a solution.** Read Core's resolution steps and cautions, then expand the problem and findings for context. Core 0.3.x retains its original CLI explanation view.
- **Jump to the source.** Review findings in the editor and Reported Locations, with verified file navigation and Core context in hover.
- **Explore your modules.** Run Doctor, open Core-generated SVG graphs and inspect a module's original Core output.
- **Work across applications.** Discover nested Symfony projects and additional JetBrains content roots, then select the active application.
- **Use English or German.** UI localization follows the IDE; Core Live diagnosis language can be selected independently.

Core supplies the architecture rules and explanations. The plugin presents them with native JetBrains controls, without generating its own repair advice or applying automatic fixes.

## Install

### JetBrains Marketplace

Version **0.1.1** is available on the [JetBrains Marketplace][marketplace-url]. In PhpStorm, open **Settings → Plugins → Marketplace**, search for **Sillbeam**, and choose **Install**.

### From the GitHub release ZIP

1. Download `sillbeam-phpstorm-0.1.1.zip` from the [GitHub release v0.1.1](https://github.com/WebSign-Dev/sillbeam-phpstorm/releases/tag/v0.1.1). The release also provides the SHA-256 checksum.
2. Open **Settings → Plugins → ⚙ → Install Plugin from Disk…** and select the downloaded ZIP.
3. Restart PhpStorm if prompted.

Version **0.1.2** is in preparation. To build and test that candidate locally, follow the [development guide](docs/development.md). Changes since 0.1.1 are listed in the [changelog](CHANGELOG.md).

### Requirements

- **PhpStorm 2026.2.3** is the compile and test baseline; the minimum IDE build is **262**, with no fixed upper bound. Newer builds require separate verification.
- **PHP 8.4+** and a Symfony application with [Sillbeam Core](https://github.com/WebSign-Dev/sillbeam-core) installed through Composer.
- A trusted local JetBrains project. PHP and the application must be accessible on the local filesystem; remote and Docker PHP interpreters are not supported.

Core v0.3.x uses architecture JSON and original CLI explanations. The Core v0.4.x line uses structured **Core Data Live v1** diagnoses. Test baselines are the stable releases Core v0.3.0 and v0.4.0; see [Core compatibility and exact contracts](docs/reference/core-integration.md).

## Get started

1. Open and trust your Symfony project with Core installed.
2. Select a local PHP interpreter in PhpStorm, or set an absolute executable in **Settings → Sillbeam**.
3. Open **View → Tool Windows → Sillbeam**. Choose **Select application…** in the tool window if several are found. To switch later, use the application selector or **More → Select application…**.
4. Choose **Run check**. Read Core explanations and open a verified finding to navigate to its source.
5. Save your changes to trigger another check with the default settings.

The tool window opens in the left sidebar by default and respects previously saved positions. Core reads **saved files only**. Editing invalidates previous editor diagnostics; a manual check never saves documents. [Full user guide and troubleshooting](docs/user-guide.md).

## Settings

The settings below describe the 0.1.2 candidate. Configure the project under **Settings → Sillbeam**. Settings persist in `.idea/sillbeam.xml`.

| Setting | Default | Meaning |
| --- | --- | --- |
| Core output language | Automatic | Follow the IDE language, or request German or English for Core Live diagnoses. |
| Active application | Automatic for one candidate | Select which discovered Symfony application to analyze. |
| Application search root | Empty | Optional root inside the project's content roots; relative paths resolve against those roots. |
| Automatic checks | On | Enable initial and event-driven checks. Manual checks remain available. |
| Check after save | On | Check relevant saved documents when automatic checks are enabled. |
| Live mode | Off | Check after a typing pause; Core still reads saved files. |
| Save after typing pause | Off | In live mode, save edited PHP files in the active trusted application. If a PHP file cannot be saved, the automatic check waits for you to save and retry. |
| Debounce | 800 ms | Coalesce changes; configurable from 100 to 10,000 ms. |
| Process timeout | 60 s | Timeout per Core process; configurable from 1 to 600 s. |
| PHP executable | Empty | Use PhpStorm's local interpreter or specify the absolute path to a local executable file. |

UI labels follow the IDE language. The Core language setting does not translate legacy CLI output. Disable automatic checks for a fully manual workflow; disabling check-after-save alone does not disable external file events. [Event and language behavior](docs/user-guide.md).

## Privacy and limitations

The plugin sends no telemetry, makes no network requests and uploads no source code. It executes your application's local Symfony console and installed dependencies, which must be trusted. It does not install Core or run a background server. Saving after a typing pause requires explicit opt-in. [Security and data handling](SECURITY.md).

- Unsaved buffers are not analyzed. Findings without verified files and lines remain in Reported Locations.
- Untrusted projects cannot run Core. Remote PHP interpreters are rejected.
- Discovery is bounded at depth 8 and 5,000 directories. Use the application search root for deeper applications.
- The GitHub v0.1.1 ZIP passed installed-package tests on Linux, Windows and macOS. Physical HiDPI testing remains open. See the [verification history](docs/verification.md).

## Documentation and support

| For users | For contributors |
| --- | --- |
| [User guide and troubleshooting](docs/user-guide.md) | [Development, tests and packaging](docs/development.md) |
| [Core documentation](https://docs.sillbeam.dev/) | [Plugin architecture](docs/architecture.md) |
| [Changelog](CHANGELOG.md) | [Core integration and schemas](docs/reference/core-integration.md) |
| [Report an issue][issues-url] | [Contributing](CONTRIBUTING.md) · [CI](docs/ci.md) · [Verification](docs/verification.md) |

---

## License

WebSign distributes Sillbeam for PhpStorm under the [MIT License](LICENSE). See the [third-party notices](THIRD_PARTY_NOTICES.md) for the bundled Core schemas.

<div align="center">

[Documentation](docs/README.md) · [Changelog](CHANGELOG.md) · [Report an issue][issues-url] · [Back to top](#readme-top)

</div>

[marketplace-url]: https://plugins.jetbrains.com/plugin/36639-sillbeam
[issues-url]: https://github.com/WebSign-Dev/sillbeam-phpstorm/issues
[ci-url]: https://github.com/WebSign-Dev/sillbeam-phpstorm/actions/workflows/release-check.yml

<!-- Badges: no published version or install count is claimed before publication. -->
[marketplace-shield]: https://img.shields.io/badge/Marketplace-JetBrains-ff4b0b
[ci-shield]: https://github.com/WebSign-Dev/sillbeam-phpstorm/actions/workflows/release-check.yml/badge.svg?branch=main
[phpstorm-shield]: https://img.shields.io/badge/PhpStorm-2026.2%2B-7651cb
[php-shield]: https://img.shields.io/badge/PHP-%E2%89%A5%208.4-777bb4?logo=php&logoColor=white
