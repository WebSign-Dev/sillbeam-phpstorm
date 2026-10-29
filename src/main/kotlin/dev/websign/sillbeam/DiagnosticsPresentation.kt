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
    /** Only remove an exact metadata prefix; never interpret rules or infer diagnoses. */
    fun message(finding: Finding): String {
        val prefix = if (finding.file != null && finding.line != null) "${finding.file}:${finding.line}: " else null
        return if (prefix != null) finding.message.removePrefix(prefix) else finding.message
    }
    private fun contextFields(finding: Finding): List<Pair<String, String>> =
        listOf("module" to "Module", "target" to "Target module", "class" to "Class", "project" to "Project")
            .mapNotNull { (key, label) -> finding.context[key]?.takeIf { it.isNotBlank() }?.let { label to it } }

    fun explanation(finding: Finding): String = buildString {
        append("What Core reported\n${message(finding)}\n")
        contextFields(finding).forEach { (label, value) -> append("\n$label: $value") }
        finding.suggestion?.takeIf { it.isNotBlank() }?.let { append("\n\nCore hint (individual finding)\n$it") }
    }
    fun tooltip(finding: Finding): String {
        fun html(value: String) = com.intellij.openapi.util.text.StringUtil.escapeXmlEntities(value)
            .replace("\r\n", "\n").replace("\n", "<br>")
        return buildString {
            append("<html><body><div style='width: 480px'><b>Sillbeam · Architecture finding</b>")
            append("<p><b>What Core reported</b><br>${html(message(finding))}</p>")
            val fields = contextFields(finding)
            if (fields.isNotEmpty()) {
                append("<p>")
                fields.forEachIndexed { index, (label, value) ->
                    if (index > 0) append("<br>")
                    append("<b>$label:</b> ${html(value)}")
                }
                append("</p>")
            }
            finding.suggestion?.takeIf { it.isNotBlank() }?.let {
                append("<p><b>Core hint (individual finding)</b><br>${html(it)}</p>")
            }
            append("<p><b>Rule:</b> ${html(finding.rule)} · <b>Severity:</b> ${html(finding.severity)}</p>")
            append("</div></body></html>")
        }
    }
    fun detail(finding: Finding): String = buildString {
        append(explanation(finding))
        append("\n\nTechnical details\n\n")
        append("Original finding\n${finding.message}\n\n")
        append("Rule: ${finding.rule}\nSeverity: ${finding.severity}\n")
        finding.file?.let { append("File: $it\n") }
        finding.line?.let { append("Line: $it\n") }
        if (finding.context.isNotEmpty()) {
            append("\nOriginal JSON context\n")
            finding.context.forEach { (key, value) -> append("$key: ${value ?: "null"}\n") }
        }
    }
}
