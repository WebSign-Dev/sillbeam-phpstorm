package dev.websign.sillbeam

import com.intellij.openapi.util.Disposer
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import java.nio.file.Path

class LiveDiagnosisViewTest : BasePlatformTestCase() {
    companion object { private val DESCRIPTOR = object : com.intellij.testFramework.LightProjectDescriptor() {} }
    override fun getProjectDescriptor() = DESCRIPTOR
    override fun createTempDirTestFixture(): com.intellij.testFramework.fixtures.TempDirTestFixture = com.intellij.testFramework.fixtures.impl.TempDirTestFixtureImpl()
    private fun snapshot(): Snapshot = Snapshot(CoreData.parseLive(LocalProcess.Output(1, javaClass.getResource("/core-data/live.de.json")!!.readText(), ""), "de"), emptyMap())
    fun testLiveCardsAreImmediateAndNeverDemandTheLegacyDocument() {
        var loads = 0
        val panel = ProblemsPanel(project, Path.of(project.basePath!!), {}, {}, { loads++ }, {})
        Disposer.register(testRootDisposable, panel)
        panel.setSize(1280, 180)
        val snapshot = snapshot()
        panel.update("", snapshot, OriginalView())
        panel.setActive(true)
        assertEquals(0, loads)
        assertTrue(panel.liveView.isVisible)
        assertEquals(1, panel.liveView.cards.size)
        val card = panel.liveView.cards.single()
        assertFalse(card.backgroundToggle.isSelected)
        assertFalse(card.findingsToggle.isSelected)
        assertFalse(card.technicalToggle.isSelected)
        card.backgroundToggle.doClick()
        assertTrue(card.backgroundContent.isVisible)
        panel.update("", snapshot, OriginalView())
        assertTrue("Same snapshot updates preserve disclosure state", panel.liveView.cards.single().backgroundToggle.isSelected)
        panel.update("Stale", null, OriginalView())
        assertEquals(0, panel.liveView.cards.size)
        assertFalse(panel.loadButton.isVisible)
    }
    fun testSwitchToLegacyPreservesTheOriginalViewerDemand() {
        var loads = 0
        val panel = ProblemsPanel(project, Path.of(project.basePath!!), {}, {}, { loads++ }, {})
        Disposer.register(testRootDisposable, panel)
        panel.setActive(true)
        panel.update("", snapshot(), OriginalView())
        val legacy = Snapshot(Report(true, true, emptyList()), emptyMap())
        panel.update("", legacy, OriginalView())
        assertEquals(1, loads)
        assertFalse(panel.liveView.isVisible)
    }

    fun testVerifiedFileAndFindingActionsAreBoundToSnapshotIdentity() {
        val root = java.nio.file.Files.createTempDirectory("sillbeam-card-links")
        val report = snapshot().report
        val group = CoreDiagnosisPresentation.present(report.coreData!!).single()
        group.files.forEach { path -> java.nio.file.Files.createDirectories(root.resolve(path).parent); java.nio.file.Files.writeString(root.resolve(path), "<?php") }
        val owner = Snapshot(report, emptyMap(), application = CoreApplication(root, "0.4.0", root.resolve("vendor")))
        val opened = mutableListOf<String>()
        val findings = mutableListOf<Finding>()
        val view = LiveDiagnosisView({ _, finding -> findings.add(finding) }, { _, path -> opened.add(path) })
        Disposer.register(testRootDisposable, view)
        view.showSnapshot(owner)
        val buttons = mutableListOf<javax.swing.JButton>()
        fun collect(c: java.awt.Container) { c.components.forEach { if (it is javax.swing.JButton) buttons.add(it); if (it is java.awt.Container) collect(it) } }
        collect(view)
        val file = buttons.first { it.toolTipText == group.files.first() }
        val deadline = System.nanoTime() + 5_000_000_000L
        while (!file.isEnabled && System.nanoTime() < deadline) { com.intellij.util.ui.UIUtil.dispatchAllInvocationEvents(); Thread.sleep(10) }
        assertTrue(file.isEnabled)
        assertTrue(file.text.startsWith(group.files.first().substringAfterLast('/')))
        assertEquals(group.files.first(), file.toolTipText)
        assertEquals(javax.swing.SwingConstants.LEFT, file.horizontalAlignment)
        file.doClick()
        assertEquals(listOf(group.files.first()), opened)
        view.cards.single().findingsToggle.doClick()
        val location = buttons.first { it.text.endsWith(":42") }
        location.doClick()
        assertSame(report.findings.single(), findings.single())
        view.showSnapshot(null)
        file.doClick(); location.doClick()
        assertEquals(1, opened.size); assertEquals(1, findings.size)
    }
    fun testApplicationSelectionReloadAndRunGatingUseExistingCallbacks() {
        val panel = ProblemsPanel(project, Path.of(project.basePath!!), {}, {}, {}, {})
        Disposer.register(testRootDisposable, panel)
        val a = CoreApplication(Path.of("/apps/a"), "0.4.0", Path.of("/apps/a/vendor"))
        val b = a.copy(root = Path.of("/apps/b"))
        val selected = mutableListOf<CoreApplication>()
        var reloads = 0
        panel.selectApplication = { selected.add(it) }; panel.reloadApplications = { reloads++ }
        panel.updateApplications(listOf(a, b), a, false)
        assertTrue(selected.isEmpty())
        panel.update("Trust this project before running Core", null, OriginalView())
        assertFalse(panel.runButton.isEnabled)
        panel.applicationBox.selectedIndex = 1
        assertEquals(listOf(b), selected)
        panel.reloadButton.doClick(); assertEquals(1, reloads)
        panel.updateApplications(listOf(a, b), b, true)
        panel.update("Ready", null, OriginalView())
        assertTrue(panel.runButton.isEnabled)
    }

