package dev.websign.sillbeam

import com.intellij.openapi.editor.colors.EditorColorsManager
import com.intellij.openapi.editor.ex.EditorEx
import com.intellij.openapi.util.Disposer
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.util.ui.UIUtil
import java.awt.image.BufferedImage
import java.nio.file.Files
import java.nio.file.Path
import javax.imageio.ImageIO

class NativeCliViewTest : BasePlatformTestCase() {
    companion object { private val DESCRIPTOR = object : com.intellij.testFramework.LightProjectDescriptor() {} }
    override fun getProjectDescriptor() = DESCRIPTOR
    private fun awaitView(view: NativeCliView) {
        // Let queued IDE work acquire the write-intent lock while the test waits.
        PlatformTestUtil.waitWithEventsDispatching(
            { "Native CLI view did not finish" }, { view.isReady }, 10, {})
    }
    fun testRapidPresentationReplacementAndDisposalCannotRestoreStaleDocument() {
        val view = NativeCliView(project)
        Disposer.register(testRootDisposable, view)
        val old = javaClass.getResource("/cli/multiple.txt")!!.readText()
        val current = javaClass.getResource("/cli/corrected.txt")!!.readText()
        view.showOutput(old); view.showOutput(current)
        awaitView(view)
        assertEquals(current, view.editor!!.document.text)
        assertTrue(view.editor!!.isViewer)
        view.showOutput(old); view.showOutput("")
        UIUtil.dispatchAllInvocationEvents()
        assertNull(view.editor)
        view.showOutput(old)
        Disposer.dispose(view)
        UIUtil.dispatchAllInvocationEvents()
        assertNull(view.editor)
    }
    fun testEditorUsesNativeLightAndDarkSchemeColorsWithoutChangingCoreText() {
        val view = NativeCliView(project)
        Disposer.register(testRootDisposable, view)
        val text = javaClass.getResource("/cli/cycle.txt")!!.readText()
        view.showOutput(text); awaitView(view)
        val schemes = EditorColorsManager.getInstance().allSchemes
        val light = schemes.maxBy { it.defaultBackground.red + it.defaultBackground.green + it.defaultBackground.blue }
        val dark = schemes.minBy { it.defaultBackground.red + it.defaultBackground.green + it.defaultBackground.blue }
        assertTrue(light.defaultBackground != dark.defaultBackground)
        for (scheme in listOf(light, dark)) {
            (view.editor as EditorEx).colorsScheme = scheme
            assertEquals(scheme.defaultBackground, view.editor!!.colorsScheme.defaultBackground)
            assertEquals(scheme.defaultForeground, view.editor!!.colorsScheme.defaultForeground)
            assertEquals(text, view.editor!!.document.text)
            assertTrue(view.layout!!.sections.any { it.title.endsWith("IMPORTANT CONTEXT") })
        }
    }
    fun testRenderRealCoreMainViewAtNarrowAndWideWidths() {
        val panel = ProblemsPanel(project, Path.of(project.basePath!!), {}, {}, {}, {})
        Disposer.register(testRootDisposable, panel)
        val report = ReportParser.parse(javaClass.getResource("/reports/multiple.json")!!.readText().replace("__PROJECT__", project.basePath!!), 1)
        val snapshot = Snapshot(report, emptyMap(), 165)
        val text = javaClass.getResource("/cli/multiple.txt")!!.readText()
        panel.update("", snapshot, OriginalView(snapshot, OriginalPhase.READY, text, 180))
        awaitView(panel.cliView)
        val output = Path.of(System.getProperty("sillbeam.screenshots"))
        Files.createDirectories(output)
        fun layout(component: java.awt.Container) {
            component.doLayout()
            component.components.filterIsInstance<java.awt.Container>().forEach(::layout)
        }
        for (width in listOf(520, 1400)) {
            panel.setSize(width, 840)
            panel.dispatchEvent(java.awt.event.ComponentEvent(panel, java.awt.event.ComponentEvent.COMPONENT_RESIZED))
            assertEquals(width >= 1000, panel.split.secondComponent != null)
            layout(panel)
            UIUtil.dispatchAllInvocationEvents()
            layout(panel)
            val image = BufferedImage(width, 840, BufferedImage.TYPE_INT_RGB)
            val graphics = image.createGraphics()
            try { panel.paint(graphics) } finally { graphics.dispose() }
            ImageIO.write(image, "png", output.resolve("core-main-$width.png").toFile())
            assertTrue(panel.cliView.width > 0)
            assertEquals(text, panel.cliView.editor!!.document.text)
        }
    }
    fun testLatestSearchAndLargeFoldToggleRemainCurrent() {
        val view = NativeCliView(project)
        Disposer.register(testRootDisposable, view)
        val text = javaClass.getResource("/cli/multiple.txt")!!.readText().repeat(40)
        view.showOutput(text); awaitView(view)
        assertTrue(view.editor!!.foldingModel.allFoldRegions.size > 64)
        view.setOriginalMode(true)
        val foldDeadline = System.nanoTime() + 5_000_000_000L
        while (view.editor!!.foldingModel.allFoldRegions.any { !it.isExpanded } && System.nanoTime() < foldDeadline) {
            UIUtil.dispatchAllInvocationEvents(); Thread.sleep(10)
        }
        assertTrue(view.editor!!.foldingModel.allFoldRegions.all { it.isExpanded })
        view.find("WHAT IS WRONG"); view.find("POSSIBLE NEXT STEPS")
        val searchDeadline = System.nanoTime() + 5_000_000_000L
        while (view.editor!!.selectionModel.selectedText != "POSSIBLE NEXT STEPS" && System.nanoTime() < searchDeadline) {
            UIUtil.dispatchAllInvocationEvents(); Thread.sleep(10)
        }
        UIUtil.dispatchAllInvocationEvents()
        assertEquals("POSSIBLE NEXT STEPS", view.editor!!.selectionModel.selectedText)
        view.setOriginalMode(false)
        view.showOutput("")
        UIUtil.dispatchAllInvocationEvents()
        assertNull(view.editor)
    }

