package dev.websign.sillbeam

import com.intellij.codeInsight.daemon.DaemonCodeAnalyzer
import com.intellij.ide.trustedProjects.TrustedProjects
import com.intellij.ide.trustedProjects.TrustedProjectsListener
import com.intellij.openapi.Disposable
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.application.ReadAction
import com.intellij.openapi.components.Service
import com.intellij.openapi.editor.Document
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.fileTypes.LanguageFileType
import com.intellij.openapi.progress.ProcessCanceledException
import com.intellij.openapi.project.Project
import com.intellij.openapi.roots.ProjectRootManager
import com.intellij.openapi.vfs.VirtualFile
import com.jetbrains.php.config.PhpProjectConfigurationFacade
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.*
import java.util.concurrent.atomic.AtomicLong

@Service(Service.Level.PROJECT)
class AnalysisService(private val project: Project) : Disposable {
    @Volatile var revision = 0L; private set
    val snapshots = SnapshotStore()
    val originalDiagnostics = OriginalDiagnosticsCache(snapshots)
    @Volatile var activeApplication: CoreApplication? = null; private set
    @Volatile var applications: List<CoreApplication> = emptyList(); private set
    @Volatile var status = "Not installed"; private set
    private val worker = Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "Sillbeam architecture").apply { isDaemon = true } }
    private val watchRequests = mutableListOf<com.intellij.openapi.vfs.LocalFileSystem.WatchRequest>()
    private var pending: ScheduledFuture<*>? = null
    private var pendingOriginal: Future<*>? = null
    private var pendingSave: ScheduledFuture<*>? = null
    private val saveGeneration = AtomicLong()
    private val changed = ConcurrentHashMap.newKeySet<Document>()
    private var saving = false
    @Volatile private var metadataDirectories: Set<Path> = emptySet()
    @Volatile private var canonicalWorkspaceRoots: List<Path> = emptyList()
    @Volatile private var sourceDirectories: Set<Path> = emptySet()
    @Volatile private var disposed = false
    var onUpdate: (() -> Unit)? = null
    private fun settings() = project.getService(SillbeamSettings::class.java)
    private fun trusted() = !project.isDisposed && TrustedProjects.isProjectTrusted(project)

    init {
        ApplicationManager.getApplication().messageBus.connect(this).subscribe(TrustedProjectsListener.TOPIC, object : TrustedProjectsListener {
            override fun onProjectTrusted(project: Project) { if (project === this@AnalysisService.project) reloadApplications() }
            override fun onProjectUntrusted(project: Project) { if (project === this@AnalysisService.project) reloadApplications() }
        })
        project.messageBus.connect(this).subscribe(com.intellij.openapi.roots.ModuleRootListener.TOPIC, object : com.intellij.openapi.roots.ModuleRootListener {
            override fun rootsChanged(event: com.intellij.openapi.roots.ModuleRootEvent) { reloadApplications() }
        })
    }
    fun start() = reloadApplications()
    fun settingsChanged() = reloadApplications()
    @Synchronized fun selectApplication(root: Path) {
        if (disposed || !trusted()) return
        settings().activeApplication = root.toAbsolutePath().normalize().toString()
        reloadApplications()
    }
    private fun <T> readProjectModel(cancelled: () -> Boolean = { disposed || project.isDisposed }, read: () -> T): T {
        checkCancelled(cancelled)
        if (ApplicationManager.getApplication().isReadAccessAllowed) return read()
        return ReadAction.nonBlocking(Callable { read() }).expireWhen(cancelled).executeSynchronously()
    }

    private fun workspaceRootPaths(cancelled: () -> Boolean): List<Path> = readProjectModel(cancelled) {
        listOfNotNull(project.basePath) + ProjectRootManager.getInstance(project).contentRoots.map { it.path }
    }.map(Path::of)

    internal fun workspaceRoots(cancelled: () -> Boolean = { disposed || project.isDisposed }): List<Path> =
        workspaceRootPaths(cancelled).mapNotNull(::realPath).distinct()
    private fun stopSaves() { saveGeneration.incrementAndGet(); pendingSave?.cancel(false); pendingSave = null; changed.clear() }
    /** Invalidation immediately revokes every captured process and publication token. */
    @Synchronized private fun invalidate(): Long {
        val token = snapshots.invalidate()
        invalidateTools()
        pending?.cancel(false)
        pendingOriginal?.cancel(false)
        originalDiagnostics.invalidate()
        refresh()
        return token
    }
    @Synchronized fun reloadApplications(delay: Long = 0, detectionOnly: Boolean = !settings().automatic) {
        if (disposed) return
        stopSaves()
        val token = invalidate()
        activeApplication = null
        clearWatches()
        canonicalWorkspaceRoots = emptyList()
        sourceDirectories = emptySet()
        status = if (trusted()) "Looking for Sillbeam applications" else "Trust this project before running Core"
        refresh()
        if (!trusted()) { applications = emptyList(); return }
        pending = worker.schedule({ discover(token, detectionOnly) }, delay.coerceAtLeast(0), TimeUnit.MILLISECONDS)
    }
    private fun discover(token: Long, detectionOnly: Boolean) {
        fun cancelled() = disposed || project.isDisposed || !snapshots.isCurrent(token) || !trusted()
        try {
            checkCancelled(::cancelled)
            val roots = workspaceRoots(::cancelled)
            val configured = settings().applicationRoot.trim()
            val found = if (configured.isEmpty()) CoreDetector.discover(roots, ::cancelled) else {
                val candidates = roots.map { it.resolve(configured).normalize() }.mapNotNull { try { it.toRealPath() } catch (_: Exception) { null } }
                    .filter { file -> roots.any { file.startsWith(it) } }.distinct()
                val detected = candidates.mapNotNull(CoreDetector::application)
                val metadata = candidates.flatMap { candidate ->
                    try {
                        val vendor = Applications.configuredVendor(candidate)
                        listOfNotNull(vendor.resolve("composer"), try { vendor.toRealPath().resolve("composer") } catch (_: Exception) { null })
                    } catch (_: Exception) { emptyList() }
                }.toSet()
                ApplicationDiscovery(detected, listOf("Configured application root must name an installed Core application inside a project content root"), metadata)
            }
            val app = synchronized(this) {
                if (cancelled()) return
                canonicalWorkspaceRoots = roots
                applications = found.applications
                metadataDirectories = found.metadataDirectories
                val fileSystem = com.intellij.openapi.vfs.LocalFileSystem.getInstance()
                metadataDirectories.map { it.parent }.distinct().forEach { path ->
                    fileSystem.addRootToWatch(path.toString(), true)?.let(watchRequests::add)
                }
                val selected = found.applications.firstOrNull { it.root.toString() == settings().activeApplication }
                    ?: found.applications.singleOrNull()
                activeApplication = selected
                if (selected != null) {
                    settings().activeApplication = selected.root.toString()
                    listOf(selected.root).forEach { path ->
                        fileSystem.addRootToWatch(path.toString(), true)?.let(watchRequests::add)
                    }
                    status = "Ready — ${selected.root}"
                } else status = if (found.applications.isNotEmpty()) "Select a Sillbeam application"
                    else "Not installed: ${found.issues.joinToString("; ").ifEmpty { "Core not installed in project content roots" }}"
                refresh()
                selected
            }
            if (app != null && !detectionOnly) analyze(token, app)
        } catch (_: CancellationException) {
        } catch (e: Exception) { synchronized(this) { if (!cancelled()) { status = "Execution error: ${e.message}"; refresh() } } }
    }
    private fun owned(document: Document): Boolean {
        val file = FileDocumentManager.getInstance().getFile(document) ?: return false
        val app = activeApplication ?: return false
        return SourceFiles.isRelevant(app, Path.of(file.path))
    }
    @Synchronized fun edited(document: Document) {
        if (disposed || !trusted() || !owned(document)) return
        status = if (settings().automatic && settings().liveMode) "Stale — waiting for typing pause" else "Stale — changes pending save"
        invalidate()
        if (!settings().automatic) return
        changed.add(document)
        if (settings().liveMode) scheduleSave()
    }
    @Synchronized fun saved(document: Document) {
        if (disposed || saving || !owned(document)) return
        changed.remove(document)
        invalidate()
        if (settings().automatic && settings().onSave) request(settings().debounceMs.toLong())
    }
    @Synchronized private fun scheduleSave() {
        pendingSave?.cancel(false)
        val serial = saveGeneration.incrementAndGet()
        val app = activeApplication ?: return
        val allowSave = settings().saveAfterPause
        pendingSave = worker.schedule({
            val candidates = if (allowSave) findAutosaveCandidates(app, serial) else emptyList()
            ApplicationManager.getApplication().invokeLater { checkAfterPause(app, serial, candidates) }
        }, settings().debounceMs.coerceIn(100, 10000).toLong(), TimeUnit.MILLISECONDS)
    }

    private data class AutosaveCandidate(val document: Document, val file: VirtualFile, val path: Path, val target: Path)

    private fun findAutosaveCandidates(app: CoreApplication, serial: Long): List<AutosaveCandidate> {
        val manager = FileDocumentManager.getInstance()
        val files = readProjectModel({ disposed || project.isDisposed || saveGeneration.get() != serial || !trusted() }) {
            changed.mapNotNull { document ->
                manager.getFile(document)?.takeIf { isLocalPhpFile(it) }?.let { document to it }
            }.toMap()
        }
        val nestedApplications = mutableMapOf<Path, Boolean>()
        fun belongsToApp(path: Path): Boolean {
            if (!SourceFiles.isPhpSource(app, path)) return false
            // Explicit application selection can hide nested apps from the discovery list.
            return generateSequence(path.parent) { it.parent }.takeWhile { it != app.root }.none { directory ->
                nestedApplications.getOrPut(directory) {
                    Files.isRegularFile(directory.resolve("composer.json")) && CoreDetector.application(directory) != null
                }
            }
        }
        return files.mapNotNull { (document, file) ->
            if (disposed || saveGeneration.get() != serial || !trusted()) return emptyList()
            val path = Path.of(file.path).normalize()
            if (!belongsToApp(path)) return@mapNotNull null
            val target = realPath(path) ?: return@mapNotNull null
            if (!Files.isRegularFile(target) || (path != target && !belongsToApp(target))) return@mapNotNull null
            AutosaveCandidate(document, file, path, target)
        }
    }

    @Synchronized private fun checkAfterPause(app: CoreApplication, serial: Long, candidates: List<AutosaveCandidate>) {
        fun isCurrent() = !disposed && activeApplication === app && serial == saveGeneration.get() &&
            trusted() && settings().automatic && settings().liveMode
        if (!isCurrent()) return
        pendingSave = null
        val manager = FileDocumentManager.getInstance()
        changed.removeIf { !owned(it) || !manager.isDocumentUnsaved(it) }
        if (changed.isEmpty()) {
            request()
            return
        }
        var savedPhp = false
        if (!settings().saveAfterPause) {
            status = "Stale — ${SillbeamBundle.message("autosave.pending")}"
            refresh()
            return
        }
        saving = true
        try {
            for ((document, file, path, target) in candidates) {
                if (!isCurrent() || !settings().saveAfterPause) return
                if (document !in changed || !manager.isDocumentUnsaved(document)) continue
                if (manager.getFile(document) != file || !isLocalPhpFile(file) ||
                    Path.of(file.path).normalize() != path || realPath(path) != target) continue
                val saveFailed = try {
                    if (file.isWritable) manager.saveDocumentAsIs(document)
                    manager.isDocumentUnsaved(document) || manager.getFile(document) != file || !file.isValid
                } catch (e: ProcessCanceledException) {
                    throw e
                } catch (_: RuntimeException) {
                    true
                }
                if (!isCurrent()) return
                if (saveFailed) {
                    status = "Stale — ${SillbeamBundle.message("autosave.failed", file.name)}"
                    invalidate()
                    return
                }
                changed.remove(document)
                savedPhp = true
            }
        } finally { saving = false }
        if (savedPhp) request()
        else {
            status = "Stale — ${SillbeamBundle.message("autosave.pending")}"
            refresh()
        }
    }

    private fun isLocalPhpFile(file: VirtualFile): Boolean =
        file.isValid && file.isInLocalFileSystem && !file.isDirectory && (file.fileType as? LanguageFileType)?.language?.id == "PHP"

    private fun realPath(path: Path): Path? = try { path.toRealPath() } catch (_: IOException) { null }
    @Synchronized fun request(delay: Long = 0, detectionOnly: Boolean = false) {
        if (disposed) return
        if (!trusted()) { reloadApplications(); return }
        val app = activeApplication
        if (app == null) { reloadApplications(delay, detectionOnly); return }
        val token = invalidate()
        if (detectionOnly) { status = "Ready — ${app.root}"; refresh(); return }
        pending = worker.schedule({ analyze(token, app) }, delay.coerceAtLeast(0), TimeUnit.MILLISECONDS)
    }
    fun externalChanged() = reloadApplications(settings().debounceMs.toLong())
    @Synchronized fun sourceChanged(file: Path, deleted: Boolean = false, fromSave: Boolean = false) {
        if (disposed) return
        val app = activeApplication ?: return
        if (!SourceFiles.changed(app, file, deleted, sourceDirectories)) return
        // Own saves are delivered by the document listener and must coalesce with autosave.
        if (fromSave) return
        status = "Stale — saved sources changed"
        invalidate()
        if (settings().automatic) request(settings().debounceMs.toLong())
    }
    fun filesChanged(events: List<com.intellij.openapi.vfs.newvfs.events.VFileEvent>) {
        if (disposed) return
        val changes = events.flatMap { event ->
            val paths = mutableListOf(event.path)
            when (event) {
                is com.intellij.openapi.vfs.newvfs.events.VFileMoveEvent -> paths.add(event.oldParent.path + "/" + event.file.name)
                is com.intellij.openapi.vfs.newvfs.events.VFilePropertyChangeEvent -> if (event.propertyName == com.intellij.openapi.vfs.VirtualFile.PROP_NAME) paths.add(event.file.parent.path + "/" + event.oldValue)
            }
            val directory = event.file?.isDirectory == true || event is com.intellij.openapi.vfs.newvfs.events.VFileCreateEvent && event.isDirectory
            paths.map { SourceChange(Path.of(it).toAbsolutePath().normalize(), event is com.intellij.openapi.vfs.newvfs.events.VFileDeleteEvent || paths.size > 1, event.isFromSave, directory && event !is com.intellij.openapi.vfs.newvfs.events.VFileDeleteEvent) }
        }
        val roots = canonicalWorkspaceRoots + workspaceRootPaths { disposed || project.isDisposed }
        if (changes.any { change ->
            val file = change.path
            (roots.any { root -> file.startsWith(root) && root.relativize(file).none { it.toString() in SourceFiles.excludedDirectories } } &&
                    applications.none { file.startsWith(it.vendor) || file.startsWith(it.vendorPath) } && (environmentChanged(file) || change.directory)) ||
                metadataDirectories.any { file == it.resolve("installed.json") || (change.directory || change.deleted) && it.startsWith(file) } ||
                change.deleted && applications.any { it.root.startsWith(file) }
        }) { reloadApplications(settings().debounceMs.toLong()); return }
        changes.forEach { sourceChanged(it.path, it.deleted, it.fromSave) }
    }
    private data class SourceChange(val path: Path, val deleted: Boolean, val fromSave: Boolean, val directory: Boolean)

    /** Composer and console changes can affect discovery even outside the active application. */
    fun environmentChanged(file: Path): Boolean {
        val name = file.fileName?.toString() ?: return false
        return name == "composer.json" || name == "composer.lock" || name == "installed.json" && file.parent?.fileName?.toString() == "composer" ||
            name == "console" && file.parent?.fileName?.toString() == "bin"
    }
    @Synchronized fun cancel() { stopSaves(); invalidate(); status = "Ready — cancelled"; refresh() }
    internal fun cliClient(app: CoreApplication, cancelled: () -> Boolean): CoreCliClient {
        val configured = settings().phpExecutable.trim()
        val php = if (configured.isNotEmpty()) configured else readProjectModel(cancelled) {
            val interpreter = PhpProjectConfigurationFacade.getInstance(project).interpreter
            check(interpreter != null && !interpreter.isRemote) { "Configure a local PhpStorm PHP interpreter or explicit PHP executable in Settings > Sillbeam" }
            checkNotNull(interpreter.pathToPhpExecutable) { "The configured PhpStorm PHP interpreter has no executable path" }
        }
        return CoreCliClient(php, app.root, settings().timeoutSeconds.coerceIn(1, 600), cancelled, ::trusted)
    }
    private fun invalidateTools() {
        revision++
        if (!project.isDisposed) project.messageBus.syncPublisher(SillbeamEvents.TOPIC).invalidated()
    }
    private fun analyze(token: Long, app: CoreApplication) {
        fun cancelled() = disposed || project.isDisposed || !snapshots.isCurrent(token) || activeApplication !== app || !trusted()
        fun state(value: String) { synchronized(this) { if (!cancelled()) { status = value; refresh() } } }
        try {
            checkCancelled(::cancelled)
            val current = CoreDetector.application(app.root)
            if (current != app) { reloadApplications(); return }
            val client = cliClient(app, ::cancelled)
            val php = client.phpExecutable
            client.verifyPhp()
            state("Analysis running")
            val before = Fingerprint.capture(app, ::cancelled)
            synchronized(this) { if (cancelled()) return; sourceDirectories = before.directories }
            val start = System.nanoTime()
            val language = CoreData.diagnosisLocale(settings().language, com.intellij.DynamicBundle.getLocale().toLanguageTag())
            val report = CoreData.runArchitectureCheck(app.version, language, ::cancelled, client::run)
            val after = Fingerprint.capture(app, false, ::cancelled)
            if (before.fingerprint != after.fingerprint) { state("Ready — source files changed during analysis; save or run again"); return }
            val elapsed = (System.nanoTime() - start) / 1_000_000
            synchronized(this) {
                if (cancelled()) return
                if (snapshots.publish(token, report, before.contents, elapsed, php, app, before.fingerprint, before.directories)) state(when {
                    !report.hasCompleteEvidence -> "Analysis incomplete — available findings only"
                    report.valid -> "Architecture valid"
                    else -> "Architecture violations found"
                } + " (${elapsed} ms)")
            }
        } catch (_: CancellationException) {
        } catch (_: InterruptedException) { Thread.currentThread().interrupt()
        } catch (e: Exception) { state("Execution error: ${e.message}") }
    }
    @Synchronized fun cancelOriginalDiagnostics() {
        if (disposed || !originalDiagnostics.cancel()) return
        pendingOriginal?.cancel(false); pendingOriginal = null; refreshPresentation()
    }
    @Synchronized fun requestOriginalDiagnostics() {
        if (disposed || !trusted()) return
        val owner = snapshots.current ?: return
        val app = owner.application ?: return
        if (activeApplication !== app) return
        val request = originalDiagnostics.begin(owner) ?: return
        refreshPresentation()
        pendingOriginal = worker.submit {
            fun cancelled() = disposed || project.isDisposed || activeApplication !== app || !trusted() || !originalDiagnostics.isCurrent(request)
            fun stillMatches(): Boolean {
                if (cancelled()) return false
                val evidence = Fingerprint.capture(app, false, ::cancelled)
                return synchronized(this@AnalysisService) {
                    if (cancelled()) false
                    else if (evidence.fingerprint == owner.sourceFingerprint) true
                    else {
                        if (snapshots.invalidateIfCurrent(owner)) {
                            invalidateTools()
                            originalDiagnostics.invalidate(); status = "Ready — source files changed; run check again"; refresh()
                        }
                        false
                    }
                }
            }
            try {
                if (!stillMatches()) return@submit
                if (owner.report.coreData != null) {
                    val text = CoreDiagnosisText.render(owner.report)
                    if (stillMatches()) originalDiagnostics.complete(request, text, owner.durationMs ?: 0)
                    return@submit
                }
                val php = owner.phpExecutable ?: error("Run an architecture check before loading Core diagnoses")
                val start = System.nanoTime()
                val output = CoreCliClient(php, app.root, settings().timeoutSeconds.coerceIn(1, 600), ::cancelled, ::trusted)
                    .run(listOf("sillbeam:architecture", "--all", "-v"))
                if (!stillMatches()) return@submit
                val expected = if (!owner.report.complete) 2 else if (owner.report.valid) 0 else 1
                check(output.exit == expected && output.stdout.isNotBlank()) { "Core CLI differs from this snapshot (exit ${output.exit}, expected $expected). Run check again." }
                originalDiagnostics.complete(request, output.stdout, (System.nanoTime() - start) / 1_000_000)
            } catch (_: CancellationException) {
            } catch (_: InterruptedException) { Thread.currentThread().interrupt()
            } catch (e: Exception) { originalDiagnostics.fail(request, e.message ?: "Core CLI execution failed")
            } finally { refreshPresentation() }
        }
    }
    private fun refreshPresentation() {
        if (disposed || project.isDisposed) return
        com.intellij.openapi.wm.ToolWindowManager.getInstance(project).invokeLater { if (!disposed && !project.isDisposed) { onUpdate?.invoke(); project.messageBus.syncPublisher(SillbeamEvents.TOPIC).changed() } }
    }
    private fun refresh() {
        ApplicationManager.getApplication().invokeLater {
            if (!disposed && !project.isDisposed) { onUpdate?.invoke(); project.messageBus.syncPublisher(SillbeamEvents.TOPIC).changed(); DaemonCodeAnalyzer.getInstance(project).restart(this) }
        }
    }
    private fun clearWatches() {
        val fileSystem = com.intellij.openapi.vfs.LocalFileSystem.getInstance()
        watchRequests.forEach(fileSystem::removeWatchedRoot)
        watchRequests.clear()
    }
    @Synchronized override fun dispose() { disposed = true; invalidateTools(); activeApplication = null; clearWatches(); snapshots.invalidate(); pending?.cancel(false); pendingOriginal?.cancel(false); originalDiagnostics.invalidate(); stopSaves(); worker.shutdownNow(); onUpdate = null }
}
