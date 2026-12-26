package dev.websign.sillbeam

import java.nio.file.Path

class CoreCliClient(private val php: String, private val root: Path, private val timeoutSeconds: Int, private val cancelled: () -> Boolean, private val trusted: () -> Boolean) {
    val phpExecutable: String get() = php
    fun run(args: List<String>): LocalProcess.Output {
        return LocalProcess.run(
            listOf(requireExecutable(), "bin/console") + args + listOf("--no-ansi", "--no-interaction"), root, timeoutSeconds, cancelled)
    }

    private fun requireExecutable(): String {
        check(trusted()) { "Trust this project before running Core" }
        checkCancelled(cancelled)
        val executable = checkNotNull(PhpExecutable.resolve(php)) { SillbeamBundle.message("settings.invalid") }
        checkCancelled(cancelled)
        return executable.toString()
    }

    fun verifyPhp() {
        val result = LocalProcess.run(listOf(requireExecutable(), "-r", "echo PHP_VERSION_ID;"), root, 5, cancelled)
        check(result.exit == 0 && Regex("[0-9]+").matches(result.stdout) && (result.stdout.toLongOrNull() ?: 0) >= 80400) {
            "Sillbeam Core requires a local PHP 8.4+ interpreter"
        }
    }
}
