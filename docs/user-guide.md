# User guide

[Overview](../README.md) · [Deutsch](../README.de.md) · [Documentation](README.md)

## Installation and first check

The [Marketplace link is pending](../README.md#jetbrains-marketplace). For a local build, follow [development and packaging](development.md), then install the ZIP through **Settings → Plugins → ⚙ → Install Plugin from Disk…** and restart when prompted.

Open a trusted Symfony application with PHP 8.4+ and a Composer installation of Sillbeam Core 0.3.0 or later. A declaration in `composer.json` alone is not enough: Core's installed package metadata and files must exist. The plugin never installs or updates Core.

Configure PhpStorm's **local** PHP interpreter, or enter an absolute executable under **Settings → Sillbeam**. Remote and Docker interpreters cannot be executed. Open **View → Tool Windows → Sillbeam** and select **Run check**, or use **Tools → Run Sillbeam Architecture Check**.

## Applications and trust

Sillbeam searches the project base directory and local JetBrains content roots, including nested Symfony applications. One application is selected automatically. For multiple candidates use **Select application…** in the tool window. The same action is available in the **More** menu when the selector is hidden. **Reload** refreshes discovery. An application search root can target a deeper application, but must remain inside a project content root. Discovery stops at depth 8 or 5,000 directories and skips directory symlinks, generated folders and vendor trees.

Switching applications cancels pending operations, invalidates diagnostics and closes old auxiliary views. Each operation captures its application root and source state. The project must be trusted before any PHP or Core execution; revoking trust cancels current work. Sillbeam never grants trust itself.

## Reading the result

The tool window opens in the **left sidebar** for projects without a saved position. Saved positions are respected. In left/right sidebars, status, metrics, actions, diagnoses and **Reported Locations** stack vertically, including at 250 px width. Drag the native splitter to choose how much space locations receive; that choice persists while resizing and updating content. Locations collapse independently. Moving the tool window to the top or bottom retains the compact horizontal layout.

- **Core Live v1:** native cards show Core's title, modules, resolution steps, cautions and affected files. Expand problem context, original findings or technical details as needed. Missing resolutions and partial exports are explicit.
- **Core 0.3.x:** the original CLI explanation is shown in a native wrapped text viewer. Search, previous/next section and **Original Core Output** operate on the cached text. Core provides grouping and wording; the plugin does not reconstruct diagnoses from rule codes.
- **Reported Locations:** all original findings remain available, including ones without navigable metadata. Select an item to inspect it; use Enter, double-click or Open to navigate when Core supplies a verified file and line.
- **Editor and Problems:** current saved snapshots supply editor annotations and hover context. Native **Problems → File** exposes the current file's annotations alongside PHP inspections; Sillbeam does not publish a second project-wide Problems source. **Show Core solution** opens the associated Live diagnosis when available.

Findings outside the active application or without verified paths/lines remain visible without an invented editor position. Unsaved changes invalidate editor evidence. A Core result can be incomplete while still containing useful findings; inspect its warnings and execution details.

## Automatic checks and saving

Defaults are automatic checks **on**, check after save **on**, live mode **off**, and save after typing pause **off**, with 800 ms debounce and a 60 s process timeout. See the [complete settings table](../README.md#settings).

Core analyzes the **whole saved application**, not an unsaved editor buffer. With automatic checks enabled, relevant source and configuration events trigger work. PHP, YAML/YML, XML, JSON, lock files, console files and root `.env` variants participate in invalidation. Generated/vendor trees are excluded.

Live mode requests a check after a typing pause. With the save opt-in enabled, Sillbeam saves edited PHP files in the active trusted application, then checks the files on disk. Edited YAML, root `.env` variants such as `.env.local.php` and files belonging to a separate nested application stay unsaved until you or the IDE save them. If a PHP file cannot be saved, save it manually before retrying the check. A manual check reads the current disk state and leaves all buffers untouched. Turning off check-after-save does not disable external VFS events; turn off **Automatic checks** for a fully manual workflow.

One serialized worker coordinates analysis and legacy explanation loading per project. New changes revoke old results and cancel obsolete processes. Search, selection, folding and hovering do not run additional analyses. Legacy explanation text is loaded once per current visible snapshot; hidden tool windows do not request it.

## Language

The plugin UI follows the IDE language and includes English and German bundles. **Core output language** selects Automatic, German or English for Core Live diagnoses independently. Automatic follows the IDE locale; unsupported locales fall back to Core's advertised default. The plugin never translates Core text. Core 0.3.x CLI output retains its own original language.

## Doctor, Graph and module inspection

Use **Doctor** to check the application installation. Its status and cancellation are independent of Graph and module inspection. Open **Graph** directly to generate a graph when absent or open the current one. The native read-only graph editor supports scrolling and zoom; module focus and additional operations are available in the secondary actions menu.

Module inspection uses the selected snapshot's full descriptor class and shows original Core output, with an optional verbose view. Graph layout, diagnoses and all repair advice come from Core. These actions share local interpreter, trust, timeout and cancellation checks. Starting another architecture check or changing sources invalidates auxiliary evidence. The native status-bar widget shows architecture status and runs a check on click.

## Troubleshooting

| Symptom | Check |
| --- | --- |
| Core not installed / no application | Run Composer in the application yourself, check `vendor/composer/installed.json`, confirm `bin/console` resolves inside the application, then Reload. Custom `vendor-dir` and Composer path installations are supported. |
| Several applications or a deeply nested project | Select the active application, or set an application search root inside a content root and Reload. |
| PHP unavailable or unsupported | Select a local PHP 8.4+ interpreter. Enter the absolute path to a regular local executable file without shell arguments. Sillbeam validates the file before starting PHP. |
| Run disabled | Trust the project and select an available application. |
| Symfony fails before JSON output | Use the official Core console adapter described below; the plugin never edits `bin/console`. |
| Invalid JSON, unsupported schema, timeout or inconsistent exit code | Read the visible execution error, check the installed Core version and process timeout, and compare the command in the application's directory. Live API failures do not silently fall back to legacy output. |
| Old result disappears while editing | This prevents stale annotations. Save and run again; external changes during analysis can also discard a snapshot. |
| Core finding appears only in Locations | Check whether Core supplied an eligible existing file and line within the active application and whether the document still matches the snapshot. |
| Tool window remains at the bottom | A saved IDE position takes priority; use PhpStorm's tool-window menu to move it to the left. |

### Symfony bootstrap failures

When Symfony cannot boot before the JSON command executes, adapt your application's existing Console Application import to the official adapter:

```php
use Sillbeam\Core\Console\Application;
```

Keep the application's Kernel and bootstrap. Make this change manually after consulting the [Core documentation](https://docs.sillbeam.dev/); Sillbeam for PhpStorm never changes application bootstrap code.

## Support and verification limits

See [verification status](verification.md) for the resolved local Graph internal-API check, Linux evidence and outstanding Windows/macOS/manual-installation confirmation. See [security and data handling](../SECURITY.md) for execution boundaries.

For reproducible functional problems, [open an issue](https://github.com/WebSign-Dev/sillbeam-phpstorm/issues) with IDE/plugin/Core/PHP versions, settings, reproduction steps and redacted relevant output. Do not include application secrets or complete proprietary reports.
