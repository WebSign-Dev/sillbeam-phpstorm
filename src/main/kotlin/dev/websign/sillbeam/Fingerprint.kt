package dev.websign.sillbeam

import com.google.gson.GsonBuilder
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.security.MessageDigest

/** Saved byte evidence is separate from normalized PHP editor text. No directory/file symlinks. */
data class SourceEvidence(val fingerprint: String, val contents: Map<Path, String>, val directories: Set<Path>)
object Fingerprint {
    private val json = GsonBuilder().disableHtmlEscaping().create()
    private fun hash() = MessageDigest.getInstance("SHA-256")
    private fun ByteArray.hex() = java.util.HexFormat.of().formatHex(this)
    fun capture(app: CoreApplication, cancelled: () -> Boolean = { false }): SourceEvidence = capture(app, true, cancelled)

    /** Revalidation needs the same saved-byte evidence without retaining another editor snapshot. */
    fun capture(app: CoreApplication, retainEditorContents: Boolean, cancelled: () -> Boolean = { false }): SourceEvidence {
        val digest = hash()
        val contents = mutableMapOf<Path, String>()
        val sourceDirectories = mutableSetOf<Path>()
        val queue = ArrayDeque<Path>().apply { add(app.root) }
        var directories = 0
        var files = 0
        while (queue.isNotEmpty()) {
            checkCancelled(cancelled)
            check(++directories <= 10000) { "Source snapshot directory limit exceeded" }
            val dir = queue.removeFirst()
            val entries = Files.list(dir).use { it.sorted().toList() }
            for (file in entries) {
                checkCancelled(cancelled)
                if (file.startsWith(app.vendor) || file.startsWith(app.vendorPath) || Files.isSymbolicLink(file)) continue
                if (Files.isDirectory(file, NOFOLLOW_LINKS)) {
                    if (file.fileName.toString() !in SourceFiles.excludedDirectories) queue.add(file)
                } else if (Files.isRegularFile(file, NOFOLLOW_LINKS) && SourceFiles.isRelevant(app, file)) {
                    check(++files <= 100000) { "Source snapshot file limit exceeded" }
                    sourceDirectories.add(dir)
                    val content = hash()
                    val editor = if (retainEditorContents && file.toString().endsWith(".php", true) && !file.fileName.toString().startsWith(".env")) ByteArrayOutputStream() else null
                    Files.newInputStream(file).use { stream ->
                        val buffer = ByteArray(8192)
                        while (true) {
                            checkCancelled(cancelled)
                            val count = stream.read(buffer)
                            if (count < 0) break
                            content.update(buffer, 0, count)
                            editor?.write(buffer, 0, count)
                        }
                    }
                    if (editor != null) contents[file] = editor.toString(Charsets.UTF_8).replace("\r\n", "\n")
                    digest.update(json.toJson(listOf(app.root.relativize(file).toString(), content.digest().hex())).toByteArray(Charsets.UTF_8))
                }
            }
        }
        return SourceEvidence(digest.digest().hex(), contents.toMap(), sourceDirectories.toSet())
    }
}