    fun testPresentationFlowsOnlyWhitespaceAndOriginalModeRestoresEveryHardBreak() {
        val view = NativeCliView(project)
        Disposer.register(testRootDisposable, view)
        val text = "    WHAT IS WRONG\n      Original Core paragraph\n      continues at terminal width.\n\n    POSSIBLE NEXT STEPS\n      1. Original hint\n      continues here.\n      2. Separate hint\n\n    ORIGINAL FINDINGS\n      Unchanged evidence\n"
        view.showOutput(text); awaitView(view)
        val editor = view.editor!!
        val first = text.indexOf("Original Core paragraph")
        val second = text.indexOf("continues at")
        assertEquals("Prose continuation should share its visual line", editor.offsetToVisualPosition(first).line, editor.offsetToVisualPosition(second).line)
        assertEquals(text, editor.document.text)
        val evidence = text.indexOf("Unchanged evidence")
        assertTrue(editor.foldingModel.allFoldRegions.none { it.startOffset < evidence && it.endOffset > evidence && it.placeholderText == " " })
        view.setOriginalMode(true)
        assertTrue(editor.offsetToVisualPosition(first).line < editor.offsetToVisualPosition(second).line)
        assertEquals(text, editor.document.text)
        view.setOriginalMode(false)
        assertEquals(editor.offsetToVisualPosition(first).line, editor.offsetToVisualPosition(second).line)
    }

    fun testExplicitSectionNavigationWinsOverBatchedInitialPositioning() {
        val view = NativeCliView(project)
        Disposer.register(testRootDisposable, view)
        view.setSize(1200, 500)
        var selectedOffset = -1
        view.addContainerListener(object : java.awt.event.ContainerAdapter() {
            override fun componentAdded(event: java.awt.event.ContainerEvent?) {
                com.intellij.openapi.application.ApplicationManager.getApplication().invokeLater {
                    if (view.editor != null && !view.isReady && selectedOffset < 0) {
                        view.nextSection()
                        selectedOffset = view.editor!!.caretModel.offset
                    }
                }
            }
        })
        view.showOutput(javaClass.getResource("/cli/multiple.txt")!!.readText().repeat(40))
        awaitView(view)
        assertTrue("Navigation must occur while decoration is pending", selectedOffset >= 0)
        assertEquals("An explicit choice must not be replaced by automatic scrolling", selectedOffset, view.editor!!.caretModel.offset)
    }

    fun testInitialExplanationUsesLaidOutNativeEditorGeometry() {
        val view = NativeCliView(project)
        Disposer.register(testRootDisposable, view)
        view.setSize(1280, 180)
        view.showOutput(javaClass.getResource("/cli/portrait-statistics.txt")!!.readText())
        awaitView(view)
        fun layout(c: java.awt.Container) { c.doLayout(); c.components.filterIsInstance<java.awt.Container>().forEach(::layout) }
        layout(view); UIUtil.dispatchAllInvocationEvents(); layout(view)
        val editor = view.editor!!
        val first = view.layout!!.sections.first { it.title == "WHAT IS WRONG" }.start
        val expected = editor.offsetToXY(first).y
        val actual = editor.scrollingModel.visibleArea.y
        assertTrue("Initial explanation must not leave old clipped header lines: $actual vs $expected", kotlin.math.abs(actual - expected) < editor.lineHeight)
    }

}
