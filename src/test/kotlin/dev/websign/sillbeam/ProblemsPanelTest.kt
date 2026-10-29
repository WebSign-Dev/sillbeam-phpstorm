package dev.websign.sillbeam

import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.openapi.util.Disposer
import com.intellij.util.ui.UIUtil
import java.nio.file.Path

class ProblemsPanelTest : BasePlatformTestCase() {
    companion object { private val DESCRIPTOR = object : com.intellij.testFramework.LightProjectDescriptor() {} }
    override fun getProjectDescriptor() = DESCRIPTOR
    private fun panel(load: () -> Unit = {}, navigate: (Finding) -> Unit = {}): ProblemsPanel =
        ProblemsPanel(project, Path.of(project.basePath!!), {}, {}, load, navigate).also { Disposer.register(testRootDisposable, it) }
    private fun awaitView(panel: ProblemsPanel) {
        val deadline = System.nanoTime() + 10_000_000_000L
        while (!panel.cliView.isReady && System.nanoTime() < deadline) { UIUtil.dispatchAllInvocationEvents(); Thread.sleep(10) }
        assertTrue("Native Core document must finish background preparation", panel.cliView.isReady)
    }
    fun testVisibleCoreViewLoadsOncePerSnapshotAndStaleTextDisappears() {
        var loads = 0
        val panel = panel({ loads++ })
        val report = ReportParser.parse(javaClass.getResource("/reports/violations.json")!!.readText(), 1)
        val snapshot = Snapshot(report, emptyMap(), 23)
        panel.update("", snapshot, OriginalView())
        assertEquals(0, loads)
        panel.setActive(true)
        repeat(4) { panel.update("", snapshot, OriginalView()) }
        assertEquals(1, loads)
        val text = javaClass.getResource("/cli/violations.txt")!!.readText()
        panel.update("", snapshot, OriginalView(snapshot, OriginalPhase.READY, text, 8))
        awaitView(panel)
        assertEquals(text, panel.cliView.editor!!.document.text)
        assertTrue(panel.cliView.editor!!.settings.isUseSoftWraps)
        assertTrue(panel.cliView.editor!!.foldingModel.allFoldRegions.isNotEmpty())
        assertTrue(panel.cliView.editor!!.foldingModel.allFoldRegions.none { it.isExpanded })
        panel.search.text = "WHAT IS WRONG"; panel.search.postActionEvent()
        val searchDeadline = System.nanoTime() + 5_000_000_000L
        while (panel.cliView.editor!!.selectionModel.selectedText != "WHAT IS WRONG" && System.nanoTime() < searchDeadline) {
            UIUtil.dispatchAllInvocationEvents(); Thread.sleep(10)
        }
        assertEquals("WHAT IS WRONG", panel.cliView.editor!!.selectionModel.selectedText)
        panel.referenceToggle.doClick()
        assertTrue(panel.cliView.editor!!.foldingModel.allFoldRegions.all { it.isExpanded })
        assertEquals(text, panel.cliView.editor!!.document.text)
        panel.referenceToggle.doClick()
        assertTrue(panel.cliView.editor!!.foldingModel.allFoldRegions.none { it.isExpanded })
        assertEquals(1, loads)
        panel.update("Changes pending", null, OriginalView(snapshot, OriginalPhase.READY, text))
        assertNull(panel.cliView.editor)
        assertEquals(0, panel.findingsModel.size())
        val next = snapshot.copy(durationMs = 24)
        panel.setActive(false)
        panel.update("", next, OriginalView())
        assertEquals(1, loads)
        panel.setActive(true)
        assertEquals(2, loads)
    }
    fun testLocationsAreSecondaryTechnicalDetailsCollapsedAndNavigationUsesSelection() {
        var loads = 0
        val opened = mutableListOf<Finding>()
        val panel = panel({ loads++ }, opened::add)
        val first = Finding("source.parse", "fatal", "first original", "src/A.php", 1, null)
        val second = first.copy(message = "second original", file = "src/B.php", line = 2)
        val general = first.copy(message = "general original", file = null, line = null)
        val snapshot = Snapshot(Report(false, false, listOf(first, second, general)), emptyMap())
        panel.update("", snapshot, OriginalView())
        assertFalse(panel.locationsToggle.isSelected)
        assertNull(panel.split.secondComponent)
        assertFalse(panel.technicalToggle.isSelected)
        panel.locationsToggle.doClick()
        assertNotNull(panel.split.secondComponent)
        panel.findingsList.selectedIndex = 1
        panel.openButton.doClick()
        assertEquals(listOf(second), opened)
        assertTrue(panel.findingDetail.text.contains("second original"))
        panel.findingsList.selectedIndex = 2
        assertFalse(panel.openButton.isEnabled)
        panel.technicalToggle.doClick()
        assertTrue(panel.technicalToggle.isSelected)
        assertEquals(0, loads)
        panel.setSize(500, 600); panel.dispatchEvent(java.awt.event.ComponentEvent(panel, java.awt.event.ComponentEvent.COMPONENT_RESIZED))
        assertTrue(panel.split.isVertical)
        panel.setSize(1400, 600); panel.dispatchEvent(java.awt.event.ComponentEvent(panel, java.awt.event.ComponentEvent.COMPONENT_RESIZED))
        assertFalse(panel.split.isVertical)
    }
    fun testAllRealCoreReferencesRemainVerbatimAndWarningsNeverFold() {
        val panel = panel()
        val cases = mapOf("valid" to 0, "violations" to 1, "related" to 1, "multiple" to 1, "corrected" to 0,
            "inactive" to 1, "private" to 1, "unknown" to 1, "cycle" to 1, "unavailable-config" to 2, "incomplete" to 2)
        for ((name, exit) in cases) {
            val report = ReportParser.parse(javaClass.getResource("/reports/$name.json")!!.readText(), exit)
            val snapshot = Snapshot(report, emptyMap())
            val text = javaClass.getResource("/cli/$name.txt")!!.readText()
            panel.update("", snapshot, OriginalView(snapshot, OriginalPhase.READY, text, 1))
            awaitView(panel)
            assertEquals(name, text, panel.cliView.editor!!.document.text)
            assertEquals(report.findings.size, panel.findingsModel.size())
            val warnings = panel.cliView.layout!!.sections.filter { it.title.endsWith("IMPORTANT CONTEXT") }
            warnings.forEach { warning ->
                assertTrue(panel.cliView.editor!!.foldingModel.allFoldRegions.none { warning.start in it.startOffset until it.endOffset })
            }
        }
    }
}
