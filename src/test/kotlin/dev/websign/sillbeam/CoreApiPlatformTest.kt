package dev.websign.sillbeam

import com.google.gson.JsonPrimitive
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.testFramework.fixtures.TempDirTestFixture
import com.intellij.testFramework.fixtures.impl.TempDirTestFixtureImpl
import java.nio.file.Files
import java.nio.file.Path

/** Real process routing and snapshot ownership; responses are the same official fixture as VS Code. */
class CoreApiPlatformTest : BasePlatformTestCase() {
    companion object { private val DESCRIPTOR = object : com.intellij.testFramework.LightProjectDescriptor() {} }
    override fun getProjectDescriptor() = DESCRIPTOR
    override fun createTempDirTestFixture(): TempDirTestFixture = TempDirTestFixtureImpl()
    private var previousSettings: SillbeamSettings? = null
    override fun setUp() {
        super.setUp()
        previousSettings = SillbeamSettings().also { it.loadState(project.getService(SillbeamSettings::class.java)) }
    }
    override fun tearDown() {
        try {
            val service = project.getService(AnalysisService::class.java)
            service.cancel()
            val root = Path.of(project.basePath!!).resolve("live-api")
            if (Files.exists(root)) Files.walk(root).use { paths -> paths.sorted(Comparator.reverseOrder()).forEach(Files::deleteIfExists) }
            previousSettings?.let { project.getService(SillbeamSettings::class.java).loadState(it) }
            service.reloadApplications(detectionOnly = true)
        } finally { super.tearDown() }
    }

    private fun await(label: String, service: AnalysisService, condition: () -> Boolean) {
        PlatformTestUtil.waitWithEventsDispatching({ "$label: ${service.status}" }, { condition() }, 30, {})
    }

    fun testLiveDiagnosesNeverStartAdditionalCliAndInvalidApiNeverFallsBack() {
        val root = Path.of(project.basePath!!).resolve("live-api")
        fun write(name: String, text: String) {
            val file = root.resolve(name); Files.createDirectories(file.parent); Files.writeString(file, text)
        }
        write("composer.json", "{}")
        write("vendor/composer/installed.json", """[{"name":"websign-dev/sillbeam-core","version":"dev-v0.4.x"}]""")
        write("vendor/websign-dev/sillbeam-core/composer.json", """{"name":"websign-dev/sillbeam-core"}""")
        write("bin/console", "<?php")
        write("var/capabilities.json", javaClass.getResource("/core-data/capabilities.json")!!.readText())
        write("var/live.json", javaClass.getResource("/core-data/live.de.json")!!.readText())
        val proxy = root.resolve("php-proxy")
        write("php-proxy", """#!/usr/bin/env python3
import sys, pathlib, json, os
root = pathlib.Path(${JsonPrimitive(root.toString())})
if sys.argv[1:] == ['-r', 'echo PHP_VERSION_ID;']:
    print('80400', end=''); sys.exit(0)
with (root / 'var/calls.log').open('a') as log: log.write(json.dumps(sys.argv[1:]) + '\n')
assert '--no-ansi' in sys.argv and '--no-interaction' in sys.argv
assert os.environ['NO_COLOR'] == '1'
if 'sillbeam:api:capabilities' in sys.argv:
    print((root / 'var/capabilities.json').read_text()); sys.exit(0)
if 'sillbeam:api' in sys.argv:
    assert '--locale=de' in sys.argv
    print((root / 'var/live.json').read_text()); sys.exit(1)
sys.exit(99)
""")
        val settings = project.getService(SillbeamSettings::class.java)
        settings.applicationRoot = "live-api"
        settings.automatic = false; settings.phpExecutable = TestProcesses.executable(proxy).toString(); settings.language = "de"
        val service = project.getService(AnalysisService::class.java)
        val applicationRoot = root.toRealPath()
        service.reloadApplications(detectionOnly = true)
        await("Live application discovered", service) { service.activeApplication?.root == applicationRoot }
        service.request()
        await("Live snapshot", service) { service.snapshots.current != null }
        val owner = service.snapshots.current!!
        assertEquals("D1", owner.report.findings.single().diagnosisId)
        repeat(5) { service.requestOriginalDiagnostics() }
        await("Snapshot diagnoses", service) { service.originalDiagnostics.view.phase == OriginalPhase.READY }
        assertTrue(service.originalDiagnostics.view.text.contains("Nicht deklarierte Modulabhängigkeit"))
        assertTrue(service.originalDiagnostics.view.text.contains("Prüfe die benötigte Abhängigkeitsrichtung."))
        assertSame(owner, service.snapshots.current)
        assertEquals(2, Files.readAllLines(root.resolve("var/calls.log")).size)
        service.cancelOriginalDiagnostics()
        assertSame(owner, service.snapshots.current)
        write("var/capabilities.json", "{}")
        service.request()
        await("Malformed capabilities stop analysis", service) { service.status.startsWith("Execution error") }
        assertNull(service.snapshots.current)
        assertEquals(OriginalPhase.NOT_LOADED, service.originalDiagnostics.view.phase)
        assertEquals(3, Files.readAllLines(root.resolve("var/calls.log")).size)
        assertFalse(Files.readString(root.resolve("var/calls.log")).contains("sillbeam:architecture"))
    }
}
