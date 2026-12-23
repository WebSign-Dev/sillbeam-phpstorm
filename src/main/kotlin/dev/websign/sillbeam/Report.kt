package dev.websign.sillbeam

import java.nio.file.Files
import java.nio.file.Path

/** Core findings retain order and identity, including identical entries. */
data class Finding(val rule: String, val severity: String, val message: String, val file: String?, val line: Int?, val suggestion: String?, val context: Map<String, String?> = emptyMap(), val index: Int? = null, val diagnosisId: String? = null) {
    val description: String get() = "[$rule] $message"
}
data class Report(
    val valid: Boolean, val complete: Boolean, val findings: List<Finding>,
    val moduleCount: Int? = null, val projectCount: Int? = null,
    val modules: List<CoreModule> = emptyList(), val projects: List<CoreProject> = emptyList(),
    val coreData: CoreLiveDocument? = null, val coreDocument: com.google.gson.JsonObject? = null,
) {
    val status: String get() = if (!complete) "unavailable" else if (valid) "valid" else "violations"
    val exportStatus: String? get() = coreData?.exportState?.status
    val hasCompleteEvidence: Boolean get() = complete && (coreData == null || exportStatus == "complete")
    val diagnoses: List<CoreDiagnosis> get() = coreData?.diagnostics?.diagnoses.orEmpty()
    fun findingsFor(diagnosis: CoreDiagnosis): List<Finding> = diagnosis.findingIndexes.map { findings[it.toInt()] }
}
internal fun validateArchitectureVerdict(valid: Boolean, complete: Boolean, findingsComplete: Boolean, severities: Collection<String>) {
    require(!valid || severities.isEmpty()) { "Valid architecture contains findings" }
    require(!complete || "fatal" !in severities) { "Complete architecture analysis contains a fatal finding" }
    require(!complete || valid || !findingsComplete || severities.isNotEmpty()) {
        "Architecture violations have no findings in the complete diagnostics"
    }
}

object ReportParser {
    fun parse(json: String, exit: Int): Report {
        val obj = CoreSchema.read(json, "architecture-report.schema.json", "Architecture", exit)
        val status = obj["status"].asString
        val valid = obj["valid"].asBoolean
        val complete = obj["complete"].asBoolean
        val expected = if (status == "valid") 0 else if (status == "violations") 1 else 2
        require(exit == expected && valid == (status == "valid") && complete == (status != "unavailable")) {
            "Architecture status, completeness and exit code disagree"
        }
        val findings = obj["findings"].asJsonArray.map { element ->
            val f = element.asJsonObject
            val context = f["context"].asJsonObject
            fun string(key: String) = context[key]?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString
            val line = context["line"]?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }
                ?.toString()?.toIntOrNull()?.takeIf { it > 0 }
            Finding(f["rule"].asString, f["severity"].asString, f["message"].asString, string("file"), line, string("suggestion"),
                context.entrySet().associate { (key, value) -> key to if (value.isJsonNull) null else value.asString })
        }
        validateArchitectureVerdict(valid, complete, true, findings.map { it.severity })
        val gson = com.google.gson.Gson()
        val modules = obj["modules"].asJsonArray.map { gson.fromJson(it, CoreModule::class.java) }
        val projects = obj["projects"].asJsonArray.map { gson.fromJson(it, CoreProject::class.java) }
        return Report(valid, complete, findings, modules.size, projects.size, modules, projects, coreDocument = obj)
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
data class Snapshot(
    val report: Report, val contents: Map<Path, String>, val durationMs: Long? = null, val phpExecutable: String? = null,
    val application: CoreApplication? = null, val sourceFingerprint: String? = null, val sourceDirectories: Set<Path> = emptySet(),
)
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
    @Synchronized fun publish(token: Long, report: Report, contents: Map<Path, String>, durationMs: Long? = null, phpExecutable: String? = null, application: CoreApplication? = null, sourceFingerprint: String? = null, sourceDirectories: Set<Path> = emptySet()): Boolean {
        if (token != generation) return false
        current = Snapshot(report, contents.toMap(), durationMs, phpExecutable, application, sourceFingerprint, sourceDirectories.toSet())
        return true
    }
}
