package dev.websign.sillbeam

import com.google.gson.JsonParser
import java.nio.file.Files
import java.nio.file.Path

data class CoreInstallation(val installed: Boolean, val supported: Boolean = false, val diagnosis: String, val version: String? = null)
object CoreDetector {
    fun application(root: Path): CoreApplication? = Applications.detect(root)
    fun discover(roots: List<Path>, cancelled: () -> Boolean = { false }): ApplicationDiscovery = Applications.discover(roots, cancelled)

    private fun supports(version: String?): Boolean {
        if (version in setOf("dev-v0.4.x", "dev-dev-v0.4.x")) return true
        val match = Regex("""(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)(?:-([0-9A-Za-z.-]+))?(?:\+[0-9A-Za-z.-]+)?""")
            .matchEntire(version ?: return false) ?: return false
        val (major, minor) = match.groupValues.drop(1).take(2).map { it.toBigInteger() }
        if (match.groupValues[4].isNotEmpty()) return false
        return major.signum() > 0 || minor > 3.toBigInteger() ||
            minor == 3.toBigInteger()
    }

    fun detect(root: Path): CoreInstallation = try {
        val composer = root.resolve("composer.json")
        val config = if (Files.isRegularFile(composer)) JsonParser.parseString(Files.readString(composer)).asJsonObject else null
        val vendor = root.resolve(config?.getAsJsonObject("config")?.get("vendor-dir")?.asString ?: "vendor")
        val metadata = vendor.resolve("composer/installed.json")
        if (!Files.isRegularFile(metadata)) CoreInstallation(false, diagnosis = "Core not installed") else {
            val data = JsonParser.parseString(Files.readString(metadata))
            val packages = if (data.isJsonArray) data.asJsonArray else data.asJsonObject["packages"].asJsonArray
            val pkg = packages.map { it.asJsonObject }.firstOrNull { it["name"]?.asString == "websign-dev/sillbeam-core" }
            if (pkg == null) CoreInstallation(false, diagnosis = "Core not installed") else {
                val path = pkg["install-path"]?.asString?.let { metadata.parent.resolve(it) }
                    ?: vendor.resolve("websign-dev/sillbeam-core")
                val actual = path.resolve("composer.json")
                if (!Files.isRegularFile(actual) || JsonParser.parseString(Files.readString(actual)).asJsonObject["name"]?.asString != "websign-dev/sillbeam-core")
                    CoreInstallation(false, diagnosis = "Core package installation missing")
                else {
                    val version = pkg["version"]?.asString?.removePrefix("v")
                    val supported = supports(version)
                    CoreInstallation(true, supported, if (supported) "Ready" else "Unsupported Core version: $version; expected 0.3.0 or higher or dev-v0.4.x", version)
                }
            }
        }
    } catch (e: Exception) { CoreInstallation(false, diagnosis = "Cannot read Composer installation: ${e.message}") }
}
