package dev.websign.sillbeam

import com.google.gson.JsonPrimitive
import com.intellij.ide.trustedProjects.TrustedProjects
import com.intellij.openapi.application.WriteAction
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.editor.Document
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.fileEditor.FileDocumentSynchronizationVetoer
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VirtualFileManager
import com.intellij.openapi.vfs.newvfs.BulkFileListener
import com.intellij.openapi.vfs.newvfs.events.VFileDeleteEvent
import com.intellij.openapi.vfs.newvfs.events.VFileEvent
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.testFramework.fixtures.TempDirTestFixture
import com.intellij.testFramework.fixtures.impl.TempDirTestFixtureImpl
import com.intellij.util.ui.UIUtil
import java.nio.file.Files
import java.nio.file.Path

class ApplicationLifecyclePlatformTest : BasePlatformTestCase() {
    companion object { private val DESCRIPTOR = object : com.intellij.testFramework.LightProjectDescriptor() {} }
    override fun getProjectDescriptor() = DESCRIPTOR
    override fun createTempDirTestFixture(): TempDirTestFixture = TempDirTestFixtureImpl()
    private val created = mutableListOf<Path>()
    private var previousSettings: SillbeamSettings? = null
    override fun setUp() {
        super.setUp()
        // A cached light project can outlive its temp fixture; restore only its own canonical root.
        com.intellij.openapi.vfs.newvfs.impl.VfsRootAccess.allowRootAccess(testRootDisposable, Files.createDirectories(Path.of(project.basePath!!)).toRealPath().toString())
        previousSettings = SillbeamSettings().also { it.loadState(project.getService(SillbeamSettings::class.java)) }
    }
    override fun tearDown() {
        try {
            val service = project.getService(AnalysisService::class.java)
            service.cancel()
            created.asReversed().forEach { root ->
                if (Files.exists(root)) Files.walk(root).use { paths -> paths.sorted(Comparator.reverseOrder()).forEach(Files::deleteIfExists) }
            }
            Files.deleteIfExists(Path.of(project.basePath!!).resolve("php-proxy"))
            previousSettings?.let { project.getService(SillbeamSettings::class.java).loadState(it) }
            service.reloadApplications(detectionOnly = true)
        } finally { super.tearDown() }
    }
    private fun await(label: String, condition: () -> Boolean) {
        PlatformTestUtil.waitWithEventsDispatching(
            { "$label: ${project.getService(AnalysisService::class.java).status}" }, { condition() }, 30, {})
    }
    private fun app(name: String, base: Path = Path.of(project.basePath!!)): Path {
        val root = base.resolve(name)
        created.add(root)
        fun write(name: String, text: String) {
            val path = root.resolve(name); Files.createDirectories(path.parent); Files.writeString(path, text)
        }
        write("composer.json", "{}")
        write("bin/console", "<?php")
        write("vendor/composer/installed.json", """[{"name":"websign-dev/sillbeam-core","version":"v0.3.0"}]""")
        write("vendor/websign-dev/sillbeam-core/composer.json", """{"name":"websign-dev/sillbeam-core"}""")
        write("src/Foo.php", "<?php\n// $name\n")
        write("var/report.json", javaClass.getResource("/reports/violations.json")!!.readText().replace("__PROJECT__", root.toString().replace('\\', '/')))
        return root.toRealPath()
    }
    private fun configureProxy() {
        val root = Path.of(project.basePath!!)
        val proxy = root.resolve("php-proxy")
        Files.writeString(proxy, """#!/usr/bin/env python3
import os, sys, pathlib, time
root = pathlib.Path.cwd()
with (root / 'var/calls.log').open('a') as log: log.write(' '.join(sys.argv[1:]) + ' pid=' + str(os.getpid()) + '\n')
if '-r' in sys.argv:
    print('80400', end=''); sys.exit(0)
kind = 'original' if '--all' in sys.argv else 'json'
(root / ('var/pid-' + kind)).write_text(str(os.getpid()))
while (root / ('var/hold-' + kind)).exists(): time.sleep(0.01)
if kind == 'original': print('CORE DIAGNOSES ' + root.name); sys.exit(1)
print((root / 'var/report.json').read_text()); sys.exit(1)
""")
        project.getService(SillbeamSettings::class.java).apply { automatic = false; phpExecutable = TestProcesses.executable(proxy).toString() }
    }
    private fun exited(pid: Long) = !ProcessHandle.of(pid).map { it.isAlive }.orElse(false)
    fun testSwitchCancelsProcessesClearsEverySnapshotAndRestoresSelection() {
        val a = app("apps/a"); val b = app("apps/b"); configureProxy()
        LocalFileSystem.getInstance().refreshAndFindFileByNioFile(a.parent)!!.refresh(false, true)
        val service = project.getService(AnalysisService::class.java)
        service.start()
        await("Applications discovered") { service.applications.size == 2 }
        assertNull(service.activeApplication)
        service.selectApplication(a)
        await("A selected") { service.activeApplication?.root == a }
        assertEquals(a.toString(), project.getService(SillbeamSettings::class.java).activeApplication)
        assertFalse(Files.exists(a.resolve("var/calls.log")))
        Files.writeString(a.resolve("var/hold-json"), "hold")
        service.request()
        await("A process started") { Files.exists(a.resolve("var/pid-json")) }
        val pid = Files.readString(a.resolve("var/pid-json")).toLong()
        service.selectApplication(b)
        assertNull(service.snapshots.current)
        await("A terminated and B selected") { exited(pid) && service.activeApplication?.root == b }
        service.request()
        await("B snapshot") { service.snapshots.current?.application?.root == b }
        val snapshot = service.snapshots.current!!
        assertNotNull(snapshot.sourceFingerprint)
        assertTrue(snapshot.contents.keys.all { it.startsWith(b) })
        service.settingsChanged()
        await("Stored B restored") { service.activeApplication?.root == b }
        Files.delete(a.resolve("var/hold-json"))
        service.selectApplication(a)
        await("A reselected") { service.activeApplication?.root == a }
        service.request()
        await("A snapshot") { service.snapshots.current?.application?.root == a }
        Files.writeString(a.resolve("var/hold-original"), "hold")
        service.requestOriginalDiagnostics()
        await("A original process") { Files.exists(a.resolve("var/pid-original")) }
        val original = Files.readString(a.resolve("var/pid-original")).toLong()
        service.selectApplication(b)
        assertEquals(OriginalPhase.NOT_LOADED, service.originalDiagnostics.view.phase)
        await("Old original process terminated") { exited(original) && service.activeApplication?.root == b }
        assertNull(service.snapshots.current)
    }
    fun testUntrustedProjectCannotLaunchAnyCliAndTrustGrantReloads() {
        val a = app("nested/app"); configureProxy()
        val old = System.getProperty("idea.trust.headless.disabled")
        // Exercise real trust decisions even in a headless test host.
        System.setProperty("idea.trust.headless.disabled", "false")
        try {
            TrustedProjects.setProjectTrusted(project, false)
            assertFalse(TrustedProjects.isProjectTrusted(project))
            val service = project.getService(AnalysisService::class.java)
            service.start(); service.request()
            await("Trust status") { service.status.contains("Trust") }
            assertFalse(Files.exists(a.resolve("var/calls.log")))
            assertNull(service.snapshots.current)
            TrustedProjects.setProjectTrusted(project, true)
            await("Trust grant selects application") { service.activeApplication?.root == a }
            service.request()
            await("Trusted analysis") { service.snapshots.current?.application?.root == a }
            TrustedProjects.setProjectTrusted(project, false)
            assertNull(service.snapshots.current)
            assertEquals(OriginalPhase.NOT_LOADED, service.originalDiagnostics.view.phase)
        } finally {
            TrustedProjects.setProjectTrusted(project, true)
            if (old == null) System.clearProperty("idea.trust.headless.disabled") else System.setProperty("idea.trust.headless.disabled", old)
        }
    }

