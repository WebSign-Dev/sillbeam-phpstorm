package dev.websign.sillbeam

import com.intellij.ide.ui.LafManager
import com.intellij.openapi.editor.colors.EditorColorsManager
import com.intellij.openapi.util.Disposer
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.ui.JBColor
import com.intellij.ui.scale.JBUIScale
import com.intellij.util.ui.UIUtil
import java.awt.Container
import java.awt.image.BufferedImage
import java.nio.file.Files
import java.nio.file.Path
import java.text.MessageFormat
import java.util.Locale
import java.util.ResourceBundle
import javax.imageio.ImageIO
import javax.swing.*

class SolutionFirstLayoutTest : BasePlatformTestCase() {
    companion object { private val DESCRIPTOR = object : com.intellij.testFramework.LightProjectDescriptor() {} }
    override fun getProjectDescriptor() = DESCRIPTOR
    private fun report() = CoreData.parseLive(LocalProcess.Output(1, javaClass.getResource("/core-data/live.de.json")!!.readText(), ""), "de")
    private fun layout(c: Container) { c.doLayout(); c.components.filterIsInstance<Container>().forEach(::layout) }
    private fun render(panel: JComponent, name: String, width: Int, height: Int) {
        panel.setSize(width, height)
        panel.dispatchEvent(java.awt.event.ComponentEvent(panel, java.awt.event.ComponentEvent.COMPONENT_RESIZED))
        repeat(3) { layout(panel); UIUtil.dispatchAllInvocationEvents() }
        val image = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
        val graphics = image.createGraphics(); try { panel.paint(graphics) } finally { graphics.dispose() }
        val output = Path.of(System.getProperty("sillbeam.screenshots")); Files.createDirectories(output)
        ImageIO.write(image, "png", output.resolve("solution-$name-${width}x$height.png").toFile())
    }
    fun testNativeLightDarkCompactExpandedAndHiDpiMatrix() {
        val manager = EditorColorsManager.getInstance()
        val originalScheme = manager.globalScheme
        val laf = LafManager.getInstance()
        val originalTheme = laf.currentUIThemeLookAndFeel
        val originalLaf = UIManager.getLookAndFeel()
        val originalDark = !JBColor.isBright()
        val scale = JBUIScale.scale(1f)
        try {
            for ((name, dark) in listOf("light" to false, "dark" to true)) {
                val theme = if (dark) laf.defaultDarkLaf else laf.defaultLightLaf
                if (theme != null) { laf.setCurrentUIThemeLookAndFeel(theme); laf.updateUI() }
                else { UIManager.setLookAndFeel(if (dark) "com.intellij.ide.ui.laf.darcula.DarculaLaf" else "com.intellij.ide.ui.laf.IntelliJLaf"); JBColor.setDark(dark) }
                val scheme = if (dark) manager.allSchemes.minBy { it.defaultBackground.red + it.defaultBackground.green + it.defaultBackground.blue }
                    else manager.allSchemes.maxBy { it.defaultBackground.red + it.defaultBackground.green + it.defaultBackground.blue }
                manager.setGlobalScheme(scheme)
                val panel = ProblemsPanel(project, Path.of(project.basePath!!), {}, {}, {}, {})
                Disposer.register(testRootDisposable, panel)
                val snapshot = Snapshot(report(), emptyMap(), 175)
                val apps = listOf(CoreApplication(Path.of("/workspace/billing"), "0.4.0", Path.of("/workspace/billing/vendor")), CoreApplication(Path.of("/workspace/catalog"), "0.4.0", Path.of("/workspace/catalog/vendor")))
                panel.updateTools(project.getService(CoreToolsService::class.java), true, snapshot)
                panel.updateApplications(apps, apps.first(), true)
                panel.update("", snapshot, OriginalView())
                for ((w, h) in listOf(1280 to 180, 1280 to 240, 1600 to 300, 1600 to 450, 1920 to 600, 520 to 240)) {
                    render(panel, name, w, h)
                    assertTrue("Live body survives $w x $h", panel.liveView.height >= h - 100)
                    assertTrue(panel.liveView.cards.single().width > 200)
                    assertEquals(scheme.defaultBackground.rgb, panel.liveView.scroll.viewport.background.rgb)
                    assertTrue(panel.runButton.height >= 24)
                    if (w >= 900) assertTrue("Reload text and icon fit", panel.reloadButton.width >= panel.reloadButton.getFontMetrics(panel.reloadButton.font).stringWidth(panel.reloadButton.text) + panel.reloadButton.insets.left + panel.reloadButton.insets.right + panel.reloadButton.icon.iconWidth)
                    assertEquals("A newly rendered diagnosis starts at its title", 0, panel.liveView.scroll.viewport.viewPosition.y)
                    if (h <= 300) assertNull(panel.split.secondComponent)
                }
                val card = panel.liveView.cards.single()
                card.backgroundToggle.doClick(); card.findingsToggle.doClick(); card.technicalToggle.doClick()
                render(panel, "$name-expanded", 1280, 600)
                assertTrue(card.backgroundContent.height > 0)
                assertTrue(card.findingsContent.height > 0)
                val original = report()
                val data = original.coreData!!
                val partial = original.copy(coreData = data.copy(exportState = CoreExport("partial"), completeness = data.completeness.copy(references = "partial"), diagnostics = data.diagnostics.copy(diagnoses = data.diagnostics.diagnoses.map { it.copy(resolutions = emptyList()) })))
                panel.update("", Snapshot(partial, emptyMap()), OriginalView())
                render(panel, "$name-partial-no-resolution", 1280, 240)
                JBUIScale.setUserScaleFactorForTest(1.5f)
                val scaled = ProblemsPanel(project, Path.of(project.basePath!!), {}, {}, {}, {})
                Disposer.register(testRootDisposable, scaled)
                scaled.update("", snapshot, OriginalView())
                render(scaled, "$name-hidpi150", 1920, 300)
                assertTrue(scaled.runButton.height >= 36)
                assertTrue(scaled.liveView.height > 100)
                JBUIScale.setUserScaleFactorForTest(scale)
            }
        } finally {
            JBUIScale.setUserScaleFactorForTest(scale)
            if (originalTheme != null) { laf.setCurrentUIThemeLookAndFeel(originalTheme); laf.updateUI() } else UIManager.setLookAndFeel(originalLaf)
            manager.setGlobalScheme(originalScheme); JBColor.setDark(originalDark)
        }
    }
    fun testBothUiLocalesAndLongUntrustedCoreTextWrapWithoutHtmlInterpretation() {
        for (locale in listOf(Locale.ENGLISH, Locale.GERMAN)) {
            val bundle = ResourceBundle.getBundle("messages.SillbeamBundle", locale)
            val view = LiveDiagnosisView({ _, _ -> }, { _, _ -> }, { key, args -> MessageFormat(bundle.getString(key), locale).format(args) })
            Disposer.register(testRootDisposable, view)
            val report = report(); val data = report.coreData!!
            val diagnosis = data.diagnostics.diagnoses.single()
            val longTitle = "<html><b>" + "VeryLongUnbrokenCoreIdentifier".repeat(8) + "</b>"
            val text = diagnosis.translations.getValue("de").copy(title = longTitle, caution = "Core warning — " + "long explanation ".repeat(25))
            view.showSnapshot(Snapshot(report.copy(coreData = data.copy(diagnostics = data.diagnostics.copy(diagnoses = listOf(diagnosis.copy(translations = mapOf("de" to text)))))), emptyMap()))
            render(view, "${locale.language}-long-core", 520, 600)
            assertEquals(bundle.getString("live.background"), view.cards.single().backgroundToggle.text)
            val areas = mutableListOf<DiagnosisText>()
            fun collect(c: Container) { c.components.forEach { if (it is DiagnosisText) areas.add(it); if (it is Container) collect(it) } }
            collect(view)
            val title = areas.single { it.text == longTitle }
            assertTrue("Long Core title wraps", title.height > title.getFontMetrics(title.font).height)
            assertTrue(title.width <= 520)
        }
    }
    fun testSidebarControlsStayReachableAndWideLayoutRestores() {
        val panel = ProblemsPanel(project, Path.of(project.basePath!!), {}, {}, {}, {})
        Disposer.register(testRootDisposable, panel)
        val app = CoreApplication(Path.of("/workspace/billing"), "0.4.0", Path.of("/workspace/billing/vendor"))
        val snapshot = Snapshot(report(), emptyMap(), 175)
        panel.updateTools(project.getService(CoreToolsService::class.java), true, snapshot)
        panel.updateApplications(listOf(app), app, true)
        panel.update("", snapshot, OriginalView())
        for (width in listOf(280, 320, 420, 520)) {
            render(panel, "sidebar", width, 800)
            assertTrue(panel.applicationBox.isVisible)
            assertNull(panel.split.secondComponent)
            for (control in listOf(panel.applicationBox, panel.reloadButton, panel.runButton, panel.overflowButton, panel.doctorToggle)) {
                val point = SwingUtilities.convertPoint(control.parent, control.location, panel)
                assertTrue("Control outside sidebar: $control at $point", point.x >= 0 && point.x + control.width <= width)
                assertTrue(control.height > 0)
            }
            assertTrue(panel.liveView.height > 500)
        }
        render(panel, "sidebar-back-to-wide", 1600, 600)
        assertNotNull(panel.split.secondComponent)
        assertTrue(panel.applicationBox.isVisible)
        assertTrue(panel.liveView.width > 500)
    }

