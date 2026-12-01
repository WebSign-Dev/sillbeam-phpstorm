package dev.websign.sillbeam

import com.intellij.ide.ui.LafManager
import com.intellij.openapi.editor.colors.EditorColorsManager
import com.intellij.openapi.util.Disposer
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.ui.JBColor
import com.intellij.util.ui.JBUI
import com.intellij.util.ui.UIUtil
import java.awt.Container
import java.awt.image.BufferedImage
import java.nio.file.Files
import java.nio.file.Path
import javax.imageio.ImageIO
import javax.swing.SwingUtilities
import javax.swing.UIManager

class ThemeConsistencyTest : BasePlatformTestCase() {
    companion object { private val DESCRIPTOR = object : com.intellij.testFramework.LightProjectDescriptor() {} }
    override fun getProjectDescriptor() = DESCRIPTOR
    private fun awaitView(panel: ProblemsPanel) {
        // Yield the test write-intent lock while asynchronous IDE work completes (notably on macOS).
        com.intellij.testFramework.PlatformTestUtil.waitWithEventsDispatching(
            { "Native CLI view did not finish" }, { panel.cliView.isReady }, 10, {})
        assertTrue(panel.cliView.isReady)
    }
    private fun render(panel: ProblemsPanel, name: String, width: Int, height: Int = 650) {
        fun layout(container: Container) { container.doLayout(); container.components.filterIsInstance<Container>().forEach(::layout) }
        panel.setSize(width, height)
        panel.dispatchEvent(java.awt.event.ComponentEvent(panel, java.awt.event.ComponentEvent.COMPONENT_RESIZED))
        layout(panel); UIUtil.dispatchAllInvocationEvents(); layout(panel)
        val image = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
        val graphics = image.createGraphics()
        try { panel.paint(graphics) } finally { graphics.dispose() }
        val output = Path.of(System.getProperty("sillbeam.screenshots")); Files.createDirectories(output)
        ImageIO.write(image, "png", output.resolve("polished-$name-${width}x$height.png").toFile())
    }
    fun testLightDarkContentSchemesNativeDelegatesAndEmptyStates() {
        val panel = ProblemsPanel(project, Path.of(project.basePath!!), {}, {}, {}, {})
        Disposer.register(testRootDisposable, panel)
        val manager = EditorColorsManager.getInstance()
        val originalScheme = manager.globalScheme
        val lafManager = LafManager.getInstance()
        val originalTheme = lafManager.currentUIThemeLookAndFeel
        val originalLaf = UIManager.getLookAndFeel()
        val originalDark = !JBColor.isBright()
        val schemes = manager.allSchemes
        val light = schemes.maxBy { it.defaultBackground.red + it.defaultBackground.green + it.defaultBackground.blue }
        val dark = schemes.minBy { it.defaultBackground.red + it.defaultBackground.green + it.defaultBackground.blue }
        val report = ReportParser.parse(javaClass.getResource("/reports/portrait-statistics.json")!!.readText().replace("__PROJECT__", project.basePath!!), 1)
        val snapshot = Snapshot(report, emptyMap(), 165)
        val text = javaClass.getResource("/cli/portrait-statistics.txt")!!.readText()
        try {
            for ((name, scheme) in listOf("light" to light, "dark" to dark)) {
                val nativeTheme = if (name == "dark") lafManager.defaultDarkLaf else lafManager.defaultLightLaf
                if (nativeTheme != null) { lafManager.setCurrentUIThemeLookAndFeel(nativeTheme); lafManager.updateUI() }
                else {
                    println("Headless IDE theme manager: checking $name editor scheme and native Swing delegates, not a complete IDE theme.")
                    UIManager.setLookAndFeel(if (name == "dark") "com.intellij.ide.ui.laf.darcula.DarculaLaf" else "com.intellij.ide.ui.laf.IntelliJLaf")
                    JBColor.setDark(name == "dark")
                }
                manager.setGlobalScheme(scheme)
                SwingUtilities.updateComponentTreeUI(panel)
                panel.setSearchVisible(false)
                panel.update("Not installed: Core not installed", null, OriginalView())
                assertNull(panel.split.secondComponent)
                assertFalse(panel.loadButton.isVisible)
                assertFalse(panel.searchField.parent.isVisible)
                assertTrue(panel.emptyTitle.text.contains("not available"))
                assertEquals(scheme.defaultBackground.rgb, panel.emptySurface.background.rgb)
                assertEquals(scheme.defaultBackground.rgb, panel.findingsList.background.rgb)
                assertEquals(scheme.defaultBackground.rgb, panel.findingDetail.background.rgb)
                assertEquals(panel.runButton.ui.javaClass, panel.openButton.ui.javaClass)
                assertEquals(panel.runButton.font.size, panel.search.font.size)
                assertEquals(panel.runButton.font.size, panel.summary.font.size)
                assertTrue(panel.runButton.preferredSize.height >= JBUI.scale(24))
                assertTrue(panel.searchField.preferredSize.width >= JBUI.scale(220))
                render(panel, "$name-empty", 1400)
                panel.update("", snapshot, OriginalView(snapshot, OriginalPhase.ERROR, error = "Actual CLI error"))
                assertTrue(panel.loadButton.preferredSize.width >= panel.loadButton.getFontMetrics(panel.loadButton.font).stringWidth(panel.loadButton.text) + panel.loadButton.insets.left + panel.loadButton.insets.right)
                panel.setSearchVisible(false)
                panel.update("", snapshot, OriginalView(snapshot, OriginalPhase.READY, text, 180))
                awaitView(panel)
                assertEquals(scheme.defaultBackground.rgb, panel.cliView.editor!!.colorsScheme.defaultBackground.rgb)
                assertEquals(scheme.defaultBackground.rgb, panel.findingsList.background.rgb)
                assertTrue(panel.cliView.editor!!.colorsScheme.editorFontSize >= panel.search.font.size)
                assertFalse(panel.searchField.parent.isVisible)
                panel.setSearchVisible(true)
                assertTrue(panel.searchField.parent.isVisible)
                assertFalse(panel.loadButton.isVisible)
                panel.setSearchVisible(false)
                for (height in listOf(180, 200, 230, 300, 500, 800)) {
                    for (width in listOf(520, 1400)) {
                        panel.setSize(width, height)
                        panel.dispatchEvent(java.awt.event.ComponentEvent(panel, java.awt.event.ComponentEvent.COMPONENT_RESIZED))
                        if (panel.locationsToggle.isSelected) panel.diagnosesToggle.doClick()
                        render(panel, "$name-core", width, height)
                        val headerBudget = if (width < JBUI.scale(620) && height > width) 150 else 100
                        assertTrue("Core must retain body height at ${width}x$height", panel.cliView.height >= height - JBUI.scale(headerBudget))
                        if (height <= JBUI.scale(300) || width < JBUI.scale(1000)) assertNull(panel.split.secondComponent)
                    }
                }
                render(panel, "$name-core", 1400)
                assertNotNull(panel.split.secondComponent)
                if (panel.locationsToggle.isSelected) panel.diagnosesToggle.doClick()
                for (height in listOf(180, 230, 300)) {
                    for (width in listOf(520, 1400)) {
                        panel.setSize(width, height)
                        panel.dispatchEvent(java.awt.event.ComponentEvent(panel, java.awt.event.ComponentEvent.COMPONENT_RESIZED))
                        if (!panel.locationsToggle.isSelected) panel.locationsToggle.doClick()
                        render(panel, "$name-locations", width, height)
                        assertEquals(21, panel.findingsModel.size())
                    }
                }
                if (panel.locationsToggle.isSelected) panel.locationsToggle.doClick()
                for ((width, height) in listOf(1280 to 180, 1280 to 240, 1600 to 300, 1600 to 450, 1920 to 600)) {
                    if (panel.locationsToggle.isSelected) panel.diagnosesToggle.doClick()
                    render(panel, "$name-acceptance", width, height)
                    assertEquals(height > 300, panel.split.secondComponent != null)
                    assertTrue(panel.summary.isVisible)
                    if (height <= 300) {
                        panel.locationsToggle.doClick()
                        render(panel, "$name-acceptance-locations", width, height)
                        panel.detailsToggle.doClick()
                        render(panel, "$name-acceptance-details", width, height)
                        assertTrue(panel.findingDetail.width > width - 100)
                        panel.detailsToggle.doClick()
                    }
                }
                if (panel.locationsToggle.isSelected) panel.diagnosesToggle.doClick()
                val oldScale = com.intellij.ui.scale.JBUIScale.scale(1f)
                try {
                    com.intellij.ui.scale.JBUIScale.setUserScaleFactorForTest(1.5f)
                    val scaled = ProblemsPanel(project, Path.of(project.basePath!!), {}, {}, {}, {})
                    Disposer.register(testRootDisposable, scaled)
                    scaled.update("", snapshot, OriginalView(snapshot, OriginalPhase.READY, text))
                    awaitView(scaled)
                    render(scaled, "$name-hidpi", 2100, 300)
                    assertTrue(scaled.runButton.height >= 36)
                    assertTrue(scaled.cliView.height > 150)
                    scaled.locationsToggle.doClick()
                    render(scaled, "$name-hidpi-locations", 2100, 300)
                } finally {
                    com.intellij.ui.scale.JBUIScale.setUserScaleFactorForTest(oldScale)
                }
                val tooltip = javax.swing.JEditorPane().apply {
                    contentType = "text/html"
                    putClientProperty(javax.swing.JEditorPane.HONOR_DISPLAY_PROPERTIES, true)
                    font = SillbeamUi.font()
                    foreground = scheme.defaultForeground; background = scheme.defaultBackground
                    isEditable = false
                    setText(DiagnosticsPresentation.tooltip(report.findings.first()))
                    // Let Swing measure the same HTML width a native popup requests.
                    // Forcing a narrower bitmap would clip CSS-sized content.
                    val naturalWidth = preferredSize.width
                    setSize(naturalWidth, 2000)
                    setSize(naturalWidth, preferredSize.height)
                }
                val tooltipImage = BufferedImage(tooltip.width, tooltip.height, BufferedImage.TYPE_INT_RGB)
                val tooltipGraphics = tooltipImage.createGraphics()
                try { tooltip.paint(tooltipGraphics) } finally { tooltipGraphics.dispose() }
                ImageIO.write(tooltipImage, "png", Path.of(System.getProperty("sillbeam.screenshots")).resolve("hover-$name.png").toFile())
                val valid = Snapshot(Report(true, true, emptyList(), 2, 0), emptyMap(), 100)
                val validText = javaClass.getResource("/cli/valid.txt")!!.readText()
                panel.update("", valid, OriginalView(valid, OriginalPhase.READY, validText, 120))
                awaitView(panel)
                assertNull(panel.split.secondComponent)
                assertFalse(panel.locationsToggle.isVisible)
                render(panel, "$name-valid", 1400)
            }
        } finally {
            if (originalTheme != null) { lafManager.setCurrentUIThemeLookAndFeel(originalTheme); lafManager.updateUI() }
            else UIManager.setLookAndFeel(originalLaf)
            JBColor.setDark(originalDark)
            manager.setGlobalScheme(originalScheme)
            SwingUtilities.updateComponentTreeUI(panel)
        }
    }
}
