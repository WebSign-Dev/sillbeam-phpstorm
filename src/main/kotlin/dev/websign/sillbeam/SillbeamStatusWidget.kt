package dev.websign.sillbeam

import com.intellij.openapi.project.Project
import com.intellij.openapi.wm.StatusBar
import com.intellij.openapi.wm.StatusBarWidget
import com.intellij.openapi.wm.StatusBarWidgetFactory
import com.intellij.util.Consumer
import java.awt.event.MouseEvent

class SillbeamStatusWidgetFactory : StatusBarWidgetFactory {
    override fun getId() = SillbeamStatusWidget.ID
    override fun getDisplayName() = "Sillbeam"
    override fun isAvailable(project: Project) = true
    override fun isEnabledByDefault() = true
    override fun createWidget(project: Project): StatusBarWidget = SillbeamStatusWidget(project)
    override fun canBeEnabledOn(statusBar: StatusBar) = true
}
class SillbeamStatusWidget(private val project: Project) : StatusBarWidget, StatusBarWidget.TextPresentation {
    companion object { const val ID = "Sillbeam.Status" }
    private var bar: StatusBar? = null
    init {
        project.messageBus.connect(this).subscribe(SillbeamEvents.TOPIC, object : SillbeamListener {
            override fun changed() { bar?.updateWidget(ID) }
        })
    }
    override fun ID() = ID
    override fun getPresentation(): StatusBarWidget.WidgetPresentation = this
    override fun getText(): String {
        val analysis = project.getService(AnalysisService::class.java)
        val snapshot = analysis.snapshots.current
        val label = if (snapshot?.report?.complete == true && snapshot.report.coreData?.errors?.any { it.code == "export.path_unavailable" } == true)
            SillbeamBundle.message(if (snapshot.report.valid) "tools.status.last.valid" else "tools.status.last.violations")
        else ArchitecturePresentation.from(if (snapshot == null) analysis.status else "", snapshot).title
        return "Sillbeam: $label"
    }
    override fun getTooltipText(): String {
        val analysis = project.getService(AnalysisService::class.java)
        return listOfNotNull(analysis.activeApplication?.root?.toString(), ArchitecturePresentation.from(analysis.status, analysis.snapshots.current).detail).joinToString("\n")
    }
    override fun getAlignment() = 0.5f
    override fun getClickConsumer(): Consumer<MouseEvent> = Consumer { project.getService(AnalysisService::class.java).request() }
    override fun install(statusBar: StatusBar) { bar = statusBar }
    override fun dispose() { bar = null }
}
