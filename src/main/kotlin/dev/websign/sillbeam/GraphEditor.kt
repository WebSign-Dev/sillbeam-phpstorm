package dev.websign.sillbeam

import com.intellij.openapi.fileEditor.*
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.openapi.util.UserDataHolderBase
import com.intellij.openapi.fileTypes.PlainTextFileType
import com.intellij.testFramework.LightVirtualFile
import com.intellij.ui.components.JBScrollPane
import com.intellij.openapi.util.IconLoader
import com.intellij.util.concurrency.AppExecutorUtil
import com.intellij.openapi.application.ApplicationManager
import com.intellij.util.ui.JBUI
import java.awt.*
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.beans.PropertyChangeListener
import javax.swing.*

class SillbeamGraphFile(val graph: CoreGraph) : LightVirtualFile("Sillbeam Graph.svg", PlainTextFileType.INSTANCE, "") {
    init { isWritable = false }
}
class SillbeamGraphEditorProvider : FileEditorProvider, com.intellij.openapi.project.DumbAware {
    override fun accept(project: Project, file: VirtualFile) = file is SillbeamGraphFile
    override fun createEditor(project: Project, file: VirtualFile): FileEditor = SillbeamGraphEditor(file as SillbeamGraphFile)
    override fun getEditorTypeId() = "sillbeam-core-graph"
    override fun getPolicy() = FileEditorPolicy.HIDE_DEFAULT_EDITOR
}
class SillbeamGraphEditor(private val file: SillbeamGraphFile) : UserDataHolderBase(), FileEditor {
    private val panel = JPanel(BorderLayout())
    val zoom = JComboBox(arrayOf("75%", "100%", "200%"))
    val status = JLabel(SillbeamBundle.message("tools.loading"))
    @Volatile private var disposed = false
    private var image: Image? = null
    private val canvas: JPanel = object : JPanel(), Scrollable {
        override fun paintComponent(g: Graphics) {
            super.paintComponent(g)
            image?.let { g.drawImage(it, 0, 0, width, height, this) }
        }
        override fun getPreferredSize(): Dimension {
            val source = image ?: return Dimension(1, 1)
            val factor = when (zoom.selectedIndex) { 0 -> 0.75; 2 -> 2.0; else -> 1.0 }
            val width = maxOf(1, (scroll.viewport.extentSize.width * factor).toInt())
            return Dimension(width, maxOf(1, (width.toDouble() * source.getHeight(this) / source.getWidth(this)).toInt()))
        }
        override fun getPreferredScrollableViewportSize(): Dimension = preferredSize
        // Keep the selected zoom and SVG aspect ratio even when the image is
        // smaller than the viewport; JPanel alone stretches to fill that space.
        override fun getScrollableTracksViewportWidth() = false
        override fun getScrollableTracksViewportHeight() = false
        override fun getScrollableUnitIncrement(visible: Rectangle, orientation: Int, direction: Int) = JBUI.scale(16)
        override fun getScrollableBlockIncrement(visible: Rectangle, orientation: Int, direction: Int) =
            maxOf(1, (if (orientation == SwingConstants.HORIZONTAL) visible.width else visible.height) - JBUI.scale(16))
    }
    val scroll: JBScrollPane = JBScrollPane(canvas)
    init {
        canvas.isOpaque = true; SillbeamUi.surface(canvas)
        canvas.isFocusable = true; canvas.accessibleContext.accessibleName = SillbeamBundle.message("tools.graph.title")
        zoom.selectedIndex = 1; zoom.accessibleContext.accessibleName = SillbeamBundle.message("tools.graph.zoom")
        zoom.addActionListener { canvas.revalidate(); canvas.repaint() }
        scroll.viewport.addComponentListener(object : ComponentAdapter() { override fun componentResized(e: ComponentEvent?) { canvas.revalidate() } })
        val controls = JPanel(FlowLayout(FlowLayout.LEADING)).apply {
            border = JBUI.Borders.empty(2, 6); add(JLabel(SillbeamBundle.message("tools.graph.zoom"))); add(zoom); add(status)
        }
        panel.add(controls, BorderLayout.NORTH); panel.add(scroll, BorderLayout.CENTER)
        AppExecutorUtil.getAppExecutorService().execute {
            try {
                GraphSvg.validate(file.graph.svg)
                // Use the public icon API; SVGLoader is an internal SDK class.
                // The validated, bounded SVG is materialized only for this load.
                val temporary = java.nio.file.Files.createTempFile("sillbeam-graph-", ".svg")
                val loaded = try {
                    java.nio.file.Files.writeString(temporary, file.graph.svg, Charsets.UTF_8)
                    val icon = checkNotNull(IconLoader.findIcon(temporary.toUri().toURL(), false))
                    // Resolve before any default-scale size/paint access so HiDPI
                    // cannot multiply GraphSvg's validated native pixel budget.
                    checkNotNull(IconLoader.toImage(icon, com.intellij.ui.scale.ScaleContext.createIdentity()))
                } finally {
                    java.nio.file.Files.deleteIfExists(temporary)
                }
                ApplicationManager.getApplication().invokeLater {
                    if (!disposed) {
                        image = loaded
                        status.text = SillbeamBundle.message("tools.graph.exit.${file.graph.exitCode}")
                        canvas.revalidate(); canvas.repaint()
                    }
                }
            } catch (_: Exception) {
                ApplicationManager.getApplication().invokeLater { if (!disposed) status.text = SillbeamBundle.message("tools.graph.render.error") }
            }
        }
    }
    override fun getComponent(): JComponent = panel
    override fun getPreferredFocusedComponent(): JComponent = canvas
    override fun getName() = SillbeamBundle.message("tools.graph.title")
    override fun setState(state: FileEditorState) {}
    override fun isModified() = false
    override fun isValid() = !disposed
    override fun addPropertyChangeListener(listener: PropertyChangeListener) {}
    override fun removePropertyChangeListener(listener: PropertyChangeListener) {}
    override fun getFile(): VirtualFile = file
    override fun dispose() { disposed = true; image?.flush(); image = null }
}
