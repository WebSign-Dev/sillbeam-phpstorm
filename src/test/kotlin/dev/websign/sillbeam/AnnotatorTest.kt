package dev.websign.sillbeam
import org.junit.Assert.*
import org.junit.Test
import java.nio.file.Files
class AnnotatorTest {
    @Test fun realFindingMapsToReportedFileAndLineAndCorrectionRemovesIt() {
        val root = java.nio.file.Path.of(System.getProperty("sillbeam.integration.root"))
        val file = root.resolve("src/Module/A/Consumer.php").toRealPath()
        val text = "<?php\nnamespace App\\Module\\A;\nfinal class Consumer {\n    public function make(): \\App\\Module\\B\\Target { return new \\App\\Module\\B\\Target(); }\n}\n"
        val json = javaClass.getResource("/reports/violations.json")!!.readText().replace("__PROJECT__", root.toString().replace('\\', '/'))
        val snapshot = Snapshot(ReportParser.parse(json, 1), mapOf(file to text))
        val result = SillbeamAnnotator().doAnnotate(EditorInput(file, text, snapshot, root))
        assertEquals(1, result.findings.size)
        val finding = result.findings.single()
        val range = Locations.lineRange(text, finding.line!!)!!
        assertTrue(text.substring(range.first, range.second).contains("new \\App\\Module\\B\\Target()"))
        val corrected = Snapshot(ReportParser.parse(javaClass.getResource("/reports/corrected.json")!!.readText(), 0), mapOf(file to text))
        assertTrue(SillbeamAnnotator().doAnnotate(EditorInput(file, text, corrected, root)).findings.isEmpty())
    }
    @Test fun generalExecutionFindingRemainsInOverviewWithoutInventingEditorLocation() {
        val root = Files.createTempDirectory("sillbeam-annotations")
        val file = Files.writeString(root.resolve("Test.php"), "<?php")
        val report = ReportParser.parse(javaClass.getResource("/reports/unavailable-config.json")!!.readText(), 2)
        assertTrue(report.findings.isNotEmpty())
        assertTrue(report.findings.all { it.file == null })
        val snapshot = Snapshot(report, mapOf(file to "<?php"))
        assertTrue(SillbeamAnnotator().doAnnotate(EditorInput(file, "<?php", snapshot, root)).findings.isEmpty())
    }
    @Test fun symlinkProjectMapsCanonicalCorePathsToEditorAlias() {
        val root = Files.createTempDirectory("sillbeam-real")
        val file = Files.writeString(root.resolve("Test.php"), "<?php\n")
        val parent = Files.createTempDirectory("sillbeam-link")
        val alias = Files.createSymbolicLink(parent.resolve("app"), root)
        val finding = Finding("source.parse", "fatal", "real report location", file.toString(), 1, null)
        val snapshot = Snapshot(Report(false, false, listOf(finding)), mapOf(alias.resolve("Test.php") to "<?php\n"))
        val mapped = SillbeamAnnotator().doAnnotate(EditorInput(alias.resolve("Test.php"), "<?php\n", snapshot, alias))
        assertEquals(1, mapped.findings.size)
    }

}
