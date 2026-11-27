package dev.websign.sillbeam

import java.nio.file.Path

/** Shared saved-source / watcher policy. Environment values are never interpreted. */
object SourceFiles {
    val excludedDirectories = setOf(".git", "node_modules", "vendor", "var", "dist", "build", ".idea")
    fun isRelevant(app: CoreApplication, candidate: Path): Boolean {
        val file = candidate.toAbsolutePath().normalize()
        if (!file.startsWith(app.root) || (file.startsWith(app.vendor) || file.startsWith(app.vendorPath))) return false
        val relative = app.root.relativize(file)
        if (relative.toString().replace('\\', '/') == ".vscode/settings.json" || relative.any { it.toString() in excludedDirectories }) return false
        val name = file.fileName?.toString() ?: return false
        return Regex("\\.(php|ya?ml|xml|json|lock)$", RegexOption.IGNORE_CASE).containsMatchIn(name) ||
            name == "console" || file.parent == app.root && Regex("\\.env(?:\\.[\\w.-]+)?").matches(name)
    }
    fun changed(app: CoreApplication, file: Path, deleted: Boolean, sourceDirectories: Set<Path>): Boolean =
        isRelevant(app, file) || deleted && file.startsWith(app.root) && sourceDirectories.any { it.startsWith(file) }
}