    fun testContentRootsExplicitRootAndSourceEventsStayApplicationScoped() {
        val a = app("apps/a"); val b = app("apps/b"); configureProxy()
        val service = project.getService(AnalysisService::class.java)
        val settings = project.getService(SillbeamSettings::class.java)
        settings.applicationRoot = "apps/a"
        service.start()
        await("Explicit A") { service.activeApplication?.root == a }
        service.request()
        await("Initial A snapshot") { service.snapshots.current != null }
        val initial = service.snapshots.current!!
        service.sourceChanged(b.resolve("src/Foo.php"))
        assertSame(initial, service.snapshots.current)
        service.sourceChanged(a.resolve("var/cache.php"))
        assertSame(initial, service.snapshots.current)
        Files.writeString(a.resolve(".env.local"), "PRIVATE_TEST_VALUE=changed")
        service.sourceChanged(a.resolve(".env.local"))
        assertNull(service.snapshots.current)
        service.request()
        await("New env snapshot") { service.snapshots.current != null }
        service.sourceChanged(a.resolve("src"), deleted = true)
        assertNull(service.snapshots.current)
        // A disjoint content root must be searched even though it is outside basePath.
        val other = Files.createTempDirectory("sillbeam-content-root").toRealPath()
        val external = app("external", other)
        settings.applicationRoot = ""
        com.intellij.testFramework.PsiTestUtil.addContentRoot(module, com.intellij.openapi.vfs.LocalFileSystem.getInstance().refreshAndFindFileByNioFile(other)!!)
        assertTrue(service.workspaceRoots().contains(other.toRealPath()))
        await("External content application discovered") { service.applications.any { it.root == external } }
        settings.applicationRoot = "../outside-project"
        service.settingsChanged()
        await("Outside root rejected") { service.status.startsWith("Not installed") }
        assertNull(service.activeApplication)
    }