    fun testReportedLocationsRemainAlongsideDiagnosesInNarrowSidebar() {
        val panel = ProblemsPanel(project, Path.of(project.basePath!!), {}, {}, {}, {})
        Disposer.register(testRootDisposable, panel)
        panel.setSidebarLayout(true)
        panel.updateTools(project.getService(CoreToolsService::class.java), true)
        panel.update("", Snapshot(report(), emptyMap(), 175), OriginalView())
        for (width in listOf(250, 300, 400, 600)) {
            render(panel, "vertical-locations", width, 800)
            assertTrue("Reported Locations must remain attached at $width px", SwingUtilities.isDescendingFrom(panel.findingsList, panel))
            assertTrue("Diagnoses remain attached", SwingUtilities.isDescendingFrom(panel.liveView, panel))
            assertTrue(panel.sidebarSplit.isVertical)
            assertNull(panel.split.secondComponent)
            assertTrue(panel.findingsList.height > 0)
            assertTrue(panel.liveView.height > 250)
            val locations = SwingUtilities.convertPoint(panel.locationsDisclosure.parent, panel.locationsDisclosure.location, panel)
            val diagnosis = SwingUtilities.convertPoint(panel.liveView.parent, panel.liveView.location, panel)
            assertTrue("Locations below diagnoses", locations.y > diagnosis.y)
            assertTrue(panel.graphButton.isVisible)
            for (control in listOf(panel.runButton, panel.graphButton, panel.overflowButton, panel.doctorToggle)) {
                val point = SwingUtilities.convertPoint(control.parent, control.location, panel)
                assertTrue("Action outside $width px sidebar", point.x >= 0 && point.x + control.width <= width)
                assertTrue(control.height > 0)
            }
            panel.locationsDisclosure.doClick()
            render(panel, "collapsed-locations", width, 800)
            assertFalse(SwingUtilities.isDescendingFrom(panel.findingsList, panel))
            assertTrue(SwingUtilities.isDescendingFrom(panel.locationsDisclosure, panel))
            panel.locationsDisclosure.doClick()
            render(panel, "reopened-locations", width, 800)
            assertTrue(SwingUtilities.isDescendingFrom(panel.findingsList, panel))
        }
        panel.setSidebarLayout(false)
        render(panel, "manual-bottom", 1600, 600)
        assertNotNull(panel.split.secondComponent)
        assertFalse(panel.split.isVertical)
        panel.setSidebarLayout(true)
        render(panel, "back-to-left", 600, 800)
        assertTrue(panel.sidebarSplit.isVertical)
        assertTrue(SwingUtilities.isDescendingFrom(panel.findingsList, panel))
        panel.doctorToggle.doClick()
        render(panel, "sidebar-doctor", 300, 800)
        assertTrue(SwingUtilities.isDescendingFrom(panel.findingsList, panel))
        panel.update("Ready", null, OriginalView())
        render(panel, "sidebar-stale", 250, 800)
        assertEquals(0, panel.findingsModel.size())
        assertTrue(SwingUtilities.isDescendingFrom(panel.locationsDisclosure, panel))
    }

