package dev.websign.sillbeam

import com.intellij.openapi.components.*
import com.intellij.openapi.options.Configurable
import com.intellij.openapi.options.ConfigurationException
import com.intellij.openapi.project.Project
import com.intellij.util.xmlb.XmlSerializerUtil
import javax.swing.*

@Service(Service.Level.PROJECT)
@State(name = "SillbeamSettings", storages = [Storage("sillbeam.xml")])
class SillbeamSettings : PersistentStateComponent<SillbeamSettings> {
    var activeApplication = ""
    var applicationRoot = ""
    var automatic = true
    var onSave = true
    var liveMode = false
    var saveAfterPause = false
    var debounceMs = 800
    var phpExecutable = ""
    var timeoutSeconds = 60
    /** auto follows the IDE locale; de/en explicitly select Core diagnosis language. */
    var language = "auto"
    override fun getState() = this
    override fun loadState(state: SillbeamSettings) { XmlSerializerUtil.copyBean(state, this) }
}
class SillbeamConfigurable(private val project: Project) : Configurable {
    private val automatic = JCheckBox(SillbeamBundle.message("settings.automatic"))
    private val onSave = JCheckBox(SillbeamBundle.message("settings.onSave"))
    private val liveMode = JCheckBox(SillbeamBundle.message("settings.liveMode"))
    private val mode = JCheckBox(SillbeamBundle.message("settings.save"))
    private val debounce = JSpinner(SpinnerNumberModel(800, 100, 10000, 100))
    private val timeout = JSpinner(SpinnerNumberModel(60, 1, 600, 1))
    private val php = JTextField(36)
    private val application = JComboBox<String>()
    private val applicationRoot = JTextField(36)
    private val language = com.intellij.openapi.ui.ComboBox(arrayOf("auto", "de", "en")).apply {
        renderer = object : DefaultListCellRenderer() {
            override fun getListCellRendererComponent(list: JList<*>?, value: Any?, index: Int, selected: Boolean, focus: Boolean): java.awt.Component =
                super.getListCellRendererComponent(list, when (value) {
                    "auto", "de", "en" -> SillbeamBundle.message("settings.language.$value")
                    else -> value
                }, index, selected, focus)
        }
        accessibleContext.accessibleName = SillbeamBundle.message("settings.language")
        toolTipText = SillbeamBundle.message("settings.language.tip")
    }
    private fun languageSection(): JComponent = JPanel(java.awt.BorderLayout(0, com.intellij.util.ui.JBUI.scale(4))).apply {
        border = com.intellij.util.ui.JBUI.Borders.emptyBottom(12)
        add(JLabel(SillbeamBundle.message("settings.language")).apply { labelFor = language }, java.awt.BorderLayout.NORTH)
        add(language, java.awt.BorderLayout.CENTER)
        add(com.intellij.ui.components.JBTextArea(SillbeamBundle.message("settings.language.tip")).apply {
            isEditable = false; isOpaque = false; lineWrap = true; wrapStyleWord = true; rows = 2
            font = com.intellij.util.ui.UIUtil.getLabelFont()
            foreground = com.intellij.util.ui.UIUtil.getContextHelpForeground()
        }, java.awt.BorderLayout.SOUTH)
        maximumSize = java.awt.Dimension(Int.MAX_VALUE, preferredSize.height)
    }
    private fun settings() = project.getService(SillbeamSettings::class.java)
    override fun getDisplayName() = "Sillbeam"
    override fun createComponent(): JComponent = JPanel().apply {
        layout = BoxLayout(this, BoxLayout.Y_AXIS)
        add(languageSection())
        add(JLabel(SillbeamBundle.message("settings.application"))); add(application)
        add(JLabel(SillbeamBundle.message("settings.application.root"))); add(applicationRoot)
        add(automatic); add(onSave); add(liveMode); add(mode)
        add(JLabel(SillbeamBundle.message("settings.manual")))
        add(JLabel(SillbeamBundle.message("settings.debounce"))); add(debounce)
        add(JLabel(SillbeamBundle.message("settings.timeout"))); add(timeout)
        add(JLabel(SillbeamBundle.message("settings.php"))); add(php)
        add(JLabel(SillbeamBundle.message("settings.saved")))
        components.filterIsInstance<JComponent>().forEach { it.alignmentX = java.awt.Component.LEFT_ALIGNMENT }
        reset()
    }
    override fun isModified(): Boolean = settings().let {
        onSave.isSelected != it.onSave || liveMode.isSelected != it.liveMode || automatic.isSelected != it.automatic || mode.isSelected != it.saveAfterPause || debounce.value != it.debounceMs || timeout.value != it.timeoutSeconds || php.text.trim() != it.phpExecutable || language.selectedItem != it.language || application.selectedItem != it.activeApplication || applicationRoot.text.trim() != it.applicationRoot
    }
    override fun apply() {
        val path = php.text.trim()
        if (path.isNotEmpty() && (!java.nio.file.Path.of(path).isAbsolute || !java.nio.file.Files.isExecutable(java.nio.file.Path.of(path))))
            throw ConfigurationException(SillbeamBundle.message("settings.invalid"))
        settings().apply {
            this.automatic = this@SillbeamConfigurable.automatic.isSelected
            onSave = this@SillbeamConfigurable.onSave.isSelected
            liveMode = this@SillbeamConfigurable.liveMode.isSelected
            saveAfterPause = mode.isSelected; debounceMs = debounce.value as Int
            timeoutSeconds = timeout.value as Int; phpExecutable = path
            language = this@SillbeamConfigurable.language.selectedItem as String
            activeApplication = this@SillbeamConfigurable.application.selectedItem as? String ?: ""
            applicationRoot = this@SillbeamConfigurable.applicationRoot.text.trim()
        }
        project.getService(AnalysisService::class.java).settingsChanged()
    }
    override fun reset() { settings().let {
        application.removeAllItems()
        (listOf("") + project.getService(AnalysisService::class.java).applications.map { app -> app.root.toString() } + listOf(it.activeApplication)).distinct().forEach(application::addItem)
        application.selectedItem = it.activeApplication
        applicationRoot.text = it.applicationRoot
        onSave.isSelected = it.onSave; liveMode.isSelected = it.liveMode
        automatic.isSelected = it.automatic; mode.isSelected = it.saveAfterPause
        debounce.value = it.debounceMs.coerceIn(100, 10000); timeout.value = it.timeoutSeconds.coerceIn(1, 600); php.text = it.phpExecutable
        language.selectedItem = it.language.takeIf { value -> value in setOf("auto", "de", "en") } ?: "auto"
    } }
}
