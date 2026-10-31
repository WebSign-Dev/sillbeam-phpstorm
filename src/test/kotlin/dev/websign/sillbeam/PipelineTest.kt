package dev.websign.sillbeam

import org.junit.Assert.*
import org.junit.Test
import java.nio.file.Files

class PipelineTest {
    private fun report(name: String) = javaClass.getResource("/reports/$name.json")!!.readText()
    @Test fun acceptsRealCoreExitCodes() {
        assertTrue(ReportParser.parse(report("valid"), 0).valid)
        assertEquals("code.undeclared_dependency", ReportParser.parse(report("violations"), 1).findings.first().rule)
        assertFalse(ReportParser.parse(report("incomplete"), 2).complete)
    }
    @Test fun rejectsUnknownSchemaMalformedJsonAndExecutionFailure() {
        for ((json, code) in listOf("{}" to 0, "not json" to 1, report("valid").replace("\"schema_version\": 1", "\"schema_version\": 2") to 0, report("valid") to 7)) {
            assertThrows(IllegalArgumentException::class.java) { ReportParser.parse(json, code) }
        }
    }
    @Test fun pathsNeverGuessAndLinesAreOneBased() {
        val root = Files.createTempDirectory("sillbeam-path")
        val file = Files.writeString(root.resolve("Test.php"), "<?php\nhello\n")
        assertEquals(file.toRealPath(), Locations.resolve(root, "Test.php"))
        assertNull(Locations.resolve(root, "missing.php"))
        assertNull(Locations.resolve(root, "\u0000"))
        assertNull(Locations.resolve(root, "../outside.php"))
        assertEquals(6 to 11, Locations.lineRange("<?php\nhello\n", 2))
        assertNull(Locations.lineRange("x", 0))
        assertNull(Locations.lineRange("x", 2))
    }
    @Test fun detectionRequiresAnActualSupportedInstallation() {
        val root = Files.createTempDirectory("sillbeam-detect")
        assertFalse(CoreDetector.detect(root).installed)
        Files.createDirectories(root.resolve("vendor/composer"))
        Files.writeString(root.resolve("vendor/composer/installed.json"), """{"packages":[{"name":"websign-dev/sillbeam-core","version":"v0.3.0","install-path":"../websign-dev/sillbeam-core"}]}""")
        assertFalse(CoreDetector.detect(root).installed)
        val pkg = root.resolve("vendor/websign-dev/sillbeam-core")
        Files.createDirectories(pkg.resolve("src"))
        Files.writeString(pkg.resolve("composer.json"), """{"name":"websign-dev/sillbeam-core"}""")
        assertTrue(CoreDetector.detect(root).supported)
        val metadata = root.resolve("vendor/composer/installed.json")
        for (version in listOf("0.3.0", "v0.3.1", "0.10.0", "1.0.0", "0.3.0+build.1")) {
            Files.writeString(metadata, """{"packages":[{"name":"websign-dev/sillbeam-core","version":"$version"}]}""")
            assertTrue("Expected support for $version", CoreDetector.detect(root).supported)
        }
        for (version in listOf("0.2.0", "0.2.99", "0.3.0-beta.1", "dev-main", "garbage")) {
            Files.writeString(metadata, """{"packages":[{"name":"websign-dev/sillbeam-core","version":"$version"}]}""")
            val detected = CoreDetector.detect(root)
            assertTrue(detected.installed)
            assertFalse("Expected rejection for $version", detected.supported)
            assertTrue(detected.diagnosis.contains("0.3.0 or higher"))
        }
    }
    @Test fun preservesEveryOriginalFindingIncludingIdenticalEntries() {
        val json = com.google.gson.JsonParser.parseString(report("violations")).asJsonObject
        val findings = json.getAsJsonArray("findings")
        findings.add(findings[0].deepCopy())
        assertEquals(2, ReportParser.parse(json.toString(), 1).findings.size)
    }
    @Test fun generationsDiscardStaleRunsAndCorrectionReplacesFindings() {
        val snapshots = SnapshotStore()
        val first = snapshots.invalidate()
        val second = snapshots.invalidate()
        assertFalse(snapshots.publish(first, ReportParser.parse(report("violations"), 1), emptyMap()))
        assertTrue(snapshots.publish(second, ReportParser.parse(report("violations"), 1), emptyMap()))
        assertTrue(snapshots.current!!.report.findings.isNotEmpty())
        assertTrue(snapshots.publish(snapshots.invalidate(), ReportParser.parse(report("valid"), 0), emptyMap()))
        assertTrue(snapshots.current!!.report.findings.isEmpty())
    }
}
