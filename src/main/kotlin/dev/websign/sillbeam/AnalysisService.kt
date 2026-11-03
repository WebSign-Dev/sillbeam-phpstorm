package dev.websign.sillbeam

import com.intellij.codeInsight.daemon.DaemonCodeAnalyzer
import com.intellij.openapi.Disposable
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.Service
import com.intellij.openapi.editor.Document
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.project.Project
import com.jetbrains.php.config.PhpProjectConfigurationFacade
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.*
import java.util.concurrent.atomic.AtomicLong

@Service(Service.Level.PROJECT)
class AnalysisService(private val project: Project) : Disposable {
    val snapshots = SnapshotStore()
    val originalDiagnostics = OriginalDiagnosticsCache(snapshots)
    private var pendingOriginal: Future<*>? = null
    @Volatile var status = "Not installed"; private set
    private val worker = Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "Sillbeam architecture").apply { isDaemon = true } }
    private var pending: ScheduledFuture<*>? = null
    private var pendingSave: ScheduledFuture<*>? = null
    private val saveGeneration = AtomicLong()
    private val changed = ConcurrentHashMap.newKeySet<Document>()
    private var saving = false
    @Volatile private var installed = false
    @Volatile private var disposed = false
    var onUpdate: (() -> Unit)? = null
    private fun settings() = project.getService(SillbeamSettings::class.java)
    private fun root() = project.basePath?.let(Path::of)
    fun start() { request(0, detectionOnly = !settings().automatic) }
    fun settingsChanged() { saveGeneration.incrementAndGet(); pendingSave?.cancel(false); changed.clear(); request(0, detectionOnly = !settings().automatic) }
    private fun owned(document: Document): Boolean {
        val file = FileDocumentManager.getInstance().getFile(document) ?: return false
        val root = root() ?: return false
        return file.extension.equals("php", true) && Path.of(file.path).startsWith(root) && !file.path.contains("/vendor/")
    }
    fun edited(document: Document) {
        if (!owned(document)) return
        val inactive = status.startsWith("Not installed") || status.startsWith("Execution error")
        if (snapshots.current != null || !inactive && (installed || status.startsWith("Analysis running"))) {
            status = if (installed && settings().automatic && settings().saveAfterPause) "Stale — waiting for typing pause" else "Stale — changes pending save"
        }
        invalidate()
        if (!installed || !settings().automatic) return
        changed.add(document)
        if (settings().saveAfterPause) scheduleSave()
    }
    fun saved(document: Document) {
        if (saving || !owned(document) || !installed || !settings().automatic) return
        changed.remove(document)
        request(settings().debounceMs.toLong())
    }
    @Synchronized private fun invalidate(): Long {
        val token = snapshots.invalidate()
        originalDiagnostics.invalidate()
        pendingOriginal?.cancel(false)
        refresh()
        return token
    }
    @Synchronized private fun scheduleSave() {
        pendingSave?.cancel(false)
        val serial = saveGeneration.incrementAndGet()
        pendingSave = com.intellij.util.concurrency.AppExecutorUtil.getAppScheduledExecutorService().schedule({
            ApplicationManager.getApplication().invokeLater {
                if (!disposed && serial == saveGeneration.get() && settings().automatic && settings().saveAfterPause) {
                    saving = true
                    try {
                        val manager = FileDocumentManager.getInstance()
                        changed.toList().forEach { if (owned(it) && manager.isDocumentUnsaved(it)) manager.saveDocument(it) }
                        changed.clear()
                    } finally { saving = false }
                    request(0)
                }
            }
        }, settings().debounceMs.coerceIn(100, 10000).toLong(), TimeUnit.MILLISECONDS)
    }
    @Synchronized fun request(delay: Long = 0, detectionOnly: Boolean = false) {
        if (disposed) return
        val token = invalidate()
        pending?.cancel(false)
        pending = worker.schedule({ analyze(token, detectionOnly) }, delay.coerceAtLeast(0), TimeUnit.MILLISECONDS)
    }
    fun externalChanged() { request(settings().debounceMs.toLong(), detectionOnly = !settings().automatic) }
    fun cancel() { saveGeneration.incrementAndGet(); pendingSave?.cancel(false); changed.clear(); invalidate(); pending?.cancel(false); status = "Ready — cancelled"; refresh() }
    private fun analyze(token: Long, detectionOnly: Boolean) {
        val root = root() ?: return
        fun cancelled() = disposed || project.isDisposed || !snapshots.isCurrent(token)
        fun state(value: String) { if (!cancelled()) { status = value; refresh() } }
        try {
            if (cancelled()) return
            val core = CoreDetector.detect(root)
            installed = core.installed && core.supported
            if (!installed) { state(if (core.installed) "Execution error: ${core.diagnosis}" else "Not installed: ${core.diagnosis}"); return }
            check(Files.isRegularFile(root.resolve("bin/console"))) { "bin/console missing in project root" }
            val configured = settings().phpExecutable.trim()
            val php = if (configured.isNotEmpty()) configured else {
                val interpreter = PhpProjectConfigurationFacade.getInstance(project).interpreter
                check(interpreter != null && !interpreter.isRemote) { "Configure a local PhpStorm PHP interpreter or explicit PHP executable in Settings > Sillbeam" }
                interpreter.pathToPhpExecutable
            }
            check(!php.isNullOrBlank() && Files.isExecutable(Path.of(php))) { "PHP interpreter is missing or not executable" }
            val version = LocalProcess.run(listOf(php, "-r", "echo PHP_VERSION_ID;"), root, 5, ::cancelled)
            check(version.exit == 0 && (version.stdout.trim().toIntOrNull() ?: 0) >= 80400) { "Sillbeam Core requires a local PHP 8.4+ interpreter" }
            state("Ready")
            if (detectionOnly || cancelled()) return
            state("Analysis running")
            val before = sourceContents(root)
            val start = System.nanoTime()
            val output = LocalProcess.run(listOf(php, "bin/console", "sillbeam:architecture", "--format=json"), root, settings().timeoutSeconds.coerceIn(1,600), ::cancelled)
            val report = try { ReportParser.parse(output.stdout, output.exit) } catch (e: IllegalArgumentException) {
                throw IllegalStateException("${e.message}. If Symfony cannot boot, use Sillbeam\\Core\\Console\\Application in bin/console (manual change). ${output.stderr.take(1500)}", e)
            }
            if (cancelled()) return
            if (before != sourceContents(root)) {
                state("Ready — source files changed during analysis; save or run again")
                return
            }
            val elapsed = (System.nanoTime() - start) / 1_000_000
            if (snapshots.publish(token, report, before, elapsed, php)) state(when {
                !report.complete -> "Analysis incomplete — available findings only"
                report.valid -> "Architecture valid"
                else -> "Architecture violations found"
            } + " (${elapsed} ms)")
        } catch (_: CancellationException) {
        } catch (_: InterruptedException) { Thread.currentThread().interrupt()
        } catch (e: Exception) { state("Execution error: ${e.message}") }
    }
    /** Cancel only the opaque text load; keep the architecture and its editor evidence. */
    @Synchronized fun cancelOriginalDiagnostics() {
        if (disposed || !originalDiagnostics.cancel()) return
        pendingOriginal?.cancel(false)
        pendingOriginal = null
        refreshPresentation()
    }
    /** One additional Core run only on explicit demand, serialized with live JSON checks. */
    @Synchronized fun requestOriginalDiagnostics() {
        if (disposed) return
        val owner = snapshots.current ?: return
        val request = originalDiagnostics.begin(owner) ?: return
        refreshPresentation()
        pendingOriginal = worker.submit {
            val root = root()
            if (root == null) {
                originalDiagnostics.fail(request, "Project root is unavailable")
                refreshPresentation()
                return@submit
            }
            fun cancelled() = disposed || project.isDisposed || !originalDiagnostics.isCurrent(request)
            fun stillMatches(): Boolean {
                if (cancelled()) return false
                val contents = sourceContents(root)
                // A cancelled scan must not invalidate a snapshot or a subsequent retry.
                return synchronized(this@AnalysisService) {
                    if (cancelled()) false
                    else if (contents == owner.contents) true
                    else {
                        if (snapshots.invalidateIfCurrent(owner)) {
                            originalDiagnostics.invalidate()
                            status = "Ready — source files changed; run check again"
                            refresh()
                        }
                        false
                    }
                }
            }
            try {
                if (!stillMatches()) return@submit
                val php = owner.phpExecutable ?: error("Run an architecture check before loading Core diagnoses")
                val start = System.nanoTime()
                val output = LocalProcess.run(listOf(php, "bin/console", "sillbeam:architecture", "--all", "--no-ansi", "-v"), root,
                    settings().timeoutSeconds.coerceIn(1, 600), ::cancelled)
                if (!stillMatches()) return@submit
                val expected = if (!owner.report.complete) 2 else if (owner.report.valid) 0 else 1
                check(output.exit == expected && output.stdout.isNotBlank()) {
                    "Core CLI differs from this snapshot (exit ${output.exit}, expected $expected). Run check again. ${output.stderr.take(1500)}"
                }
                originalDiagnostics.complete(request, output.stdout, (System.nanoTime() - start) / 1_000_000)
            } catch (_: CancellationException) {
            } catch (_: InterruptedException) { Thread.currentThread().interrupt()
            } catch (e: Exception) { originalDiagnostics.fail(request, e.message ?: "Core CLI execution failed")
            } finally { refreshPresentation() }
        }
    }
    private fun refreshPresentation() {
        if (disposed || project.isDisposed) return
        com.intellij.openapi.wm.ToolWindowManager.getInstance(project).invokeLater {
            if (!disposed && !project.isDisposed) onUpdate?.invoke()
        }
    }
    private fun sourceContents(root: Path): Map<Path,String> {
        val result = mutableMapOf<Path,String>()
        Files.walkFileTree(root, object : java.nio.file.SimpleFileVisitor<Path>() {
            override fun preVisitDirectory(dir: Path, attrs: java.nio.file.attribute.BasicFileAttributes): java.nio.file.FileVisitResult =
                if (dir != root && dir.fileName.toString() in setOf("vendor", "var", ".git", ".idea", "node_modules", "build")) java.nio.file.FileVisitResult.SKIP_SUBTREE else java.nio.file.FileVisitResult.CONTINUE
            override fun visitFile(file: Path, attrs: java.nio.file.attribute.BasicFileAttributes): java.nio.file.FileVisitResult {
                if (file.toString().endsWith(".php") || file.toString().endsWith(".yaml") || file.fileName.toString() in setOf("composer.json", "composer.lock"))
                    result[file.toAbsolutePath().normalize()] = Files.readString(file).replace("\r\n", "\n")
                return java.nio.file.FileVisitResult.CONTINUE
            }
        })
        return result
    }
    private fun refresh() {
        ApplicationManager.getApplication().invokeLater {
            if (!disposed && !project.isDisposed) {
                onUpdate?.invoke()
                DaemonCodeAnalyzer.getInstance(project).restart(this)
            }
        }
    }
    @Synchronized override fun dispose() { disposed = true; snapshots.invalidate(); pending?.cancel(false); pendingOriginal?.cancel(false); originalDiagnostics.invalidate(); saveGeneration.incrementAndGet(); pendingSave?.cancel(false); worker.shutdownNow(); onUpdate = null; changed.clear() }
}
