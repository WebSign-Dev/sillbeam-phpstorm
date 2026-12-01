package dev.websign.sillbeam

import com.google.gson.JsonPrimitive
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.psi.PsiDocumentManager
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.testFramework.fixtures.TempDirTestFixture
import com.intellij.testFramework.fixtures.impl.TempDirTestFixtureImpl
import com.intellij.util.ui.UIUtil
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import java.nio.file.Path

/** Actual events, actual worker, actual PHP/Core, actual PHP editor. */
class CoordinatorPlatformTest : BasePlatformTestCase() {
    override fun createTempDirTestFixture(): TempDirTestFixture = TempDirTestFixtureImpl()
    override fun setUp() {
        super.setUp()
        // A cached light project can outlive its temp fixture; restore only its own canonical root.
        com.intellij.openapi.vfs.newvfs.impl.VfsRootAccess.allowRootAccess(testRootDisposable, Files.createDirectories(Path.of(project.basePath!!)).toRealPath().toString())
    }
    private fun awaitCondition(label: String, condition: () -> Boolean) {
        val deadline = System.nanoTime() + 30_000_000_000L
        while (!condition() && System.nanoTime() < deadline) {
            UIUtil.dispatchAllInvocationEvents()
            Thread.sleep(25)
        }
        assertTrue(label + " / final=" + project.getService(AnalysisService::class.java).status, condition())
    }
    fun testSaveDebounceAutosaveCorrectionAndNoCore() {
        val source = Path.of(System.getProperty("sillbeam.integration.root"))
        val root = Path.of(project.basePath!!)
        fun copy(relative: String, text: String) {
            val file = root.resolve(relative)
            Files.createDirectories(file.parent)
            Files.writeString(file, text)
        }
        for (dir in listOf("src", "config", "bin")) {
            Files.walk(source.resolve(dir)).use { paths -> paths.filter(Files::isRegularFile).forEach {
                copy(source.relativize(it).toString(), Files.readString(it))
            } }
        }
        copy("bin/console", Files.readString(source.resolve("bin/console")).replace(
            "require dirname(__DIR__).'/vendor/autoload.php';",
            "\$loader = require dirname(__DIR__).'/vendor/autoload.php'; \$loader->setPsr4('App\\\\', dirname(__DIR__).'/src');"
        ))
        for (name in listOf("composer.json", "composer.lock")) copy(name, Files.readString(source.resolve(name)))
        val consumer = com.intellij.openapi.vfs.LocalFileSystem.getInstance().refreshAndFindFileByNioFile(root.resolve("src/Module/A/Consumer.php"))!!
        assertTrue("Test source must belong to actual project root", Path.of(consumer.path).startsWith(root))
        Files.createSymbolicLink(root.resolve("vendor"), source.resolve("vendor"))
        val php = TestProcesses.php()
        val proxy = root.resolve("php-proxy")
        val calls = root.resolve("calls.txt")
        Files.writeString(proxy, """#!/usr/bin/env python3
import os, sys, time, subprocess
if 'sillbeam:architecture' in sys.argv:
    with open(${JsonPrimitive(calls.toString())}, 'a') as log: log.write('check\n')
    if os.path.exists(${JsonPrimitive(root.resolve("slow.txt").toString())}): time.sleep(1)
if os.name == 'nt': sys.exit(subprocess.run([${JsonPrimitive(php.toString())}] + sys.argv[1:]).returncode)
os.execv(${JsonPrimitive(php.toString())}, [${JsonPrimitive(php.toString())}] + sys.argv[1:])
""")
        val settings = project.getService(SillbeamSettings::class.java)
        settings.phpExecutable = TestProcesses.executable(proxy).toString(); settings.debounceMs = 800
        myFixture.configureFromExistingVirtualFile(consumer)
        val service = project.getService(AnalysisService::class.java)
        runBlocking { SillbeamStartup().execute(project) }
        awaitCondition("Initial actual Core check: ${service.status}") { service.snapshots.current?.report?.valid == true }
        Files.writeString(calls, "")
        val document = myFixture.editor.document
        val violation = "<?php\nnamespace App\\Module\\A;\nfinal class Consumer {\n    public function make(): \\App\\Module\\B\\Target { return new \\App\\Module\\B\\Target(); }\n}\n"
        val burstStart = System.nanoTime()
        repeat(10) { n ->
            WriteCommandAction.runWriteCommandAction(project) { document.setText(violation + "// edit $n\n") }
            PsiDocumentManager.getInstance(project).commitAllDocuments()
            FileDocumentManager.getInstance().saveDocument(document)
        }
        println("Sillbeam 10-save burst took ${(System.nanoTime() - burstStart) / 1_000_000} ms")
        awaitCondition("Real save event must produce violation: ${service.status}") { service.snapshots.current?.report?.findings?.any { it.rule == "code.undeclared_dependency" } == true }
        assertEquals("Ten quick saves must coalesce into one Core run", 1, Files.readAllLines(calls).size)
        val annotations = myFixture.doHighlighting().filter { it.description?.startsWith("Sillbeam:") == true }
        assertEquals(1, annotations.size)
        assertTrue(annotations.single().description!!.contains("does not declare a direct dependency"))
        assertTrue(annotations.single().toolTip!!.contains("Declare the target module as a direct dependency"))
        val jsonSnapshot = service.snapshots.current!!
        val callsBeforeOriginal = Files.readAllLines(calls).size
        repeat(5) { service.requestOriginalDiagnostics() }
        awaitCondition("Original CLI should load once") { service.originalDiagnostics.view.phase == OriginalPhase.READY }
        assertSame(jsonSnapshot, service.snapshots.current)
        assertEquals(callsBeforeOriginal + 1, Files.readAllLines(calls).size)
        val exactCore = LocalProcess.run(listOf(php.toString(), "bin/console", "sillbeam:architecture", "--all", "--no-ansi", "-v"), root, 30)
        assertEquals(exactCore.stdout, service.originalDiagnostics.view.text)
        val nativeLayout = CliTextLayout.prepare(exactCore.stdout)
        assertEquals(exactCore.stdout, nativeLayout.text)
        assertTrue(nativeLayout.sections.any { it.title == "TECHNICAL DETAILS" && it.foldEnd != null })
        assertTrue(nativeLayout.sections.any { it.title == "POSSIBLE NEXT STEPS" && it.foldEnd == null })
        assertFalse(service.originalDiagnostics.view.text.contains("\u001b"))
        assertTrue(service.originalDiagnostics.view.text.contains("WHAT IS WRONG"))
        repeat(5) { service.requestOriginalDiagnostics() }
        assertEquals(callsBeforeOriginal + 1, Files.readAllLines(calls).size)
        val descriptor = com.intellij.openapi.vfs.LocalFileSystem.getInstance().refreshAndFindFileByNioFile(root.resolve("src/Module/A/AModule.php"))!!
        val descriptorDoc = FileDocumentManager.getInstance().getDocument(descriptor)!!
        WriteCommandAction.runWriteCommandAction(project) {
            descriptorDoc.setText(descriptorDoc.text.replace("SillbeamModule]", "SillbeamModule(dependencies: [\\App\\Module\\B\\BModule::class])]"))
        }
        PsiDocumentManager.getInstance(project).commitAllDocuments()
        assertEquals(OriginalPhase.NOT_LOADED, service.originalDiagnostics.view.phase)
        assertEquals("", service.originalDiagnostics.view.text)
        FileDocumentManager.getInstance().saveDocument(descriptorDoc)
        awaitCondition("Dependency declaration must clear finding: ${service.status}") { service.snapshots.current?.report?.valid == true }
        assertEmpty(myFixture.doHighlighting().filter { it.description?.startsWith("Sillbeam:") == true })
        service.requestOriginalDiagnostics()
        awaitCondition("Corrected original CLI") { service.originalDiagnostics.view.phase == OriginalPhase.READY }
        assertTrue(service.originalDiagnostics.view.text.contains("Architecture valid"))
        settings.liveMode = true; settings.saveAfterPause = true
        val priorCalls = Files.readAllLines(calls).size
        Files.writeString(root.resolve("slow.txt"), "delay test interpreter")
        service.request()
        awaitCondition("Slow run must have started") { Files.readAllLines(calls).size > priorCalls }
        WriteCommandAction.runWriteCommandAction(project) { document.setText(violation + "// autosave\n") }
        PsiDocumentManager.getInstance(project).commitAllDocuments()
        Files.delete(root.resolve("slow.txt"))
        awaitCondition("Typing pause must save changed file and analyze") {
            !FileDocumentManager.getInstance().isDocumentUnsaved(document) && service.snapshots.current?.contents?.get(Path.of(consumer.path)) == document.text
        }
        val beforeSlowCli = service.snapshots.current!!
        val beforeSlowCliCalls = Files.readAllLines(calls).size
        Files.writeString(root.resolve("slow.txt"), "delay original CLI")
        service.requestOriginalDiagnostics()
        awaitCondition("Slow original CLI must have started") { Files.readAllLines(calls).size > beforeSlowCliCalls }
        assertEquals(OriginalPhase.LOADING, service.originalDiagnostics.view.phase)
        WriteCommandAction.runWriteCommandAction(project) { document.insertString(document.textLength, "// invalidate original CLI\n") }
        PsiDocumentManager.getInstance(project).commitAllDocuments()
        Files.delete(root.resolve("slow.txt"))
        assertEquals(OriginalPhase.NOT_LOADED, service.originalDiagnostics.view.phase)
        awaitCondition("New saved snapshot after original CLI cancellation") {
            service.snapshots.current !== beforeSlowCli && service.snapshots.current?.contents?.get(Path.of(consumer.path)) == document.text
        }
        assertEquals(OriginalPhase.NOT_LOADED, service.originalDiagnostics.view.phase)
        // A second changed document must still autosave if a manual run supersedes analysis.
        WriteCommandAction.runWriteCommandAction(project) { descriptorDoc.insertString(descriptorDoc.textLength, "// pending autosave\n") }
        PsiDocumentManager.getInstance(project).commitAllDocuments()
        WriteCommandAction.runWriteCommandAction(project) { document.insertString(document.textLength, "// manual save while another file awaits autosave\n") }
        PsiDocumentManager.getInstance(project).commitAllDocuments()
        FileDocumentManager.getInstance().saveDocument(document)
        service.request()
        awaitCondition("Manual check must preserve pending autosave") {
            !FileDocumentManager.getInstance().isDocumentUnsaved(descriptorDoc) && service.snapshots.current?.report?.valid == true
        }
        Files.delete(root.resolve("vendor"))
        service.request()
        awaitCondition("Missing Core must become inactive") { service.status.startsWith("Not installed") }
        assertNull(service.snapshots.current)
    }
}
