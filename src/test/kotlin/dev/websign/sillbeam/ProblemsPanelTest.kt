package dev.websign.sillbeam

import com.intellij.testFramework.fixtures.BasePlatformTestCase
import java.nio.file.Path

class ProblemsPanelTest : BasePlatformTestCase() {
    companion object { private val DESCRIPTOR = object : com.intellij.testFramework.LightProjectDescriptor() {} }
    override fun getProjectDescriptor() = DESCRIPTOR
    fun testOriginalTextSelectionNavigationSearchAndStaleRemoval() {
        val root = Path.of(project.basePath!!)
        val json = javaClass.getResource("/reports/violations.json")!!.readText().replace("__PROJECT__", root.toString())
        val report = ReportParser.parse(json, 1)
        val finding = report.findings.single()
        var loads = 0
        val opened = mutableListOf<Finding>()
        val panel = ProblemsPanel(root, {}, {}, { loads++ }, opened::add)
        val snapshot = Snapshot(report, emptyMap(), 23)
        panel.update("", snapshot, OriginalView())
        assertTrue(panel.summary.text.contains("23 ms"))
        assertEquals(1, panel.findingsModel.size())
        assertTrue(panel.findingDetail.text.contains(finding.message))
        assertTrue(panel.openButton.isEnabled)
        panel.openButton.doClick()
        assertEquals(listOf(finding), opened)
        assertEquals(0, loads)
        panel.loadButton.doClick()
        assertEquals(1, loads)
        val original = "  01 original Core section\nWHAT IS WRONG\nExact original content <literal>\n"
        panel.update("", snapshot, OriginalView(snapshot, OriginalPhase.READY, original, 8))
        assertEquals(original, panel.originalText.text)
        assertTrue(panel.originalText.lineWrap)
        assertFalse(panel.loadButton.isEnabled)
        panel.search.text = "WHAT IS WRONG"
        panel.search.postActionEvent()
        assertEquals("WHAT IS WRONG", panel.originalText.selectedText)
        assertEquals(1, loads)
        panel.update("Changes pending", null, OriginalView(snapshot, OriginalPhase.READY, original))
        assertEquals("", panel.originalText.text)
        assertEquals(0, panel.findingsModel.size())
        assertFalse(panel.openButton.isEnabled)
        assertFalse(panel.loadButton.isEnabled)
        val general = Finding("report.execution", "fatal", "Actual error", null, null, null)
        val incomplete = Snapshot(Report(false, false, listOf(general)), emptyMap())
        panel.update("", incomplete, OriginalView())
        assertEquals(1, panel.findingsModel.size())
        assertFalse(panel.openButton.isEnabled)
        panel.openButton.doClick()
        assertEquals(1, opened.size)
        assertTrue(panel.summary.text.contains("1 fatal errors"))
    }
    fun testMultipleLocationsSelectionDoesNotRunCoreOrLoseSelectionOnPresentationRefresh() {
        val root = Path.of(project.basePath!!)
        val first = Finding("source.parse", "fatal", "first original", "src/A.php", 1, null)
        val second = Finding("source.parse", "fatal", "second original", "src/B.php", 2, null)
        var loads = 0
        val opened = mutableListOf<Finding>()
        val panel = ProblemsPanel(root, {}, {}, { loads++ }, opened::add)
        val snapshot = Snapshot(Report(false, false, listOf(first, second)), emptyMap())
        panel.update("", snapshot, OriginalView())
        panel.findingsList.selectedIndex = 1
        panel.openButton.doClick()
        panel.update("", snapshot, OriginalView(snapshot, OriginalPhase.LOADING))
        assertEquals(second, panel.findingsList.selectedValue)
        assertTrue(panel.findingDetail.text.contains("second original"))
        assertEquals(listOf(second), opened)
        assertEquals(0, loads)
    }
    fun testAllRealCoreReferenceDocumentsAreDisplayedVerbatim() {
        val root = Path.of(project.basePath!!)
        val panel = ProblemsPanel(root, {}, {}, {}, {})
        val cases = mapOf("valid" to 0, "violations" to 1, "related" to 1, "multiple" to 1, "corrected" to 0,
            "inactive" to 1, "private" to 1, "unknown" to 1, "cycle" to 1, "unavailable-config" to 2, "incomplete" to 2)
        for ((name, exit) in cases) {
            val report = ReportParser.parse(javaClass.getResource("/reports/$name.json")!!.readText(), exit)
            val snapshot = Snapshot(report, emptyMap())
            val original = javaClass.getResource("/cli/$name.txt")!!.readText()
            panel.update("", snapshot, OriginalView(snapshot, OriginalPhase.READY, original, 1))
            assertEquals(name, original, panel.originalText.text)
            assertEquals(report.findings.size, panel.findingsModel.size())
            assertFalse(panel.loadButton.isEnabled)
        }
        val related = javaClass.getResource("/cli/related.txt")!!.readText()
        assertTrue(related.contains("2 findings · 1 diagnosis"))
        val multiple = javaClass.getResource("/cli/multiple.txt")!!.readText()
        assertTrue(multiple.contains("3 findings · 2 diagnoses"))
        assertTrue(multiple.contains("DIAGNOSIS OVERVIEW"))
        val cycle = javaClass.getResource("/cli/cycle.txt")!!.readText()
        assertTrue(cycle.contains("IMPORTANT CONTEXT"))
        assertTrue(cycle.contains("which dependency your application should remove"))
    }

}