    fun testShortDiagnosisLeavesRemainingHeightForLocations() {
        val panel = ProblemsPanel(project, Path.of(project.basePath!!), {}, {}, {}, {})
        Disposer.register(testRootDisposable, panel)
        panel.setSidebarLayout(true)
        panel.update("", Snapshot(report(), emptyMap(), 175), OriginalView())
        for (width in listOf(250, 300, 400, 600)) {
            render(panel, "content-fit", width, 1000)
            val contentHeight = panel.liveView.scroll.viewport.view.preferredSize.height
            assertTrue("Locations follow the diagnosis at $width px without a blank area", panel.liveView.height <= contentHeight + 8)
            assertTrue("Remaining height belongs to locations", panel.findingsList.parent.height > 250)
        }
        val collapsedHeight = panel.liveView.height
        panel.liveView.cards.single().backgroundToggle.doClick()
        render(panel, "content-fit-expanded", 600, 1000)
        assertTrue("Expanded context receives content-dependent height", panel.liveView.height > collapsedHeight)
    }

    fun testManyDiagnosesReserveLocationsAndManualSplitterChoiceWins() {
        val panel = ProblemsPanel(project, Path.of(project.basePath!!), {}, {}, {}, {})
        Disposer.register(testRootDisposable, panel)
        panel.setSidebarLayout(true)
        val original = report()
        val data = original.coreData!!
        val many = original.copy(coreData = data.copy(diagnostics = data.diagnostics.copy(
            diagnoses = (1..20).map { data.diagnostics.diagnoses.single().copy(id = "layout-diagnosis-$it") })))
        panel.update("", Snapshot(many, emptyMap(), 175), OriginalView())
        for (width in listOf(250, 600)) {
            render(panel, "many-diagnoses", width, 900)
            assertEquals(20, panel.liveView.cards.size)
            assertTrue("Many diagnoses scroll", panel.liveView.height < panel.liveView.scroll.viewport.view.preferredSize.height)
            assertTrue("Locations retain usable space", panel.findingsList.parent.height > 100)
            assertNull(panel.split.secondComponent)
        }
        panel.sidebarSplit.proportion = 0.4f
        render(panel, "manual-content-split", 600, 1000)
        assertEquals(0.4f, panel.sidebarSplit.proportion, 0.001f)
        panel.update("", Snapshot(original, emptyMap(), 175), OriginalView())
        render(panel, "manual-content-after-update", 300, 1100)
        assertEquals("Manual ratio survives content and width changes", 0.4f, panel.sidebarSplit.proportion, 0.001f)
        panel.locationsDisclosure.doClick(); panel.locationsDisclosure.doClick()
        render(panel, "manual-content-reopened", 600, 1000)
        assertEquals(0.4f, panel.sidebarSplit.proportion, 0.001f)
    }

}