    fun testChangedSourceDuringProcessAndNestedEditorMappingRejectStaleEvidence() {
        val a = app("nested/app"); configureProxy()
        val settings = project.getService(SillbeamSettings::class.java)
        settings.applicationRoot = "nested/app"
        val service = project.getService(AnalysisService::class.java)
        service.start(); await("Nested selection") { service.activeApplication?.root == a }
        Files.writeString(a.resolve("var/hold-json"), "hold")
        service.request(); await("Held JSON") { Files.exists(a.resolve("var/pid-json")) }
        Files.writeString(a.resolve("config.xml"), "<changed/>")
        Files.delete(a.resolve("var/hold-json"))
        await("Changed during check") { service.status.contains("source files changed during analysis") }
        assertNull(service.snapshots.current)
        // Relative finding locations must resolve against nested application, never project basePath.
        Files.createDirectories(a.resolve("src/Module/A"))
        Files.writeString(a.resolve("src/Module/A/Consumer.php"), "<?php\n// one\n// two\n// three\n")
        val report = com.google.gson.JsonParser.parseString(Files.readString(a.resolve("var/report.json"))).asJsonObject
        report.getAsJsonArray("findings")[0].asJsonObject.getAsJsonObject("context").addProperty("file", "src/Module/A/Consumer.php")
        Files.writeString(a.resolve("var/report.json"), report.toString())
        val file = com.intellij.openapi.vfs.LocalFileSystem.getInstance().refreshAndFindFileByNioFile(a.resolve("src/Module/A/Consumer.php"))!!
        myFixture.configureFromExistingVirtualFile(file)
        await("Nested application after editor setup") { service.activeApplication?.root == a }
        service.request(); await("Nested snapshot") { service.snapshots.current != null }
        val annotator = SillbeamAnnotator()
        val input = annotator.collectInformation(myFixture.file)
        assertNotNull("path=${myFixture.file.virtualFile.path}; text=${myFixture.file.text}; snapshot=${service.snapshots.current}", input)
        assertEquals(a, input!!.root)
        assertEquals(1, annotator.doAnnotate(input).findings.size)
        assertEquals(1, myFixture.doHighlighting().count { it.description?.startsWith("Sillbeam:") == true })
        service.selectApplication(app("other/app"))
        assertNull(service.snapshots.current)
        assertNull(annotator.collectInformation(myFixture.file))
    }

