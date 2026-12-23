package dev.websign.sillbeam

import com.google.gson.JsonNull
import com.google.gson.JsonParser
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.openapi.util.Disposer
import com.intellij.util.ui.UIUtil
import java.nio.file.Path

class ProblemsPanelTest : BasePlatformTestCase() {
    fun testPartialReportsAreIncompleteAndUnassignedFindingsRemainVisible() {
        fun load(name: String) = javaClass.getResource("/core-data/contracts/$name.json")!!.readText()
        val panel = panel()
        val valid = CoreData.parseLive(LocalProcess.Output(3, load("live-partial-valid"), ""), "en")
        val validSnapshot = Snapshot(valid, emptyMap())
        assertTrue(valid.valid)
        assertEquals(ArchitecturePhase.INCOMPLETE, ArchitecturePresentation.from("", validSnapshot).phase)
        val status = SillbeamBundle.message("state.partial_valid")
        assertEquals(status, ArchitecturePresentation.from("", validSnapshot).title)
        val snapshots = project.getService(AnalysisService::class.java).snapshots
        val widget = SillbeamStatusWidget(project)
        Disposer.register(testRootDisposable, widget)
        try {
            assertTrue(snapshots.publish(snapshots.invalidate(), valid, emptyMap()))
            assertEquals("Sillbeam: $status", widget.getText())
        } finally { snapshots.invalidate() }
        panel.update("", validSnapshot, OriginalView())
        assertEquals(0, panel.findingsList.model.size)
        fun containsText(component: java.awt.Component, text: String): Boolean =
            component is javax.swing.text.JTextComponent && component.text == text ||
                component is java.awt.Container && component.components.any { containsText(it, text) }
        assertTrue(containsText(panel.liveView, SillbeamBundle.message("live.partial")))

        val body = JsonParser.parseString(load("live-billing-orders-violation")).asJsonObject.apply {
            getAsJsonObject("export").addProperty("status", "partial")
            getAsJsonObject("completeness").addProperty("diagnostics", "partial")
            getAsJsonObject("summary").addProperty("diagnosis_count", 0)
            getAsJsonObject("diagnostics").apply {
                getAsJsonArray("diagnoses").remove(0)
                getAsJsonArray("findings")[0].asJsonObject.add("diagnosis_id", JsonNull.INSTANCE)
            }
        }
        val partial = CoreData.parseLive(LocalProcess.Output(3, body.toString(), ""), "en")
        val partialSnapshot = Snapshot(partial, emptyMap())
        panel.update("", partialSnapshot, OriginalView())
        assertEquals(SillbeamBundle.message("state.partial_violations"), ArchitecturePresentation.from("", partialSnapshot).title)
        assertEquals(1, panel.findingsList.model.size)
        assertEquals(partial.findings.single(), panel.findingsList.model.getElementAt(0))
        assertNull(panel.findingsList.model.getElementAt(0).diagnosisId)
        assertTrue(containsText(panel.liveView, SillbeamBundle.message("live.unassigned")))
    }

    fun testApplicationPickerPromptsAndDistinguishesIdenticalDirectoryNames() {
        val panel = ProblemsPanel(project, Path.of(project.basePath!!), {}, {}, {}, {})
        Disposer.register(testRootDisposable, panel)
        val root = Path.of(project.basePath!!)
        val first = CoreApplication(root.resolve("one/app"), "0.3.0", root.resolve("one/app/vendor"))
        val second = CoreApplication(root.resolve("two/app"), "0.3.0", root.resolve("two/app/vendor"))
        val selected = mutableListOf<CoreApplication>()
        panel.selectApplication = selected::add
        panel.setSize(700, 500)
        panel.updateApplications(listOf(first, second), null, false)
        assertTrue(panel.applicationBox.isVisible)
        val picker = panel.applicationBox
        assertEquals(-1, picker.selectedIndex)
        val prompt = picker.renderer.getListCellRendererComponent(javax.swing.JList<String>(), null, -1, false, false) as javax.swing.JLabel
        assertEquals(SillbeamBundle.message("live.application"), prompt.text)
        assertTrue(picker.getItemAt(0).contains(first.root.toString()))
        assertTrue(picker.getItemAt(1).contains(second.root.toString()))
        assertFalse(panel.runButton.isEnabled)
        picker.selectedIndex = 1
        panel.updateApplications(listOf(first, second), second, true)
        assertEquals(listOf(second), selected)
        assertEquals(1, picker.selectedIndex)
        assertTrue(panel.runButton.isEnabled)
    }