    fun testLiveLocalizedFindingAndHintReachTheRegisteredNativeEditorAnnotator() {
        val text = "<?php\n" + (2..45).joinToString("\n") { "// line $it" } + "\n"
        val psi = myFixture.addFileToProject("src/Module/Billing/BillingService.php", text)
        myFixture.configureFromExistingVirtualFile(psi.virtualFile)
        val path = Path.of(psi.virtualFile.path)
        val root = path.parent.parent.parent.parent
        val report = snapshot().report
        val service = project.getService(AnalysisService::class.java)
        service.snapshots.publish(service.snapshots.invalidate(), report, mapOf(path to text), application = CoreApplication(root, "0.4.0", root.resolve("vendor")))
        val highlights = myFixture.doHighlighting().filter { it.description?.startsWith("Sillbeam:") == true }
        assertEquals(1, highlights.size)
        assertTrue(highlights.single().description!!.contains("Das Modul billing verwendet"))
        assertTrue(highlights.single().toolTip!!.contains("Deklariere die direkte Abhängigkeit"))
        assertEquals(Locations.lineRange(text, 42)!!.first, highlights.single().startOffset)
        service.snapshots.invalidate()
        com.intellij.codeInsight.daemon.DaemonCodeAnalyzer.getInstance(project).restart(this)
        assertTrue(myFixture.doHighlighting().none { it.description?.startsWith("Sillbeam:") == true })
    }

    fun testPartialExportMessagesAreExplicitAndCoreIssuesStayVerbatim() {
        val view = LiveDiagnosisView({ _, _ -> }, { _, _ -> })
        Disposer.register(testRootDisposable, view)
        val report = snapshot().report; val data = report.coreData!!
        val issue = CoreExportError("export.path_unavailable", "references", "warning", null, emptyMap(), mapOf("de" to CoreErrorTranslation("Original Core error <unchanged>")))
        val partial = data.copy(exportState = CoreExport("partial"), completeness = data.completeness.copy(diagnostics = "partial"), errors = listOf(issue, issue), diagnostics = data.diagnostics.copy(diagnoses = data.diagnostics.diagnoses.map { it.copy(resolutions = emptyList()) }))
        view.showSnapshot(Snapshot(report.copy(coreData = partial), emptyMap()))
        val values = mutableListOf<String>()
        fun collect(c: java.awt.Container) { c.components.forEach { if (it is DiagnosisText) values.add(it.text); if (it is java.awt.Container) collect(it) } }
        collect(view)
        assertTrue(values.contains("Partial Core export. Counts reflect available evidence."))
        assertTrue(values.contains("Core diagnostics are incomplete."))
        assertTrue(values.contains("Core did not provide a concrete resolution."))
        assertEquals(1, values.count { it.contains("Original Core error <unchanged>") })
        assertTrue(values.any { it.contains("Some source paths could not be verified") })
    }
}