    fun testDirectoryImportAndMoveInvalidateEvenWithoutChildEvents() {
        val a = app("imports/app"); configureProxy()
        val service = project.getService(AnalysisService::class.java)
        val settings = project.getService(SillbeamSettings::class.java)
        settings.applicationRoot = "imports/app"
        service.start(); await("Import application") { service.activeApplication?.root == a }
        service.request(); await("Snapshot before import") { service.snapshots.current != null }
        Files.createDirectories(a.resolve("imported")); Files.writeString(a.resolve("imported/New.php"), "<?php")
        val root = com.intellij.openapi.vfs.LocalFileSystem.getInstance().refreshAndFindFileByNioFile(a)!!
        service.filesChanged(listOf(com.intellij.openapi.vfs.newvfs.events.VFileCreateEvent(null, root, "imported", true, null, null, null, false)))
        assertNull("A directory import can contain new source files without individual child events", service.snapshots.current)
        await("Import discovery completed") { service.activeApplication?.root == a }
        service.request(); await("Snapshot before move") { service.snapshots.current != null }
        Files.createDirectories(a.resolve("var/moved")); Files.writeString(a.resolve("var/moved/Move.php"), "<?php")
        val moved = com.intellij.openapi.vfs.LocalFileSystem.getInstance().refreshAndFindFileByNioFile(a.resolve("var/moved"))!!
        val event = com.intellij.openapi.vfs.newvfs.events.VFileMoveEvent(null, moved, root)
        com.intellij.openapi.application.WriteAction.run<RuntimeException> { moved.move(null, root) }
        service.filesChanged(listOf(event))
        assertNull("Moving a directory from excluded var into source scope invalidates the snapshot", service.snapshots.current)
    }

    fun testInstallingCoreInPreviouslyUnknownApplicationTriggersDiscoveryFromVendorMetadata() {
        val a = app("installed/a"); configureProxy()
        val b = Path.of(project.basePath!!).resolve("installed/b")
        Files.createDirectories(b.resolve("bin")); Files.writeString(b.resolve("bin/console"), "<?php")
        Files.writeString(b.resolve("composer.json"), "{}")
        created.add(b)
        Files.createDirectories(b.resolve("vendor/composer"))
        val parent = com.intellij.openapi.vfs.LocalFileSystem.getInstance().refreshAndFindFileByNioFile(b.resolve("vendor/composer"))!!
        val service = project.getService(AnalysisService::class.java)
        service.start(); await("Only existing application") { service.activeApplication?.root == a }
        assertEquals(1, service.applications.size)
        app("installed/b")
        assertEquals(1, service.applications.size)
        service.filesChanged(listOf(com.intellij.openapi.vfs.newvfs.events.VFileCreateEvent(null, parent, "installed.json", false, null, null, null, false)))
        assertNull("Installation metadata must invalidate selection before rediscovery", service.activeApplication)
        await("New Core installation discovered and selection restored") {
            service.applications.any { it.root == b } && service.activeApplication?.root == a
        }
        assertEquals(a, service.activeApplication!!.root)
    }

    fun testExplicitRootWatchesCanonicalVendorMetadataOutsideContentRoots() {
        val a = app("symlink/app"); configureProxy()
        val outside = Files.createTempDirectory("sillbeam-vendor").toRealPath()
        created.add(outside)
        // The VFS test guard also needs the canonical root of this external fixture on macOS.
        com.intellij.openapi.vfs.newvfs.impl.VfsRootAccess.allowRootAccess(testRootDisposable, outside.toString())
        Files.move(a.resolve("vendor"), outside.resolve("vendor"))
        Files.createSymbolicLink(a.resolve("vendor"), outside.resolve("vendor"))
        val parent = com.intellij.openapi.vfs.LocalFileSystem.getInstance().refreshAndFindFileByNioFile(outside.resolve("vendor/composer"))!!
        project.getService(SillbeamSettings::class.java).applicationRoot = "symlink/app"
        val service = project.getService(AnalysisService::class.java)
        service.start(); await("Explicit symlink application") { service.activeApplication?.root == a }
        service.filesChanged(listOf(com.intellij.openapi.vfs.newvfs.events.VFileCreateEvent(null, parent, "installed.json", false, null, null, null, false)))
        assertNull("Canonical vendor metadata is relevant for explicit roots too", service.activeApplication)
    }

