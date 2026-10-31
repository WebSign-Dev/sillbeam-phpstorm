package dev.websign.sillbeam

import com.intellij.openapi.Disposable
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.EditorFactory
import com.intellij.openapi.editor.colors.EditorColorsManager
import com.intellij.openapi.editor.ScrollType
import com.intellij.openapi.editor.ex.EditorEx
import com.intellij.openapi.editor.markup.HighlighterLayer
import com.intellij.openapi.editor.markup.HighlighterTargetArea
import com.intellij.openapi.editor.markup.TextAttributes
import com.intellij.openapi.project.Project
import com.intellij.util.concurrency.AppExecutorUtil
import java.awt.BorderLayout
import java.awt.Font
import java.util.concurrent.Future
import java.util.concurrent.atomic.AtomicLong
import javax.swing.JPanel

/** Read-only native IDE editor. Text preparation never runs on the UI thread. */
class NativeCliView(private val project: Project) : JPanel(BorderLayout()), Disposable {
    var editor: Editor? = null; private set
    var layout: CliTextLayout? = null; private set
    var isReady = false; private set
    private var originalMode = false
    private var initialPositionPending = false
    private var requestedText = ""
    private var pending: Future<*>? = null
    private val generation = AtomicLong()
    private val searchGeneration = AtomicLong()
    private val foldGeneration = AtomicLong()
    @Volatile private var disposed = false

