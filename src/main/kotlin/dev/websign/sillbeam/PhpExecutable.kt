package dev.websign.sillbeam

import java.io.IOException
import java.nio.file.Files
import java.nio.file.InvalidPathException
import java.nio.file.Path

internal object PhpExecutable {
    fun resolve(value: String): Path? {
        val path = try { Path.of(value) } catch (_: InvalidPathException) { return null }
        if (!isLocalAbsolute(path)) return null
        val target = try { path.toRealPath() } catch (_: IOException) { return null }
        return target.takeIf { isLocalAbsolute(it) && Files.isRegularFile(it) && Files.isExecutable(it) }
    }

    // Windows UNC paths can address network shares, including through a symlink.
    private fun isLocalAbsolute(path: Path): Boolean =
        path.isAbsolute && path.root?.toString()?.startsWith("\\\\") == false
}
