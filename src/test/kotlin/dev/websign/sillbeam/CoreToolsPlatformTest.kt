package dev.websign.sillbeam

import com.google.gson.JsonParser
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.testFramework.fixtures.TempDirTestFixture
import com.intellij.testFramework.fixtures.impl.TempDirTestFixtureImpl
import java.nio.file.Files
import java.nio.file.Path

/** Actual subprocesses, independent state and native editor providers; no Core domain logic in the fake. */
class CoreToolsPlatformTest : BasePlatformTestCase() {
    companion object { private val DESCRIPTOR = object : com.intellij.testFramework.LightProjectDescriptor() {} }
    override fun getProjectDescriptor() = DESCRIPTOR
    override fun createTempDirTestFixture(): TempDirTestFixture = TempDirTestFixtureImpl()
    private val created = mutableListOf<Path>()
    private var previousSettings: SillbeamSettings? = null
    override fun setUp() { super.setUp(); previousSettings = SillbeamSettings().also { it.loadState(project.getService(SillbeamSettings::class.java)) } }
    override fun tearDown() {
        try {
            project.getService(CoreToolsService::class.java).cancelAll()
            project.getService(AnalysisService::class.java).cancel()
            created.asReversed().forEach { root -> if (Files.exists(root)) Files.walk(root).use { it.sorted(Comparator.reverseOrder()).forEach(Files::deleteIfExists) } }
            previousSettings?.let { project.getService(SillbeamSettings::class.java).loadState(it) }
            project.getService(AnalysisService::class.java).reloadApplications(detectionOnly = true)
        } finally { super.tearDown() }
    }
    private fun await(label: String, condition: () -> Boolean) {
        PlatformTestUtil.waitWithEventsDispatching(
            { "$label: ${project.getService(AnalysisService::class.java).status}" }, { condition() }, 30, {})
    }
    private fun runningProxy(root: Path, command: String): List<ProcessHandle> {
        val pidFile = root.resolve("var/pid-$command")
        await("$command process started") { Files.exists(pidFile) && Files.readString(pidFile).toLongOrNull() != null }
        return TestProcesses.runningProxy(Files.readString(pidFile).toLong())
    }
    private fun recordedCalls(root: Path): List<List<String>> =
        Files.newDirectoryStream(root.resolve("var/calls"), "*.json").use { entries ->
            entries.map { entry ->
                JsonParser.parseString(Files.readString(entry)).asJsonArray.map { it.asString }
            }
        }

