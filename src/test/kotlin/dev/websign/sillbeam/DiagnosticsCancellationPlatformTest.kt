package dev.websign.sillbeam

import com.google.gson.JsonPrimitive
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.testFramework.fixtures.TempDirTestFixture
import com.intellij.testFramework.fixtures.impl.TempDirTestFixtureImpl
import com.intellij.testFramework.PlatformTestUtil
import java.nio.file.Files
import java.nio.file.Path

/** Actual PHP/Core behind test-only process gates, using the production worker and cancellation. */
class DiagnosticsCancellationPlatformTest : BasePlatformTestCase() {
    companion object { private val DESCRIPTOR = object : com.intellij.testFramework.LightProjectDescriptor() {} }
    override fun getProjectDescriptor() = DESCRIPTOR
    override fun createTempDirTestFixture(): TempDirTestFixture = TempDirTestFixtureImpl()

    private fun waitForState(service: AnalysisService, calls: Path, label: String, condition: () -> Boolean) {
        PlatformTestUtil.waitWithEventsDispatching(
            { "$label: ${service.status}; Core calls=${if (Files.exists(calls)) Files.readAllLines(calls) else emptyList()}" },
            { condition() }, 30, {})
    }

    fun testIndependentCancellationRetrySourceChangesAndDisposalWithRealCoreAndAnnotations() {
        val fixture = Path.of(System.getProperty("sillbeam.integration.root"))
        val root = Path.of(project.basePath!!)
        fun write(relative: String, text: String) {
            val path = root.resolve(relative); Files.createDirectories(path.parent); Files.writeString(path, text)
        }
        for (directory in listOf("src", "config", "bin")) {
            Files.walk(fixture.resolve(directory)).use { paths -> paths.filter(Files::isRegularFile).forEach {
                write(fixture.relativize(it).toString(), Files.readString(it))
            } }
        }
        for (name in listOf("composer.json", "composer.lock")) write(name, Files.readString(fixture.resolve(name)))
        write("bin/console", Files.readString(fixture.resolve("bin/console")).replace(
            "require dirname(__DIR__).'/vendor/autoload.php';",
            "\$loader = require dirname(__DIR__).'/vendor/autoload.php'; \$loader->setPsr4('App\\\\', dirname(__DIR__).'/src');"))
        write("src/Module/A/Consumer.php", "<?php\nnamespace App\\Module\\A;\nfinal class Consumer {\n    public function make(): \\App\\Module\\B\\Target { return new \\App\\Module\\B\\Target(); }\n}\n")
        Files.createSymbolicLink(root.resolve("vendor"), fixture.resolve("vendor"))
        val gates = Files.createDirectories(root.resolve("var/cancellation-test"))
        val calls = gates.resolve("calls.log")
        val holdOriginal = gates.resolve("hold-original")
        val holdOutput = gates.resolve("hold-output")
        val holdJson = gates.resolve("hold-json")
        val php = TestProcesses.php()
        val proxy = root.resolve("php-proxy")
        Files.writeString(proxy, """#!/usr/bin/env python3
import os, sys, time, pathlib, subprocess
base = pathlib.Path(${JsonPrimitive(gates.toString())})
php = ${JsonPrimitive(php.toString())}
if 'sillbeam:architecture' in sys.argv:
    kind = 'original' if '--all' in sys.argv else 'json'
    with (base / 'calls.log').open('a') as log: log.write(f'{kind} {os.getpid()}\n')
    gate = base / ('hold-original' if kind == 'original' else 'hold-json')
    while gate.exists(): time.sleep(0.01)
    if kind == 'original':
        result = subprocess.run([php] + sys.argv[1:], capture_output=True)
        (base / f'ready-{os.getpid()}').write_text('Core completed')
        while (base / 'hold-output').exists(): time.sleep(0.01)
        sys.stdout.buffer.write(result.stdout)
        sys.stderr.buffer.write(result.stderr)
        sys.exit(result.returncode)
if os.name == 'nt': sys.exit(subprocess.run([php] + sys.argv[1:]).returncode)
os.execv(php, [php] + sys.argv[1:])
""")
        val settings = project.getService(SillbeamSettings::class.java)
        settings.automatic = false; settings.phpExecutable = TestProcesses.executable(proxy).toString()
        settings.applicationRoot = "."
        val fileSystem = LocalFileSystem.getInstance()
        fileSystem.refreshAndFindFileByNioFile(root)!!.refresh(false, true)
        val consumer = fileSystem.findFileByNioFile(root.resolve("src/Module/A/Consumer.php"))!!
        myFixture.configureFromExistingVirtualFile(consumer)
        val service = project.getService(AnalysisService::class.java)
        fun recorded(kind: String): List<Long> = if (!Files.exists(calls)) emptyList() else Files.readAllLines(calls).mapNotNull {
            val parts = it.split(' ')
            if (parts.firstOrNull() == kind) parts.getOrNull(1)?.toLongOrNull() else null
        }
        fun await(label: String, condition: () -> Boolean) = waitForState(service, calls, label, condition)
        val applicationRoot = root.toRealPath()
        service.reloadApplications(detectionOnly = true)
        await("Real Core application must be discovered") { service.activeApplication?.root == applicationRoot }
        fun exited(pid: Long) = !ProcessHandle.of(pid).map { it.isAlive }.orElse(false)
        fun nextOriginal(): Long {
            val count = recorded("original").size
            service.requestOriginalDiagnostics()
            await("Original process must start") { recorded("original").size > count }
            return recorded("original").last()
        }
        fun analyze(): Snapshot {
            service.request()
            await("Real architecture report must contain its original finding") { service.snapshots.current?.report?.findings?.size == 1 }
            return service.snapshots.current!!
        }
        val owner = analyze()
        val originalFinding = owner.report.findings.single()
        val before = myFixture.doHighlighting().filter { it.description?.startsWith("Sillbeam:") == true }.map { it.description }
        assertEquals(1, before.size)
        val panel = ProblemsPanel(project, root, { service.request() }, { target ->
            if (target == CancellationTarget.CORE_DIAGNOSES) service.cancelOriginalDiagnostics() else service.cancel()
        }, { service.requestOriginalDiagnostics() }, {})
        Disposer.register(testRootDisposable, panel)
        Files.writeString(holdOriginal, "gate")
        val running = nextOriginal() // Held during startup, before actual Core execution.
        panel.update(service.status, owner, service.originalDiagnostics.view)
        panel.cancelButton.doClick()
        await("Only the text process must terminate") { exited(running) }
        assertEquals(OriginalPhase.CANCELLED, service.originalDiagnostics.view.phase)
        assertSame(owner, service.snapshots.current)
        assertSame(originalFinding, service.snapshots.current!!.report.findings.single())
        assertEquals(before, myFixture.doHighlighting().filter { it.description?.startsWith("Sillbeam:") == true }.map { it.description })
        Files.delete(holdOriginal)
        Files.writeString(holdOutput, "gate")
        val completedCore = nextOriginal()
        await("Core has completed but output has not yet been returned") { Files.exists(gates.resolve("ready-$completedCore")) }
        service.cancelOriginalDiagnostics()
        service.requestOriginalDiagnostics() // Old completion cannot overwrite this replacement.
        await("Pre-completion cancellation must terminate the old loader") { exited(completedCore) }
        Files.delete(holdOutput)
        await("Explicit retry must become READY") { service.originalDiagnostics.view.phase == OriginalPhase.READY }
        assertSame(owner, service.snapshots.current)
        assertTrue(service.originalDiagnostics.view.text.contains("WHAT IS WRONG"))
        assertFalse(service.originalDiagnostics.view.text.isBlank())
        val cached = service.originalDiagnostics.view.text
        service.cancelOriginalDiagnostics() // Completion won this race: cancellation is now a no-op.
        assertEquals(cached, service.originalDiagnostics.view.text)
        val replacement = analyze() // Architecture checks still work after a cancelled text load.
        assertNotSame(owner, replacement)
        Files.writeString(holdOriginal, "gate")
        val stale = nextOriginal()
        write("src/Module/A/Consumer.php", Files.readString(root.resolve("src/Module/A/Consumer.php")) + "// actual external source change\n")
        service.request()
        await("Changed source supersedes the old text process") { exited(stale) && service.snapshots.current != null && service.snapshots.current !== replacement }
        assertEquals(OriginalPhase.NOT_LOADED, service.originalDiagnostics.view.phase)
        Files.writeString(holdJson, "gate")
        val jsonCount = recorded("json").size
        service.request()
        await("Architecture process must run") { recorded("json").size > jsonCount && service.status.startsWith("Analysis running") }
        val jsonPid = recorded("json").last()
        service.cancel()
        await("Architecture cancellation still terminates its process") { exited(jsonPid) }
        assertNull(service.snapshots.current)
        assertEquals(OriginalPhase.NOT_LOADED, service.originalDiagnostics.view.phase)
        assertTrue(service.status.contains("cancelled"))
        Files.delete(holdJson)
        analyze()
        val disposing = nextOriginal()
        service.dispose()
        await("Dispose terminates outstanding original work") { exited(disposing) }
        assertNull(service.snapshots.current)
        assertEquals(OriginalPhase.NOT_LOADED, service.originalDiagnostics.view.phase)
    }
}
