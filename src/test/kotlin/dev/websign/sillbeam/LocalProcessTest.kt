package dev.websign.sillbeam
import org.junit.Assert.*
import org.junit.Test
import java.nio.file.Files
import java.util.concurrent.CancellationException
class LocalProcessTest {
    @Test fun executionFailureIsExplicit() {
        assertThrows(java.io.IOException::class.java) { LocalProcess.run(listOf("/nonexistent/sillbeam-php"), Files.createTempDirectory("sillbeam"), 1) }
    }
    @Test fun capturesExitOneAsAnOrdinaryResult() {
        val output = LocalProcess.run(listOf("php", "-r", "fwrite(STDERR, 'diagnostic'); echo 'report'; exit(1);"), Files.createTempDirectory("sillbeam"), 5)
        assertEquals(1, output.exit); assertEquals("report", output.stdout); assertEquals("diagnostic", output.stderr)
    }
    @Test fun timeoutTerminatesRunningProcess() {
        val start = System.nanoTime()
        assertThrows(IllegalStateException::class.java) { LocalProcess.run(listOf("php", "-r", "sleep(10);"), Files.createTempDirectory("sillbeam"), 1) }
        assertTrue((System.nanoTime() - start) / 1_000_000 < 4000)
    }
    @Test fun cancellationTerminatesRunningProcess() {
        assertThrows(CancellationException::class.java) { LocalProcess.run(listOf("php", "-r", "sleep(10);"), Files.createTempDirectory("sillbeam"), 10) { true } }
    }
    @Test fun realSymfonyCoreRoundTrip() {
        val root = java.nio.file.Path.of(System.getProperty("sillbeam.integration.root"))
        assertTrue("Run composer install in integration/app first", Files.isRegularFile(root.resolve("vendor/autoload.php")))
        val output = LocalProcess.run(listOf("php", "bin/console", "sillbeam:architecture", "--format=json"), root, 30)
        assertTrue(ReportParser.parse(output.stdout, output.exit).valid)
        assertTrue(CoreDetector.detect(root).supported)
    }
}
