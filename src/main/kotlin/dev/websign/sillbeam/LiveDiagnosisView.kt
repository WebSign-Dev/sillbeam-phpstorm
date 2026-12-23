package dev.websign.sillbeam

import com.intellij.icons.AllIcons
import com.intellij.openapi.Disposable
import com.intellij.openapi.application.ApplicationManager
import com.intellij.ui.components.JBScrollPane
import com.intellij.ui.components.JBTextArea
import com.intellij.util.concurrency.AppExecutorUtil
import com.intellij.util.ui.JBUI
import com.intellij.util.ui.UIUtil
import java.awt.*
import javax.swing.*

/** Native wrapping vertical flow. Width belongs to the viewport; height belongs to the text. */
internal class DiagnosisColumn(private val textColumns: Int? = null) : JPanel(), Scrollable {
    init { layout = object : LayoutManager {
        override fun addLayoutComponent(name: String?, c: Component?) {}
        override fun removeLayoutComponent(c: Component?) {}
        override fun minimumLayoutSize(parent: Container) = Dimension(0, 0)
        override fun preferredLayoutSize(parent: Container): Dimension = measure(false)
        override fun layoutContainer(parent: Container) { measure(true) }
    }; isOpaque = false }
    private fun measure(place: Boolean): Dimension {
        val target = (width.takeIf { it > 0 } ?: parent?.width?.takeIf { it > 0 } ?: JBUI.scale(600))
        val fullWidth = maxOf(1, target - insets.left - insets.right)
        val available = textColumns?.let { minOf(fullWidth, getFontMetrics(SillbeamUi.font()).charWidth('m') * it) } ?: fullWidth
        var y = insets.top
        components.filter { it.isVisible }.forEach { c ->
            c.setSize(available, Short.MAX_VALUE.toInt())
            if (c is Container) c.doLayout()
            val h = c.preferredSize.height
            if (place) c.setBounds(insets.left, y, available, h)
            y += h
        }
        return Dimension(target, y + insets.bottom)
    }
    override fun getPreferredScrollableViewportSize() = preferredSize
    override fun getScrollableTracksViewportWidth() = true
    override fun getScrollableTracksViewportHeight() = false
    override fun getScrollableUnitIncrement(r: Rectangle, orientation: Int, direction: Int) = getFontMetrics(SillbeamUi.font()).height
    override fun getScrollableBlockIncrement(r: Rectangle, orientation: Int, direction: Int) = maxOf(1, r.height - getScrollableUnitIncrement(r, orientation, direction))
}
internal class DiagnosisText(value: String, val emphasis: Boolean = false, val secondary: Boolean = false, private val title: Boolean = false) : JBTextArea(value) {
    init {
        isEditable = false; isOpaque = false; lineWrap = true; wrapStyleWord = true; isFocusable = true
        // Read-only paragraphs must not each scroll their own caret into the viewport on layout.
        caret = object : javax.swing.text.DefaultCaret() {
            override fun adjustVisibility(rectangle: Rectangle) { if (this@DiagnosisText.isFocusOwner) super.adjustVisibility(rectangle) }
        }.apply { updatePolicy = javax.swing.text.DefaultCaret.NEVER_UPDATE }
        getAccessibleContext().accessibleName = value; refreshTheme()
    }
    fun refreshTheme() { font = if (title) SillbeamUi.titleFont() else if (emphasis) SillbeamUi.font().deriveFont(Font.BOLD) else SillbeamUi.font(); foreground = if (secondary) UIUtil.getContextHelpForeground() else SillbeamUi.contentForeground }
    override fun getPreferredSize(): Dimension {
        val w = maxOf(1, width.takeIf { it > 0 } ?: parent?.width ?: JBUI.scale(600))
        setSize(w, Short.MAX_VALUE.toInt())
        return super.getPreferredSize().apply { width = w }
    }
}
class DiagnosisCard internal constructor(val group: PresentedDiagnosis, label: (String, Array<out Any>) -> String) : JPanel(BorderLayout()) {
    val backgroundToggle = JToggleButton(label("live.background", emptyArray()))
    val findingsToggle = JToggleButton(label("live.findings", arrayOf(group.findings.size)))
    val technicalToggle = JToggleButton(label("technical", emptyArray()))
    val backgroundContent: JPanel = DiagnosisColumn()
    val findingsContent: JPanel = DiagnosisColumn()
    val technicalContent: JPanel = DiagnosisColumn()
    internal val body = DiagnosisColumn(100)
    init {
        isOpaque = false
        border = javax.swing.BorderFactory.createCompoundBorder(JBUI.Borders.customLine(com.intellij.ui.JBColor.border(), 0, 0, 1, 0), JBUI.Borders.empty(8, 12, 8, 12))
        add(body, BorderLayout.CENTER)
    }
}

