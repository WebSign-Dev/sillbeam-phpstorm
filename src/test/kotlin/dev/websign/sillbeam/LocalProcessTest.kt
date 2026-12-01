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
    @Test fun preCancelledRequestDoesNotStartAProcess() {
        assertThrows(CancellationException::class.java) { LocalProcess.run(listOf("/nonexistent/should-not-start"), Files.createTempDirectory("sillbeam"), 1) { true } }
    }
    @Test fun processIsColorlessAndSharesOneUtf8OutputBudget() {
        val root = Files.createTempDirectory("sillbeam-output")
        assertEquals("1", LocalProcess.run(listOf("php", "-r", "echo getenv('NO_COLOR');"), root, 5).stdout)
        assertThrows(Exception::class.java) {
            LocalProcess.run(listOf("php", "-r", "echo str_repeat('a', 9 * 1024 * 1024); fwrite(STDERR, str_repeat('b', 9 * 1024 * 1024));"), root, 10)
        }
    }
    @Test fun cancellationAfterParentExitTerminatesObservedChild() {
        val root = Files.createTempDirectory("sillbeam-child")
        val pidFile = root.resolve("child.pid")
        val start = System.nanoTime()
        try {
            assertThrows(CancellationException::class.java) {
                LocalProcess.run(listOf(if (System.getProperty("os.name").startsWith("Windows")) "python" else "python3", "-c",
                    "import subprocess,sys,time,pathlib; child=subprocess.Popen([sys.executable,'-c','import time; time.sleep(20)']); pathlib.Path('child.pid').write_text(str(child.pid)); time.sleep(0.3)"), root, 10) {
                    Files.exists(pidFile) && System.nanoTime() - start > 600_000_000L
                }
            }
            val pid = Files.readString(pidFile).trim().toLong()
            val deadline = System.nanoTime() + 2_000_000_000L
            while (ProcessHandle.of(pid).map { it.isAlive }.orElse(false) && System.nanoTime() < deadline) Thread.sleep(10)
            assertFalse("Child must terminate even after its parent has exited", ProcessHandle.of(pid).map { it.isAlive }.orElse(false))
        } finally {
            if (Files.exists(pidFile)) ProcessHandle.of(Files.readString(pidFile).trim().toLong()).ifPresent { it.destroyForcibly() }
        }
    }
}
