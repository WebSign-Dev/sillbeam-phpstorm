package dev.websign.sillbeam

import com.intellij.openapi.Disposable
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.editor.colors.EditorColorsManager
import com.intellij.openapi.editor.colors.EditorColorsListener
import com.intellij.openapi.project.Project
import com.intellij.openapi.wm.ToolWindow
import com.intellij.openapi.wm.ToolWindowFactory
import com.intellij.openapi.wm.ToolWindowManager
import com.intellij.openapi.wm.ex.ToolWindowManagerListener
import com.intellij.openapi.fileEditor.OpenFileDescriptor
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.ui.JBSplitter
import com.intellij.ui.SearchTextField
import com.intellij.ui.components.JBList
import com.intellij.ui.components.JBScrollPane
import com.intellij.ui.components.JBTextArea
import com.intellij.ui.content.ContentFactory
import com.intellij.util.concurrency.AppExecutorUtil
import com.intellij.util.ui.JBUI
import com.intellij.util.ui.UIUtil
import com.intellij.util.ui.WrapLayout
import java.awt.*
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.nio.file.Path
import javax.swing.*

/** Core content is unchanged; native chrome, empty states and surfaces share one theme contract. */
class ProblemsPanel(
    project: Project,
    private val root: Path,
    runCheck: () -> Unit,
    cancel: () -> Unit,
    private val loadOriginal: () -> Unit,
    private val navigate: (Finding) -> Unit,
) : JPanel(BorderLayout()), Disposable {
    val statusTitle = JLabel()
    val summary = wrappedText("Architecture counts").apply { rows = 1 }
    val cliView = NativeCliView(project)
    val originalStatus = wrappedText("Core diagnosis status").apply { rows = 1 }
    val runButton = JButton("Run check").apply { addActionListener { runCheck() } }
    val cancelButton = JButton("Cancel").apply { addActionListener { cancel() } }
    val loadButton = JButton("Load Core diagnoses").apply { addActionListener { loadOriginal() } }
    val referenceToggle = JToggleButton("Original Core Output").apply {
        toolTipText = "Expand technical evidence in the same original Core report; group numbers belong only to this run"
        addActionListener { cliView.setOriginalMode(isSelected) }
    }
    val locationsToggle = JToggleButton("Locations").apply { addActionListener { locationsPreferenceSet = true; updateLocationsLayout() } }
    val technicalToggle = JCheckBox("Technical details").apply { addActionListener { updateFindingExplanation() } }
    val searchField = SearchTextField(false)
    val search = searchField.textEditor.apply { accessibleContext.accessibleName = "Find in Core diagnoses" }
    private val previousButton = JButton("Previous").apply { addActionListener { cliView.find(search.text, true) } }
    private val nextButton = JButton("Next").apply { addActionListener { cliView.find(search.text) } }
    private val nextSectionButton = JButton("Next section").apply { addActionListener { cliView.nextSection() } }
    val findingsModel = DefaultListModel<Finding>()
    val findingsList = JBList(findingsModel)
    val findingDetail = wrappedText("Selected finding explanation, Core hint and optional technical evidence").apply { isOpaque = true }
    val openButton = JButton("Open location").apply { addActionListener { openSelection() } }
    val split = JBSplitter(true, 0.6f)
    val emptySurface = JPanel(GridBagLayout())
    val emptyTitle = JLabel()
    val emptyMessage = wrappedText("Architecture result availability").apply { rows = 3 }
    private val contentDeck = JPanel(CardLayout())
    private val main = JPanel(BorderLayout())
    private val header = JPanel(BorderLayout(0, JBUI.scale(6)))
    private val statusRow = JPanel(BorderLayout(JBUI.scale(8), 0))
    private val searchBar = JPanel(WrapLayout(FlowLayout.LEADING, JBUI.scale(6), 0))
    private val technicalPane = JBScrollPane(findingDetail).apply { minimumSize = JBUI.size(0, 60) }
    private val locationsContent = JBSplitter(true, 0.58f).apply {
        dividerWidth = JBUI.scale(6)
        divider.toolTipText = "Drag to resize the location list and selected finding explanation"
    }
    private val locationsHeading = JLabel("Reported locations")
    private val locationsPane = JPanel(BorderLayout(0, JBUI.scale(8)))
    private val locationsScroll = JBScrollPane(findingsList).apply { horizontalScrollBarPolicy = ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER }
    private var lastSnapshot: Snapshot? = null
    private var demandedSnapshot: Snapshot? = null
    private var originalPhase = OriginalPhase.NOT_LOADED
    private var active = false
    private var locationsPreferenceSet = false
    private var wideProportion = 0.7f
    private var narrowProportion = 0.6f
    private var themeReady = false
    private var disposed = false
    init {
        Disposer.register(this, cliView)
        header.border = JBUI.Borders.empty(12, 16)
        header.add(JPanel(BorderLayout(0, JBUI.scale(4))).apply {
            isOpaque = false; add(statusTitle, BorderLayout.NORTH); add(summary, BorderLayout.CENTER)
        }, BorderLayout.NORTH)
        header.add(JPanel(WrapLayout(FlowLayout.LEADING, JBUI.scale(6), 0)).apply {
            isOpaque = false; add(runButton); add(cancelButton); add(referenceToggle); add(locationsToggle)
        }, BorderLayout.CENTER)
        statusRow.isOpaque = false
        statusRow.add(originalStatus, BorderLayout.CENTER); statusRow.add(loadButton, BorderLayout.EAST)
        header.add(statusRow, BorderLayout.SOUTH)
        add(header, BorderLayout.NORTH)
        searchField.preferredSize = JBUI.size(240, 30)
        searchField.minimumSize = JBUI.size(140, 30)
        searchField.textEditor.emptyText.text = "Search Core diagnoses"
        searchBar.border = JBUI.Borders.empty(8, 12)
        searchBar.add(searchField)
        searchBar.add(previousButton)
        searchBar.add(nextButton)
        searchBar.add(nextSectionButton)
        search.addActionListener { cliView.find(search.text) }
        main.add(searchBar, BorderLayout.NORTH)
        val emptyCard = JPanel(BorderLayout(0, JBUI.scale(10))).apply {
            isOpaque = false; add(emptyTitle, BorderLayout.NORTH); add(emptyMessage, BorderLayout.CENTER)
        }
        emptySurface.add(emptyCard, GridBagConstraints().apply {
            gridx = 0; gridy = 0; weightx = 1.0; fill = GridBagConstraints.HORIZONTAL
            insets = JBUI.insets(32)
        })
        contentDeck.add(emptySurface, "empty"); contentDeck.add(cliView, "core")
        main.add(contentDeck, BorderLayout.CENTER)
        // EditorImpl can report its last allocated width as a minimum after layout.
        // Bound the pane containers, so that native dragging can shrink either side.
        main.minimumSize = JBUI.size(240, 120)
        locationsPane.minimumSize = JBUI.size(280, 120)
        split.setResizeEnabled(true)
        split.dividerWidth = JBUI.scale(8)
        split.divider.toolTipText = "Drag to resize Core output and reported locations"
        split.accessibleContext.accessibleName = "Resizable Core output and reported locations"
        split.firstComponent = main
        add(split, BorderLayout.CENTER)
        findingsList.selectionMode = ListSelectionModel.SINGLE_SELECTION
        findingsList.accessibleContext.accessibleName = "All reported source locations — no inferred diagnosis assignment"
        findingsList.cellRenderer = object : DefaultListCellRenderer() {
            init { putClientProperty("html.disable", true); border = JBUI.Borders.empty(6, 10) }
            override fun getListCellRendererComponent(list: JList<*>?, value: Any?, index: Int, selected: Boolean, focus: Boolean): Component {
                val finding = value as Finding
                return super.getListCellRendererComponent(list, DiagnosticsPresentation.location(root, finding), index, selected, focus).also {
                    toolTipText = DiagnosticsPresentation.tooltip(finding); font = SillbeamUi.font(); border = JBUI.Borders.empty(5, 10)
                    if (!selected) { background = SillbeamUi.contentBackground; foreground = SillbeamUi.contentForeground }
                }
            }
        }
        findingsList.addListSelectionListener {
            if (!it.valueIsAdjusting) {
                updateFindingExplanation()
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
        locationsPane.border = JBUI.Borders.empty(12)
        locationsPane.add(locationsHeading, BorderLayout.NORTH)
        locationsScroll.minimumSize = JBUI.size(0, 60)
        locationsContent.firstComponent = locationsScroll
        locationsContent.secondComponent = technicalPane
        locationsPane.add(locationsContent, BorderLayout.CENTER)
        locationsScroll.border = JBUI.Borders.empty()
        locationsPane.add(JPanel(BorderLayout(0, JBUI.scale(8))).apply {
            isOpaque = false
            add(JPanel(WrapLayout(FlowLayout.LEADING, JBUI.scale(6), 0)).apply { isOpaque = false; add(openButton); add(technicalToggle) }, BorderLayout.NORTH)
        }, BorderLayout.SOUTH)
        addComponentListener(object : ComponentAdapter() { override fun componentResized(event: ComponentEvent?) { updateLocationsLayout() } })
        ApplicationManager.getApplication().messageBus.connect(this).subscribe(EditorColorsManager.TOPIC, EditorColorsListener {
            val app = ApplicationManager.getApplication()
            if (app.isDispatchThread) { if (!disposed) applyTheme() }
            else app.invokeLater { if (!disposed) applyTheme() }
        })
        themeReady = true
        applyTheme()
        update("Not installed", null, OriginalView())
    }
    override fun updateUI() {
        super.updateUI()
        if (themeReady && !disposed) applyTheme()
    }
    private fun applyTheme() {
        // This pane can be detached from the split; refresh its native delegates too.
        SwingUtilities.updateComponentTreeUI(locationsPane)
        background = SillbeamUi.panelBackground
        header.background = SillbeamUi.panelBackground
        searchBar.background = SillbeamUi.panelBackground
        statusTitle.font = SillbeamUi.titleFont()
        statusTitle.foreground = if (lastSnapshot?.report?.let { it.complete && !it.valid } == true) UIUtil.getErrorForeground() else UIUtil.getLabelForeground()
        locationsHeading.font = SillbeamUi.titleFont()
        locationsHeading.foreground = SillbeamUi.contentForeground
        technicalToggle.foreground = SillbeamUi.contentForeground
        emptyTitle.font = SillbeamUi.titleFont()
        emptyTitle.foreground = SillbeamUi.contentForeground
        for (area in listOf(summary, originalStatus, emptyMessage, findingDetail)) area.font = SillbeamUi.font()
        summary.foreground = UIUtil.getContextHelpForeground()
        originalStatus.foreground = UIUtil.getContextHelpForeground()
        emptyMessage.foreground = SillbeamUi.contentForeground
        search.font = SillbeamUi.font()
        searchField.preferredSize = null
        val searchHeight = maxOf(searchField.preferredSize.height, JBUI.scale(30))
        searchField.preferredSize = Dimension(JBUI.scale(240), searchHeight)
        searchField.minimumSize = Dimension(JBUI.scale(140), searchHeight)
        listOf(runButton, cancelButton, loadButton, referenceToggle, locationsToggle, technicalToggle, openButton,
            previousButton, nextButton, nextSectionButton).forEach(SillbeamUi::control)
        technicalToggle.isOpaque = false
        for (component in listOf(main, contentDeck, emptySurface, locationsPane, findingsList, locationsScroll, locationsScroll.viewport, findingDetail, technicalPane, technicalPane.viewport)) SillbeamUi.surface(component)
        findingsList.font = SillbeamUi.font()
        locationsContent.divider.background = SillbeamUi.panelBackground
        locationsContent.divider.isOpaque = true
        locationsContent.divider.border = JBUI.Borders.customLine(com.intellij.ui.JBColor.namedColor("Component.borderColor", com.intellij.ui.JBColor.GRAY), 1, 0, 0, 0)
        split.divider.background = SillbeamUi.panelBackground
        split.divider.isOpaque = true
        updateDividerBorder()
        cliView.applyTheme()
        revalidate(); repaint()
    }
    fun setActive(visible: Boolean) {
        val reopened = visible && !active
        active = visible
        if (reopened && !disposed) { SwingUtilities.updateComponentTreeUI(this); applyTheme() }
        demandVisibleSnapshot()
    }
    private fun demandVisibleSnapshot() {
        val snapshot = lastSnapshot ?: return
        if (!disposed && active && originalPhase == OriginalPhase.NOT_LOADED && demandedSnapshot !== snapshot) {
            demandedSnapshot = snapshot; loadOriginal()
        }
    }
    private fun updateLocationsLayout() {
        val hasFindings = !findingsModel.isEmpty
        if (!locationsPreferenceSet) locationsToggle.isSelected = hasFindings && width >= JBUI.scale(1000)
        val vertical = width < JBUI.scale(1000)
        if (split.isVertical != vertical) {
            if (split.isVertical) narrowProportion = split.proportion else wideProportion = split.proportion
            split.setOrientation(vertical)
            split.proportion = if (vertical) narrowProportion else wideProportion
        }
        updateDividerBorder()
        split.secondComponent = if (hasFindings && locationsToggle.isSelected) locationsPane else null
        revalidate(); repaint()
    }
    private fun updateDividerBorder() {
        val color = com.intellij.ui.JBColor.namedColor("Component.borderColor", com.intellij.ui.JBColor.GRAY)
        split.divider.border = if (split.isVertical) JBUI.Borders.customLine(color, 1, 0, 0, 0)
            else JBUI.Borders.customLine(color, 0, 1, 0, 0)
    }
    private fun updateFindingExplanation() {
        findingDetail.text = findingsList.selectedValue?.let {
            if (technicalToggle.isSelected) DiagnosticsPresentation.detail(it) else DiagnosticsPresentation.explanation(it)
        } ?: ""
        findingDetail.caretPosition = 0
    }
    private fun openSelection() {
        val finding = findingsList.selectedValue ?: return
        if (finding.file != null && finding.line != null) navigate(finding)
    }
    fun update(status: String, snapshot: Snapshot?, original: OriginalView) {
        if (disposed) return
        val statusText = DiagnosticsPresentation.summary(status, snapshot)
        statusTitle.text = statusText.substringBefore('\n')
        summary.text = statusText.substringAfter('\n', "")
        summary.isVisible = snapshot != null
        statusTitle.foreground = if (snapshot != null && !snapshot.report.complete) UIUtil.getLabelForeground()
            else if (snapshot != null && !snapshot.report.valid) UIUtil.getErrorForeground() else UIUtil.getLabelForeground()
        if (snapshot !== lastSnapshot) {
            val selected = findingsList.selectedValue
            findingsModel.clear()
            snapshot?.report?.findings?.forEach(findingsModel::addElement)
            if (selected != null && snapshot?.report?.findings?.contains(selected) == true) findingsList.setSelectedValue(selected, true)
            else if (!findingsModel.isEmpty) findingsList.selectedIndex = 0
            else { findingDetail.text = ""; openButton.isEnabled = false }
            lastSnapshot = snapshot
        }
        val locationLabel = "Locations (${findingsModel.size()})"
        if (locationsToggle.text != locationLabel) { locationsToggle.text = locationLabel; SillbeamUi.control(locationsToggle) }
        locationsToggle.isEnabled = !findingsModel.isEmpty
        locationsToggle.isVisible = !findingsModel.isEmpty
        updateLocationsLayout()
        val current = original.takeIf { snapshot != null && it.owner === snapshot } ?: OriginalView()
        originalPhase = current.phase
        val ready = current.phase == OriginalPhase.READY
        val running = status.startsWith("Analysis running") || current.phase == OriginalPhase.LOADING
        runButton.isEnabled = !running
        cancelButton.isVisible = running; cancelButton.isEnabled = running
        loadButton.isEnabled = snapshot != null && current.phase in setOf(OriginalPhase.NOT_LOADED, OriginalPhase.ERROR)
        loadButton.isVisible = snapshot != null && (current.phase == OriginalPhase.ERROR || current.phase == OriginalPhase.NOT_LOADED && !active)
        val loadLabel = if (current.phase == OriginalPhase.ERROR) "Retry Core diagnoses" else "Load Core diagnoses"
        if (loadButton.text != loadLabel) { loadButton.text = loadLabel; SillbeamUi.control(loadButton) }
        originalStatus.text = when (current.phase) {
            OriginalPhase.NOT_LOADED -> "Core diagnoses load when this window is visible."
            OriginalPhase.LOADING -> "Loading Core diagnoses…"
            OriginalPhase.READY -> ""
            OriginalPhase.ERROR -> current.error ?: "Core CLI execution failed"
        }
        statusRow.isVisible = snapshot != null && !ready
        searchBar.isVisible = ready
        search.isEnabled = ready
        referenceToggle.isEnabled = ready; referenceToggle.isVisible = ready
        cliView.showOutput(if (ready) current.text else "")
        emptyTitle.text = when {
            snapshot == null && status.startsWith("Not installed") -> "Sillbeam Core is not available in this project"
            running -> "Checking architecture…"
            current.phase == OriginalPhase.ERROR || status.startsWith("Execution error") -> "Architecture check unavailable"
            else -> "No current architecture result"
        }
        emptyMessage.text = if (current.phase == OriginalPhase.ERROR) current.error ?: "" else status
        (contentDeck.layout as CardLayout).show(contentDeck, if (ready) "core" else "empty")
        demandVisibleSnapshot()
    }
    private fun wrappedText(name: String): JBTextArea = JBTextArea().apply {
        isEditable = false; isOpaque = false; lineWrap = true; wrapStyleWord = true; font = SillbeamUi.font()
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
        service.onUpdate = update; update(); panel.setActive(toolWindow.isVisible)
        project.messageBus.connect(panel).subscribe(ToolWindowManagerListener.TOPIC, object : ToolWindowManagerListener {
            override fun stateChanged(toolWindowManager: ToolWindowManager) { panel.setActive(toolWindow.isVisible) }
        })
        val content = ContentFactory.getInstance().createContent(panel, "", false)
        content.setPreferredFocusableComponent(panel.runButton)
        val lifetime = Disposer.newDisposable("Sillbeam content")
        Disposer.register(lifetime, panel)
        Disposer.register(lifetime, Disposable { if (service.onUpdate === update) service.onUpdate = null })
        content.setDisposer(lifetime)
        toolWindow.contentManager.addContent(content)
    }
}
