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
            while (!process.waitFor(50, TimeUnit.MILLISECONDS)) {
                if (cancelled() || Thread.currentThread().isInterrupted) throw CancellationException()
                check(System.nanoTime() < deadline) { "Architecture check timed out after ${timeoutSeconds}s" }
                if (stdout.isDone) stdout.get() // Propagate output-limit failures before timeout.
                if (stderr.isDone) stderr.get()
            }
            if (cancelled()) throw CancellationException()
            return Output(process.exitValue(), stdout.get(2, TimeUnit.SECONDS), stderr.get(2, TimeUnit.SECONDS))
        } finally {
            if (process.isAlive) {
                process.descendants().forEach { it.destroyForcibly() }
                process.destroyForcibly()
                process.waitFor(2, TimeUnit.SECONDS)
            }
            process.inputStream.close(); process.errorStream.close(); process.outputStream.close()
            pool.shutdownNow()
        }
    }
}