    fun testDeletingSourceSubtreeCancelsRunningCheckWithoutIndividualFileEvents() {
        val a = app("deleted/app"); configureProxy()
        project.getService(SillbeamSettings::class.java).applicationRoot = "deleted/app"
        val source = com.intellij.openapi.vfs.LocalFileSystem.getInstance().refreshAndFindFileByNioFile(a.resolve("src"))!!
        val service = project.getService(AnalysisService::class.java)
        service.start(); await("Application before deletion") { service.activeApplication?.root == a }
        Files.writeString(a.resolve("var/hold-json"), "hold")
        service.request(); await("Running check before deletion") { Files.exists(a.resolve("var/pid-json")) }
        val pid = Files.readString(a.resolve("var/pid-json")).toLong()
        val deletedPaths = mutableListOf<String>()
        project.messageBus.connect(testRootDisposable).subscribe(VirtualFileManager.VFS_CHANGES, object : BulkFileListener {
            override fun after(events: List<VFileEvent>) {
                val deletions = events.filterIsInstance<VFileDeleteEvent>().filter { it.path.startsWith(source.path) }
                deletedPaths.addAll(deletions.map { it.path })
                service.filesChanged(deletions)
            }
        })
        val sourcePath = source.path
        WriteAction.run<RuntimeException> { source.delete(this) }
        assertEquals(listOf(sourcePath), deletedPaths)
        assertFalse(Files.exists(a.resolve("src")))
        await("Deleted subtree cancels its running check") { exited(pid) }
        assertNull(service.snapshots.current)
        assertTrue("A directory deletion must invalidate even before a first report was published: ${service.status}", service.status.startsWith("Stale"))
        assertEquals(OriginalPhase.NOT_LOADED, service.originalDiagnostics.view.phase)
    }

    fun testSwitchingApplicationsRevokesQueuedAutosaveOfPreviousApplication() {
        val a = app("autosave/a"); val b = app("autosave/b"); configureProxy()
        val manager = com.intellij.openapi.fileEditor.FileDocumentManager.getInstance()
        val file = com.intellij.openapi.vfs.LocalFileSystem.getInstance().refreshAndFindFileByNioFile(a.resolve("src/Foo.php"))!!
        val document = manager.getDocument(file)!!
        val savedText = Files.readString(a.resolve("src/Foo.php"))
        val service = project.getService(AnalysisService::class.java)
        service.start(); await("Autosave applications discovered") { service.applications.size == 2 }
        service.selectApplication(a); await("Autosave A selected") { service.activeApplication?.root == a }
        project.getService(SillbeamSettings::class.java).apply { automatic = true; liveMode = true; saveAfterPause = true; debounceMs = 100 }
        try {
            com.intellij.openapi.command.WriteCommandAction.runWriteCommandAction(project) { document.insertString(document.textLength, "// pending A autosave\n") }
            service.edited(document)
            assertTrue(manager.isDocumentUnsaved(document))
            val switchedAt = System.nanoTime()
            service.selectApplication(b)
            await("B checked after old autosave deadline") {
                service.snapshots.current?.application?.root == b && System.nanoTime() - switchedAt > 300_000_000L
            }
            assertTrue("Switching must not save a document owned by the previous application", manager.isDocumentUnsaved(document))
            assertEquals(savedText, Files.readString(a.resolve("src/Foo.php")))
            assertFalse("A's revoked autosave must not launch an A process", Files.exists(a.resolve("var/calls.log")))
        } finally {
            com.intellij.openapi.application.WriteAction.run<RuntimeException> { manager.reloadFromDisk(document) }
        }
    }

