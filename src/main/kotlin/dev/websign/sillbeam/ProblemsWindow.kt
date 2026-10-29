package dev.websign.sillbeam

import com.intellij.openapi.Disposable
import com.intellij.openapi.project.Project
import com.intellij.openapi.wm.ToolWindow
import com.intellij.openapi.wm.ToolWindowFactory
import com.intellij.openapi.wm.ToolWindowManager
import com.intellij.openapi.fileEditor.OpenFileDescriptor
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.ui.JBSplitter
import com.intellij.ui.components.JBList
import com.intellij.ui.components.JBScrollPane
import com.intellij.ui.components.JBTextArea
import com.intellij.ui.content.ContentFactory
import com.intellij.util.concurrency.AppExecutorUtil
import java.awt.BorderLayout
import java.awt.FlowLayout
import java.awt.Font
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.nio.file.Path
import javax.swing.*

/** Native evidence navigation beside an opaque, original Core diagnosis document. */
class ProblemsPanel(
    private val root: Path,
    runCheck: () -> Unit,
    cancel: () -> Unit,
    loadOriginal: () -> Unit,
    private val navigate: (Finding) -> Unit,
) : JPanel(BorderLayout()) {
    val summary = wrappedText("Analysis status")
    val findingsModel = DefaultListModel<Finding>()
    val findingsList = JBList(findingsModel)
    val findingDetail = wrappedText("Selected finding and technical details")
    val originalText = wrappedText("Original Core CLI diagnoses", monospace = true)
    val originalStatus = wrappedText("Original Core CLI status")
    val loadButton = JButton("Load original Core diagnoses").apply { addActionListener { loadOriginal() } }
    val openButton = JButton("Open reported location").apply { addActionListener { openSelection() } }
    val search = JTextField(14).apply { accessibleContext.accessibleName = "Search original Core diagnoses" }
    private val tabs = JTabbedPane()
    private var lastSnapshot: Snapshot? = null
    private var lastOriginalText = ""
    init {
        summary.rows = 2
        add(JPanel(BorderLayout()).apply {
            add(summary, BorderLayout.CENTER)
            add(JPanel(FlowLayout(FlowLayout.LEADING, 4, 0)).apply {
                add(JButton("Run check").apply { addActionListener { runCheck() } })
                add(JButton("Cancel").apply { addActionListener { cancel() } })
            }, BorderLayout.SOUTH)
        }, BorderLayout.NORTH)
        findingsList.selectionMode = ListSelectionModel.SINGLE_SELECTION
        findingsList.accessibleContext.accessibleName = "JSON findings and reported locations"
        findingsList.cellRenderer = object : DefaultListCellRenderer() {
            init { putClientProperty("html.disable", true) }
            override fun getListCellRendererComponent(list: JList<*>?, value: Any?, index: Int, selected: Boolean, focus: Boolean): java.awt.Component {
                val finding = value as Finding
                val label = DiagnosticsPresentation.location(root, finding) + " · ${finding.rule}"
                return super.getListCellRendererComponent(list, label, index, selected, focus).also {
                    toolTipText = finding.description
                }
            }
        }
        findingsList.addListSelectionListener {
            if (!it.valueIsAdjusting) {
                findingDetail.text = findingsList.selectedValue?.let(DiagnosticsPresentation::detail) ?: ""
                findingDetail.caretPosition = 0
                openButton.isEnabled = findingsList.selectedValue?.let { f -> f.file != null && f.line != null } == true
            }
        }
        findingsList.addMouseListener(object : MouseAdapter() {
            override fun mouseClicked(event: MouseEvent) {
                val index = findingsList.locationToIndex(event.point)
                if (event.clickCount == 1 && index >= 0 && findingsList.getCellBounds(index, index)?.contains(event.point) == true) openSelection()
            }
        })
        findingsList.inputMap.put(KeyStroke.getKeyStroke("ENTER"), "openReportedLocation")
        findingsList.actionMap.put("openReportedLocation", object : AbstractAction() {
            override fun actionPerformed(event: java.awt.event.ActionEvent?) { openSelection() }
        })
        openButton.isEnabled = false
        val evidence = JPanel(BorderLayout()).apply {
            add(JBSplitter(true, 0.4f).apply {
                firstComponent = JBScrollPane(findingsList).apply { horizontalScrollBarPolicy = ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER }
                secondComponent = JBScrollPane(findingDetail).apply { horizontalScrollBarPolicy = ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER }
            }, BorderLayout.CENTER)
            add(openButton, BorderLayout.SOUTH)
        }
        val searchBar = JPanel(FlowLayout(FlowLayout.LEADING, 4, 0)).apply {
            add(JLabel("Find:").apply { labelFor = search }); add(search)
            add(JButton("Previous").apply { addActionListener { findText(backwards = true) } })
            add(JButton("Next").apply { addActionListener { findText() } })
        }
        search.addActionListener { findText() }
        val original = JPanel(BorderLayout()).apply {
            add(JPanel(BorderLayout()).apply {
                add(loadButton, BorderLayout.NORTH)
                add(originalStatus, BorderLayout.CENTER)
                add(searchBar, BorderLayout.SOUTH)
            }, BorderLayout.NORTH)
            add(JBScrollPane(originalText).apply { horizontalScrollBarPolicy = ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER }, BorderLayout.CENTER)
        }
        tabs.addTab("Core diagnoses (original CLI)", original)
        tabs.addTab("Findings / locations (JSON)", evidence)
        add(tabs, BorderLayout.CENTER)
    }
    private fun openSelection() {
        val finding = findingsList.selectedValue ?: return
        if (finding.file != null && finding.line != null) navigate(finding)
    }
    private fun findText(backwards: Boolean = false) {
        val query = search.text
        if (query.isEmpty()) return
        val text = originalText.text
        val index = if (backwards) text.lastIndexOf(query, (originalText.selectionStart - 1).coerceAtLeast(-1), ignoreCase = true).let { if (it < 0) text.lastIndexOf(query, ignoreCase = true) else it }
            else text.indexOf(query, originalText.selectionEnd, ignoreCase = true).let { if (it < 0) text.indexOf(query, ignoreCase = true) else it }
        if (index >= 0) { originalText.requestFocusInWindow(); originalText.select(index, index + query.length) }
    }
    fun update(status: String, snapshot: Snapshot?, original: OriginalView) {
        summary.text = DiagnosticsPresentation.summary(status, snapshot)
        if (snapshot !== lastSnapshot) {
            val selected = findingsList.selectedValue
            findingsModel.clear()
            snapshot?.report?.findings?.forEach(findingsModel::addElement)
            if (selected != null && snapshot?.report?.findings?.contains(selected) == true) findingsList.setSelectedValue(selected, true)
            else if (!findingsModel.isEmpty) findingsList.selectedIndex = 0
            else { findingDetail.text = ""; openButton.isEnabled = false }
            lastSnapshot = snapshot
        }
        val current = original.takeIf { snapshot != null && it.owner === snapshot } ?: OriginalView()
        loadButton.isEnabled = snapshot != null && current.phase in setOf(OriginalPhase.NOT_LOADED, OriginalPhase.ERROR)
        loadButton.text = if (current.phase == OriginalPhase.ERROR) "Retry original Core diagnoses" else "Load original Core diagnoses"
        originalStatus.text = when (current.phase) {
            OriginalPhase.NOT_LOADED -> if (snapshot == null) "Run a check to obtain a current result." else "Diagnosis groups, counts and explanations are in the original Core view. Load on demand."
            OriginalPhase.LOADING -> "Loading original Core diagnoses…"
            OriginalPhase.READY -> "Original Core output · ${current.durationMs} ms · Group numbers apply only to this run."
            OriginalPhase.ERROR -> current.error ?: "Core CLI execution failed"
        }
        val output = if (current.phase == OriginalPhase.READY) current.text else ""
        if (output != lastOriginalText) {
            originalText.text = output; originalText.caretPosition = 0; lastOriginalText = output
        }
        search.isEnabled = current.phase == OriginalPhase.READY
    }
    private fun wrappedText(name: String, monospace: Boolean = false): JBTextArea = JBTextArea().apply {
        isEditable = false; lineWrap = true; wrapStyleWord = true
        accessibleContext.accessibleName = name
        if (monospace) font = Font(Font.MONOSPACED, Font.PLAIN, font.size)
    }
}

