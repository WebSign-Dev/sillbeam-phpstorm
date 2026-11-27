package dev.websign.sillbeam

import com.intellij.testFramework.fixtures.BasePlatformTestCase

class StaleStatePlatformTest : BasePlatformTestCase() {
    companion object { private val DESCRIPTOR = object : com.intellij.testFramework.LightProjectDescriptor() {} }
    override fun getProjectDescriptor() = DESCRIPTOR
    override fun createTempDirTestFixture(): com.intellij.testFramework.fixtures.TempDirTestFixture =
        com.intellij.testFramework.fixtures.impl.TempDirTestFixtureImpl()
    fun testEditingWithAutomaticChecksOffClearsSuccessAndPublishesStaleState() {
        val psi = myFixture.addFileToProject("stale/app/src/Changed.php", "<?php\n")
        val document = com.intellij.openapi.fileEditor.FileDocumentManager.getInstance().getDocument(psi.virtualFile)!!
        val service = project.getService(AnalysisService::class.java)
        val root = java.nio.file.Path.of(psi.virtualFile.path).parent.parent
        project.getService(SillbeamSettings::class.java).apply { automatic = false; applicationRoot = root.toString() }
        service.start()
        val detectionDeadline = System.nanoTime() + 10_000_000_000L
        while (!service.status.startsWith("Not installed") && System.nanoTime() < detectionDeadline) { com.intellij.util.ui.UIUtil.dispatchAllInvocationEvents(); Thread.sleep(10) }
        service.edited(document)
        assertTrue("Editing before Core is available must preserve the installation diagnosis", service.status.startsWith("Not installed"))
        fun write(name: String, text: String) {
            val path = root.resolve(name); java.nio.file.Files.createDirectories(path.parent); java.nio.file.Files.writeString(path, text)
        }
        write("composer.json", "{}")
        write("bin/console", "<?php")
        write("vendor/composer/installed.json", """[{"name":"websign-dev/sillbeam-core","version":"v0.3.0"}]""")
        write("vendor/websign-dev/sillbeam-core/composer.json", """{"name":"websign-dev/sillbeam-core"}""")
        project.getService(SillbeamSettings::class.java).applicationRoot = root.toString()
        service.start()
        val deadline = System.nanoTime() + 10_000_000_000L
        while (service.activeApplication == null && System.nanoTime() < deadline) { com.intellij.util.ui.UIUtil.dispatchAllInvocationEvents(); Thread.sleep(10) }
        assertNotNull(service.activeApplication)
        service.snapshots.publish(service.snapshots.invalidate(), Report(true, true, emptyList()), emptyMap(), application = service.activeApplication)
        service.edited(document)
        assertNull(service.snapshots.current)
        assertTrue("An invalidated successful result must have an explicit stale state: ${service.status}", service.status.startsWith("Stale"))
    }
}