    init {
        SillbeamUi.surface(this); border = com.intellij.util.ui.JBUI.Borders.empty(6, 10)
        addComponentListener(object : java.awt.event.ComponentAdapter() {
            override fun componentResized(event: java.awt.event.ComponentEvent?) { showInitialExplanation() }
        })
    }
    fun applyTheme() {
        SillbeamUi.surface(this)
        val viewer = editor as? EditorEx ?: return
        val scheme = EditorColorsManager.getInstance().globalScheme.clone() as com.intellij.openapi.editor.colors.EditorColorsScheme
        scheme.editorFontName = if (originalMode) scheme.consoleFontName else SillbeamUi.font().family
        scheme.editorFontSize = maxOf(scheme.consoleFontSize, SillbeamUi.font().size)
        scheme.lineSpacing = maxOf(scheme.consoleLineSpacing, 1.2f)
        val foldKey = com.intellij.openapi.editor.colors.EditorColors.FOLDED_TEXT_ATTRIBUTES
        scheme.setAttributes(foldKey, TextAttributes(scheme.getAttributes(foldKey)?.foregroundColor ?: scheme.defaultForeground, null, null, null, Font.PLAIN))
        viewer.colorsScheme = scheme
        revalidate(); repaint()
    }
    fun showOutput(text: String) {
        if (disposed || requestedText == text) return
        requestedText = text
        val token = generation.incrementAndGet()
        searchGeneration.incrementAndGet(); foldGeneration.incrementAndGet()
        pending?.cancel(true)
        isReady = false
        initialPositionPending = true
        releaseEditor()
        layout = null
        if (text.isEmpty()) { revalidate(); repaint(); return }
        pending = AppExecutorUtil.getAppExecutorService().submit {
            try {
                val prepared = CliTextLayout.prepare(text)
                val document = EditorFactory.getInstance().createDocument(text)
                document.setReadOnly(true)
                ApplicationManager.getApplication().invokeLater {
                    if (disposed || project.isDisposed || generation.get() != token) return@invokeLater
                    val viewer = EditorFactory.getInstance().createViewer(document, project)
                    editor = viewer; layout = prepared
                    applyTheme()
                    viewer.settings.apply {
                        isUseSoftWraps = true
                        isCaretRowShown = false
                        isLineNumbersShown = false
                        isLineMarkerAreaShown = false
                        isFoldingOutlineShown = !originalMode
                        isRightMarginShown = false
                        isIndentGuidesShown = false
                    }
                    (viewer as? EditorEx)?.setHorizontalScrollbarVisible(false)
                    viewer.contentComponent.accessibleContext.accessibleName = SillbeamBundle.message("search")
                    add(viewer.component, BorderLayout.CENTER)
                    decorate(viewer, prepared, token, 0)
                    revalidate(); repaint()
                }
            } catch (_: java.util.concurrent.CancellationException) {
            }
        }
    }
    private fun decorate(viewer: Editor, prepared: CliTextLayout, token: Long, from: Int) {
        if (disposed || generation.get() != token || editor !== viewer) return
        val total = prepared.sections.size + prepared.proseJoins.size
        val until = minOf(from + 64, total)
        viewer.foldingModel.runBatchFoldingOperation {
            for (index in from until until) {
                if (index < prepared.sections.size) {
                    val section = prepared.sections[index]
                    viewer.markupModel.addRangeHighlighter(section.start, section.end, HighlighterLayer.ADDITIONAL_SYNTAX,
                        TextAttributes(null, null, null, null, Font.BOLD), HighlighterTargetArea.EXACT_RANGE)
                    section.foldEnd?.let { end ->
                        viewer.foldingModel.addFoldRegion(section.start, end, "${section.title} …")?.isExpanded = originalMode
                    }
                } else {
                    val join = prepared.proseJoins[index - prepared.sections.size]
                    viewer.foldingModel.addFoldRegion(join.first, join.last + 1, " ")?.isExpanded = originalMode
                }
            }
        }
        if (until < total) ApplicationManager.getApplication().invokeLater { decorate(viewer, prepared, token, until) }
        else { isReady = true; showInitialExplanation() }
    }
    private fun showInitialExplanation() {
        val viewer = editor ?: return
        if (!isReady || !initialPositionPending || width <= 0 || height <= 0) return
        val first = if (originalMode) 0 else layout?.sections?.firstOrNull {
            it.title == "WHAT IS WRONG" || it.title == "! IMPORTANT CONTEXT"
        }?.start ?: 0
        initialPositionPending = false
        viewer.caretModel.moveToOffset(first)
        viewer.scrollingModel.scrollVertically(viewer.offsetToXY(first).y)
    }
    fun setOriginalMode(original: Boolean) {
        originalMode = original
        applyTheme()
        initialPositionPending = true
        val serial = foldGeneration.incrementAndGet()
        editor?.let { viewer ->
            viewer.settings.isFoldingOutlineShown = !original
            applyFoldMode(viewer, viewer.foldingModel.allFoldRegions, serial, 0, original)
            showInitialExplanation()
        }
    }
    private fun applyFoldMode(viewer: Editor, regions: Array<com.intellij.openapi.editor.FoldRegion>, serial: Long, from: Int, expanded: Boolean) {
        if (disposed || editor !== viewer || foldGeneration.get() != serial) return
        val until = minOf(from + 64, regions.size)
        viewer.foldingModel.runBatchFoldingOperation {
            for (index in from until until) if (regions[index].isValid) regions[index].isExpanded = expanded
        }
        if (until < regions.size) ApplicationManager.getApplication().invokeLater { applyFoldMode(viewer, regions, serial, until, expanded) }
    }
    fun find(query: String, backwards: Boolean = false) {
        if (query.isEmpty()) return
        val viewer = editor ?: return
        val text = layout?.text ?: return
        val token = generation.get()
        val searchSerial = searchGeneration.incrementAndGet()
        val selectionStart = viewer.selectionModel.selectionStart
        val selectionEnd = viewer.selectionModel.selectionEnd
        AppExecutorUtil.getAppExecutorService().execute {
            val offset = if (backwards) text.lastIndexOf(query, selectionStart - 1, ignoreCase = true).let { if (it < 0) text.lastIndexOf(query, ignoreCase = true) else it }
                else text.indexOf(query, selectionEnd, ignoreCase = true).let { if (it < 0) text.indexOf(query, ignoreCase = true) else it }
            if (offset >= 0) ApplicationManager.getApplication().invokeLater {
                if (!disposed && generation.get() == token && searchGeneration.get() == searchSerial && editor === viewer) select(offset, offset + query.length)
            }
        }
    }
    fun nextSection(backwards: Boolean = false) {
        searchGeneration.incrementAndGet()
        val viewer = editor ?: return
        val sections = layout?.sections?.filter { it.foldEnd == null } ?: return
        if (sections.isEmpty()) return
        val current = viewer.caretModel.offset
        val target = if (backwards) sections.lastOrNull { it.start < current } ?: sections.last() else sections.firstOrNull { it.start > current } ?: sections.first()
        select(target.start, target.end)
    }
    private fun select(start: Int, end: Int) {
        initialPositionPending = false
        foldGeneration.incrementAndGet()
        val viewer = editor ?: return
        viewer.foldingModel.runBatchFoldingOperation {
            viewer.foldingModel.allFoldRegions.filter { start in it.startOffset until it.endOffset }.forEach { it.isExpanded = true }
        }
        viewer.caretModel.moveToOffset(start)
        viewer.selectionModel.setSelection(start, end)
        viewer.scrollingModel.scrollToCaret(ScrollType.MAKE_VISIBLE)
        viewer.contentComponent.requestFocusInWindow()
    }
    private fun releaseEditor() {
        editor?.let { EditorFactory.getInstance().releaseEditor(it) }
        editor = null
        removeAll()
    }
    override fun dispose() {
        disposed = true; generation.incrementAndGet(); searchGeneration.incrementAndGet(); foldGeneration.incrementAndGet(); pending?.cancel(true)
        requestedText = ""; layout = null; isReady = false
        releaseEditor()
    }
}
