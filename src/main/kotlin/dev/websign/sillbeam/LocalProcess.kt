package dev.websign.sillbeam

import java.io.ByteArrayOutputStream
import java.nio.file.Path
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.CancellationException

object LocalProcess {
    data class Output(val exit: Int, val stdout: String, val stderr: String)
    fun run(arguments: List<String>, root: Path, timeoutSeconds: Int, cancelled: () -> Boolean = { false }): Output {
        if (cancelled() || Thread.currentThread().isInterrupted) throw CancellationException()
        val process = ProcessBuilder(arguments).directory(root.toFile()).apply { environment()["NO_COLOR"] = "1" }.start()
        val descendants = linkedMapOf<Long, ProcessHandle>()
        fun observeDescendants() { process.descendants().use { handles -> handles.forEach { descendants[it.pid()] = it } } }
        observeDescendants()
        val pool = Executors.newFixedThreadPool(2)
        val bytes = AtomicLong()
        fun read(stream: java.io.InputStream): String = stream.use { input ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                require(bytes.addAndGet(count.toLong()) <= 16 * 1024 * 1024) { "Core output exceeds 16 MiB" }
                out.write(buffer, 0, count)
            }
            out.toString(Charsets.UTF_8)
        }
        val stdout = pool.submit<String> { read(process.inputStream) }
        val stderr = pool.submit<String> { read(process.errorStream) }
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(timeoutSeconds.toLong())
        try {
            while (true) {
                observeDescendants()
                checkCancelled(cancelled)
                check(System.nanoTime() < deadline) { "Architecture check timed out after ${timeoutSeconds}s" }
                if (stdout.isDone) stdout.get() // Propagate output-limit failures before timeout.
                if (stderr.isDone) stderr.get()
                if (!process.isAlive && stdout.isDone && stderr.isDone)
                    return Output(process.exitValue(), stdout.get(), stderr.get())
                // A child can keep stdout/stderr open after the CLI parent exits. Keep polling
                // cancellation and retain observed handles instead of blocking in Future.get.
                if (process.isAlive) process.waitFor(25, TimeUnit.MILLISECONDS) else Thread.sleep(25)
            }
        } finally {
            observeDescendants()
            descendants.values.toList().asReversed().forEach { if (it.isAlive) it.destroyForcibly() }
            if (process.isAlive) {
                process.destroyForcibly()
                process.waitFor(2, TimeUnit.SECONDS)
            }
            process.inputStream.close(); process.errorStream.close(); process.outputStream.close()
            pool.shutdownNow()
        }
    }
}
