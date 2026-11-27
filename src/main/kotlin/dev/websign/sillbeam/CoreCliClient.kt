package dev.websign.sillbeam

import java.nio.file.Path

class CoreCliClient(private val php: String, private val root: Path, private val timeoutSeconds: Int, private val cancelled: () -> Boolean, private val trusted: () -> Boolean) {
    val phpExecutable: String get() = php
    fun run(args: List<String>): LocalProcess.Output {
        requireTrusted()
        return LocalProcess.run(
            listOf(php, "bin/console") + args + listOf("--no-ansi", "--no-interaction"), root, timeoutSeconds, cancelled)
    }

    private fun requireTrusted() {
        check(trusted()) { "Trust this project before running Core" }
        checkCancelled(cancelled)
    }

    fun verifyPhp() {
        requireTrusted()
        val result = LocalProcess.run(listOf(php, "-r", "echo PHP_VERSION_ID;"), root, 5, cancelled)
        check(result.exit == 0 && Regex("[0-9]+").matches(result.stdout) && (result.stdout.toLongOrNull() ?: 0) >= 80400) {
            "Sillbeam Core requires a local PHP 8.4+ interpreter"
        }
    }
}
