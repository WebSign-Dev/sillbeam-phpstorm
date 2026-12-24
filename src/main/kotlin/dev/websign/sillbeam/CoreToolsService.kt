package dev.websign.sillbeam

import com.intellij.openapi.Disposable
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.application.PathManager
import com.intellij.openapi.components.Service
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.fileEditor.OpenFileDescriptor
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.ide.trustedProjects.TrustedProjects
import com.intellij.testFramework.LightVirtualFile
import com.intellij.openapi.fileTypes.PlainTextFileType
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.CancellationException
import java.util.concurrent.Executors
import java.util.concurrent.Future

/** Each Core operation owns its request, result and cancellation independently of architecture. */
enum class ToolPhase { IDLE, LOADING, READY, ERROR, CANCELLED }
data class ToolState<T>(val phase: ToolPhase = ToolPhase.IDLE, val application: CoreApplication? = null, val value: T? = null, val error: String? = null)
data class CoreGraph(val svg: String, val application: CoreApplication, val exitCode: Int, val descriptor: String?)
data class ModuleInspection(val descriptor: String, val text: String, val verbose: Boolean, val exitCode: Int)
internal class CoreOperation<T> {
    @Volatile var state = ToolState<T>(); private set
    @Volatile private var generation = 0L
    var job: Future<*>? = null
    @Synchronized fun begin(app: CoreApplication, retain: Boolean): Long {
        job?.cancel(false)
        state = ToolState(ToolPhase.LOADING, app, if (retain) state.value else null)
        return ++generation
    }
    fun owns(token: Long) = generation == token
    @Synchronized fun complete(token: Long, value: T) { if (owns(token)) state = state.copy(phase = ToolPhase.READY, value = value, error = null) }
    @Synchronized fun fail(token: Long, error: String) { if (owns(token)) state = state.copy(phase = ToolPhase.ERROR, error = error) }
    @Synchronized fun cancel(reset: Boolean = false) {
        ++generation; job?.cancel(false); job = null
        state = if (reset) ToolState() else state.copy(phase = ToolPhase.CANCELLED, error = null)
    }
}
@Service(Service.Level.PROJECT)
class CoreToolsService(private val project: Project) : Disposable {
    private val analysis get() = project.getService(AnalysisService::class.java)
    private val doctorOperation = CoreOperation<DoctorReport>()
    private val graphOperation = CoreOperation<CoreGraph>()
    private val inspectionOperation = CoreOperation<ModuleInspection>()
    val doctor get() = doctorOperation.state
    val graph get() = graphOperation.state
    val inspection get() = inspectionOperation.state
    val busy get() = listOf(doctor.phase, graph.phase, inspection.phase).any { it == ToolPhase.LOADING }
    private val executor = Executors.newFixedThreadPool(3) { r -> Thread(r, "Sillbeam Core tools").apply { isDaemon = true } }
    @Volatile private var disposed = false
    private data class OwnedDocument(val file: VirtualFile, val revision: Long)
    private val documents = mutableMapOf<String, MutableList<OwnedDocument>>()
    init {
        project.messageBus.connect(this).subscribe(SillbeamEvents.TOPIC, object : SillbeamListener {
            override fun invalidated() { invalidate() }
        })
    }
    private fun notifyChanged() {
        ApplicationManager.getApplication().invokeLater { if (!disposed && !project.isDisposed) project.messageBus.syncPublisher(SillbeamEvents.TOPIC).changed() }
    }
    private fun requireApplication(): CoreApplication {
        check(TrustedProjects.isProjectTrusted(project)) { SillbeamBundle.message("tools.trust") }
        return checkNotNull(analysis.activeApplication) { SillbeamBundle.message("tools.select.application") }
    }
    private fun <T> launch(operation: CoreOperation<T>, retain: Boolean = false, snapshot: Snapshot? = null, work: (CoreApplication, CoreCliClient, () -> Boolean) -> T, present: (T, Long) -> Unit = { _, _ -> }) {
        if (disposed) return
        val app = requireApplication()
        val revision = analysis.revision
        val token = operation.begin(app, retain)
        fun current() = !disposed && !project.isDisposed && operation.owns(token) && analysis.activeApplication === app && analysis.revision == revision && TrustedProjects.isProjectTrusted(project) && (snapshot == null || analysis.snapshots.current === snapshot)
        notifyChanged()
        operation.job = executor.submit {
            try {
                checkCancelled { !current() }
                val value = work(app, analysis.cliClient(app) { !current() }, { !current() })
                if (current()) {
                    operation.complete(token, value)
                    ApplicationManager.getApplication().invokeLater { if (current()) present(value, revision) }
                }
            } catch (_: CancellationException) { if (current()) operation.cancel()
            } catch (_: InterruptedException) { Thread.currentThread().interrupt(); if (current()) operation.cancel()
            } catch (e: Exception) { if (current()) operation.fail(token, e.message ?: SillbeamBundle.message("tools.execution.error"))
            } finally { notifyChanged() }
        }
    }
    fun runDoctor() = launch(doctorOperation, work = { _, client, _ ->
        val result = client.run(listOf("sillbeam:doctor", "--format=json"))
        DoctorParser.parse(result.stdout, result.exit)
    })
    fun cancelDoctor() { if (doctor.phase == ToolPhase.LOADING) { doctorOperation.cancel(); notifyChanged() } }
    fun cancelGraph() { if (graph.phase == ToolPhase.LOADING) { graphOperation.cancel(); notifyChanged() } }
    fun cancelInspection() { if (inspection.phase == ToolPhase.LOADING) { inspectionOperation.cancel(); notifyChanged() } }
    fun cancelAll() { cancelDoctor(); cancelGraph(); cancelInspection() }
    fun inspectModule(owner: Snapshot, descriptor: String, verbose: Boolean) {
        require(owner === analysis.snapshots.current && owner.application === analysis.activeApplication && owner.report.modules.any { it.className == descriptor }) { SillbeamBundle.message("tools.run.first") }
        launch(inspectionOperation, snapshot = owner, work = { _, client, _ ->
            val result = client.run(listOf("sillbeam:inspect:module", descriptor) + if (verbose) listOf("-v") else emptyList())
            require(result.exit in 0..2) { SillbeamBundle.message("tools.inspect.exit", result.exit) }
            ModuleInspection(descriptor, result.stdout, verbose, result.exit)
        }, present = { result, revision ->
            closeDocuments("inspection")
            val file = LightVirtualFile("Sillbeam Module — ${result.descriptor.substringAfterLast('\\')}.txt", PlainTextFileType.INSTANCE, result.text).apply { isWritable = false }
            openDocument("inspection", file, revision)
        })
    }
    fun generateGraph(owner: Snapshot? = null, descriptor: String? = null) {
        if (descriptor != null) require(owner === analysis.snapshots.current && owner?.application === analysis.activeApplication && owner?.report?.modules?.any { it.className == descriptor } == true) { SillbeamBundle.message("tools.run.first") }
        launch(graphOperation, retain = true, snapshot = owner, work = { app, client, cancelled ->
            val base = Path.of(PathManager.getSystemPath()).resolve("sillbeam/graphs")
            Files.createDirectories(base)
            val canonical = base.toRealPath()
            require(!canonical.startsWith(app.root)) { SillbeamBundle.message("tools.graph.outside") }
            val directory = Files.createTempDirectory(canonical, "graph-").toRealPath()
            try {
                checkCancelled(cancelled)
                val file = directory.resolve("architecture.svg")
                val args = listOf("sillbeam:graph", "--format=svg", "--output=$file") + if (descriptor != null) listOf("--module=$descriptor") else emptyList()
                val result = client.run(args)
                GraphSvg.checkExit(result.exit)
                val svg = GraphSvg.readOutput(directory, file)
                checkCancelled(cancelled)
                CoreGraph(svg, app, result.exit, descriptor)
            } finally { GraphSvg.removeDirectory(directory) }
        }, present = { _, revision -> openGraph(revision) })
    }
    fun openGraph() = openGraph(analysis.revision)
    private fun openGraph(revision: Long) {
        val result = graph.value ?: return
        if (result.application !== analysis.activeApplication || disposed) return
        closeDocuments("graph")
        openDocument("graph", SillbeamGraphFile(result), revision)
    }
    private fun openDocument(kind: String, file: VirtualFile, revision: Long) {
        if (disposed || project.isDisposed || analysis.revision != revision) return
        documents.getOrPut(kind) { mutableListOf() }.add(OwnedDocument(file, revision))
        OpenFileDescriptor(project, file).navigate(true)
    }
    private fun closeDocuments(kind: String, beforeRevision: Long? = null) {
        val entries = documents[kind] ?: return
        val closing = entries.filter { beforeRevision == null || it.revision < beforeRevision }
        entries.removeAll(closing.toSet())
        if (entries.isEmpty()) documents.remove(kind)
        closing.forEach { FileEditorManager.getInstance(project).closeFile(it.file) }
    }
    private fun invalidate() {
        doctorOperation.cancel(true); graphOperation.cancel(true); inspectionOperation.cancel(true)
        val revision = analysis.revision
        ApplicationManager.getApplication().invokeLater {
            if (!project.isDisposed) { closeDocuments("graph", revision); closeDocuments("inspection", revision) }
        }
        notifyChanged()
    }
    override fun dispose() {
        disposed = true; doctorOperation.cancel(true); graphOperation.cancel(true); inspectionOperation.cancel(true); executor.shutdownNow()
        ApplicationManager.getApplication().invokeLater { if (!project.isDisposed) { closeDocuments("graph"); closeDocuments("inspection") } }
    }
}
