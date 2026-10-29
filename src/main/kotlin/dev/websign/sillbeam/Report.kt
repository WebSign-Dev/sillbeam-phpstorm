package dev.websign.sillbeam

import com.google.gson.JsonParser
import java.nio.file.Files
import java.nio.file.Path

/** Core v0.2.0 schema 1. Rules are opaque identifiers, never reimplemented here. */
data class Finding(val rule: String, val severity: String, val message: String, val file: String?, val line: Int?, val suggestion: String?, val context: Map<String, String?> = emptyMap()) {
    val description: String get() = "[$rule] $message"
}
data class Report(val valid: Boolean, val complete: Boolean, val findings: List<Finding>, val moduleCount: Int? = null, val projectCount: Int? = null)
object ReportParser {
    fun parse(json: String, exit: Int): Report {
        try {
            require(exit in 0..2) { "CLI execution failed (exit $exit)" }
            val obj = JsonParser.parseString(json).asJsonObject
            require(obj["schema_version"]?.toString() == "1") { "Unsupported or missing JSON schema version" }
            val status = obj["status"].asString
            val valid = obj["valid"].also { require(it.isJsonPrimitive && it.asJsonPrimitive.isBoolean) }.asBoolean
            val complete = obj["complete"].also { require(it.isJsonPrimitive && it.asJsonPrimitive.isBoolean) }.asBoolean
            require(obj["modules"].isJsonArray && obj["projects"].isJsonArray)
            require(when (exit) {
                0 -> status == "valid" && valid && complete
                1 -> status == "violations" && !valid && complete
                else -> status == "unavailable" && !valid && !complete
            }) { "Inconsistent Core status / exit code" }
            val findings = obj["findings"].asJsonArray.map { element ->
                val f = element.asJsonObject
                val context = f["context"].asJsonObject
                fun string(key: String) = context[key]?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString
                val line = context["line"]?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }
                    ?.toString()?.toIntOrNull()?.takeIf { it > 0 }
                val severity = f["severity"].asString
                require(severity in setOf("error", "fatal"))
                Finding(f["rule"].asString, severity, f["message"].asString, string("file"), line, string("suggestion"), context.entrySet().associate { (key, value) -> key to if (value.isJsonNull) null else value.asString })
            }.distinct()
            require(!valid || findings.isEmpty())
            return Report(valid, complete, findings, obj["modules"].asJsonArray.size(), obj["projects"].asJsonArray.size())
        } catch (e: Exception) {
            throw IllegalArgumentException(e.message ?: "Invalid Core JSON", e)
        }
    }
}
object Locations {
    fun resolve(root: Path, raw: String?): Path? = try {
        if (raw.isNullOrBlank()) null else {
            val file = root.resolve(raw).normalize().toRealPath()
            file.takeIf { it.startsWith(root.toRealPath()) && Files.isRegularFile(it) }
        }
    } catch (_: Exception) { null }
    /** Resolve on a background thread; a missing/invalid line is not a guessed navigation target. */
    fun navigation(root: Path, finding: Finding): Pair<Path, Int>? = try {
        val line = finding.line
        val path = resolve(root, finding.file)
        if (line == null || path == null || lineRange(Files.readString(path), line) == null) null else path to (line - 1)
    } catch (_: Exception) { null }
    fun lineRange(text: String, line: Int): Pair<Int, Int>? {
        if (line < 1) return null
        var start = 0
        repeat(line - 1) {
            val end = text.indexOf('\n', start)
            if (end < 0) return null
            start = end + 1
        }
        val end = text.indexOf('\n', start).let { if (it < 0) text.length else it }
        return start to end
    }
}
data class Snapshot(val report: Report, val contents: Map<Path, String>, val durationMs: Long? = null, val phpExecutable: String? = null)
class SnapshotStore {
    private var generation = 0L
    @Volatile var current: Snapshot? = null; private set
    @Synchronized fun invalidate(): Long { current = null; return ++generation }
    @Synchronized fun invalidateIfCurrent(owner: Snapshot): Boolean {
        if (current !== owner) return false
        current = null
        ++generation
        return true
    }
    @Synchronized fun isCurrent(token: Long) = token == generation
    @Synchronized fun publish(token: Long, report: Report, contents: Map<Path, String>, durationMs: Long? = null, phpExecutable: String? = null): Boolean {
        if (token != generation) return false
        current = Snapshot(report, contents.toMap(), durationMs, phpExecutable)
        return true
    }
}