    companion object { private val DESCRIPTOR = object : com.intellij.testFramework.LightProjectDescriptor() {} }
    override fun getProjectDescriptor() = DESCRIPTOR
    private fun panel(load: () -> Unit = {}, navigate: (Finding) -> Unit = {}): ProblemsPanel =
        ProblemsPanel(project, Path.of(project.basePath!!), {}, {}, load, navigate).also { Disposer.register(testRootDisposable, it) }
    private fun awaitView(panel: ProblemsPanel) {
        PlatformTestUtil.waitWithEventsDispatching(
            { "Native Core document did not finish background preparation" }, { panel.cliView.isReady }, 10, {})
    }
    fun testDoctorParticipatesInViewKeyboardNavigationWithoutFindings() {
        val panel = panel()
        panel.updateTools(project.getService(CoreToolsService::class.java), true)
        panel.update("Ready", null, OriginalView())
        panel.diagnosesToggle.actionMap.get("view-RIGHT").actionPerformed(null)
        assertTrue(panel.doctorToggle.isSelected)
        panel.doctorToggle.actionMap.get("view-HOME").actionPerformed(null)
        assertTrue(panel.diagnosesToggle.isSelected)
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
        assertNull(panel.split.secondComponent)
        assertFalse(panel.cliView.isShowing)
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
    fun testNoResultAndValidEmptyStatesNeverShowAnEmptySourcePane() {
        val panel = panel()
        panel.setSize(1400, 500)
        panel.dispatchEvent(java.awt.event.ComponentEvent(panel, java.awt.event.ComponentEvent.COMPONENT_RESIZED))
        panel.update("Not installed: Core not installed", null, OriginalView())
        assertNull(panel.split.secondComponent)
        assertFalse(panel.loadButton.isVisible)
        assertFalse(panel.search.isShowing)
        assertFalse(panel.locationsToggle.isEnabled)
        val valid = Snapshot(Report(true, true, emptyList(), 2, 0), emptyMap(), 123)
        panel.update("", valid, OriginalView())
        assertNull(panel.split.secondComponent)
        assertFalse(panel.locationsToggle.isEnabled)
        assertFalse(panel.openButton.isEnabled)
    }

    fun testLongCoreContentCannotLockLocationsWidthAndUserSizingSurvivesUpdates() {
        val panel = panel()
        val finding = Finding("code.undeclared_dependency", "error", "Original Core message " + "long-context ".repeat(200), "src/Module/A/Consumer.php", 4, "Original Core hint")
        val snapshot = Snapshot(Report(false, true, listOf(finding)), emptyMap())
        val text = "SILLBEAM CORE / Architecture\n" + finding.message + "\n"
        panel.setSize(3440, 530)
        panel.dispatchEvent(java.awt.event.ComponentEvent(panel, java.awt.event.ComponentEvent.COMPONENT_RESIZED))
        panel.update("", snapshot, OriginalView(snapshot, OriginalPhase.READY, text))
        awaitView(panel)
        fun layout(c: java.awt.Container) { c.doLayout(); c.components.filterIsInstance<java.awt.Container>().forEach(::layout) }
        layout(panel)
        println("Splitter baseline: main minimum=${panel.split.firstComponent.minimumSize}, locations minimum=${panel.split.secondComponent.minimumSize}, pane width=${panel.split.secondComponent.width}")
        panel.split.proportion = 0.7f; layout(panel)
        val initial = panel.split.secondComponent.width
        panel.split.proportion = 0.55f; layout(panel)
        println("After resizing: proportion=${panel.split.proportion}, main minimum=${panel.split.firstComponent.minimumSize}, source minimum=${panel.split.secondComponent.minimumSize}")
        assertTrue("Long content must not pin the divider: $initial -> ${panel.split.secondComponent.width}", panel.split.secondComponent.width > initial + 300)
        assertTrue(panel.split.secondComponent.width >= 320)
        panel.update("", snapshot, OriginalView(snapshot, OriginalPhase.READY, text))
        layout(panel)
        assertEquals(0.55f, panel.split.proportion, 0.001f)
        panel.locationsToggle.doClick(); panel.locationsToggle.doClick(); layout(panel)
        assertEquals(0.55f, panel.split.proportion, 0.001f)
        val beforeDrag = panel.split.secondComponent.width
        val divider = panel.split.divider
        divider.dispatchEvent(java.awt.event.MouseEvent(divider, java.awt.event.MouseEvent.MOUSE_DRAGGED,
            System.currentTimeMillis(), java.awt.event.MouseEvent.BUTTON1_DOWN_MASK, -200, 20, 0, 0, 0, false, java.awt.event.MouseEvent.NOBUTTON))
        layout(panel)
        assertTrue("Native divider mouse drag must resize the source pane", panel.split.secondComponent.width > beforeDrag + 150)
        val wide = panel.split.proportion
        panel.setSize(600, 650)
        panel.dispatchEvent(java.awt.event.ComponentEvent(panel, java.awt.event.ComponentEvent.COMPONENT_RESIZED))
        layout(panel)
        panel.split.proportion = 0.45f; layout(panel)
        panel.setSize(3440, 530)
        panel.dispatchEvent(java.awt.event.ComponentEvent(panel, java.awt.event.ComponentEvent.COMPONENT_RESIZED))
        layout(panel)
        assertEquals(wide, panel.split.proportion, 0.001f)
    }
    fun testSelectedFindingExplainsTheProblemWithoutExpandingTechnicalDetails() {
        val panel = panel()
        val finding = ReportParser.parse(javaClass.getResource("/reports/violations.json")!!.readText(), 1).findings.single()
        panel.update("", Snapshot(Report(false, true, listOf(finding)), emptyMap()), OriginalView())
        assertFalse(panel.technicalToggle.isSelected)
        assertTrue("Selected explanation must be visible by default", panel.findingDetail.parent.parent.isVisible)
        assertTrue(panel.findingDetail.text.contains(finding.suggestion.orEmpty()))
        assertFalse(panel.findingDetail.text.contains("Original JSON context"))
        panel.technicalToggle.doClick()
        assertTrue(panel.findingDetail.text.contains("Original JSON context"))
        panel.technicalToggle.doClick()
        assertTrue(panel.findingDetail.text.contains(finding.suggestion.orEmpty()))
        assertFalse(panel.findingDetail.text.contains("Original JSON context"))
    }

    fun testCompactHeaderAndSelectionKeepAllTwentyOneFindingsWithoutNavigationOrCoreRuns() {
        var loads = 0
        val opened = mutableListOf<Finding>()
        val panel = panel({ loads++ }, opened::add)
        val findings = (1..21).map { Finding("code.undeclared_dependency", "error", "Original Core finding $it", "src/PortraitController.php", it, "Original Core hint") }
        val snapshot = Snapshot(Report(false, true, findings, 10, 0), emptyMap(), 533)
        val text = javaClass.getResource("/cli/related.txt")!!.readText()
        panel.update("", snapshot, OriginalView(snapshot, OriginalPhase.READY, text))
        awaitView(panel)
        fun layout(c: java.awt.Container) { c.doLayout(); c.components.filterIsInstance<java.awt.Container>().forEach(::layout) }
        for (height in listOf(180, 200, 230)) {
            panel.setSize(1200, height)
            panel.dispatchEvent(java.awt.event.ComponentEvent(panel, java.awt.event.ComponentEvent.COMPONENT_RESIZED))
            layout(panel)
            assertTrue("Header must leave room for Core at $height px", panel.cliView.height >= height - 100)
            assertNull("Low windows must not split the document", panel.split.secondComponent)
        }
        assertFalse("Search is secondary and initially collapsed", panel.searchField.parent.isVisible)
        assertEquals(21, panel.findingsModel.size())
        panel.locationsToggle.doClick()
        layout(panel)
        panel.findingsList.selectedIndex = 20
        assertTrue(panel.findingDetail.text.contains("Original Core finding 21"))
        val rect = panel.findingsList.getCellBounds(20, 20)
        panel.findingsList.dispatchEvent(java.awt.event.MouseEvent(panel.findingsList, java.awt.event.MouseEvent.MOUSE_CLICKED,
            System.currentTimeMillis(), 0, rect.x + 2, rect.y + 2, 1, false))
        assertTrue("Single click selects only", opened.isEmpty())
        panel.findingsList.actionMap.get("openReportedLocation").actionPerformed(null)
        assertEquals(listOf(findings.last()), opened)
        panel.locationsToggle.doClick()
        panel.referenceToggle.doClick()
        panel.technicalToggle.doClick()
        assertEquals(0, loads)
        assertEquals(text, panel.cliView.editor!!.document.text)
    }

    fun testOverflowTracksDocumentAvailabilityAndVisibleTechnicalControl() {
        val panel = panel()
        val originalItem = panel.overflow.components.filterIsInstance<javax.swing.JCheckBoxMenuItem>().first { it.text == "Original Core Output" }
        val technicalItem = panel.overflow.components.filterIsInstance<javax.swing.JMenuItem>().first { it.text == "Open finding technical details" }
        assertFalse("No Core document means the original-output action is unavailable", originalItem.isEnabled)
        val snapshot = Snapshot(Report(false, true, listOf(Finding("rule", "error", "Core message", "A.php", 1, null))), emptyMap())
        panel.update("", snapshot, OriginalView(snapshot, OriginalPhase.READY, "Core document"))
        assertTrue(originalItem.isEnabled)
        panel.referenceToggle.doClick()
        panel.technicalToggle.doClick()
        assertTrue(originalItem.isSelected)
        assertTrue(technicalItem.isEnabled)
        assertTrue(panel.diagnosesToggle.isSelected)
        panel.update("Stale — changes pending save", null, OriginalView())
        assertFalse(originalItem.isEnabled)
    }
    fun testLowLocationsSwitchBetweenFullListAndDetailsAndFileHeadingActuallyPaints() {
        val panel = panel()
        val findings = (1..21).map { Finding("rule", "error", "Original $it", "src/PortraitController.php", it, null) }
        panel.update("", Snapshot(Report(false, true, findings), emptyMap()), OriginalView())
        panel.setSize(1200, 180)
        panel.dispatchEvent(java.awt.event.ComponentEvent(panel, java.awt.event.ComponentEvent.COMPONENT_RESIZED))
        panel.locationsToggle.doClick()
        fun layout(c: java.awt.Container) { c.doLayout(); c.components.filterIsInstance<java.awt.Container>().forEach(::layout) }
        layout(panel)
        assertTrue("List gets the main area", panel.findingsList.height >= 60)
        assertNull("No squeezed permanent detail pane", panel.findingDetail.parent.parent.parent)
        panel.detailsToggle.doClick()
        layout(panel)
        assertTrue(panel.findingDetail.width > 1000)
        assertTrue(panel.findingDetail.text.contains("Original 1"))
        panel.detailsToggle.doClick()
        layout(panel)
        val renderer = panel.findingsList.cellRenderer.getListCellRendererComponent(panel.findingsList, findings.first(), 0, true, false) as java.awt.Container
        renderer.setSize(500, renderer.preferredSize.height)
        val image = java.awt.image.BufferedImage(500, renderer.height, java.awt.image.BufferedImage.TYPE_INT_RGB)
        val graphics = image.createGraphics()
        try { renderer.paint(graphics) } finally { graphics.dispose() }
        val labels = renderer.components.filterIsInstance<javax.swing.JLabel>()
        assertTrue(labels.any { it.text.contains("(21)") })
        assertTrue("Renderer children must have real bounds when painted", labels.all { it.width > 0 && it.height > 0 })
    }

    fun testCoreOrderAndIdentitySurviveVisualFileGroupingAndViewChanges() {
        val panel = panel()
        val first = Finding("rule", "error", "Same Core message", "A.php", 1, null)
        val middle = first.copy(file = "B.php")
        val duplicate = first.copy()
        val original = listOf(first, middle, duplicate)
        val snapshot = Snapshot(Report(false, true, original), emptyMap())
        panel.update("", snapshot, OriginalView())
        for (index in original.indices) assertSame("Original order at $index", original[index], panel.findingsModel[index])
        panel.findingsList.selectedIndex = 2
        panel.update("", snapshot.copy(durationMs = 2), OriginalView())
        assertEquals("Duplicate identity must keep its selected index", 2, panel.findingsList.selectedIndex)
    }
    fun testThreeHundredPixelsIsStillAFullWidthCompactDiagnosis() {
        val panel = panel()
        panel.setSize(1600, 300)
        val snapshot = Snapshot(Report(false, true, listOf(Finding("rule", "error", "Core message", "A.php", 1, null)), 10, 0), emptyMap(), 533)
        panel.update("", snapshot, OriginalView(snapshot, OriginalPhase.READY, "Core document"))
        panel.dispatchEvent(java.awt.event.ComponentEvent(panel, java.awt.event.ComponentEvent.COMPONENT_RESIZED))
        assertNull("300px must prioritize one usable main area", panel.split.secondComponent)
        assertTrue("Structured counts fit the compact header at 1280+ widths", panel.summary.isVisible)
    }

    fun testClosingExpandedLocationsKeepsDiagnosesAndSurvivesResize() {
        val panel = panel()
        panel.setSize(1600, 450)
        panel.update("", Snapshot(Report(false, true, listOf(Finding("rule", "error", "Core", "A.php", 1, null))), emptyMap()), OriginalView())
        assertNotNull(panel.split.secondComponent)
        panel.closeLocations.doClick()
        assertFalse("Closing the sidebar must not switch to full Locations", panel.locationsToggle.isSelected)
        assertTrue(panel.diagnosesToggle.isSelected)
        assertNull(panel.split.secondComponent)
        panel.setSize(1920, 600)
        panel.dispatchEvent(java.awt.event.ComponentEvent(panel, java.awt.event.ComponentEvent.COMPONENT_RESIZED))
        assertNull(panel.split.secondComponent)
    }
    fun testNarrowLocalizedLocationActionsReportTheirWrappedHeight() {
        val panel = panel()
        val german = java.util.ResourceBundle.getBundle("messages.SillbeamBundle", java.util.Locale.GERMAN)
        panel.openButton.text = german.getString("open")
        panel.detailsToggle.text = german.getString("back.locations")
        panel.technicalToggle.text = german.getString("technical")
        listOf(panel.openButton, panel.detailsToggle, panel.technicalToggle).forEach { it.isVisible = true; SillbeamUi.control(it) }
        val footer = panel.openButton.parent
        footer.setSize(260, 200)
        assertTrue("Wrapped actions must reserve every row", footer.preferredSize.height >= panel.openButton.preferredSize.height * 2)
    }

    fun testFontChangeRecalculatesMinimumLayoutWithoutAWindowResize() {
        val panel = panel()
        panel.setSize(1600, 450)
        panel.update("", Snapshot(Report(false, true, listOf(Finding("rule", "error", "Core", "A.php", 1, null))), emptyMap()), OriginalView())
        assertNotNull(panel.split.secondComponent)
        val previous = javax.swing.UIManager.getFont("Label.font")
        try {
            javax.swing.UIManager.put("Label.font", previous.deriveFont(26f))
            javax.swing.SwingUtilities.updateComponentTreeUI(panel)
            assertNull("Larger native UI text requires compact mode even without resizing", panel.split.secondComponent)
        } finally {
            javax.swing.UIManager.put("Label.font", previous)
            javax.swing.SwingUtilities.updateComponentTreeUI(panel)
        }
    }

    fun testOrdinaryTechnicalToggleNeverChangesTheMainView() {
        val panel = panel()
        val snapshot = Snapshot(Report(false, true, listOf(Finding("rule", "error", "Core original", "A.php", 1, null))), emptyMap())
        panel.setSize(1600, 450)
        panel.update("", snapshot, OriginalView())
        assertTrue(panel.diagnosesToggle.isSelected)
        panel.technicalToggle.doClick()
        assertTrue("Ordinary technical details must leave Diagnoses selected", panel.diagnosesToggle.isSelected)
        assertFalse(panel.locationsToggle.isSelected)
    }
    fun testOriginalLoadingCancelDoesNotInvokeArchitectureCancellation() {
        var architectureCancels = 0
        var originalCancels = 0
        val panel = ProblemsPanel(project, Path.of(project.basePath!!), {}, { target ->
            if (target == CancellationTarget.ARCHITECTURE) architectureCancels++ else originalCancels++
        }, {}, {}).also { Disposer.register(testRootDisposable, it) }
        val snapshot = Snapshot(Report(false, true, listOf(Finding("rule", "error", "Core original", "A.php", 1, null))), emptyMap())
        panel.update("Architecture violations found", snapshot, OriginalView(snapshot, OriginalPhase.LOADING))
        panel.cancelButton.doClick()
        assertEquals("Original text loading needs its own cancellation", 0, architectureCancels)
        assertEquals(1, originalCancels)
        panel.update("Analysis running", null, OriginalView())
        panel.cancelButton.doClick()
        assertEquals(1, architectureCancels)
        assertEquals(1, originalCancels)
    }

    fun testExplicitTechnicalActionNavigatesAndOrdinaryToggleRetainsViewAndSelection() {
        val panel = panel()
        val findings = (1..2).map { Finding("rule", "error", "Core original $it", "A.php", it, null) }
        val snapshot = Snapshot(Report(false, true, findings), emptyMap())
        panel.setSize(1280, 180)
        panel.update("", snapshot, OriginalView())
        panel.findingsList.selectedIndex = 1
        val action = panel.overflow.components.filterIsInstance<javax.swing.JMenuItem>().single { it.text == "Open finding technical details" }
        action.doClick()
        assertTrue(panel.locationsToggle.isSelected)
        assertTrue(panel.detailsToggle.isSelected)
        assertTrue(panel.technicalToggle.isSelected)
        assertTrue(panel.findingDetail.text.contains("Rule: rule"))
        action.doClick()
        assertTrue("Open is idempotent", panel.technicalToggle.isSelected)
        panel.technicalToggle.doClick()
        assertTrue(panel.locationsToggle.isSelected)
        assertTrue(panel.detailsToggle.isSelected)
        assertEquals(1, panel.findingsList.selectedIndex)
        panel.diagnosesToggle.doClick()
        panel.technicalToggle.doClick()
        assertTrue(panel.diagnosesToggle.isSelected)
        assertFalse(panel.locationsToggle.isSelected)
        panel.locationsToggle.doClick()
        assertEquals(1, panel.findingsList.selectedIndex)
        assertTrue(panel.technicalToggle.isSelected)
        val german = java.util.ResourceBundle.getBundle("messages.SillbeamBundle", java.util.Locale.GERMAN)
        assertEquals("Technische Finding-Details öffnen", german.getString("open.finding.technical"))
    }
    fun testCancelledOriginalIsRetryableWithoutAutomaticReloadOnReopen() {
        var loads = 0
        val panel = panel({ loads++ })
        val finding = Finding("rule", "error", "Core original", "A.php", 1, null)
        val snapshot = Snapshot(Report(false, true, listOf(finding)), emptyMap())
        panel.update("", snapshot, OriginalView(snapshot, OriginalPhase.CANCELLED))
        panel.setActive(true); panel.setActive(false); panel.setActive(true)
        assertEquals(0, loads)
        assertEquals(1, panel.findingsModel.size())
        assertSame(finding, panel.findingsModel[0])
        assertFalse(panel.cancelButton.isVisible)
        assertTrue(panel.loadButton.isEnabled)
        assertTrue(panel.loadButton.isVisible)
        assertTrue(panel.originalStatus.text.contains("retained"))
        panel.loadButton.doClick()
        assertEquals(1, loads)
        panel.setActive(false)
        panel.update("", snapshot, OriginalView(snapshot, OriginalPhase.LOADING))
        assertTrue("Hiding the window does not cancel project-owned work", panel.cancelButton.isEnabled)
    }

}