    private fun app(name: String): Path {
        val root = Path.of(project.basePath!!).resolve(name); created.add(root)
        fun write(path: String, text: String) { val file = root.resolve(path); Files.createDirectories(file.parent); Files.writeString(file, text) }
        write("composer.json", "{}"); write("bin/console", "<?php")
        write("vendor/composer/installed.json", """[{"name":"websign-dev/sillbeam-core","version":"v0.3.0"}]""")
        write("vendor/websign-dev/sillbeam-core/composer.json", """{"name":"websign-dev/sillbeam-core"}""")
        write("var/report.json", javaClass.getResource("/reports/violations.json")!!.readText().replace("__PROJECT__", root.toString().replace('\\', '/')))
        write("var/core.svg", javaClass.getResource("/auxiliary/core-architecture.svg")!!.readText())
        Files.createDirectory(root.resolve("var/calls"))
        write("php-proxy", """#!/usr/bin/env python3
import sys, os, pathlib, time, json, tempfile
root = pathlib.Path.cwd()
if os.name == 'nt': sys.stdout.reconfigure(newline='\n')
if '-r' in sys.argv: print('80400', end=''); sys.exit(0)
command = sys.argv[2]
# Publish one complete entry per process. Concurrent Windows appends can overlap.
with tempfile.NamedTemporaryFile(mode='w', encoding='utf-8', dir=root / 'var/calls',
                                 suffix='.tmp', delete=False) as call:
    json.dump(sys.argv[2:], call)
entry = pathlib.Path(call.name)
entry.rename(entry.with_suffix('.json'))
(root / ('var/pid-' + command.replace(':','-'))).write_text(str(os.getpid()))
while (root / ('var/hold-' + command.replace(':','-'))).exists(): time.sleep(.01)
if command == 'sillbeam:doctor':
    if (root / 'var/bad-doctor').exists(): print('{}'); sys.exit(0)
    print(json.dumps({'schema_version':1,'status':'action required','exit_code':1,'summary':{'verified':0,'action required':2,'not verified':0},'checks':[{'id':'console.adapter','status':'action required','description':'Core check','detail':'Full original detail'}]*2,'errors':[]})); sys.exit(1)
if command == 'sillbeam:graph':
    path = pathlib.Path(next(a.split('=',1)[1] for a in sys.argv if a.startswith('--output=')))
    (root / 'var/output-path').write_text(str(path))
    path.write_text('<svg><script>bad</script></svg>' if (root / 'var/bad-svg').exists() else (root / 'var/core.svg').read_text()); sys.exit(1)
if command == 'sillbeam:inspect:module': print('Core module text '+sys.argv[3]+(' verbose' if '-v' in sys.argv else '')); sys.exit(2)
print((root / 'var/report.json').read_text()); sys.exit(1)
""")
        return root
    }
    private fun select(root: Path) {
        project.getService(SillbeamSettings::class.java).apply { automatic = false; phpExecutable = TestProcesses.executable(root.resolve("php-proxy")).toString() }
        val analysis = project.getService(AnalysisService::class.java)
        analysis.selectApplication(root)
        await("Application selected") { analysis.activeApplication?.root == root }
    }
    fun testDoctorCancellationAndRetryAreIndependentOfArchitecture() {
        val root = app("doctor/app"); select(root)
        val analysis = project.getService(AnalysisService::class.java); val tools = project.getService(CoreToolsService::class.java)
        analysis.request(); await("Architecture") { analysis.snapshots.current != null }
        val owner = analysis.snapshots.current!!
        Files.writeString(root.resolve("var/hold-sillbeam-doctor"), "hold")
        tools.runDoctor()
        val doctorProcesses = runningProxy(root, "sillbeam-doctor")
        tools.cancelDoctor()
        await("Doctor process and launcher stopped") { doctorProcesses.none { it.isAlive } }
        assertEquals(ToolPhase.CANCELLED, tools.doctor.phase); assertSame(owner, analysis.snapshots.current)
        Files.delete(root.resolve("var/hold-sillbeam-doctor"))
        tools.runDoctor(); await("Doctor complete") { tools.doctor.phase == ToolPhase.READY }
        assertEquals(2, tools.doctor.value!!.checks.size)
        assertEquals("Full original detail", tools.doctor.value!!.checks[1].detail)
        Files.writeString(root.resolve("var/bad-doctor"), "bad")
        tools.runDoctor(); await("Doctor error") { tools.doctor.phase == ToolPhase.ERROR }
        assertSame(owner, analysis.snapshots.current)
        analysis.selectApplication(app("doctor/other"))
        assertEquals(ToolPhase.IDLE, tools.doctor.phase)
    }
    fun testFocusedGraphInspectionEditorAndTemporaryCleanupUseExactDescriptor() {
        val root = app("graph/app"); select(root)
        val analysis = project.getService(AnalysisService::class.java); val tools = project.getService(CoreToolsService::class.java)
        analysis.request(); await("Module snapshot") { analysis.snapshots.current != null }
        val owner = analysis.snapshots.current!!; val descriptor = owner.report.modules.first().className
        tools.generateGraph(owner, descriptor); await("Graph ready") { tools.graph.phase == ToolPhase.READY }
        val output = Path.of(Files.readString(root.resolve("var/output-path")))
        assertFalse("Output directory removed even on success", Files.exists(output.parent))
        await("Separate graph editor") { FileEditorManager.getInstance(project).openFiles.any { it is SillbeamGraphFile } }
        val graphFile = FileEditorManager.getInstance(project).openFiles.filterIsInstance<SillbeamGraphFile>().single()
        // BasePlatformTestCase uses TestEditorManagerImpl (text-only); verify registration and
        // payload here, and exercise the native editor renderer/zoom directly in CoreToolsUiTest.
        assertTrue(com.intellij.openapi.extensions.ExtensionPointName.create<com.intellij.openapi.fileEditor.FileEditorProvider>("com.intellij.fileEditorProvider").extensionList.any { it is SillbeamGraphEditorProvider })
        assertEquals(descriptor, graphFile.graph.descriptor)
        assertFalse(graphFile.isWritable)
        tools.inspectModule(owner, descriptor, false); await("Normal inspection ready") { tools.inspection.phase == ToolPhase.READY }
        assertEquals("Core module text $descriptor\n", tools.inspection.value!!.text)
        assertFalse(tools.inspection.value!!.verbose)
        await("Separate inspection editor") {
            FileEditorManager.getInstance(project).openFiles.any { it.name.startsWith("Sillbeam Module") }
        }
        tools.inspectModule(owner, descriptor, true); await("Inspection ready") { tools.inspection.phase == ToolPhase.READY }
        assertEquals("Core module text $descriptor verbose\n", tools.inspection.value!!.text)
        assertEquals(2, tools.inspection.value!!.exitCode)
        assertTrue(recordedCalls(root).any { "--module=$descriptor" in it })
        Files.writeString(root.resolve("var/bad-svg"), "bad")
        tools.generateGraph(); await("Rejected SVG") { tools.graph.phase == ToolPhase.ERROR }
        assertFalse(Files.exists(Path.of(Files.readString(root.resolve("var/output-path"))).parent))
        analysis.sourceChanged(root.resolve("src/New.php"))
        assertEquals(ToolPhase.IDLE, tools.graph.phase); assertEquals(ToolPhase.IDLE, tools.inspection.phase)
        await("Stale editors closed") { FileEditorManager.getInstance(project).openFiles.none { it is SillbeamGraphFile || it.name.startsWith("Sillbeam Module") } }
    }