    fun testTypingPauseSavesOnlyPhpAndManualCheckUsesSavedFiles() {
        val root = app("autosave/mixed")
        val child = app("autosave/mixed/nested/app")
        val php = root.resolve("src/Foo.php")
        val childPhp = child.resolve("src/Foo.php")
        val yaml = root.resolve("services.yaml")
        val env = root.resolve(".env")
        val envPhp = root.resolve(".env.local.php")
        Files.writeString(yaml, "services: {}\n")
        Files.writeString(env, "SILLBEAM_TEST=original\n")
        Files.writeString(envPhp, "<?php return [];\n")
        val untouched = listOf(yaml, env, envPhp, childPhp)
        val original = (listOf(php) + untouched).associateWith(Files::readString)
        val manager = FileDocumentManager.getInstance()
        val documents = original.keys.associateWith { path ->
            manager.getDocument(LocalFileSystem.getInstance().refreshAndFindFileByNioFile(path)!!)!!
        }
        configureProxy()
        val service = project.getService(AnalysisService::class.java)
        val settings = project.getService(SillbeamSettings::class.java)
        settings.applicationRoot = "autosave/mixed"
        service.start()
        await("Mixed app discovered") { service.activeApplication?.root == root }
        assertEquals(listOf(root), service.applications.map { it.root })
        settings.apply { automatic = true; liveMode = true; saveAfterPause = false; debounceMs = 100 }
        try {
            WriteCommandAction.runWriteCommandAction(project) {
                documents.values.forEach { document ->
                    document.insertString(document.textLength, "# draft\n")
                    service.edited(document)
                }
            }
            await("Opt-in disabled") { service.status.contains(SillbeamBundle.message("autosave.pending")) }
            assertNull(service.snapshots.current)
            assertTrue(documents.values.all(manager::isDocumentUnsaved))
            assertFalse(Files.exists(root.resolve("var/calls.log")))
            service.request()
            await("Manual run reads saved PHP") { service.snapshots.current?.contents?.get(php) == original[php] }
            assertTrue(documents.values.all(manager::isDocumentUnsaved))

            settings.saveAfterPause = true
            service.edited(documents.getValue(php))
            await("Opt-in checks newly saved PHP") {
                service.snapshots.current?.contents?.get(php) == documents.getValue(php).text
            }
            assertEquals(documents.getValue(php).text, Files.readString(php))
            assertFalse(manager.isDocumentUnsaved(documents.getValue(php)))
            for (path in untouched) {
                assertTrue(manager.isDocumentUnsaved(documents.getValue(path)))
                assertEquals(original[path], Files.readString(path))
            }
            service.edited(documents.getValue(env))
            assertNull("Non-PHP edits still invalidate the report", service.snapshots.current)
        } finally {
            service.cancel()
            WriteAction.run<RuntimeException> { documents.values.filter(manager::isDocumentUnsaved).forEach { manager.reloadFromDisk(it) } }
        }
    }

