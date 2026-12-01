package dev.websign.sillbeam

import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.testFramework.fixtures.impl.TempDirTestFixtureImpl
import java.nio.file.Files
import java.nio.file.Path

/** Runs the production IDE service against both locked Core installations, without response proxies. */
class CoreCompatibilityPlatformTest : BasePlatformTestCase() {
    companion object { private val DESCRIPTOR = object : com.intellij.testFramework.LightProjectDescriptor() {} }
    override fun getProjectDescriptor() = DESCRIPTOR
    override fun createTempDirTestFixture() = TempDirTestFixtureImpl()

    fun testCore030() = exercise("sillbeam.integration.root", false)
    fun testPinnedCore04() = exercise("sillbeam.integration.live", true)

    private fun exercise(property: String, live: Boolean) {
        val fixture = Path.of(System.getProperty(property))
        check(Files.isRegularFile(fixture.resolve("vendor/autoload.php"))) { "Install both CI fixtures first: $fixture" }
        val root = Path.of(project.basePath!!).resolve(if (live) "compat-live" else "compat-legacy")
        Files.createDirectories(root)
        for (dir in listOf("src", "config", "bin")) {
            Files.walk(fixture.resolve(dir)).use { paths -> paths.filter(Files::isRegularFile).forEach { source ->
                val target = root.resolve(fixture.relativize(source))
                Files.createDirectories(target.parent); Files.copy(source, target)
            } }
        }
        for (name in listOf("composer.json", "composer.lock")) Files.copy(fixture.resolve(name), root.resolve(name))
        val console = root.resolve("bin/console")
        Files.writeString(console, Files.readString(console).replace("require dirname(__DIR__).'/vendor/autoload.php';",
            "\$loader = require dirname(__DIR__).'/vendor/autoload.php'; \$loader->setPsr4('App\\\\', dirname(__DIR__).'/src');"))
        Files.createSymbolicLink(root.resolve("vendor"), fixture.resolve("vendor"))
        LocalFileSystem.getInstance().refreshAndFindFileByNioFile(root)!!.refresh(false, true)
        val settings = project.getService(SillbeamSettings::class.java)
        val previous = SillbeamSettings().also { it.loadState(settings) }
        val service = project.getService(AnalysisService::class.java)
        fun await(label: String, predicate: () -> Boolean) {
            PlatformTestUtil.waitWithEventsDispatching(
                { "$label: ${service.status}" }, { predicate() }, 40, {})
        }
        try {
            settings.automatic = false; settings.phpExecutable = TestProcesses.php().toString(); settings.language = "en"
            settings.applicationRoot = root.fileName.toString()
            service.reloadApplications(detectionOnly = true)
            await("Real Core application discovered") { service.activeApplication?.root == root.toRealPath() }
            service.request()
            await("Real Core valid application") { service.snapshots.current?.report?.valid == true }
            val consumer = root.resolve("src/Module/A/Consumer.php")
            Files.writeString(consumer, "<?php\nnamespace App\\Module\\A;\nfinal class Consumer {\n public function make(): \\App\\Module\\B\\Target { return new \\App\\Module\\B\\Target(); }\n}\n")
            service.request()
            await("Real Core dependency finding") { service.snapshots.current?.report?.findings?.any { it.rule == "code.undeclared_dependency" } == true }
            val snapshot = service.snapshots.current!!
            assertNotNull(Locations.navigation(root, snapshot.report.findings.first()))
            if (live) assertFalse("Live diagnoses must come from real Core API", snapshot.report.diagnoses.isEmpty())
            service.requestOriginalDiagnostics()
            await("Core diagnoses") { service.originalDiagnostics.view.phase == OriginalPhase.READY }
            assertFalse(service.originalDiagnostics.view.text.isBlank())
            assertSame(snapshot, service.snapshots.current)
        } finally {
            service.cancel(); settings.loadState(previous)
            Files.walk(root).use { paths -> paths.sorted(Comparator.reverseOrder()).forEach(Files::deleteIfExists) }
            service.reloadApplications(detectionOnly = true)
        }
    }
}
