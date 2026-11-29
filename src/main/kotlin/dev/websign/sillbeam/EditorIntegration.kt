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
                    service.filesChanged(events)
                }
            })
        service.start()
    }
}
data class EditorInput(val path: Path, val text: String, val snapshot: Snapshot, val root: Path)
data class EditorResult(val text: String, val findings: List<Finding>, val snapshot: Snapshot)
class SillbeamAnnotator : ExternalAnnotator<EditorInput, EditorResult>() {
    // The default overload suppresses annotators when the IDE already found errors.
    // These findings are already verified by Core against the saved snapshot.
    override fun collectInformation(file: PsiFile, editor: com.intellij.openapi.editor.Editor, hasErrors: Boolean): EditorInput? =
        collectInformation(file)

    override fun collectInformation(file: PsiFile): EditorInput? {
        val virtual = file.virtualFile ?: return null
        if (!virtual.extension.equals("php", true)) return null
        val snapshot = file.project.getService(AnalysisService::class.java).snapshots.current ?: return null
        val path = try { Path.of(virtual.canonicalPath ?: virtual.path).normalize() } catch (_: Exception) { return null }
        val saved = snapshot.contents[path] ?: return null
        val text = file.text
        if (saved != text) return null
        return EditorInput(path, text, snapshot, snapshot.application?.root ?: Path.of(file.project.basePath ?: return null))
    }
    override fun doAnnotate(input: EditorInput): EditorResult {
        val path = try { input.path.toRealPath() } catch (_: java.io.IOException) { return EditorResult(input.text, emptyList(), input.snapshot) }
        val matches = input.snapshot.report.findings.filter { Locations.resolve(input.root, it.file) == path }
        return EditorResult(input.text, matches, input.snapshot)
    }
    override fun apply(file: PsiFile, result: EditorResult, holder: AnnotationHolder) {
        val current = file.project.getService(AnalysisService::class.java).snapshots.current ?: return
        val path = try { Path.of(file.virtualFile.canonicalPath ?: file.virtualFile.path).normalize() } catch (_: Exception) { return }
        if (current !== result.snapshot || file.text != result.text || current.contents[path] != result.text) return
        result.findings.forEach { finding ->
            val range = finding.line?.let { Locations.lineRange(result.text, it) } ?: return@forEach
            val annotation = holder.newAnnotation(HighlightSeverity.ERROR, "Sillbeam: ${DiagnosticsPresentation.message(finding, current.application?.root)}")
                .range(TextRange(range.first, range.second))
                .tooltip(DiagnosticsPresentation.tooltip(finding, current.report.modules, current.application?.root))
            finding.diagnosisId?.let { id -> annotation.withFix(ShowCoreSolution(current, id)) }
            annotation.create()
        }
    }
}
class RunArchitectureAction : AnAction() {
    override fun actionPerformed(event: AnActionEvent) { event.project?.getService(AnalysisService::class.java)?.request() }
    override fun update(event: AnActionEvent) { event.presentation.isEnabledAndVisible = event.project != null }
}

/** Navigates to existing Core advice. It never changes source or produces a finding. */
class ShowCoreSolution(private val owner: Snapshot, private val diagnosisId: String) : com.intellij.codeInsight.intention.IntentionAction {
    override fun getText() = SillbeamBundle.message("editor.show.solution")
    override fun getFamilyName() = "Sillbeam"
    override fun startInWriteAction() = false
    override fun isAvailable(project: Project, editor: com.intellij.openapi.editor.Editor?, file: PsiFile?) =
        project.getService(AnalysisService::class.java).snapshots.current === owner &&
            owner.report.diagnoses.any { it.id == diagnosisId } && file != null &&
            SillbeamAnnotator().collectInformation(file)?.snapshot === owner
    override fun invoke(project: Project, editor: com.intellij.openapi.editor.Editor?, file: PsiFile?) {
        if (!isAvailable(project, editor, file)) return
        val window = com.intellij.openapi.wm.ToolWindowManager.getInstance(project).getToolWindow("Sillbeam Problems") ?: return
        window.show { if (isAvailable(project, editor, file)) project.messageBus.syncPublisher(SillbeamEvents.TOPIC).showDiagnosis(owner, diagnosisId) }
    }
}
