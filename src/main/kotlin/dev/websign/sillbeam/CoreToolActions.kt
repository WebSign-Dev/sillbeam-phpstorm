package dev.websign.sillbeam

import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.Messages
import com.intellij.openapi.ui.popup.JBPopupFactory
import javax.swing.DefaultListCellRenderer
import javax.swing.JList

object CoreToolActions {
    fun safely(project: Project, action: () -> Unit) {
        try { action() } catch (e: Exception) { Messages.showErrorDialog(project, e.message ?: SillbeamBundle.message("tools.execution.error"), "Sillbeam") }
    }
    fun chooseModule(project: Project, selected: (Snapshot, String) -> Unit) {
        val analysis = project.getService(AnalysisService::class.java)
        val owner = analysis.snapshots.current
        if (owner == null || owner.report.modules.isEmpty()) {
            Messages.showInfoMessage(project, SillbeamBundle.message(if (owner == null) "tools.run.first" else "tools.no.modules"), "Sillbeam")
            return
        }
        JBPopupFactory.getInstance().createPopupChooserBuilder(owner.report.modules)
            .setTitle(SillbeamBundle.message("tools.module.select"))
            .setRenderer(object : DefaultListCellRenderer() {
                override fun getListCellRendererComponent(list: JList<*>?, value: Any?, index: Int, selected: Boolean, focus: Boolean): java.awt.Component {
                    val module = value as? CoreModule
                    super.getListCellRendererComponent(list, module?.let { "${it.id} — ${it.className} · ${it.scope} · ${it.project ?: "shared"}" }.orEmpty(), index, selected, focus)
                    putClientProperty("html.disable", true)
                    return this
                }
            }).setItemChosenCallback { module ->
                if (!project.isDisposed && analysis.snapshots.current === owner) safely(project) { selected(owner, module.className) }
            }.createPopup().showInFocusCenter()
    }
}
