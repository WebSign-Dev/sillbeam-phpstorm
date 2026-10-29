package dev.websign.sillbeam

import com.intellij.openapi.Disposable
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.project.Project
import com.intellij.openapi.wm.ToolWindow
import com.intellij.openapi.wm.ToolWindowFactory
import com.intellij.openapi.wm.ToolWindowManager
import com.intellij.openapi.wm.ex.ToolWindowManagerListener
import com.intellij.openapi.fileEditor.OpenFileDescriptor
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.ui.JBSplitter
import com.intellij.ui.components.JBList
import com.intellij.ui.components.JBScrollPane
import com.intellij.ui.components.JBTextArea
import com.intellij.ui.content.ContentFactory
import com.intellij.util.concurrency.AppExecutorUtil
import com.intellij.util.ui.UIUtil
import com.intellij.util.ui.WrapLayout
import java.awt.BorderLayout
import java.awt.FlowLayout
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.nio.file.Path
import javax.swing.*

/** Core's own readable document is primary; raw evidence is always secondary. */
class ProblemsPanel(
    project: Project,
    private val root: Path,
    runCheck: () -> Unit,
    cancel: () -> Unit,
    private val loadOriginal: () -> Unit,
    private val navigate: (Finding) -> Unit,
) : JPanel(BorderLayout()), Disposable {
    val summary = wrappedText("Architecture status").apply { rows = 2 }
    val cliView = NativeCliView(project)
    val originalStatus = wrappedText("Core diagnosis status").apply { rows = 1 }
    val loadButton = JButton("Load Core diagnoses").apply { addActionListener { loadOriginal() } }
    val referenceToggle = JToggleButton("Original Core Output").apply {
        toolTipText = "Show the same complete Core text with technical sections expanded"
        addActionListener { cliView.setOriginalMode(isSelected) }
    }
    val locationsToggle = JToggleButton("Locations").apply { addActionListener { locationsPreferenceSet = true; updateLocationsLayout() } }
    val technicalToggle = JCheckBox("Technical details").apply { addActionListener { technicalPane.isVisible = isSelected; revalidate() } }
    val search = JTextField(12).apply { accessibleContext.accessibleName = "Find in Core diagnoses" }
    val findingsModel = DefaultListModel<Finding>()
    val findingsList = JBList(findingsModel)
    val findingDetail = wrappedText("Selected original finding and technical evidence")
    val openButton = JButton("Open location").apply { addActionListener { openSelection() } }
    val split = JBSplitter(true, 0.7f)
    private val technicalPane = JBScrollPane(findingDetail).apply { isVisible = false; preferredSize = java.awt.Dimension(200, 160) }
    private val locationsPane = JPanel(BorderLayout())
    private var lastSnapshot: Snapshot? = null
    private var demandedSnapshot: Snapshot? = null
    private var originalPhase = OriginalPhase.NOT_LOADED
    private var active = false
    private var locationsPreferenceSet = false
    private var disposed = false
    init {
        Disposer.register(this, cliView)
        add(JPanel(BorderLayout()).apply {
            add(summary, BorderLayout.NORTH)
            add(JPanel(WrapLayout(FlowLayout.LEADING, 4, 2)).apply {
                add(JButton("Run check").apply { addActionListener { runCheck() } })
                add(JButton("Cancel").apply { addActionListener { cancel() } })
                add(referenceToggle); add(locationsToggle)
            }, BorderLayout.CENTER)
            add(JPanel(BorderLayout()).apply { add(originalStatus, BorderLayout.CENTER); add(loadButton, BorderLayout.EAST) }, BorderLayout.SOUTH)
        }, BorderLayout.NORTH)
        val searchBar = JPanel(WrapLayout(FlowLayout.LEADING, 4, 2)).apply {
            add(JLabel("Find:").apply { labelFor = search }); add(search)
            add(JButton("Previous").apply { addActionListener { cliView.find(search.text, true) } })
            add(JButton("Next").apply { addActionListener { cliView.find(search.text) } })
            add(JButton("Next section").apply { addActionListener { cliView.nextSection() } })
        }
        search.addActionListener { cliView.find(search.text) }
        val main = JPanel(BorderLayout()).apply { add(searchBar, BorderLayout.NORTH); add(cliView, BorderLayout.CENTER) }
        split.firstComponent = main
        add(split, BorderLayout.CENTER)
        findingsList.selectionMode = ListSelectionModel.SINGLE_SELECTION
        findingsList.accessibleContext.accessibleName = "All reported source locations — no inferred diagnosis assignment"
        findingsList.cellRenderer = object : DefaultListCellRenderer() {
            init { putClientProperty("html.disable", true) }
            override fun getListCellRendererComponent(list: JList<*>?, value: Any?, index: Int, selected: Boolean, focus: Boolean): java.awt.Component {
                val finding = value as Finding
                return super.getListCellRendererComponent(list, DiagnosticsPresentation.location(root, finding), index, selected, focus).also { toolTipText = finding.message }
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
        locationsPane.add(JLabel("Reported locations — all findings"), BorderLayout.NORTH)
        locationsPane.add(JBScrollPane(findingsList).apply { horizontalScrollBarPolicy = ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER }, BorderLayout.CENTER)
        locationsPane.add(JPanel(BorderLayout()).apply {
            add(JPanel(FlowLayout(FlowLayout.LEADING, 4, 2)).apply { add(openButton); add(technicalToggle) }, BorderLayout.NORTH)
            add(technicalPane, BorderLayout.CENTER)
        }, BorderLayout.SOUTH)
        addComponentListener(object : ComponentAdapter() { override fun componentResized(event: ComponentEvent?) { updateLocationsLayout() } })
    }
    fun setActive(visible: Boolean) { active = visible; demandVisibleSnapshot() }
    private fun demandVisibleSnapshot() {
        val snapshot = lastSnapshot ?: return
        if (!disposed && active && originalPhase == OriginalPhase.NOT_LOADED && demandedSnapshot !== snapshot) {
            demandedSnapshot = snapshot
            loadOriginal()
        }
    }
    private fun updateLocationsLayout() {
        if (!locationsPreferenceSet) locationsToggle.isSelected = width >= 1000
        split.setOrientation(width < 1000)
        split.secondComponent = if (locationsToggle.isSelected) locationsPane else null
        revalidate(); repaint()
    }
    private fun openSelection() {
        val finding = findingsList.selectedValue ?: return
        if (finding.file != null && finding.line != null) navigate(finding)
    }
    fun update(status: String, snapshot: Snapshot?, original: OriginalView) {
        if (disposed) return
        summary.text = DiagnosticsPresentation.summary(status, snapshot)
        summary.foreground = if (snapshot != null && !snapshot.report.complete) UIUtil.getContextHelpForeground()
            else if (snapshot != null && !snapshot.report.valid) UIUtil.getErrorForeground() else UIUtil.getLabelForeground()
        if (snapshot !== lastSnapshot) {
            val selected = findingsList.selectedValue
            findingsModel.clear()
            snapshot?.report?.findings?.forEach(findingsModel::addElement)
            if (selected != null && snapshot?.report?.findings?.contains(selected) == true) findingsList.setSelectedValue(selected, true)
            else if (!findingsModel.isEmpty) findingsList.selectedIndex = 0
            else { findingDetail.text = ""; openButton.isEnabled = false }
            lastSnapshot = snapshot
            locationsToggle.text = "Locations (${findingsModel.size()})"
        }
        val current = original.takeIf { snapshot != null && it.owner === snapshot } ?: OriginalView()
        originalPhase = current.phase
        loadButton.isEnabled = snapshot != null && current.phase in setOf(OriginalPhase.NOT_LOADED, OriginalPhase.ERROR)
        loadButton.isVisible = current.phase in setOf(OriginalPhase.NOT_LOADED, OriginalPhase.ERROR)
        loadButton.text = if (current.phase == OriginalPhase.ERROR) "Retry Core diagnoses" else "Load Core diagnoses"
        originalStatus.text = when (current.phase) {
            OriginalPhase.NOT_LOADED -> if (snapshot == null) "Run a check to obtain a current result." else "Core diagnoses load when this window is visible."
            OriginalPhase.LOADING -> "Loading Core diagnoses…"
            OriginalPhase.READY -> "Core v0.2.0 · ${current.durationMs} ms · Group numbers belong only to this run."
            OriginalPhase.ERROR -> current.error ?: "Core CLI execution failed"
        }
        cliView.showOutput(if (current.phase == OriginalPhase.READY) current.text else "")
        search.isEnabled = current.phase == OriginalPhase.READY
        referenceToggle.isEnabled = current.phase == OriginalPhase.READY
        demandVisibleSnapshot()
    }
    private fun wrappedText(name: String): JBTextArea = JBTextArea().apply {
        isEditable = false; lineWrap = true; wrapStyleWord = true; font = UIUtil.getLabelFont()
        accessibleContext.accessibleName = name
    }
    override fun dispose() { disposed = true; active = false }
}

class ProblemsWindow : ToolWindowFactory {
    override fun createToolWindowContent(project: Project, toolWindow: ToolWindow) {
        toolWindow.title = "Sillbeam"
        val service = project.getService(AnalysisService::class.java)
        val root = Path.of(project.basePath ?: return)
        val panel = ProblemsPanel(project, root, { service.request() }, { service.cancel() }, { service.requestOriginalDiagnostics() }) { finding ->
            AppExecutorUtil.getAppExecutorService().execute {
                val (path, line) = Locations.navigation(root, finding) ?: return@execute
                val file = LocalFileSystem.getInstance().refreshAndFindFileByNioFile(path) ?: return@execute
                ToolWindowManager.getInstance(project).invokeLater {
                    if (!project.isDisposed && file.isValid) OpenFileDescriptor(project, file, line, 0).navigate(true)
                }
            }
        }
        val update = { panel.update(service.status, service.snapshots.current, service.originalDiagnostics.view) }
        service.onUpdate = update
        update()
        panel.setActive(toolWindow.isVisible)
        project.messageBus.connect(panel).subscribe(ToolWindowManagerListener.TOPIC, object : ToolWindowManagerListener {
            override fun stateChanged(toolWindowManager: ToolWindowManager) { panel.setActive(toolWindow.isVisible) }
        })
        val content = ContentFactory.getInstance().createContent(panel, "", false)
        content.setPreferredFocusableComponent(panel.search)
        val lifetime = Disposer.newDisposable("Sillbeam content")
        Disposer.register(lifetime, panel)
        Disposer.register(lifetime, Disposable { if (service.onUpdate === update) service.onUpdate = null })
        content.setDisposer(lifetime)
        toolWindow.contentManager.addContent(content)
    }
}
