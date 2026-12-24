# Development, tests and packaging

[Documentation](README.md) · [CI policy](ci.md) · [Verification status](verification.md)

## Toolchain

The build pins **Kotlin 2.3.20**, **IntelliJ Platform Gradle Plugin 2.19.0**, **Gradle Wrapper 9.9.4** and **PhpStorm 2026.2.3 / PS-262.10968.76**. Use **JDK 25** in `JAVA_HOME`; the plugin depends on `com.jetbrains.php`. The minimum IDE build is `262`, with no fixed upper bound. Plugin Verifier **1.411** checks the packaged artifact separately.

The wrapper verifies the distribution ZIP against the hash in `gradle/wrapper/gradle-wrapper.properties`. The setup action verifies the committed wrapper JAR. When updating Gradle, verify both files against the [official Gradle checksums](https://gradle.org/release-checksums/) and update the two pins together.

The plugin and the separate installed-test project compile without IntelliJ bytecode instrumentation. The build checks for GUI Designer forms and Java `@NotNull` bytecode contracts, which would require instrumentation. Use `-PinstrumentPluginCode=true` to run a comparison or when developing an instrumented source set.

Tests additionally require local **PHP 8.4+**, **Composer**, **Python 3** and **Node.js**. CI pins its exact versions in the [setup action](../.github/actions/setup/action.yml). Run commands from the repository root. No developer-specific JDK, IDE or Gradle-cache path is required.

## Install isolated Core fixtures

```sh
python3 scripts/ci/fixtures.py
python3 integration/verify.py --app build/ci-fixtures/legacy --output build/core-roundtrip
```

The fixture installer pins stable Core v0.3.0 and v0.4.0 and recreates **only** `build/ci-fixtures/{legacy,live}` from `ci/fixture-template` and the lockfiles under `ci/fixtures`. It validates Composer metadata, platform requirements and exact installed Core versions/commits. This needs dependency access or an existing Composer cache. It never changes the developer's `integration/app` working copy. Keep development Core installs in a separate local fixture so the stable locks remain reproducible. The fixture locks use patched HttpKernel 7.4 because patched HttpKernel 8.x rejects FrameworkBundle 7.4. The Live fixture also resolves DependencyInjection 8.1.11 because 8.1.13 and newer in the 8.x line reject the patched HttpKernel 7.4 baseline.

The CLI roundtrip exercises 11 real legacy scenarios: valid architecture, undeclared/private/inactive/unknown references, related and independent diagnoses, a correction, a cycle, a parse failure and a configuration failure. With `--output`, JSON, original CLI text and timings go under `build/core-roundtrip`; the temporary application edits are restored afterward.

## Test and build

```sh
node --test scripts/ci/test/*.test.mjs
python3 -m unittest discover -s scripts/ci/test -p 'test_*.py'
./gradlew compileKotlin compileTestKotlin verifyPluginProjectConfiguration test \
  -PintegrationRoot="$PWD/build/ci-fixtures/legacy" \
  -PliveIntegrationRoot="$PWD/build/ci-fixtures/live"
./gradlew buildPlugin
```

On Linux without a display, prefix IDE tests with `xvfb-run -a dbus-run-session --`. The [release workflow](../.github/workflows/release-check.yml) installs Ubuntu's `at-spi2-core` and `dbus-daemon` for the Linux IDE test hosts so their private D-Bus session can activate `org.a11y.Bus`. On Windows use `gradlew.bat` and run `scripts/ci/windows-launcher.ps1` before the complete test suite. Tests require symlink support. The [CI setup](../.github/actions/setup/action.yml) prepares the test fixtures and toolchain.

JUnit XML and HTML reports live in `build/test-results/test` and `build/reports/tests/test`. Native layout screenshots are written to `build/screenshots`. The full suite includes platform tests, local subprocesses, both locked Core integrations, editor highlighting, trust/cancellation, locale, schema and native layout checks. Missing, failing or skipped tests fail the CI report gate.

The ZIP is `build/distributions/sillbeam-phpstorm-0.1.1.zip`. Validate its contents and record its SHA-256:

```sh
python3 scripts/ci/package.py record build/distributions/sillbeam-phpstorm-0.1.1.zip
./gradlew verifyPlugin verifyPluginStructure \
  -PcandidateZip="$PWD/build/distributions/sillbeam-phpstorm-0.1.1.zip"
./gradlew -p ci/installed test \
  -PcandidateZip="$PWD/build/distributions/sillbeam-phpstorm-0.1.1.zip" \
  -PintegrationRoot="$PWD/build/ci-fixtures/legacy" \
  -PliveIntegrationRoot="$PWD/build/ci-fixtures/live"
```

`ci/installed` is a separate host with no plugin sources. It installs the candidate ZIP and checks class origins, exact JAR bytes and real services against both Core baselines. All consumers verify the same ZIP; do not rebuild between verification and distribution. The strict Plugin Verifier passes locally against the compile baseline after replacing the internal SVG renderer. [Native CI confirmation remains pending](verification.md); successful local checks alone do not mean release approval.

## Local IDE and interactive development

```sh
./gradlew test buildPlugin -PlocalIde=/absolute/path/to/phpstorm \
  -PintegrationRoot="$PWD/build/ci-fixtures/legacy" \
  -PliveIntegrationRoot="$PWD/build/ci-fixtures/live"
./gradlew runIde -PlocalIde=/absolute/path/to/phpstorm
```

The optional `localIde` must match the compile baseline. Without it, Gradle resolves the pinned PhpStorm distribution. `runIde` opens a separate IDE sandbox.

For an editable legacy example, install dependencies with `composer install --working-dir=integration/app`, then open `integration/app` in the sandbox. Without `-PintegrationRoot`, tests use this application as their legacy default; the live tests still need `build/ci-fixtures/live`.

Change `integration/app/src/Module/A/Consumer.php` to:

```php
<?php
namespace App\Module\A;
final class Consumer {
    public function make(): \App\Module\B\Target { return new \App\Module\B\Target(); }
}
```

After saving and checking, expect `code.undeclared_dependency` at line 4. Declare `dependencies: [\App\Module\B\BModule::class]` on the existing `SillbeamModule` attribute in `AModule.php`; the next check removes the finding. An unused `use` statement alone is not an architecture violation.

## Regenerating committed fixtures

Only when deliberately updating the recorded legacy fixtures, start from the unmodified `integration/app` template and run:

```sh
composer install --working-dir=integration/app --no-interaction --prefer-dist
python3 integration/verify.py
```

Without `--output`, the script rewrites `src/test/resources/reports`, `src/test/resources/cli` and the ignored `integration/measurements.json`. Only the application-root prefix is normalized to `__PROJECT__`; Core messages, findings and ordering remain original. Review every fixture diff. Do not use this mode for routine verification.

## Repository layout

| Path | Purpose |
| --- | --- |
| `src/main/kotlin/dev/websign/sillbeam` | Plugin services, validated Core transport, editor and native views |
| `src/main/resources` | Plugin descriptor, original light/dark icons, localization and official Core schemas |
| `src/test` | Kotlin/JUnit and platform tests with recorded Core reports/text |
| `ci/fixture-template`, `ci/fixtures` | Minimal Symfony app and independently locked Core baselines |
| `ci/installed` | Source-independent candidate installation tests |
| `integration/app`, `integration/verify.py` | Editable legacy example and real CLI fixture generator |
| `scripts` | CI policy, fixtures, workflow lint and package/report gates |
| `docs`, `DESIGN.md` | User/contributor guides, contracts and current verification limits |
| `build`, `.gradle*`, `.intellijPlatform`, `.kotlin` | Ignored generated output and local caches |

Keep the Gradle wrapper JAR, both launcher scripts, Composer locks, runtime icon variants and recorded test fixtures in Git. They are required build/test/runtime inputs. Do not commit generated ZIPs, timings, vendor directories, local IDE state or environment secrets.
