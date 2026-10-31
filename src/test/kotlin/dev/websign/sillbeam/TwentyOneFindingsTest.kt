package dev.websign.sillbeam

import org.junit.Assert.*
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Path

/** Isolated real Core 0.3.0 application; never changes the shared fixture or Core. */
class TwentyOneFindingsTest {
    @Test fun realPortraitStatisticsCaseRetainsAllFindingsAndTheAuthoritativeDocument() {
        val fixture = Path.of(System.getProperty("sillbeam.integration.root"))
        val root = Files.createTempDirectory("sillbeam-portrait-statistics")
        try {
            fun write(relative: String, value: String) {
                val path = root.resolve(relative)
                Files.createDirectories(path.parent)
                Files.writeString(path, value)
            }
            Files.createSymbolicLink(root.resolve("vendor"), fixture.resolve("vendor"))
            write("composer.json", Files.readString(fixture.resolve("composer.json")))
            write("src/Kernel.php", Files.readString(fixture.resolve("src/Kernel.php")))
            write("bin/console", Files.readString(fixture.resolve("bin/console")).replace(
                "require dirname(__DIR__).'/vendor/autoload.php';",
                "\$loader = require dirname(__DIR__).'/vendor/autoload.php'; \$loader->setPsr4('App\\\\', dirname(__DIR__).'/src');"))
            Files.createDirectories(root.resolve("config/packages"))
            write("src/Module/Portrait/PortraitModule.php", "<?php\nnamespace App\\Module\\Portrait;\n#[\\Sillbeam\\Core\\Module\\Attribute\\SillbeamModule]\nfinal class PortraitModule {}\n")
            write("src/Module/Statistics/StatisticsModule.php", "<?php\nnamespace App\\Module\\Statistics;\n#[\\Sillbeam\\Core\\Module\\Attribute\\SillbeamModule]\nfinal class StatisticsModule {}\n")
            write("src/Module/Statistics/Target.php", "<?php\nnamespace App\\Module\\Statistics;\nfinal class Target {}\n")
            val source = "<?php\nnamespace App\\Module\\Portrait;\nfinal class PortraitController {\n" +
                (1..21).joinToString("\n") { "public function make$it(): \\App\\Module\\Statistics\\Target { return new \\App\\Module\\Statistics\\Target(); }" } + "\n}\n"
            write("src/Module/Portrait/PortraitController.php", source)
            val output = LocalProcess.run(listOf("php", "bin/console", "sillbeam:architecture", "--format=json"), root, 30)
            assertEquals(output.stderr + output.stdout, 1, output.exit)
            val report = ReportParser.parse(output.stdout, output.exit)
            assertEquals(21, report.findings.size)
            assertEquals(21, report.findings.map { it.line }.distinct().size)
            report.findings.forEach { assertNotNull(Locations.navigation(root, it)) }
            val original = LocalProcess.run(listOf("php", "bin/console", "sillbeam:architecture", "--all", "--no-ansi", "-v"), root, 30)
            assertEquals(1, original.exit)
            assertTrue(original.stdout.contains("Portrait")); assertTrue(original.stdout.contains("Statistics"))
            assertEquals(original.stdout, CliTextLayout.prepare(original.stdout).text)
            // Core alone supplies any diagnosis count/grouping in this document.
            val outputDir = Path.of(System.getProperty("sillbeam.screenshots")); Files.createDirectories(outputDir)
            Files.writeString(outputDir.resolve("core-0.3.0-portrait-statistics.txt"), original.stdout)
            Files.writeString(outputDir.resolve("core-0.3.0-portrait-statistics.json"), output.stdout)
        } finally {
            Files.walk(root).use { paths -> paths.sorted(Comparator.reverseOrder()).forEach { Files.deleteIfExists(it) } }
        }
    }
}
