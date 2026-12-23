package dev.websign.sillbeam

import com.intellij.icons.AllIcons
import com.intellij.openapi.Disposable
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.editor.colors.EditorColorsManager
import com.intellij.openapi.editor.colors.EditorColorsListener
import com.intellij.openapi.options.ShowSettingsUtil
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
import java.awt.*
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.nio.file.Path
import javax.swing.*

enum class CancellationTarget { ARCHITECTURE, CORE_DIAGNOSES, CORE_TOOLS }

/** Shared shell for the current opaque Core document and future structured presentation. */
class ProblemsPanel(
    private val project: Project,
    private var root: Path,
    runCheck: () -> Unit,
    cancel: (CancellationTarget) -> Unit,
    private val loadOriginal: () -> Unit,
    private val navigate: (Finding) -> Unit,
) : JPanel(BorderLayout()), Disposable {
    private fun text(key: String, vararg args: Any) = SillbeamBundle.message(key, *args)
    var openDiagnosisFile: (Snapshot, String) -> Unit = { _, _ -> }
    var reloadApplications: () -> Unit = {}
    var selectApplication: (CoreApplication) -> Unit = {}
    private var applicationContext = false
    private var permittedToRun = true
    private var updatingApplications = false
    private var applicationChoices: List<CoreApplication> = emptyList()
    val applicationBox = JComboBox<String>().apply {
        isVisible = false; toolTipText = text("live.application")
        accessibleContext.accessibleName = text("live.application")
        renderer = object : DefaultListCellRenderer() {
            override fun getListCellRendererComponent(list: JList<*>?, value: Any?, index: Int, selected: Boolean, focus: Boolean): java.awt.Component =
                super.getListCellRendererComponent(list, value ?: text("live.application"), index, selected, focus)
        }
        addActionListener { if (!updatingApplications) applicationChoices.getOrNull(selectedIndex)?.let { selectApplication(it) } }
    }
    val reloadButton = JButton(AllIcons.Actions.Refresh).apply {
        toolTipText = text("live.reload"); accessibleContext.accessibleName = text("live.reload")
        addActionListener { reloadApplications() }
    }
    val liveView = LiveDiagnosisView({ owner, finding -> if (lastSnapshot === owner) navigate(finding) }, { owner, file -> if (lastSnapshot === owner) openDiagnosisFile(owner, file) })
    private var sidebar = false
    private var graphAction: () -> Unit = {}
    val graphButton = JButton(text("tools.graph.short"), AllIcons.Toolwindows.ToolWindowHierarchy).apply {
        isVisible = false
        addActionListener { graphAction() }
    }
    private var toolsAvailable = false
    private var toolsBusy = false
    private var runDoctor: () -> Unit = {}
    private var cancelDoctor: () -> Unit = {}
    val doctorView = DoctorPanel({ runDoctor() }, { cancelDoctor() })
    val doctorToggle = JToggleButton("Doctor").apply { addActionListener {
        isSelected = true; locationsToggle.isSelected = false; diagnosesToggle.isSelected = false; updateLocationsLayout(); showMainCard()
    } }
    private val toolsMenu = JMenu()
    private var statusText = ""
    val statusTitle = JLabel()
    val summary = wrappedText(text("counts", 0, 0)).apply { rows = 1; lineWrap = false }
    val cliView = NativeCliView(project)
    val originalStatus = wrappedText(text("loading")).apply { rows = 1 }
    val runButton = JButton(text("run"), AllIcons.Actions.Execute).apply { addActionListener { runCheck() } }
    val cancelButton = JButton(text("cancel"), AllIcons.Actions.Suspend).apply { addActionListener { runningOperation?.let(cancel) } }
    val loadButton = JButton(text("load")).apply { addActionListener { loadOriginal() } }
    val referenceToggle = JToggleButton(text("original")).apply {
        toolTipText = text("original.tip")
        addActionListener { cliView.setOriginalMode(isSelected) }
    }
    val locationsToggle: JToggleButton = JToggleButton(text("locations", 0), AllIcons.Actions.Preview).apply {
        toolTipText = text("locations.tip")
        addActionListener { doctorToggle.isSelected = false; diagnosesToggle.isSelected = !isSelected; updateLocationsLayout(); showMainCard() }
    }
    val diagnosesToggle: JToggleButton = JToggleButton(text("diagnoses"), true).apply {
        addActionListener { isSelected = true; doctorToggle.isSelected = false; locationsToggle.isSelected = false; updateLocationsLayout(); showMainCard() }
    }
    val detailsToggle = JToggleButton(text("finding.details")).apply { addActionListener { updateLocationsLayout() } }
    val technicalToggle = JCheckBox(text("technical")).apply {
        addActionListener {
            updateFindingExplanation()
            updateLocationsLayout()
        }
    }
    val searchField = SearchTextField(false)
    val search = searchField.textEditor.apply { accessibleContext.accessibleName = text("search") }
    val searchToggle = JCheckBoxMenuItem(text("search")).apply { addActionListener { setSearchVisible(isSelected) } }
    private val previousButton = JButton("↑").apply { toolTipText = text("previous"); addActionListener { cliView.find(search.text, true) } }
    private val nextButton = JButton("↓").apply { toolTipText = text("next"); addActionListener { cliView.find(search.text) } }
    private val nextSectionButton = JMenuItem(text("next.section")).apply { addActionListener { cliView.nextSection() } }
    private val closeSearch = JButton("×").apply { toolTipText = text("close.search"); addActionListener { setSearchVisible(false) } }
    val findingsModel = DefaultListModel<Finding>()
    val findingsList = JBList(findingsModel)
    val findingDetail = wrappedText(text("selected")).apply { isOpaque = true }
    val openButton = JButton(text("open")).apply { addActionListener { openSelection() } }
    val split = JBSplitter(false, 0.58f)
    val emptySurface = JPanel(BorderLayout(0, JBUI.scale(8)))
    val emptyTitle = JLabel()
    val emptyMessage = wrappedText(text("state.ready")).apply { rows = 2 }
    val overflowButton = JButton(AllIcons.Actions.MoreHorizontal).apply { toolTipText = text("more"); accessibleContext.accessibleName = text("more") }
    private val contentDeck = JPanel(CardLayout())
    private val main = JPanel(BorderLayout())
    val locationsDisclosure = JToggleButton("", true).apply {
        horizontalAlignment = SwingConstants.LEFT
        isContentAreaFilled = false
        icon = AllIcons.General.ArrowRight
        selectedIcon = AllIcons.General.ArrowDown
        addActionListener { updateLocationsLayout() }
    }
    private val sidebarLocations = JPanel(BorderLayout())
    private val sidebarBody = JPanel(BorderLayout())
    internal val sidebarSplit = ContentSizedSplitter({ width ->
        if (lastSnapshot?.report?.coreData != null && !doctorToggle.isSelected)
            liveView.preferredContentHeight(width) + if (searchBar.isVisible) searchBar.preferredSize.height else 0
        else main.preferredSize.height
    }, {
        maxOf(sidebarLocations.minimumSize.height,
            locationsDisclosure.preferredSize.height + locationsFooter.preferredSize.height +
                locationsPane.insets.top + locationsPane.insets.bottom +
                maxOf(JBUI.scale(120), getFontMetrics(SillbeamUi.font()).height * 6))
    }).apply { dividerWidth = JBUI.scale(4) }

    private val header = JPanel(BorderLayout(JBUI.scale(12), 0))
    private val titleRow = JPanel(BorderLayout(JBUI.scale(12), 0))
    private var stackedHeader = false
    private val applicationControls = JPanel(BorderLayout(JBUI.scale(4), 0)).apply { isOpaque = false }
    private val applicationTools = JPanel(FlowLayout(FlowLayout.TRAILING, 0, 0)).apply { isOpaque = false }
    private val actions = JPanel(FlowLayout(FlowLayout.TRAILING, JBUI.scale(4), 0))
    val navigation = JPanel(com.intellij.util.ui.WrapLayout(FlowLayout.LEADING, JBUI.scale(4), 0))
    private val body = JPanel(BorderLayout())
    private val locationsBody = JPanel(BorderLayout())
    private val locationsFooter = JPanel(com.intellij.util.ui.WrapLayout(FlowLayout.LEADING, JBUI.scale(4), 0))
    private val locationsHeader = JPanel(BorderLayout())
    private val searchBar = JPanel(BorderLayout(JBUI.scale(4), 0))
    private val technicalPane = JBScrollPane(findingDetail).apply { minimumSize = JBUI.size(0, 45) }
    private val locationsContent = JBSplitter(true, 0.5f).apply {
        dividerWidth = JBUI.scale(6)
        divider.toolTipText = text("detail.divider")
    }
    val closeLocations: JButton = JButton("×").apply {
        toolTipText = text("close.locations")
        addActionListener {
            sidePaneToggle.isSelected = false
            locationsToggle.isSelected = false; diagnosesToggle.isSelected = true
            updateLocationsLayout()
        }
    }
    private val locationsHeading = JLabel(text("reported", 0))
    private val locationsPane = JPanel(BorderLayout(0, JBUI.scale(4)))
    private val locationsScroll = JBScrollPane(findingsList).apply { horizontalScrollBarPolicy = ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER }
    val overflow = JPopupMenu()
    val sidePaneToggle = JCheckBoxMenuItem(text("side.locations"), true).apply {
        toolTipText = text("side.locations.tip")
        addActionListener { updateLocationsLayout() }
    }
    private val countItem = JMenuItem().apply { isEnabled = false }
    private val originalMenuItem = JCheckBoxMenuItem(text("original")).apply {
        addActionListener { referenceToggle.doClick(); isSelected = referenceToggle.isSelected }
    }
    private val technicalMenuItem = JMenuItem(text("open.finding.technical")).apply {
        addActionListener {
            if (findingsList.selectedValue != null) {
                doctorToggle.isSelected = false
                technicalToggle.isSelected = true
                detailsToggle.isSelected = true
                locationsToggle.isSelected = true; diagnosesToggle.isSelected = false
                updateFindingExplanation()
                updateLocationsLayout()
            }
        }
    }
    private val previousMenuItem = JMenuItem(text("previous")).apply { addActionListener { cliView.find(search.text, true) } }
    private val nextMenuItem = JMenuItem(text("next")).apply { addActionListener { cliView.find(search.text) } }
    private var fileCounts: Map<String?, Int> = emptyMap()
    private var lastSnapshot: Snapshot? = null
    private var demandedSnapshot: Snapshot? = null
    private var originalPhase = OriginalPhase.NOT_LOADED
    private var runningOperation: CancellationTarget? = null
    private var active = false
    private var searchRequested = false
    private var wideProportion = 0.58f
    private var themeReady = false
    private var disposed = false
    init {
        Disposer.register(this, cliView)
        Disposer.register(this, liveView)
        liveView.onContentSizeChanged = { sidebarSplit.revalidate() }
        header.border = JBUI.Borders.empty(4, 12)
        statusTitle.minimumSize = JBUI.size(0, 24)
        titleRow.isOpaque = false
        titleRow.add(statusTitle, BorderLayout.CENTER)
        titleRow.add(summary, BorderLayout.EAST)
        header.add(titleRow, BorderLayout.CENTER)
        actions.isOpaque = false
        listOf(applicationBox, reloadButton, runButton, cancelButton, overflowButton).forEach(actions::add)
        header.add(actions, BorderLayout.EAST)
        add(header, BorderLayout.NORTH)
        navigation.isOpaque = false
        navigation.border = JBUI.Borders.empty(0, 12, 4, 12)
        navigation.add(diagnosesToggle); navigation.add(locationsToggle); navigation.add(doctorToggle); navigation.add(graphButton)
        doctorToggle.isVisible = false
        body.add(navigation, BorderLayout.NORTH)
        body.add(split, BorderLayout.CENTER)
        add(body, BorderLayout.CENTER)
        val views = listOf(diagnosesToggle, locationsToggle, doctorToggle)
        for (button in views) {
            for (key in listOf("LEFT", "RIGHT", "HOME", "END")) {
                button.inputMap.put(KeyStroke.getKeyStroke(key), "view-$key")
                button.actionMap.put("view-$key", object : AbstractAction() {
                    override fun actionPerformed(e: java.awt.event.ActionEvent?) {
                        val available = views.filter { it.isVisible && it.isEnabled }
                        val index = available.indexOf(button)
                        if (index < 0) return
                        val next = when (key) {
                            "LEFT" -> available[(index - 1).coerceAtLeast(0)]
                            "RIGHT" -> available[(index + 1).coerceAtMost(available.lastIndex)]
                            "HOME" -> available.first()
                            else -> available.last()
                        }
                        if (!next.isSelected) next.doClick(0)
                        next.requestFocusInWindow()
                    }
                })
            }
        }
        overflow.add(JMenuItem(text("live.application")).apply { addActionListener {
            if (applicationChoices.isEmpty()) ShowSettingsUtil.getInstance().showSettingsDialog(project, SillbeamConfigurable::class.java)
            else com.intellij.openapi.ui.popup.JBPopupFactory.getInstance().createPopupChooserBuilder(applicationChoices)
                .setTitle(text("live.application"))
                .setRenderer(object : DefaultListCellRenderer() {
                    override fun getListCellRendererComponent(list: JList<*>?, value: Any?, index: Int, selected: Boolean, focus: Boolean): java.awt.Component =
                        super.getListCellRendererComponent(list, (value as? CoreApplication)?.root?.toString().orEmpty(), index, selected, focus)
                }).setItemChosenCallback { selectApplication(it) }.createPopup().showUnderneathOf(overflowButton)
        } })
        overflow.add(JMenuItem(text("live.reload")).apply { addActionListener { reloadApplications() } })
        toolsMenu.text = text("tools.menu")
        toolsMenu.isVisible = false
        overflow.add(toolsMenu)
        overflow.add(countItem); overflow.addSeparator()
        overflow.add(originalMenuItem)
        overflow.add(searchToggle)
        overflow.add(previousMenuItem)
        overflow.add(nextMenuItem)
        overflow.add(nextSectionButton)
        overflow.add(technicalMenuItem)
        overflow.add(sidePaneToggle)
        referenceToggle.addChangeListener {
            originalMenuItem.isEnabled = referenceToggle.isEnabled
            originalMenuItem.isSelected = referenceToggle.isSelected
        }
        technicalToggle.addChangeListener {
            technicalMenuItem.isEnabled = technicalToggle.isEnabled
        }
        overflow.addSeparator()
        overflow.add(JMenuItem(text("settings")).apply { addActionListener { ShowSettingsUtil.getInstance().showSettingsDialog(project, SillbeamConfigurable::class.java) } })
        overflowButton.addActionListener { overflow.show(overflowButton, maxOf(0, overflowButton.width - overflow.preferredSize.width), overflowButton.height) }
        searchBar.border = JBUI.Borders.empty(4, 10)
        searchField.preferredSize = JBUI.size(240, 30)
        searchField.minimumSize = JBUI.size(80, 30)
        searchField.textEditor.emptyText.text = text("search")
        searchBar.add(searchField, BorderLayout.CENTER)
        searchBar.add(JPanel(FlowLayout(FlowLayout.TRAILING, JBUI.scale(2), 0)).apply {
            isOpaque = false; add(previousButton); add(nextButton); add(closeSearch)
        }, BorderLayout.EAST)
        search.addActionListener { cliView.find(search.text) }
        searchBar.isVisible = false
        main.add(searchBar, BorderLayout.NORTH)
        emptySurface.border = JBUI.Borders.empty(12, 16)
        emptySurface.add(emptyTitle, BorderLayout.NORTH)
        emptySurface.add(JBScrollPane(emptyMessage).apply { border = JBUI.Borders.empty(); viewport.isOpaque = false; isOpaque = false }, BorderLayout.CENTER)
        emptySurface.add(JPanel(FlowLayout(FlowLayout.LEADING, 0, 0)).apply { isOpaque = false; add(loadButton) }, BorderLayout.SOUTH)
        contentDeck.add(emptySurface, "empty"); contentDeck.add(cliView, "core"); contentDeck.add(liveView, "live"); contentDeck.add(doctorView, "doctor")
        main.add(contentDeck, BorderLayout.CENTER)
        main.minimumSize = JBUI.size(180, 60)
        locationsPane.minimumSize = JBUI.size(260, 60)
        split.setResizeEnabled(true)
        split.dividerWidth = JBUI.scale(6)
        split.divider.toolTipText = text("divider")
        split.accessibleContext.accessibleName = text("divider")
        split.firstComponent = main
        sidebarLocations.add(locationsDisclosure, BorderLayout.NORTH)
        sidebarBody.add(sidebarSplit, BorderLayout.CENTER)
        findingsList.emptyText.text = text("locations.empty")
        findingsList.selectionMode = ListSelectionModel.SINGLE_SELECTION
        findingsList.accessibleContext.accessibleName = text("locations.accessible")
        findingsList.cellRenderer = object : JPanel(BorderLayout()), ListCellRenderer<Finding> {
            private val heading = JLabel().apply { putClientProperty("html.disable", true) }
            private val body = DefaultListCellRenderer().apply { putClientProperty("html.disable", true) }
            init { add(heading, BorderLayout.NORTH); add(body, BorderLayout.CENTER) }
            override fun getListCellRendererComponent(list: JList<out Finding>, value: Finding, index: Int, selected: Boolean, focus: Boolean): Component {
                val groupStart = index == 0 || findingsModel[index - 1].file != value.file
                background = SillbeamUi.contentBackground
                heading.isVisible = groupStart
                heading.text = text("group", DiagnosticsPresentation.fileName(value.file), fileCounts[value.file] ?: 0)
                heading.toolTipText = DiagnosticsPresentation.fileLabel(root, value.file)
                heading.icon = com.intellij.openapi.fileTypes.FileTypeManager.getInstance().getFileTypeByFileName(DiagnosticsPresentation.fileName(value.file)).icon
                heading.font = SillbeamUi.font().deriveFont(Font.BOLD)
                heading.foreground = SillbeamUi.contentForeground
                heading.border = JBUI.Borders.empty(6, 0, 2, 0)
                body.getListCellRendererComponent(list, DiagnosticsPresentation.locationRow(value), index, selected, focus)
                body.font = SillbeamUi.font(); body.border = JBUI.Borders.empty(4, 12)
                if (!selected) { body.background = SillbeamUi.contentBackground; body.foreground = SillbeamUi.contentForeground }
                val fullPath = value.file?.let { "<p><small>" + com.intellij.openapi.util.text.StringUtil.escapeXmlEntities(DiagnosticsPresentation.fileLabel(root, it)) + "</small></p>" }.orEmpty()
                toolTipText = DiagnosticsPresentation.tooltip(value).replace("</div></body></html>", "$fullPath</div></body></html>")
                return this
            }
            // Renderer containers have no peer during offscreen IDE rendering.
            override fun paint(graphics: Graphics) { doLayout(); super.paint(graphics) }
        }
        findingsList.addListSelectionListener {
            if (!it.valueIsAdjusting) {
                updateFindingExplanation()
                openButton.isEnabled = findingsList.selectedValue?.let { f -> f.file != null && f.line != null } == true
                technicalToggle.isEnabled = findingsList.selectedValue != null
                detailsToggle.isEnabled = findingsList.selectedValue != null
            }
        }
        findingsList.addMouseListener(object : MouseAdapter() {
            override fun mouseClicked(event: MouseEvent) {
                val index = findingsList.locationToIndex(event.point)
                if (event.clickCount == 2 && SwingUtilities.isLeftMouseButton(event) && index >= 0 && findingsList.getCellBounds(index, index)?.contains(event.point) == true) openSelection()
            }
        })
        findingsList.inputMap.put(KeyStroke.getKeyStroke("ENTER"), "openReportedLocation")
        findingsList.actionMap.put("openReportedLocation", object : AbstractAction() {
            override fun actionPerformed(event: java.awt.event.ActionEvent?) { openSelection() }
        })
        openButton.isEnabled = false
        locationsPane.border = JBUI.Borders.empty(4, 12)
        locationsHeader.isOpaque = false
        locationsHeader.add(locationsHeading, BorderLayout.CENTER)
        locationsHeader.add(closeLocations, BorderLayout.EAST)
        locationsPane.add(locationsHeader, BorderLayout.NORTH)
        locationsScroll.minimumSize = JBUI.size(0, 45)
        locationsContent.firstComponent = locationsScroll
        locationsContent.secondComponent = technicalPane
        locationsPane.add(locationsBody, BorderLayout.CENTER)
        locationsScroll.border = JBUI.Borders.empty()
        technicalPane.border = JBUI.Borders.empty(4, 6)
        locationsFooter.isOpaque = false
        locationsFooter.add(openButton); locationsFooter.add(detailsToggle); locationsFooter.add(technicalToggle)
        locationsPane.add(locationsFooter, BorderLayout.SOUTH)
        com.intellij.openapi.actionSystem.CommonShortcuts.getFind().shortcuts
            .filterIsInstance<com.intellij.openapi.actionSystem.KeyboardShortcut>().forEach {
                getInputMap(WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).put(it.firstKeyStroke, "searchCore")
            }
        actionMap.put("searchCore", object : AbstractAction() {
            override fun actionPerformed(e: java.awt.event.ActionEvent?) { if (originalPhase == OriginalPhase.READY) setSearchVisible(true) }
        })
        search.getInputMap().put(KeyStroke.getKeyStroke("ESCAPE"), "closeCoreSearch")
        search.actionMap.put("closeCoreSearch", object : AbstractAction() {
            override fun actionPerformed(e: java.awt.event.ActionEvent?) { setSearchVisible(false); cliView.editor?.contentComponent?.requestFocusInWindow() }
        })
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
        SwingUtilities.updateComponentTreeUI(locationsPane)
        background = SillbeamUi.panelBackground
        body.background = SillbeamUi.panelBackground
        header.background = SillbeamUi.panelBackground
        searchBar.background = SillbeamUi.panelBackground
        statusTitle.font = SillbeamUi.font().deriveFont(Font.BOLD)
        locationsHeading.font = SillbeamUi.font().deriveFont(Font.BOLD)
        emptyTitle.font = SillbeamUi.titleFont()
        for (label in listOf(locationsHeading, emptyTitle)) label.foreground = SillbeamUi.contentForeground
        for (area in listOf(summary, originalStatus, emptyMessage, findingDetail)) area.font = SillbeamUi.font()
        summary.foreground = UIUtil.getContextHelpForeground()
        originalStatus.foreground = UIUtil.getContextHelpForeground()
        emptyMessage.foreground = SillbeamUi.contentForeground
        search.font = SillbeamUi.font()
        listOf(runButton, cancelButton, loadButton, referenceToggle, diagnosesToggle, doctorToggle, graphButton, locationsToggle, detailsToggle, technicalToggle, openButton, locationsDisclosure).forEach(SillbeamUi::control)
        locationsDisclosure.border = JBUI.Borders.empty(6, 12)
        locationsDisclosure.font = SillbeamUi.font().deriveFont(Font.BOLD)
        listOf(sidebarLocations, sidebarBody).forEach(SillbeamUi::surface)
        listOf(overflowButton, previousButton, nextButton, closeSearch, closeLocations).forEach {
            SillbeamUi.compactControl(it)
            it.accessibleContext.accessibleName = it.toolTipText
        }
        technicalToggle.isOpaque = false
        for (component in listOf(locationsBody, main, contentDeck, emptySurface, locationsPane, findingsList, locationsScroll, locationsScroll.viewport, findingDetail, technicalPane, technicalPane.viewport)) SillbeamUi.surface(component)
        findingsList.font = SillbeamUi.font()
        val borderColor = com.intellij.ui.JBColor.namedColor("Component.borderColor", com.intellij.ui.JBColor.GRAY)
        for (divider in listOf(locationsContent.divider, split.divider)) {
            divider.background = SillbeamUi.panelBackground; divider.isOpaque = true
        }
        locationsContent.divider.border = JBUI.Borders.customLine(borderColor, 1, 0, 0, 0)
        split.divider.border = JBUI.Borders.customLine(borderColor, 0, 1, 0, 0)
        cliView.applyTheme()
        liveView.applyTheme()
        doctorView.applyTheme()
        applicationBox.font = SillbeamUi.font()
        if (reloadButton.text.isNullOrEmpty()) SillbeamUi.compactControl(reloadButton) else SillbeamUi.control(reloadButton)
        updateLocationsLayout()
        revalidate(); repaint()
    }
    fun setSearchVisible(visible: Boolean) {
        searchRequested = visible
        searchToggle.isSelected = visible
        searchBar.isVisible = visible && originalPhase == OriginalPhase.READY
        if (searchBar.isVisible) {
            if (locationsToggle.isSelected) { locationsToggle.isSelected = false; diagnosesToggle.isSelected = true; updateLocationsLayout() }
            search.requestFocusInWindow()
        }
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
        if (snapshot.report.coreData != null) return
        if (!disposed && active && originalPhase == OriginalPhase.NOT_LOADED && demandedSnapshot !== snapshot) {
            demandedSnapshot = snapshot; loadOriginal()
        }
    }
    fun setSidebarLayout(value: Boolean) {
        if (sidebar == value) return
        sidebar = value
        locationsToggle.isSelected = false
        updateLocationsLayout()
    }
    private fun updateLocationsLayout() {
        val hasFindings = !findingsModel.isEmpty
        if (!hasFindings) { locationsToggle.isSelected = false; diagnosesToggle.isSelected = !doctorToggle.isSelected; detailsToggle.isSelected = false }
        navigation.isVisible = hasFindings || toolsAvailable
        val narrow = sidebar || width < JBUI.scale(420) || width < JBUI.scale(620) && height > width
        locationsToggle.isVisible = hasFindings && !sidebar
        sidePaneToggle.isVisible = !sidebar
        locationsDisclosure.text = text("reported", findingsModel.size())
        locationsDisclosure.accessibleContext.accessibleName = locationsDisclosure.text
        graphButton.isVisible = toolsAvailable
        statusTitle.font = if (sidebar) SillbeamUi.titleFont() else SillbeamUi.font().deriveFont(Font.BOLD)
        statusTitle.text = if (sidebar) "<html><body style='width: ${maxOf(80, width - JBUI.scale(48))}px'>${com.intellij.openapi.util.text.StringUtil.escapeXmlEntities(statusText)}</body></html>" else statusText
        if (narrow != stackedHeader) {
            stackedHeader = narrow
            header.removeAll()
            actions.removeAll()
            applicationControls.removeAll()
            titleRow.remove(summary)
            if (narrow) {
                applicationControls.add(applicationBox, BorderLayout.CENTER)
                applicationControls.add(reloadButton, BorderLayout.EAST)
                listOf(runButton, cancelButton, overflowButton).forEach(actions::add)
                actions.layout = com.intellij.util.ui.WrapLayout(FlowLayout.LEADING, JBUI.scale(4), 0)
                titleRow.add(summary, BorderLayout.SOUTH)
                header.add(titleRow, BorderLayout.NORTH)
                header.add(applicationControls, BorderLayout.CENTER)
                header.add(actions, BorderLayout.SOUTH)
            } else {
                listOf(applicationBox, reloadButton, runButton, cancelButton, overflowButton).forEach(actions::add)
                actions.layout = FlowLayout(FlowLayout.TRAILING, JBUI.scale(4), 0)
                titleRow.add(summary, BorderLayout.EAST)
                header.add(titleRow, BorderLayout.CENTER)
                header.add(actions, BorderLayout.EAST)
            }
        }
        if (sidebar) {
            if (graphButton.parent !== actions) actions.add(graphButton, 1)
            if (reloadButton.parent !== applicationTools) {
                applicationTools.add(reloadButton)
                applicationTools.add(overflowButton)
                applicationControls.add(applicationTools, BorderLayout.EAST)
            }
        } else {
            if (graphButton.parent !== navigation) navigation.add(graphButton)
            if (overflowButton.parent !== actions) actions.add(overflowButton)
            if (narrow && reloadButton.parent !== applicationControls) applicationControls.add(reloadButton, BorderLayout.EAST)
        }
        applicationControls.isVisible = applicationContext || sidebar
        val lineHeight = getFontMetrics(SillbeamUi.font()).height
        main.minimumSize = Dimension(if (narrow) 0 else JBUI.scale(520), lineHeight * 14)
        val locationMinHeight = lineHeight * 13 + locationsHeader.preferredSize.height + locationsFooter.preferredSize.height + JBUI.scale(18)
        locationsPane.minimumSize = Dimension(if (narrow) 0 else JBUI.scale(420), locationMinHeight)
        val chromeHeight = header.preferredSize.height + if (navigation.isVisible) navigation.preferredSize.height else 0
        val availableHeight = (height - chromeHeight).coerceAtLeast(0)
        val canSplit = !sidebar && !narrow && hasFindings && width >= main.minimumSize.width + locationsPane.minimumSize.width + split.dividerWidth &&
            availableHeight >= maxOf(main.minimumSize.height, locationsPane.minimumSize.height)
        sidePaneToggle.isEnabled = canSplit
        val sideBySide = canSplit && sidePaneToggle.isSelected && !doctorToggle.isSelected
        val showOnlyLocations = !sidebar && hasFindings && locationsToggle.isSelected
        if (sidebar) {
            if (split.secondComponent != null) wideProportion = split.proportion
            split.secondComponent = null; split.firstComponent = null
            if (sidebarBody.parent !== body) {
                body.remove(split)
                body.add(sidebarBody, BorderLayout.CENTER)
            }
            sidebarSplit.firstComponent = main
            val expanded = locationsDisclosure.isSelected
            if (expanded) {
                if (locationsDisclosure.parent !== sidebarLocations) {
                    sidebarBody.remove(locationsDisclosure)
                    sidebarLocations.add(locationsDisclosure, BorderLayout.NORTH)
                }
                sidebarLocations.add(locationsPane, BorderLayout.CENTER)
                sidebarSplit.secondComponent = sidebarLocations
            } else {
                sidebarSplit.secondComponent = null
                sidebarLocations.remove(locationsPane)
                sidebarBody.add(locationsDisclosure, BorderLayout.SOUTH)
            }
            main.minimumSize = JBUI.size(0, 90)
            sidebarLocations.minimumSize = JBUI.size(0, 110)
            locationsPane.minimumSize = JBUI.size(0, 65)
        } else {
            sidebarSplit.firstComponent = null; sidebarSplit.secondComponent = null
            sidebarLocations.remove(locationsPane)
            if (split.parent !== body) {
                body.remove(sidebarBody)
                body.add(split, BorderLayout.CENTER)
            }
            val expectedFirst = if (showOnlyLocations) locationsPane else main
            val expectedSecond = if (sideBySide && !showOnlyLocations) locationsPane else null
            if (split.firstComponent !== expectedFirst || split.secondComponent !== expectedSecond) {
                if (split.secondComponent != null) wideProportion = split.proportion
                split.secondComponent = null; split.firstComponent = null
                split.setOrientation(!sideBySide)
                split.firstComponent = expectedFirst; split.secondComponent = expectedSecond
                if (expectedSecond != null) split.proportion = wideProportion
            } else if (split.isVertical == sideBySide) split.setOrientation(!sideBySide)
        }
        val inlineDetails = !sidebar && hasFindings && availableHeight >= locationMinHeight
        val locationView = if (inlineDetails) locationsContent else if (detailsToggle.isSelected) technicalPane else locationsScroll
        if (locationsBody.componentCount == 0 || locationsBody.getComponent(0) !== locationView) {
            locationsBody.removeAll()
            if (inlineDetails) {
                locationsContent.firstComponent = locationsScroll; locationsContent.secondComponent = technicalPane
            } else {
                locationsContent.firstComponent = null; locationsContent.secondComponent = null
            }
            locationsBody.add(locationView, BorderLayout.CENTER)
        }
        locationsHeader.isVisible = inlineDetails
        detailsToggle.isVisible = !inlineDetails
        detailsToggle.isEnabled = findingsList.selectedValue != null
        detailsToggle.text = text(if (detailsToggle.isSelected) "back.locations" else "finding.details")
        technicalToggle.isVisible = inlineDetails || detailsToggle.isSelected
        reloadButton.text = if (width >= JBUI.scale(900)) text("live.reload.short") else ""
        if (reloadButton.text.isNullOrEmpty()) SillbeamUi.compactControl(reloadButton) else SillbeamUi.control(reloadButton)
        applicationBox.isVisible = applicationContext && applicationChoices.isNotEmpty() &&
            (applicationBox.selectedIndex == -1 || narrow || width >= JBUI.scale(900))
        applicationBox.preferredSize = Dimension(JBUI.scale(190), maxOf(JBUI.scale(24), runButton.preferredSize.height))
        val compact = width < JBUI.scale(620)
        runButton.text = text(if (compact) "run.compact" else "run")
        runButton.toolTipText = text("run")
        cancelButton.text = text(if (compact) "cancel.compact" else "cancel")
        cancelButton.toolTipText = text(when (runningOperation) { CancellationTarget.CORE_DIAGNOSES -> "cancel.diagnoses"; CancellationTarget.CORE_TOOLS -> "tools.cancel.all"; else -> "cancel.architecture" })
        locationsToggle.text = text("locations", findingsModel.size())
        listOf(runButton, cancelButton, locationsToggle, detailsToggle).forEach(SillbeamUi::control)
        locationsToggle.accessibleContext.accessibleName = locationsToggle.text
        summary.text = lastSnapshot?.let(DiagnosticsPresentation::metrics) ?: ""
        val minimumTitle = minOf(statusTitle.preferredSize.width, JBUI.scale(300))
        val availableMetrics = if (narrow) width - JBUI.scale(32) else width - minimumTitle - actions.preferredSize.width - JBUI.scale(52)
        summary.lineWrap = sidebar
        summary.wrapStyleWord = true
        summary.isVisible = lastSnapshot != null && (sidebar || summary.preferredSize.width <= availableMetrics)
        if (!summary.isVisible && lastSnapshot != null) {
            summary.text = text("finding.count", findingsModel.size())
            summary.isVisible = summary.preferredSize.width <= availableMetrics
        }
        showMainCard()
        revalidate(); repaint()
    }
    private fun updateFindingExplanation() {
        findingDetail.text = findingsList.selectedValue?.let {
            if (technicalToggle.isSelected) DiagnosticsPresentation.detail(it) else DiagnosticsPresentation.explanation(it)
        } ?: text("choose")
        findingDetail.caretPosition = 0
    }
    private fun openSelection() {
        val finding = findingsList.selectedValue ?: return
        if (finding.file != null && finding.line != null) navigate(finding)
    }
    private fun showMainCard() {
        (contentDeck.layout as CardLayout).show(contentDeck, when {
            doctorToggle.isSelected -> "doctor"
            lastSnapshot?.report?.coreData != null -> "live"
            originalPhase == OriginalPhase.READY -> "core"
            else -> "empty"
        })
    }
    fun updateTools(tools: CoreToolsService, canRun: Boolean, snapshot: Snapshot? = lastSnapshot) {
        toolsAvailable = true; toolsBusy = tools.busy
        graphButton.isEnabled = canRun && tools.graph.phase != ToolPhase.LOADING || tools.graph.value != null
        graphButton.toolTipText = text(if (tools.graph.value != null) "tools.graph.open" else "tools.graph.generate")
        graphAction = { CoreToolActions.safely(project) { if (tools.graph.value != null) tools.openGraph() else tools.generateGraph() } }
        doctorToggle.isVisible = true; doctorToggle.isEnabled = canRun || tools.doctor.phase != ToolPhase.IDLE
        runDoctor = { CoreToolActions.safely(project) { tools.runDoctor() } }; cancelDoctor = { tools.cancelDoctor() }
        doctorView.update(tools.doctor, canRun)
        toolsMenu.isVisible = true; toolsMenu.removeAll()
        fun action(key: String, enabled: Boolean, invoke: () -> Unit) { toolsMenu.add(JMenuItem(text(key)).apply { isEnabled = enabled; addActionListener { CoreToolActions.safely(project, invoke) } }) }
        action("tools.doctor.run", canRun && tools.doctor.phase != ToolPhase.LOADING) { doctorToggle.doClick(); tools.runDoctor() }
        action("tools.doctor.cancel", tools.doctor.phase == ToolPhase.LOADING) { tools.cancelDoctor() }
        toolsMenu.addSeparator()
        toolsMenu.add(JMenuItem(text("tools.graph.state", text(if (tools.graph.phase == ToolPhase.READY && tools.graph.value != null) "tools.graph.exit.${tools.graph.value!!.exitCode}" else "tools.phase.${tools.graph.phase.name.lowercase()}"))).apply { isEnabled = false })
        tools.graph.error?.let { error -> toolsMenu.add(JMenuItem(error).apply { isEnabled = false; putClientProperty("html.disable", true) }) }
        action("tools.graph.generate", canRun) { tools.generateGraph() }
        action("tools.graph.focus", canRun && !snapshot?.report?.modules.isNullOrEmpty()) { CoreToolActions.chooseModule(project) { owner, descriptor -> tools.generateGraph(owner, descriptor) } }
        action("tools.graph.open", tools.graph.value != null) { tools.openGraph() }
        action("tools.graph.cancel", tools.graph.phase == ToolPhase.LOADING) { tools.cancelGraph() }
        toolsMenu.addSeparator()
        action("tools.inspect", canRun && !snapshot?.report?.modules.isNullOrEmpty()) { CoreToolActions.chooseModule(project) { owner, descriptor -> tools.inspectModule(owner, descriptor, false) } }
        action("tools.inspect.verbose", canRun && !snapshot?.report?.modules.isNullOrEmpty()) { CoreToolActions.chooseModule(project) { owner, descriptor -> tools.inspectModule(owner, descriptor, true) } }
        action("tools.inspect.cancel", tools.inspection.phase == ToolPhase.LOADING) { tools.cancelInspection() }
        tools.inspection.error?.let { error -> toolsMenu.add(JMenuItem(error).apply { isEnabled = false; putClientProperty("html.disable", true) }) }
        updateLocationsLayout()
    }
    fun updateApplications(applications: List<CoreApplication>, selected: CoreApplication?, canRun: Boolean) {
        applicationContext = true
        permittedToRun = canRun
        updatingApplications = true
        try {
            if (applicationChoices != applications) {
                applicationChoices = applications.toList()
                val names = applications.groupingBy { it.root.fileName }.eachCount()
                applicationBox.model = DefaultComboBoxModel(applications.map { app ->
                    val name = if (names[app.root.fileName] == 1) app.root.fileName else app.root
                    "$name · Core ${app.version}"
                }.toTypedArray())
            }
            applicationBox.selectedIndex = applications.indexOfFirst { it.root == selected?.root }
            applicationBox.toolTipText = selected?.root?.toString() ?: text("live.application")
        } finally { updatingApplications = false }
        runButton.isEnabled = canRun && runningOperation == null
        updateLocationsLayout()
    }
    fun update(status: String, snapshot: Snapshot?, original: OriginalView) {
        snapshot?.application?.root?.let { root = it }
        if (disposed) return
        val state = ArchitecturePresentation.from(status, snapshot)
        statusText = state.title
        statusTitle.text = state.title
        statusTitle.icon = when (state.phase) {
            ArchitecturePhase.VALID -> AllIcons.General.InspectionsOK
            ArchitecturePhase.VIOLATIONS -> AllIcons.General.Error
            ArchitecturePhase.INCOMPLETE, ArchitecturePhase.ERROR, ArchitecturePhase.CONFIGURATION, ArchitecturePhase.UNSUPPORTED -> AllIcons.General.Warning
            else -> AllIcons.General.Information
        }
        statusTitle.foreground = if (state.phase == ArchitecturePhase.VIOLATIONS) UIUtil.getErrorForeground() else UIUtil.getLabelForeground()
        summary.text = DiagnosticsPresentation.summary(status, snapshot).substringAfter('\n', "")
        statusTitle.toolTipText = "<html>" + com.intellij.openapi.util.text.StringUtil.escapeXmlEntities(state.title + "\n" + summary.text + "\n" + state.detail).replace("\n", "<br>") + "</html>"
        countItem.text = "<html>" + com.intellij.openapi.util.text.StringUtil.escapeXmlEntities(summary.text.ifEmpty { state.title }).replace(" · ", "<br>") + "</html>"
        if (snapshot !== lastSnapshot) {
            val selected = findingsList.selectedValue
            val selectedIndex = findingsList.selectedIndex
            findingsModel.clear()
            val findings = snapshot?.report?.findings.orEmpty()
            fileCounts = findings.groupingBy { it.file }.eachCount()
            findings.forEach(findingsModel::addElement)
            val identity = findings.indexOfFirst { it === selected }
            val retained = if (identity >= 0) identity else if (selectedIndex in findings.indices && findings[selectedIndex] == selected) selectedIndex else -1
            if (retained >= 0) findingsList.selectedIndex = retained
            else if (!findingsModel.isEmpty) findingsList.selectedIndex = 0
            else { findingDetail.text = ""; openButton.isEnabled = false }
            lastSnapshot = snapshot
        }
        locationsToggle.text = text("locations", findingsModel.size())
        locationsHeading.text = text("reported", findingsModel.size())
        SillbeamUi.control(locationsToggle)
        locationsToggle.isEnabled = !findingsModel.isEmpty
        locationsToggle.isVisible = !sidebar && !findingsModel.isEmpty
        updateLocationsLayout()
        val live = snapshot?.report?.coreData != null
        liveView.showSnapshot(snapshot.takeIf { live })
        val current = original.takeIf { !live && snapshot != null && it.owner === snapshot } ?: OriginalView()
        originalPhase = current.phase
        val ready = current.phase == OriginalPhase.READY
        runningOperation = when {
            state.phase == ArchitecturePhase.RUNNING -> CancellationTarget.ARCHITECTURE
            current.phase == OriginalPhase.LOADING -> CancellationTarget.CORE_DIAGNOSES
            toolsBusy -> CancellationTarget.CORE_TOOLS
            else -> null
        }
        val running = runningOperation != null
        cancelButton.toolTipText = text(when (runningOperation) { CancellationTarget.CORE_DIAGNOSES -> "cancel.diagnoses"; CancellationTarget.CORE_TOOLS -> "tools.cancel.all"; else -> "cancel.architecture" })
        runButton.isEnabled = state.phase != ArchitecturePhase.RUNNING && current.phase != OriginalPhase.LOADING && permittedToRun
        cancelButton.isVisible = running; cancelButton.isEnabled = running
        loadButton.isEnabled = !live && snapshot != null && current.phase in setOf(OriginalPhase.NOT_LOADED, OriginalPhase.ERROR, OriginalPhase.CANCELLED)
        loadButton.isVisible = !live && snapshot != null && (current.phase in setOf(OriginalPhase.ERROR, OriginalPhase.CANCELLED) || current.phase == OriginalPhase.NOT_LOADED && !active)
        loadButton.text = text(if (current.phase in setOf(OriginalPhase.ERROR, OriginalPhase.CANCELLED)) "retry" else "load")
        SillbeamUi.control(loadButton)
        originalStatus.text = when (current.phase) {
            OriginalPhase.NOT_LOADED -> text("not.loaded")
            OriginalPhase.LOADING -> text("loading")
            OriginalPhase.READY -> ""
            OriginalPhase.ERROR -> current.error ?: text("load.error")
            OriginalPhase.CANCELLED -> text("load.cancelled")
        }
        searchBar.isVisible = ready && searchRequested
        search.isEnabled = ready
        searchToggle.isVisible = !live
        originalMenuItem.isVisible = !live
        previousMenuItem.isVisible = !live; nextMenuItem.isVisible = !live; nextSectionButton.isVisible = !live
        searchToggle.isEnabled = ready
        nextSectionButton.isEnabled = ready
        referenceToggle.isEnabled = ready
        originalMenuItem.isEnabled = ready
        originalMenuItem.isSelected = referenceToggle.isSelected
        technicalToggle.isEnabled = findingsList.selectedValue != null
        technicalMenuItem.isEnabled = technicalToggle.isEnabled
        previousMenuItem.isEnabled = ready
        nextMenuItem.isEnabled = ready
        cliView.showOutput(if (ready) current.text else "")
        emptyTitle.text = when {
            current.phase == OriginalPhase.LOADING -> text("loading")
            current.phase == OriginalPhase.ERROR -> text("load.error")
            current.phase == OriginalPhase.CANCELLED -> text("load.cancelled")
            else -> state.title
        }
        emptyMessage.text = when {
            current.phase == OriginalPhase.ERROR -> current.error ?: text("load.error")
            snapshot != null -> listOf(summary.text, originalStatus.text).filter { it.isNotBlank() }.joinToString("\n\n")
            else -> state.detail
        }
        showMainCard()
        demandVisibleSnapshot()
    }
    private fun wrappedText(name: String): JBTextArea = JBTextArea().apply {
        isEditable = false; isOpaque = false; lineWrap = true; wrapStyleWord = true; font = SillbeamUi.font()
        accessibleContext.accessibleName = name
    }
    override fun dispose() { disposed = true; active = false; overflow.isVisible = false }
}
class ProblemsWindow : ToolWindowFactory {
    override fun createToolWindowContent(project: Project, toolWindow: ToolWindow) {
        toolWindow.title = "Sillbeam"
        val service = project.getService(AnalysisService::class.java)
        val root = Path.of(project.basePath ?: return)
        val panel = ProblemsPanel(project, root, { service.request() }, { target ->
            when (target) {
                CancellationTarget.ARCHITECTURE -> service.cancel()
                CancellationTarget.CORE_DIAGNOSES -> service.cancelOriginalDiagnostics()
                CancellationTarget.CORE_TOOLS -> project.getService(CoreToolsService::class.java).cancelAll()
            }
        }, { service.requestOriginalDiagnostics() }) { finding ->
            val owner = service.snapshots.current
            val applicationRoot = owner?.application?.root ?: root
            if (owner == null || owner.report.findings.none { it === finding }) return@ProblemsPanel
            AppExecutorUtil.getAppExecutorService().execute {
                val (path, line) = Locations.navigation(applicationRoot, finding) ?: return@execute
                val file = LocalFileSystem.getInstance().refreshAndFindFileByNioFile(path) ?: return@execute
                ToolWindowManager.getInstance(project).invokeLater {
                    if (!project.isDisposed && file.isValid && service.snapshots.current === owner) OpenFileDescriptor(project, file, line, 0).navigate(true)
                }
            }
        }
        panel.reloadApplications = { service.reloadApplications() }
        panel.selectApplication = { service.selectApplication(it.root) }
        panel.openDiagnosisFile = { owner, candidate ->
            if (service.snapshots.current === owner && owner.report.coreData?.let { data -> CoreDiagnosisPresentation.present(data).any { candidate in it.files } } == true) {
                AppExecutorUtil.getAppExecutorService().execute {
                    val applicationRoot = owner.application?.root
                    val path = applicationRoot?.let { Locations.resolve(it, candidate) }
                    val file = path?.let { LocalFileSystem.getInstance().refreshAndFindFileByNioFile(it) }
                    if (file != null) ToolWindowManager.getInstance(project).invokeLater {
                        if (!project.isDisposed && file.isValid && service.snapshots.current === owner) OpenFileDescriptor(project, file, 0).navigate(true)
                    }
                }
            }
        }
        val tools = project.getService(CoreToolsService::class.java)
        val update = {
            panel.updateTools(tools, service.activeApplication != null && com.intellij.ide.trustedProjects.TrustedProjects.isProjectTrusted(project), service.snapshots.current)
            panel.updateApplications(service.applications, service.activeApplication, service.activeApplication != null && com.intellij.ide.trustedProjects.TrustedProjects.isProjectTrusted(project))
            panel.update(service.status, service.snapshots.current, service.originalDiagnostics.view)
        }
        project.messageBus.connect(panel).subscribe(SillbeamEvents.TOPIC, object : SillbeamListener {
            override fun changed() { update() }
            override fun showDiagnosis(owner: Snapshot, id: String) {
                if (service.snapshots.current !== owner) return
                update()
                panel.diagnosesToggle.doClick()
                panel.liveView.focusDiagnosis(owner, id)
            }
        })
        fun updatePlacement() { panel.setSidebarLayout(toolWindow.anchor == com.intellij.openapi.wm.ToolWindowAnchor.LEFT || toolWindow.anchor == com.intellij.openapi.wm.ToolWindowAnchor.RIGHT) }
        updatePlacement(); update(); panel.setActive(toolWindow.isVisible)
        project.messageBus.connect(panel).subscribe(ToolWindowManagerListener.TOPIC, object : ToolWindowManagerListener {
            override fun stateChanged(toolWindowManager: ToolWindowManager) { updatePlacement(); panel.setActive(toolWindow.isVisible) }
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
