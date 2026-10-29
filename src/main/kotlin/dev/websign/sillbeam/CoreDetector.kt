package dev.websign.sillbeam

import com.google.gson.JsonParser
import java.nio.file.Files
import java.nio.file.Path

data class CoreInstallation(val installed: Boolean, val supported: Boolean = false, val diagnosis: String)
object CoreDetector {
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
                    CoreInstallation(true, version == "0.2.0", if (version == "0.2.0") "Ready" else "Unsupported Core version: $version; expected 0.2.0")
                }
            }
        }
    } catch (e: Exception) { CoreInstallation(false, diagnosis = "Cannot read Composer installation: ${e.message}") }
}