    fun testVetoedPhpSavePreventsAutomaticCheckAndTrustRevocationPreventsRetry() {
        val root = app("autosave/denied")
        val file = root.resolve("src/Foo.php")
        val original = Files.readString(file)
        val manager = FileDocumentManager.getInstance()
        val document = manager.getDocument(LocalFileSystem.getInstance().refreshAndFindFileByNioFile(file)!!)!!
        var vetoCount = 0
        FileDocumentSynchronizationVetoer.EP_NAME.point.registerExtension(object : FileDocumentSynchronizationVetoer() {
            override fun maySaveDocument(candidate: Document, isSaveExplicit: Boolean): Boolean {
                if (candidate !== document) return true
                vetoCount++
                return false
            }
        }, testRootDisposable)
        configureProxy()
        val service = project.getService(AnalysisService::class.java)
        val settings = project.getService(SillbeamSettings::class.java)
        val trustProperty = "idea.trust.headless.disabled"
        val old = System.getProperty(trustProperty)
        System.setProperty(trustProperty, "false")
        try {
            TrustedProjects.setProjectTrusted(project, true)
            assertTrue("Autosave must start from a trusted project", TrustedProjects.isProjectTrusted(project))
            service.start()
            await("Veto app discovered") { service.activeApplication?.root == root }
            settings.apply { automatic = true; liveMode = true; saveAfterPause = true; debounceMs = 100 }
            WriteCommandAction.runWriteCommandAction(project) { document.insertString(document.textLength, "// pending save\n") }
            service.edited(document)
            await("Veto reported") { service.status.contains(SillbeamBundle.message("autosave.failed", "Foo.php")) }
            assertEquals(1, vetoCount)
            assertTrue(manager.isDocumentUnsaved(document))
            assertNull(service.snapshots.current)
            service.edited(document)
            TrustedProjects.setProjectTrusted(project, false)
            assertFalse("Trust must be revoked before the queued save", TrustedProjects.isProjectTrusted(project))
            val deadline = System.nanoTime() + 300_000_000L
            await("Trust revoked past the queued save deadline") { service.status.contains("Trust") && System.nanoTime() > deadline }
            assertEquals(1, vetoCount)
            assertEquals(original, Files.readString(file))
            assertFalse(Files.exists(root.resolve("var/calls.log")))
        } finally {
            settings.automatic = false
            service.cancel()
            WriteAction.run<RuntimeException> { manager.reloadFromDisk(document) }
            TrustedProjects.setProjectTrusted(project, true)
            if (old == null) System.clearProperty(trustProperty) else System.setProperty(trustProperty, old)
        }
    }

    fun testLoadedInterpreterRejectedAtExecution() {
        val root = app("interpreter/invalid")
        configureProxy()
        val service = project.getService(AnalysisService::class.java)
        val settings = project.getService(SillbeamSettings::class.java)
        service.start()
        await("Test app selected") { service.activeApplication?.root == root }
        val app = service.activeApplication!!
        val valid = settings.phpExecutable
        val relative = Path.of(project.basePath!!).relativize(Path.of(valid)).toString()
        for (invalid in listOf(relative, root.toString(), root.resolve("missing-php").toString(), "php\u0000")) {
            settings.loadState(SillbeamSettings().also { it.phpExecutable = invalid })
            val client = service.cliClient(app) { false }
            for (launch in listOf<() -> Unit>({ client.verifyPhp() }, { client.run(listOf("sillbeam:doctor")) })) {
                val error = runCatching(launch).exceptionOrNull()
                assertTrue("Interpreter must fail validation before process start", error is IllegalStateException)
                assertEquals(SillbeamBundle.message("settings.invalid"), error?.message)
            }
        }
        settings.phpExecutable = valid
        service.cliClient(app) { false }.verifyPhp()
        assertTrue(Files.exists(root.resolve("var/calls.log")))
    }
    fun testOnSaveCanBeDisabledWhileAutomaticRemainsEnabled() {
        val a = app("save-policy/a"); configureProxy()
        val service = project.getService(AnalysisService::class.java)
        service.selectApplication(a)
        await("Selected") { service.activeApplication?.root == a }
        val settings = project.getService(SillbeamSettings::class.java)
        settings.apply { automatic = true; onSave = false; liveMode = false; saveAfterPause = true }
        val file = com.intellij.openapi.vfs.LocalFileSystem.getInstance().refreshAndFindFileByNioFile(a.resolve("src/Foo.php"))!!
        val document = com.intellij.openapi.fileEditor.FileDocumentManager.getInstance().getDocument(file)!!
        service.selectApplication(a)
        await("Re-selected after VFS refresh") { service.activeApplication?.root == a }
        service.cancel()
        assertEquals(a, service.activeApplication?.root)
        service.saved(document)
        val until = System.nanoTime() + 1_200_000_000L
        while (System.nanoTime() < until) { UIUtil.dispatchAllInvocationEvents(); Thread.sleep(20) }
        assertNull(service.snapshots.current)
        settings.onSave = true
        assertEquals(file, com.intellij.openapi.fileEditor.FileDocumentManager.getInstance().getFile(document))
        assertTrue(SourceFiles.isRelevant(service.activeApplication!!, Path.of(file.path)))
        service.saved(document)
        await("On-save enabled") { service.snapshots.current != null }
    }

}
