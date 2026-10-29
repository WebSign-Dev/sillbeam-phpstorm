package dev.websign.sillbeam

import com.intellij.lang.annotation.AnnotationHolder
import com.intellij.lang.annotation.ExternalAnnotator
import com.intellij.lang.annotation.HighlightSeverity
import com.intellij.openapi.editor.EditorFactory
import com.intellij.openapi.editor.event.DocumentEvent
import com.intellij.openapi.editor.event.DocumentListener
import com.intellij.openapi.fileEditor.FileDocumentManagerListener
import com.intellij.openapi.project.Project
import com.intellij.openapi.startup.ProjectActivity
import com.intellij.openapi.util.TextRange
import com.intellij.psi.PsiFile
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import java.nio.file.Path

class SillbeamStartup : ProjectActivity {
    override suspend fun execute(project: Project) {
        val service = project.getService(AnalysisService::class.java)
        EditorFactory.getInstance().eventMulticaster.addDocumentListener(object : DocumentListener {
            override fun documentChanged(event: DocumentEvent) { service.edited(event.document) }
        }, service)
        com.intellij.openapi.application.ApplicationManager.getApplication().messageBus.connect(service).subscribe(FileDocumentManagerListener.TOPIC, object : FileDocumentManagerListener {
            override fun afterDocumentSaved(document: com.intellij.openapi.editor.Document) { service.saved(document) }
        })
        project.messageBus.connect(service).subscribe(com.intellij.openapi.vfs.VirtualFileManager.VFS_CHANGES,
            object : com.intellij.openapi.vfs.newvfs.BulkFileListener {
                override fun after(events: List<com.intellij.openapi.vfs.newvfs.events.VFileEvent>) {
                    val base = project.basePath ?: return
                    if (events.any { event ->
                        val path = event.path
                        path.startsWith("$base/") && !path.contains("/var/") &&
                            (path.endsWith("/composer/installed.json") || path == "$base/composer.json" || path == "$base/composer.lock" ||
                            (!path.contains("/vendor/") && (path.endsWith(".yaml") || (path.endsWith(".php") && !event.isFromSave))))
                    }) service.externalChanged()
                }
            })
        service.start()
    }
}
data class EditorInput(val path: Path, val text: String, val snapshot: Snapshot, val root: Path)
data class EditorResult(val text: String, val findings: List<Finding>, val snapshot: Snapshot)
class SillbeamAnnotator : ExternalAnnotator<EditorInput, EditorResult>() {
    override fun collectInformation(file: PsiFile): EditorInput? {
        val virtual = file.virtualFile ?: return null
        if (!virtual.extension.equals("php", true)) return null
        val snapshot = file.project.getService(AnalysisService::class.java).snapshots.current ?: return null
        val path = try { Path.of(virtual.path).normalize() } catch (_: Exception) { return null }
        val text = file.text
        if (snapshot.contents[path] != text) return null
        return EditorInput(path, text, snapshot, Path.of(file.project.basePath ?: return null))
    }
    override fun doAnnotate(input: EditorInput): EditorResult = EditorResult(input.text, input.snapshot.report.findings.filter {
        Locations.resolve(input.root, it.file)?.equals(try { input.path.toRealPath() } catch (_: Exception) { null }) == true
    }, input.snapshot)
    override fun apply(file: PsiFile, result: EditorResult, holder: AnnotationHolder) {
        val current = file.project.getService(AnalysisService::class.java).snapshots.current ?: return
        val path = try { Path.of(file.virtualFile.path).normalize() } catch (_: Exception) { return }
        if (current !== result.snapshot || file.text != result.text || current.contents[path] != result.text) return
        result.findings.forEach { finding ->
            val range = finding.line?.let { Locations.lineRange(result.text, it) } ?: return@forEach
            holder.newAnnotation(HighlightSeverity.ERROR, "Sillbeam: ${DiagnosticsPresentation.message(finding)}")
                .range(TextRange(range.first, range.second))
                .tooltip(DiagnosticsPresentation.tooltip(finding)).create()
        }
    }
}
class RunArchitectureAction : AnAction() {
    override fun actionPerformed(event: AnActionEvent) { event.project?.getService(AnalysisService::class.java)?.request() }
    override fun update(event: AnActionEvent) { event.presentation.isEnabledAndVisible = event.project != null }
}
