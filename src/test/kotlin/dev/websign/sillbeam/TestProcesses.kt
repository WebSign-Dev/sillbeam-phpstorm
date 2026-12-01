package dev.websign.sillbeam

import java.nio.file.Files
import java.nio.file.Path

/** Native entry point for test-only Python proxies; ProcessBuilder cannot execute shebangs on Windows. */
object TestProcesses {
    private val windows = System.getProperty("os.name").startsWith("Windows")
    fun php(): Path = System.getenv("PATH").split(java.io.File.pathSeparator)
        .map { Path.of(it).resolve(if (windows) "php.exe" else "php") }.first(Files::isExecutable)

    fun executable(script: Path): Path {
        if (!windows) {
            check(script.toFile().setExecutable(true)) { "Cannot make test proxy executable: $script" }
            return script
        }
        val launcher = Path.of(System.getProperty("sillbeam.test.launcher")
            ?: error("Windows requires scripts/ci/windows-launcher.ps1 before tests"))
        val executable = script.resolveSibling(script.fileName.toString() + ".exe")
        if (!Files.exists(executable)) Files.copy(launcher, executable)
        return executable
    }
}
