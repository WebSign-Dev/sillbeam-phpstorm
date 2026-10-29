package dev.websign.sillbeam

import org.junit.Assert.*
import org.junit.Test

class DiagnosticsPresentationTest {
    @Test fun hoverDoesNotPromoteGenericJsonSuggestionToGroupedAdvice() {
        val json = javaClass.getResource("/reports/violations.json")!!.readText()
        val finding = ReportParser.parse(json, 1).findings.single()
        assertNotNull(finding.suggestion)
        assertEquals("[${finding.rule}] ${finding.message}", finding.description)
    }
    @Test fun retainsFullOriginalContextAndReliableSummaryFields() {
        val json = javaClass.getResource("/reports/violations.json")!!.readText()
        val report = ReportParser.parse(json, 1)
        val finding = report.findings.single()
        assertEquals("App\\Module\\A\\AModule", finding.context["module"])
        assertEquals("App\\Module\\B\\BModule", finding.context["target"])
        assertEquals("4", finding.context["line"])
        assertEquals(finding.suggestion, finding.context["suggestion"])
        val summary = DiagnosticsPresentation.summary("", Snapshot(report, emptyMap(), 123))
        assertTrue(summary.contains("1 findings")); assertTrue(summary.contains("0 fatal errors"))
        assertTrue(summary.contains("2 modules")); assertTrue(summary.contains("0 projects"))
        assertTrue(summary.contains("Analysis complete")); assertTrue(summary.contains("123 ms"))
        assertFalse(summary.contains("1 diagnoses"))
        val fatal = ReportParser.parse(javaClass.getResource("/reports/incomplete.json")!!.readText(), 2)
        assertTrue(DiagnosticsPresentation.summary("", Snapshot(fatal, emptyMap())).contains("Analysis incomplete"))
        assertTrue(DiagnosticsPresentation.summary("", Snapshot(fatal, emptyMap())).contains("1 fatal errors"))
    }
    @Test fun nativeDetailsRetainTechnicalEvidenceAndRelativeLocation() {
        val root = java.nio.file.Path.of("/project")
        val f = Finding("future.rule", "error", "Original exact message", "/project/src/A.php", 9, null,
            linkedMapOf("module" to "A", "target" to "B", "class" to "App\\Target", "future_field" to "preserved"))
        assertEquals("src/A.php:9", DiagnosticsPresentation.location(root, f))
        val text = DiagnosticsPresentation.detail(f)
        for (part in listOf("Original exact message", "future.rule", "/project/src/A.php", "Line: 9", "module: A", "target: B", "future_field: preserved")) assertTrue(text.contains(part))
        assertEquals("General architecture finding", DiagnosticsPresentation.location(root, f.copy(file = null, line = null)))
    }

    @Test fun navigationUsesActualDifferentFilesAndReportedExistingLinesOnly() {
        val root = java.nio.file.Files.createTempDirectory("sillbeam-navigation")
        val a = java.nio.file.Files.writeString(root.resolve("A.php"), "<?php\none\n")
        val b = java.nio.file.Files.writeString(root.resolve("B.php"), "<?php\none\ntwo\n")
        val first = Finding("source.parse", "fatal", "original", "A.php", 2, null)
        val second = first.copy(file = "B.php", line = 3)
        assertEquals(a.toRealPath() to 1, Locations.navigation(root, first))
        assertEquals(b.toRealPath() to 2, Locations.navigation(root, second))
        assertNull(Locations.navigation(root, first.copy(file = null)))
        assertNull(Locations.navigation(root, first.copy(file = "Missing.php")))
        assertNull(Locations.navigation(root, first.copy(line = null)))
        assertNull(Locations.navigation(root, first.copy(line = 99)))
    }

}
