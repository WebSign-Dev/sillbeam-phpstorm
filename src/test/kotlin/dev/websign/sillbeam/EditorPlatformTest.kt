package dev.websign.sillbeam

import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.openapi.application.WriteAction
import java.nio.file.Path

/** Exercises the registered annotator through PhpStorm's real highlighting daemon. */
class EditorPlatformTest : BasePlatformTestCase() {
    companion object { private val DESCRIPTOR = object : com.intellij.testFramework.LightProjectDescriptor() {} }
    override fun getProjectDescriptor() = DESCRIPTOR
    override fun createTempDirTestFixture(): com.intellij.testFramework.fixtures.TempDirTestFixture =
        com.intellij.testFramework.fixtures.impl.TempDirTestFixtureImpl()
    fun testRealCoreFindingAppearsAndDisappearsInPhpHighlighting() {
        val text = "<?php\nnamespace App\\Module\\A;\nfinal class Consumer {\n    public function make(): \\App\\Module\\B\\Target { return new \\App\\Module\\B\\Target(); }\n}\n"
        val psi = myFixture.addFileToProject("src/Module/A/Consumer.php", text)
        myFixture.configureFromExistingVirtualFile(psi.virtualFile)
        val service = project.getService(AnalysisService::class.java)
        val root = Path.of(System.getProperty("sillbeam.integration.root"))
        val real = javaClass.getResource("/reports/violations.json")!!.readText()
        val report = ReportParser.parse(real.replace("__PROJECT__/src/Module/A/Consumer.php", psi.virtualFile.path).replace("__PROJECT__", root.toString().replace('\\', '/')), 1)
        val token = service.snapshots.invalidate()
        service.snapshots.publish(token, report, mapOf(Path.of(psi.virtualFile.path) to text), application = CoreApplication(Path.of(psi.virtualFile.path).parent.parent.parent.parent, "0.3.0", Path.of("/unused/vendor")))
        val annotator = SillbeamAnnotator()
        assertNotNull("Existing IDE errors must not hide saved Core evidence", annotator.collectInformation(psi, myFixture.editor, true))
        val input = annotator.collectInformation(psi)
        assertNotNull("Editor snapshot must match physical PHP contents; base=${project.basePath}", input)
        val mapped = SillbeamAnnotator().doAnnotate(input!!)
        assertEquals("Mapping: path=${input.path}, root=${input.root}, fs=${psi.virtualFile.fileSystem}, disk=${java.nio.file.Files.exists(input.path)}, findings=${report.findings}", 1, mapped.findings.size)
        val highlights = myFixture.doHighlighting().filter { it.description?.startsWith("Sillbeam:") == true }
        assertEquals(1, highlights.size)
        assertTrue(highlights.single().description!!.contains("does not declare a direct dependency"))
        assertFalse(highlights.single().description!!.contains(psi.virtualFile.path))
        assertTrue(highlights.single().toolTip!!.contains("code.undeclared_dependency"))
        assertTrue(highlights.single().toolTip!!.contains("Declare the target module as a direct dependency"))
        assertEquals(Locations.lineRange(text, 4)!!.first, highlights.single().startOffset)
        val corrected = ReportParser.parse(javaClass.getResource("/reports/corrected.json")!!.readText(), 0)
        service.snapshots.publish(service.snapshots.invalidate(), corrected, mapOf(Path.of(psi.virtualFile.path) to text))
        com.intellij.codeInsight.daemon.DaemonCodeAnalyzer.getInstance(project).restart(this)
        assertEmpty(myFixture.doHighlighting().filter { it.description?.startsWith("Sillbeam:") == true })
        com.intellij.openapi.command.WriteCommandAction.runWriteCommandAction(project) { myFixture.editor.document.insertString(0, " ") }
        com.intellij.psi.PsiDocumentManager.getInstance(project).commitAllDocuments()
        assertNull(SillbeamAnnotator().collectInformation(psi))
        assertNull(SillbeamAnnotator().collectInformation(psi, myFixture.editor, true))
    }
    fun testCoreSolutionNavigationIsBoundToTheCurrentSavedSnapshot() {
        val psi = myFixture.addFileToProject("src/Example.php", "<?php\n")
        myFixture.configureFromExistingVirtualFile(psi.virtualFile)
        val service = project.getService(AnalysisService::class.java)
        val report = CoreData.parseLive(LocalProcess.Output(1, javaClass.getResource("/core-data/live.de.json")!!.readText(), ""), "de")
        service.snapshots.publish(service.snapshots.invalidate(), report, mapOf(Path.of(psi.virtualFile.path) to psi.text))
        val owner = service.snapshots.current!!
        val action = ShowCoreSolution(owner, report.diagnoses.single().id)
        assertTrue(action.isAvailable(project, myFixture.editor, psi))
        assertFalse(action.startInWriteAction())
        assertEquals(report.findings.size, owner.report.findings.size)
        service.snapshots.invalidate()
        assertFalse(action.isAvailable(project, myFixture.editor, psi))
    }

}
