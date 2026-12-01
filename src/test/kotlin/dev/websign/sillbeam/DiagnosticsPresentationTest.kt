package dev.websign.sillbeam

import org.junit.Assert.*
import org.junit.Test

class DiagnosticsPresentationTest {
    @Test fun rawFindingDescriptionRemainsOriginalAndDoesNotInventGroupedAdvice() {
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
        assertEquals(java.nio.file.Path.of("src/A.php").toString() + ":9", DiagnosticsPresentation.location(root, f))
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

    @Test fun individualFindingExplainsCoreHintBeforeTechnicalEvidence() {
        val finding = ReportParser.parse(javaClass.getResource("/reports/violations.json")!!.readText(), 1).findings.single()
        val detail = DiagnosticsPresentation.detail(finding)
        assertTrue("Core's supplied suggestion must be visible and attributed", detail.contains("Core hint (individual finding)\n${finding.suggestion}"))
        assertTrue(detail.indexOf(finding.suggestion!!) < detail.indexOf("Technical details"))
        assertTrue(detail.indexOf("Module: App\\Module\\A\\AModule") < detail.indexOf("Technical details"))
        assertTrue(detail.indexOf("Target module: App\\Module\\B\\BModule") < detail.indexOf("Technical details"))
    }

    @Test fun missingCoreFieldsNeverBecomeInventedAdviceAndOnlyExactLocationPrefixesAreRemoved() {
        val unknown = Finding("future.rule", "fatal", "<Original> & message", null, null, null)
        val tooltip = DiagnosticsPresentation.tooltip(unknown)
        assertTrue(tooltip.contains("&lt;Original&gt; &amp; message"))
        assertFalse(tooltip.contains("Core hint")); assertFalse(tooltip.contains("Target module"))
        assertFalse(tooltip.contains("null")); assertTrue(tooltip.contains("future.rule"))
        val located = unknown.copy(message = "/project/A.php:2: Exact original message", file = "/project/A.php", line = 2)
        assertEquals("Exact original message", DiagnosticsPresentation.message(located))
        assertEquals("/project/A.php:2: Exact original message", DiagnosticsPresentation.message(located.copy(line = 3)))
        assertTrue(DiagnosticsPresentation.detail(located).contains("/project/A.php:2: Exact original message"))
    }

    @Test fun hoverPutsCoreHintBeforeSecondaryTechnicalContextAndDoesNotDisplayLongClassDump() {
        val finding = Finding("future.rule", "error", "Original Core problem", null, null, "Original Core hint", mapOf(
            "module" to "App\\Portrait\\PortraitModule", "target" to "App\\Statistics\\StatisticsModule", "class" to "App\\Internal\\VeryLongTechnicalClass"))
        val html = DiagnosticsPresentation.tooltip(finding)
        val pane = javax.swing.JEditorPane("text/html", html)
        val displayed = pane.document.getText(0, pane.document.length)
        assertTrue(displayed.contains("Original Core problem"))
        assertTrue(displayed.contains("Original Core hint"))
        assertFalse("Technical class dump does not belong in the default hover", displayed.contains("VeryLongTechnicalClass"))
        assertTrue(displayed.contains("PortraitModule")); assertTrue(displayed.contains("StatisticsModule"))
        assertTrue(displayed.indexOf("Original Core hint") < displayed.indexOf("future.rule"))
        assertTrue(DiagnosticsPresentation.detail(finding).contains("App\\Internal\\VeryLongTechnicalClass"))
    }

    @Test fun hoverUsesOnlyUnambiguousCoreModuleIds() {
        val report = ReportParser.parse(javaClass.getResource("/reports/violations.json")!!.readText(), 1)
        val finding = report.findings.single()
        val module = report.modules.first { it.className == finding.context["module"] }
        val unique = module.copy(id = "Billing")
        assertTrue(DiagnosticsPresentation.tooltip(finding, listOf(unique)).contains(">Billing</span>"))
        val ambiguous = listOf(unique, unique.copy(className = "Other"))
        assertFalse(DiagnosticsPresentation.tooltip(finding, ambiguous).contains(">Billing</span>"))
        assertTrue(DiagnosticsPresentation.tooltip(finding, ambiguous).contains(module.className + "</span>"))
    }

    @Test fun nativeHoverWrapsVeryLongCoreIdentifiersWithoutGrowingBeyondThePopup() {
        val original = "Original Core message " + "VeryLongIdentifier".repeat(35)
        val finding = Finding("future.rule", "error", original, null, null, null)
        val pane = javax.swing.JEditorPane("text/html", DiagnosticsPresentation.tooltip(finding))
        assertTrue("Unbroken Core tokens must fit a monitor-sized popup: ${pane.preferredSize}", pane.preferredSize.width <= 600)
        assertTrue("The exact source remains available in the full finding", DiagnosticsPresentation.detail(finding).contains(original))
    }

    @Test fun liveEditorMessageRemovesOnlyTheMatchingCanonicalLocationPrefix() {
        val root = java.nio.file.Files.createTempDirectory("sillbeam-location-prefix")
        val finding = Finding("core.rule", "error", "${root.resolve("src/Test.php")}:4: Original Core message", "src/Test.php", 4, null)
        assertEquals("Original Core message", DiagnosticsPresentation.message(finding, root))
        assertEquals(finding.message, DiagnosticsPresentation.message(finding, java.nio.file.Path.of("/other")))
        assertEquals(finding.message, DiagnosticsPresentation.message(finding.copy(line = 5), root))
    }

}
