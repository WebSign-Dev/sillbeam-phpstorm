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
    var automatic = true
    var saveAfterPause = false
    var debounceMs = 800
    var phpExecutable = ""
    var timeoutSeconds = 30
    override fun getState() = this
    override fun loadState(state: SillbeamSettings) { XmlSerializerUtil.copyBean(state, this) }
}
class SillbeamConfigurable(private val project: Project) : Configurable {
    private val automatic = JCheckBox("Enable automatic architecture checks")
    private val mode = JCheckBox("After typing pause: SAVE changed PHP file automatically, then check")
    private val debounce = JSpinner(SpinnerNumberModel(800, 100, 10000, 100))
    private val timeout = JSpinner(SpinnerNumberModel(30, 1, 600, 1))
    private val php = JTextField(36)
    private fun settings() = project.getService(SillbeamSettings::class.java)
    override fun getDisplayName() = "Sillbeam"
    override fun createComponent(): JComponent = JPanel().apply {
        layout = BoxLayout(this, BoxLayout.Y_AXIS)
        add(automatic); add(mode)
        add(JLabel("Unchecked: check after Save; the plugin does not save files."))
        add(JLabel("Debounce (milliseconds)")); add(debounce)
        add(JLabel("Timeout (seconds)")); add(timeout)
        add(JLabel("Local PHP executable override (empty: configured PhpStorm interpreter)")); add(php)
        add(JLabel("Core 0.3.0+ checks the full saved architecture; unsaved buffers are not analyzed."))
        reset()
    }
    override fun isModified(): Boolean = settings().let {
        automatic.isSelected != it.automatic || mode.isSelected != it.saveAfterPause || debounce.value != it.debounceMs || timeout.value != it.timeoutSeconds || php.text.trim() != it.phpExecutable
    }
    override fun apply() {
        val path = php.text.trim()
        if (path.isNotEmpty() && (!java.nio.file.Path.of(path).isAbsolute || !java.nio.file.Files.isExecutable(java.nio.file.Path.of(path))))
            throw ConfigurationException("Choose an absolute path to an executable local PHP interpreter")
        settings().apply {
            this.automatic = this@SillbeamConfigurable.automatic.isSelected
            saveAfterPause = mode.isSelected; debounceMs = debounce.value as Int
            timeoutSeconds = timeout.value as Int; phpExecutable = path
        }
        project.getService(AnalysisService::class.java).settingsChanged()
    }
    override fun reset() { settings().let {
        automatic.isSelected = it.automatic; mode.isSelected = it.saveAfterPause
        debounce.value = it.debounceMs.coerceIn(100, 10000); timeout.value = it.timeoutSeconds.coerceIn(1, 600); php.text = it.phpExecutable
    } }
}