/** Uses Core prose verbatim. No diagnosis inference, solution synthesis, or subprocess work. */
class LiveDiagnosisView(
    private val navigate: (Snapshot, Finding) -> Unit,
    private val openFile: (Snapshot, String) -> Unit,
    private val label: (String, Array<out Any>) -> String = { key, args -> SillbeamBundle.message(key, *args) },
) : JPanel(BorderLayout()), Disposable {
    var onContentSizeChanged: () -> Unit = {}
    private val column = DiagnosisColumn()
    internal fun preferredContentHeight(availableWidth: Int): Int {
        column.setSize(maxOf(1, availableWidth - scroll.insets.left - scroll.insets.right), column.height)
        return column.preferredSize.height + scroll.insets.top + scroll.insets.bottom + 2
    }
    val scroll = JBScrollPane(column).apply { border = JBUI.Borders.empty(); horizontalScrollBarPolicy = ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER }
    private val mutableCards = mutableListOf<DiagnosisCard>()
    val cards: List<DiagnosisCard> get() = mutableCards.toList()
    @Volatile private var owner: Snapshot? = null
    @Volatile private var disposed = false
    private val fileButtons = mutableListOf<Pair<String, JButton>>()
    private fun text(key: String, vararg args: Any) = label(key, args)
    init { add(scroll, BorderLayout.CENTER); applyTheme() }
    private fun paragraph(parent: JPanel, value: String?, bold: Boolean = false, secondary: Boolean = false, title: Boolean = false) {
        if (value.isNullOrEmpty()) return
        parent.add(DiagnosisText(value, bold, secondary, title).apply { border = JBUI.Borders.empty(2, 0, 4, 0) })
    }
    private fun section(parent: JPanel, title: String, value: String?) {
        if (value.isNullOrEmpty()) return
        paragraph(parent, title, true); paragraph(parent, value)
    }
    private fun caution(parent: JPanel, value: String?) {
        if (value.isNullOrEmpty()) return
        val warning = DiagnosisColumn().apply { border = JBUI.Borders.empty(3, 8, 4, 0) }
        paragraph(warning, text("live.caution"), true); paragraph(warning, value)
        warning.border = javax.swing.BorderFactory.createCompoundBorder(JBUI.Borders.customLine(SillbeamUi.warningForeground, 0, 2, 0, 0), warning.border)
        parent.add(warning)
    }
    private fun disclosure(parent: JPanel, toggle: JToggleButton, content: JPanel) {
        toggle.horizontalAlignment = SwingConstants.LEFT
        toggle.isContentAreaFilled = false
        toggle.border = JBUI.Borders.empty(4, 0)
        toggle.icon = AllIcons.General.ArrowRight
        toggle.selectedIcon = AllIcons.General.ArrowDown
        toggle.accessibleContext.accessibleName = toggle.text
        SillbeamUi.control(toggle)
        content.isVisible = false
        toggle.addActionListener { content.isVisible = toggle.isSelected; column.revalidate(); revalidate(); onContentSizeChanged(); repaint() }
        parent.add(toggle); parent.add(content)
    }
    private fun fileRow(snapshot: Snapshot, parent: JPanel, path: String) {
        val row = JPanel(BorderLayout(JBUI.scale(8), 0)).apply { isOpaque = false; border = JBUI.Borders.empty(1, 0) }
        val displayPath = path.replace('\\', '/')
        val name = displayPath.substringAfterLast('/')
        val parentPath = displayPath.substringBeforeLast('/', "")
        val label = if (parentPath.isEmpty()) name else "$name — $parentPath"
        val button = JButton(label, com.intellij.openapi.fileTypes.FileTypeManager.getInstance().getFileTypeByFileName(name).icon).apply {
            putClientProperty("html.disable", true)
            toolTipText = path; accessibleContext.accessibleName = text("live.open.named", path)
            isEnabled = false; SillbeamUi.control(this)
            horizontalAlignment = SwingConstants.LEFT
            isContentAreaFilled = false; isBorderPainted = false
            border = JBUI.Borders.empty(3, 0)
            addActionListener { if (!disposed && owner === snapshot) openFile(snapshot, path) }
        }
        fileButtons.add(path to button)
        row.add(button, BorderLayout.CENTER); parent.add(row)
    }
    fun showSnapshot(snapshot: Snapshot?) {
        if (disposed || owner === snapshot) return
        owner = snapshot
        column.removeAll(); mutableCards.clear(); fileButtons.clear()
        val data = snapshot?.report?.coreData
        if (data != null) {
            when (data.exportState.status) {
                "partial" -> paragraph(column, text("live.partial"), true)
                "unavailable" -> paragraph(column, text("live.unavailable"), true)
            }
            if (data.completeness.diagnostics != "complete") paragraph(column, text("live.incomplete"))
            if (data.diagnostics.findings.any { it.diagnosisId == null }) paragraph(column, text("live.unassigned"))
            if (data.errors.any { it.code == "export.path_unavailable" }) paragraph(column, text("live.paths.unavailable"))
            val locale = data.i18n.includedLocales.first()
            data.errors.map { error -> text("live.issue", text("live.domain.${error.domain}"), CoreData.translation(error.translations, locale)?.message ?: error.code) }.distinct().forEach { paragraph(column, it) }
            val groups = CoreDiagnosisPresentation.present(data)
            if (groups.isEmpty() && data.completeness.diagnostics == "complete") paragraph(column, text("live.empty"))
            groups.forEach { group ->
                val card = DiagnosisCard(group, label)
                mutableCards.add(card)
                paragraph(card.body, group.title, bold = true, title = true)
                val metadata = listOf(group.category?.takeIf { it.isNotEmpty() } ?: text("live.basis.${group.basis}"), text("live.severity.${group.severity}")) +
                    listOfNotNull(group.modules.takeIf { it.isNotEmpty() }?.let { text("live.modules") + ": " + it.joinToString(", ") })
                paragraph(card.body, metadata.joinToString(" · "), secondary = true)
                val resolution = group.resolution
                if (resolution != null) {
                    paragraph(card.body, text("live.resolution.${resolution.kind}"), true)
                    resolution.steps.forEachIndexed { i, step ->
                        val row = JPanel(BorderLayout(JBUI.scale(6), 0)).apply { isOpaque = false; border = JBUI.Borders.empty(2, 0) }
                        row.add(JLabel("${i + 1}.").apply { font = SillbeamUi.font(); verticalAlignment = SwingConstants.TOP }, BorderLayout.WEST)
                        row.add(DiagnosisText(step.ifEmpty { " " }), BorderLayout.CENTER); card.body.add(row)
                    }
                    caution(card.body, group.caution)
                } else paragraph(card.body, text("live.no.resolution"), secondary = true)
                if (group.files.isNotEmpty()) {
                    paragraph(card.body, text("live.files"), true)
                    group.files.forEach { fileRow(snapshot, card.body, it) }
                }
                section(card.body, text("live.configuration"), resolution?.configuration?.distinct()?.joinToString("\n"))
                section(card.backgroundContent, text("live.problem"), group.problem)
                section(card.backgroundContent, text("live.impact"), group.impact)
                if (resolution == null) caution(card.backgroundContent, group.caution)
                group.findings.forEach { finding ->
                    paragraph(card.findingsContent, finding.message)
                    paragraph(card.findingsContent, finding.detail?.problem)
                    if (finding.detail?.caution == true) caution(card.findingsContent, finding.detail.impact) else paragraph(card.findingsContent, finding.detail?.impact)
                    finding.hint?.takeUnless { it in listOfNotNull(finding.detail?.problem, finding.detail?.impact) + resolution?.steps.orEmpty() }?.let { paragraph(card.findingsContent, it) }
                    val reported = snapshot.report.findings.getOrNull(finding.index.toInt())
                    if (finding.location != null && reported != null) {
                        card.findingsContent.add(JButton("${finding.location.path}:${finding.location.line}", AllIcons.Actions.EditSource).apply {
                            putClientProperty("html.disable", true); horizontalAlignment = SwingConstants.LEFT
                            toolTipText = text("open"); SillbeamUi.control(this)
                            addActionListener { if (!disposed && owner === snapshot) navigate(snapshot, reported) }
                        })
                    }
                }
                section(card.technicalContent, text("live.id"), group.id)
                section(card.technicalContent, text("live.rules"), group.ruleCodes.joinToString(", "))
                section(card.technicalContent, text("live.identities"), group.moduleIdentities.joinToString("\n"))
                section(card.technicalContent, text("live.descriptors"), group.descriptors.entries.joinToString("\n") { "${it.key}: ${it.value}" })
                resolution?.let { section(card.technicalContent, text("live.resolution.id"), it.id) }
                disclosure(card.body, card.backgroundToggle, card.backgroundContent)
                disclosure(card.body, card.findingsToggle, card.findingsContent)
                disclosure(card.body, card.technicalToggle, card.technicalContent)
                column.add(card)
            }
            verifyFiles(snapshot)
        }
        applyTheme(); column.revalidate(); revalidate(); repaint()
        scroll.verticalScrollBar.value = 0
        ApplicationManager.getApplication().invokeLater { if (!disposed && owner === snapshot) scroll.viewport.viewPosition = Point(0, 0) }
    }
    fun focusDiagnosis(snapshot: Snapshot, id: String) {
        if (disposed || owner !== snapshot) return
        val card = mutableCards.firstOrNull { it.group.id == id } ?: return
        ApplicationManager.getApplication().invokeLater {
            if (!disposed && owner === snapshot) {
                card.isFocusable = true
                card.requestFocusInWindow()
                card.scrollRectToVisible(Rectangle(0, 0, card.width, minOf(card.height, scroll.viewport.height)))
            }
        }
    }
    private fun verifyFiles(snapshot: Snapshot) {
        val root = snapshot.application?.root ?: return
        val paths = fileButtons.map { it.first }.distinct()
        AppExecutorUtil.getAppExecutorService().execute {
            val available = paths.filter { path -> if (disposed || owner !== snapshot) return@execute else Locations.resolve(root, path) != null }.toSet()
            ApplicationManager.getApplication().invokeLater {
                if (!disposed && owner === snapshot) fileButtons.forEach { (path, button) -> button.isEnabled = path in available }
            }
        }
    }
    fun applyTheme() {
        background = SillbeamUi.contentBackground
        SillbeamUi.surface(column); SillbeamUi.surface(scroll); SillbeamUi.surface(scroll.viewport)
        fun apply(component: Component) {
            when (component) {
                is DiagnosisText -> component.refreshTheme()
                is AbstractButton -> { SillbeamUi.control(component); if (component is JToggleButton) component.foreground = SillbeamUi.contentForeground }
                is JLabel -> { component.font = SillbeamUi.font(); component.foreground = SillbeamUi.contentForeground }
            }
            if (component is Container) component.components.forEach(::apply)
        }
        apply(column); column.revalidate(); onContentSizeChanged(); repaint()
    }
    override fun dispose() { disposed = true; owner = null; column.removeAll(); mutableCards.clear(); fileButtons.clear() }
}