class ProblemsWindow : ToolWindowFactory {
    override fun createToolWindowContent(project: Project, toolWindow: ToolWindow) {
        val service = project.getService(AnalysisService::class.java)
        val root = Path.of(project.basePath ?: return)
        val panel = ProblemsPanel(root, { service.request() }, { service.cancel() }, { service.requestOriginalDiagnostics() }) { finding ->
            // Resolve disk paths off the UI thread; preserve Core's actual line, never guess one.
            AppExecutorUtil.getAppExecutorService().execute {
                val (path, line) = Locations.navigation(root, finding) ?: return@execute
                ToolWindowManager.getInstance(project).invokeLater {
                    if (!project.isDisposed) {
                        val file = LocalFileSystem.getInstance().findFileByNioFile(path) ?: return@invokeLater
                        OpenFileDescriptor(project, file, line, 0).navigate(true)
                    }
                }
            }
        }
        val update = { panel.update(service.status, service.snapshots.current, service.originalDiagnostics.view) }
        service.onUpdate = update
        update()
        val content = ContentFactory.getInstance().createContent(panel, "", false)
        content.setPreferredFocusableComponent(panel.findingsList)
        content.setDisposer(Disposable { if (service.onUpdate === update) service.onUpdate = null })
        toolWindow.contentManager.addContent(content)
    }
}
