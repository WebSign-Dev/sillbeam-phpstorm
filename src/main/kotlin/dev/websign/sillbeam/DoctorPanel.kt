package dev.websign.sillbeam

import com.intellij.ui.components.JBScrollPane
import com.intellij.util.ui.JBUI
import java.awt.BorderLayout
import java.awt.FlowLayout
import javax.swing.*

/** Every check, repeated identity, summary count and error remains visible as supplied by Core. */
class DoctorPanel(run: () -> Unit, cancel: () -> Unit) : JPanel(BorderLayout()) {
    val runButton = JButton(SillbeamBundle.message("tools.doctor.run")).apply { addActionListener { run() } }
    val cancelButton = JButton(SillbeamBundle.message("cancel")).apply { addActionListener { cancel() } }
    val stateLabel = JLabel()
    private val results = DiagnosisColumn()
    private var rendered: ToolState<DoctorReport>? = null
    init {
        add(JPanel(com.intellij.util.ui.WrapLayout(FlowLayout.LEADING)).apply { add(runButton); add(cancelButton); add(stateLabel) }, BorderLayout.NORTH)
        add(JBScrollPane(results).apply { border = JBUI.Borders.empty() }, BorderLayout.CENTER)
        update(ToolState(), false)
    }
    fun applyTheme() {
        SillbeamUi.control(runButton); SillbeamUi.control(cancelButton)
        stateLabel.font = SillbeamUi.font()
        fun apply(container: java.awt.Container) { container.components.forEach { if (it is DiagnosisText) it.refreshTheme(); if (it is java.awt.Container) apply(it) } }
        apply(results)
    }
    fun update(state: ToolState<DoctorReport>, canRun: Boolean) {
        runButton.isEnabled = canRun && state.phase != ToolPhase.LOADING
        cancelButton.isVisible = state.phase == ToolPhase.LOADING
        stateLabel.text = state.value?.status?.let { SillbeamBundle.message("tools.doctor.status.${it.replace(' ', '_')}") }
            ?: SillbeamBundle.message("tools.phase.${state.phase.name.lowercase()}")
        if (state == rendered) return
        rendered = state; results.removeAll()
        fun text(value: String, heading: Boolean = false) { results.add(DiagnosisText(value, heading).apply { border = JBUI.Borders.empty(4, 12) }) }
        state.error?.let { text(it) }
        state.value?.let { report ->
            text(report.summary.entries.joinToString(" · ") { (key, count) -> SillbeamBundle.message("tools.doctor.status.${key.replace(' ', '_')}") + ": $count" })
            report.checks.forEach { check ->
                text(check.description, true)
                text(SillbeamBundle.message("tools.doctor.status.${check.status.replace(' ', '_')}") + " · " + check.id)
                text(check.detail)
            }
            report.errors.forEach { error -> text(error.code, true); text(error.message) }
        }
        applyTheme(); results.revalidate(); revalidate(); repaint()
    }
}
