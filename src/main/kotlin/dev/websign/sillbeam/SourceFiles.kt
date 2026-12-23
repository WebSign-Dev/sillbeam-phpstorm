package dev.websign.sillbeam

import java.nio.file.Path

/** Shared saved-source / watcher policy. Environment values are never interpreted. */
object SourceFiles {
    val excludedDirectories = setOf(".git", "node_modules", "vendor", "var", "dist", "build", ".idea")
    private val environmentFile = Regex("\\.env(?:\\.[\\w.-]+)?")

    fun isRelevant(app: CoreApplication, candidate: Path): Boolean {
        val file = candidate.toAbsolutePath().normalize()
        if (!file.startsWith(app.root) || (file.startsWith(app.vendor) || file.startsWith(app.vendorPath))) return false
        val relative = app.root.relativize(file)
        if (relative.toString().replace('\\', '/') == ".vscode/settings.json" || relative.any { it.toString() in excludedDirectories }) return false
        val name = file.fileName?.toString() ?: return false
        return Regex("\\.(php|ya?ml|xml|json|lock)$", RegexOption.IGNORE_CASE).containsMatchIn(name) ||
            name == "console" || isEnvironmentFile(app, file)
    }
    fun changed(app: CoreApplication, file: Path, deleted: Boolean, sourceDirectories: Set<Path>): Boolean =
        isRelevant(app, file) || deleted && file.startsWith(app.root) && sourceDirectories.any { it.startsWith(file) }

    fun isPhpSource(app: CoreApplication, file: Path): Boolean =
        file.fileName?.toString()?.endsWith(".php", ignoreCase = true) == true &&
            !isEnvironmentFile(app, file) && isRelevant(app, file)

    private fun isEnvironmentFile(app: CoreApplication, file: Path): Boolean =
        file.parent == app.root && environmentFile.matches(file.fileName.toString())
}
