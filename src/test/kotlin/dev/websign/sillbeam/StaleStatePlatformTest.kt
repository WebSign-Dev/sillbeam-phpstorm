package dev.websign.sillbeam

import com.intellij.testFramework.fixtures.BasePlatformTestCase

class StaleStatePlatformTest : BasePlatformTestCase() {
    companion object { private val DESCRIPTOR = object : com.intellij.testFramework.LightProjectDescriptor() {} }
    override fun getProjectDescriptor() = DESCRIPTOR
    override fun createTempDirTestFixture(): com.intellij.testFramework.fixtures.TempDirTestFixture =
        com.intellij.testFramework.fixtures.impl.TempDirTestFixtureImpl()
    fun testEditingWithAutomaticChecksOffClearsSuccessAndPublishesStaleState() {
        val psi = myFixture.addFileToProject("src/Changed.php", "<?php\n")
        val document = com.intellij.openapi.fileEditor.FileDocumentManager.getInstance().getDocument(psi.virtualFile)!!
        val service = project.getService(AnalysisService::class.java)
        project.getService(SillbeamSettings::class.java).automatic = false
        service.edited(document)
        assertTrue("Editing before Core is available must preserve the installation diagnosis", service.status.startsWith("Not installed"))
        service.snapshots.publish(service.snapshots.invalidate(), Report(true, true, emptyList()), emptyMap())
        service.edited(document)
        assertNull(service.snapshots.current)
        assertTrue("An invalidated successful result must have an explicit stale state: ${service.status}", service.status.startsWith("Stale"))
    }
}
