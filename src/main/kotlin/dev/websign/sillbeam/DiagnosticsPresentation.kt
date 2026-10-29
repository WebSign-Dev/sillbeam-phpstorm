package dev.websign.sillbeam

import java.nio.file.Path

/** Presentation of schema fields only; this deliberately has no diagnosis grouping rules. */
object DiagnosticsPresentation {
    fun summary(status: String, snapshot: Snapshot?): String {
        if (snapshot == null) return status
        val report = snapshot.report
        val outcome = if (!report.complete) "Architecture analysis unavailable" else if (report.valid) "Architecture valid" else "Architecture violations found"
        val duration = snapshot.durationMs?.let { " · $it ms" } ?: ""
        val counts = listOfNotNull(report.moduleCount?.let { "$it modules" }, report.projectCount?.let { "$it projects" }).joinToString(" · ")
        return "$outcome\n${report.findings.size} findings · ${report.findings.count { it.severity == "fatal" }} fatal errors · " +
            (if (report.complete) "Analysis complete" else "Analysis incomplete — available evidence only") + (if (counts.isEmpty()) "" else " · $counts") + duration
    }
    fun location(root: Path, finding: Finding): String {
        val file = finding.file ?: return "General architecture finding"
        val label = try {
            val path = root.resolve(file).normalize()
            if (path.startsWith(root.normalize())) root.normalize().relativize(path).toString() else file
        } catch (_: Exception) { file }
        return label + (finding.line?.let { ":$it" } ?: "")
    }
    fun detail(finding: Finding): String = buildString {
        append("Original finding\n\n${finding.message}\n\nTechnical details\n\n")
        append("Rule: ${finding.rule}\nSeverity: ${finding.severity}\n")
        finding.file?.let { append("File: $it\n") }
        finding.line?.let { append("Line: $it\n") }
        if (finding.context.isNotEmpty()) {
            append("\nOriginal JSON context\n")
            finding.context.forEach { (key, value) -> append("$key: ${value ?: "null"}\n") }
        }
    }
}