    fun testSwitchCancelsConcurrentToolsAndCleansPendingGraphDirectory() {
        val a = app("pending/a"); val b = app("pending/b"); select(a)
        val analysis = project.getService(AnalysisService::class.java); val tools = project.getService(CoreToolsService::class.java)
        Files.writeString(a.resolve("var/hold-sillbeam-graph"), "hold")
        Files.writeString(a.resolve("var/hold-sillbeam-doctor"), "hold")
        tools.generateGraph(); tools.runDoctor()
        val graphProcesses = runningProxy(a, "sillbeam-graph")
        val doctorProcesses = runningProxy(a, "sillbeam-doctor")
        val calls = recordedCalls(a)
        val output = Path.of(calls.single { it.first() == "sillbeam:graph" }.single { it.startsWith("--output=") }.substringAfter('='))
        assertTrue(Files.isDirectory(output.parent))
        tools.cancelDoctor()
        assertEquals(ToolPhase.CANCELLED, tools.doctor.phase)
        assertEquals("Doctor cancellation does not cancel Graph", ToolPhase.LOADING, tools.graph.phase)
        analysis.selectApplication(b)
        assertEquals(ToolPhase.IDLE, tools.graph.phase)
        await("Both cancelled tools and their launchers stopped, graph directory removed") {
            graphProcesses.none { it.isAlive } && doctorProcesses.none { it.isAlive } && !Files.exists(output.parent)
        }
        await("B selected") { analysis.activeApplication?.root == b }
        assertNull(tools.graph.value); assertNull(tools.doctor.value)
    }
}
