package dev.websign.sillbeam

import com.intellij.openapi.util.Disposer
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.util.ui.UIUtil
import java.awt.Container
import java.nio.file.Path

class CoreToolsUiTest : BasePlatformTestCase() {
    companion object { private val DESCRIPTOR = object : com.intellij.testFramework.LightProjectDescriptor() {} }
    override fun getProjectDescriptor() = DESCRIPTOR
    fun testDoctorShowsEveryOriginalCheckDetailErrorAndIndependentPhase() {
        val panel = DoctorPanel({}, {})
        val check = DoctorCheck("console.adapter", "not verified", "Original Core check", "Full Core detail\nsecond line")
        val report = DoctorReport(1, "not verified", 2, mapOf("verified" to 0, "action required" to 0, "not verified" to 2), listOf(check, check), listOf(DoctorError("doctor.execution", "Original error")))
        panel.update(ToolState(ToolPhase.READY, value = report), true)
        val texts = mutableListOf<String>()
        fun collect(c: Container) { c.components.forEach { if (it is DiagnosisText) texts.add(it.text); if (it is Container) collect(it) } }
        collect(panel)
        assertEquals(2, texts.count { it == check.detail })
        assertTrue(texts.contains("Original error"))
        panel.update(ToolState(ToolPhase.LOADING), true)
        assertTrue(panel.cancelButton.isVisible); assertFalse(panel.runButton.isEnabled)
        panel.update(ToolState(ToolPhase.CANCELLED), true)
        assertFalse(panel.cancelButton.isVisible); assertTrue(panel.runButton.isEnabled)
    }
    fun testGraphEditorUsesNativeSvgImageWithZoomAndScrollableCanvas() {
        val graph = CoreGraph(javaClass.getResource("/auxiliary/core-architecture.svg")!!.readText(), CoreApplication(Path.of("/app"), "0.4.0", Path.of("/app/vendor")), 1, null)
        val file = SillbeamGraphFile(graph)
        assertFalse(file.isWritable)
        val provider = SillbeamGraphEditorProvider()
        assertTrue(provider.accept(project, file))
        val editor = provider.createEditor(project, file) as SillbeamGraphEditor
        Disposer.register(testRootDisposable, editor)
        val until = System.nanoTime() + 10_000_000_000L
        while (editor.status.text.contains("Loading") && System.nanoTime() < until) { UIUtil.dispatchAllInvocationEvents(); Thread.sleep(15) }
        assertEquals("Architecture violations", editor.status.text)
        editor.component.setSize(800, 600); editor.component.doLayout(); editor.scroll.setSize(800, 550); editor.scroll.doLayout()
        editor.zoom.selectedIndex = 1
        val fit = editor.scroll.viewport.view.preferredSize
        editor.zoom.selectedIndex = 2
        val large = editor.scroll.viewport.view.preferredSize
        assertTrue(large.width > fit.width)
        assertTrue(large.height > fit.height)
        assertFalse(editor.isModified)
    }
    fun testNativeStatusWidgetReportsArchitectureStateAndClickRunsCheck() {
        val analysis = project.getService(AnalysisService::class.java)
        analysis.snapshots.publish(analysis.snapshots.invalidate(), Report(true, true, emptyList()), emptyMap())
        val widget = SillbeamStatusWidget(project)
        Disposer.register(testRootDisposable, widget)
        assertEquals("Sillbeam: Architecture valid", widget.getText())
        widget.getClickConsumer().consume(java.awt.event.MouseEvent(javax.swing.JPanel(), 0, 0, 0, 0, 0, 1, false))
        assertNull(analysis.snapshots.current)
        analysis.cancel()
        assertEquals("Sillbeam: Architecture check cancelled", widget.getText())
    }

    fun testDoctorSelectionIsIdempotentAndDoesNotStealArchitectureViewOnUpdates() {
        val panel = ProblemsPanel(project, Path.of(project.basePath!!), {}, {}, {}, {})
        Disposer.register(testRootDisposable, panel)
        panel.updateTools(project.getService(CoreToolsService::class.java), false)
        panel.doctorToggle.isEnabled = true
        panel.doctorToggle.doClick(); assertTrue(panel.doctorToggle.isSelected)
        panel.doctorToggle.doClick(); assertTrue(panel.doctorToggle.isSelected)
        panel.update("Ready", null, OriginalView())
        assertTrue(panel.doctorToggle.isSelected)
        assertTrue(panel.doctorView.isVisible)
        panel.diagnosesToggle.doClick()
        assertFalse(panel.doctorToggle.isSelected)
        assertFalse(panel.doctorView.isVisible)
    }
}
