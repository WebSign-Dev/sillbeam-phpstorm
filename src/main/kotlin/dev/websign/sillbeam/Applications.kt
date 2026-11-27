package dev.websign.sillbeam

import com.google.gson.JsonParser
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.util.concurrent.CancellationException

/** Canonical application identity, captured by processes and snapshots. */
data class CoreApplication(val root: Path, val version: String, val vendor: Path, val vendorPath: Path = vendor)
data class ApplicationDiscovery(val applications: List<CoreApplication>, val issues: List<String>, val metadataDirectories: Set<Path> = emptySet())

internal fun checkCancelled(cancelled: () -> Boolean) {
    if (cancelled() || Thread.currentThread().isInterrupted) throw CancellationException()
}

internal object Applications {
    private val excluded = setOf(".git", "node_modules", "vendor", "var", "dist", "build", ".idea", ".vscode", ".test-workspace")
    fun configuredVendor(root: Path): Path = root.resolve(
        JsonParser.parseString(Files.readString(root.resolve("composer.json"))).asJsonObject
            .getAsJsonObject("config")?.get("vendor-dir")?.asString ?: "vendor"
    ).toAbsolutePath().normalize()

    fun detect(root: Path): CoreApplication? = try {
        val canonical = root.toRealPath()
        require(Files.isRegularFile(canonical.resolve("composer.json")))
        val core = CoreDetector.detect(canonical)
        val console = canonical.resolve("bin/console").toRealPath()
        if (!core.supported || !console.startsWith(canonical) || !Files.isRegularFile(console)) null
        else CoreApplication(canonical, checkNotNull(core.version), configuredVendor(canonical).toRealPath(), configuredVendor(canonical))
    } catch (_: Exception) { null }

    fun discover(roots: List<Path>, cancelled: () -> Boolean): ApplicationDiscovery {
        val queue = ArrayDeque<Pair<Path, Int>>()
        roots.forEach { queue.add(it to 0) }
        val seen = mutableSetOf<Path>()
        val found = linkedMapOf<Path, CoreApplication>()
        val issues = mutableListOf<String>()
        val vendorDirectories = mutableSetOf<Path>()
        val metadataDirectories = mutableSetOf<Path>()
        var limited = false
        while (queue.isNotEmpty() && seen.size < 5000) {
            checkCancelled(cancelled)
            val (candidate, depth) = queue.removeFirst()
            val root = try { candidate.toRealPath() } catch (_: Exception) { continue }
            if (vendorDirectories.any { root.startsWith(it) } || !seen.add(root)) continue
            val entries = try { Files.list(root).use { it.sorted().toList() } } catch (_: Exception) { continue }
            var vendor: Path? = null
            if (Files.isRegularFile(root.resolve("composer.json"), NOFOLLOW_LINKS)) {
                val app = detect(root)
                if (app != null) found[app.root] = app else issues.add("$root: ${CoreDetector.detect(root).diagnosis}; check bin/console")
                vendor = try { configuredVendor(root) } catch (_: Exception) { null }
                vendor?.let {
                    vendorDirectories.add(it)
                    metadataDirectories.add(it.resolve("composer"))
                    try { metadataDirectories.add(it.toRealPath().resolve("composer")) } catch (_: Exception) { }
                }
            }
            entries.filter { Files.isDirectory(it, NOFOLLOW_LINKS) && it.fileName.toString() !in excluded && vendorDirectories.none { vendorRoot -> it.startsWith(vendorRoot) } }.forEach {
                if (depth < 8) queue.add(it to depth + 1) else limited = true
            }
        }
        checkCancelled(cancelled)
        if (queue.isNotEmpty() || limited) issues.add("Discovery limited to depth 8 and 5000 directories; configure an application root for deeper workspaces.")
        return ApplicationDiscovery(found.values.toList(), issues, metadataDirectories.toSet())
    }
}
