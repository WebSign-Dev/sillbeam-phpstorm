package dev.websign.sillbeam

import java.nio.file.Path

/** Presentation of schema fields only; this deliberately has no diagnosis grouping rules. */
object DiagnosticsPresentation {
    fun summary(status: String, snapshot: Snapshot?): String {
        if (snapshot == null) return status
        val report = snapshot.report
        val outcome = if (!report.complete) SillbeamBundle.message("state.incomplete") else if (report.valid) SillbeamBundle.message("state.valid") else SillbeamBundle.message("state.violations")
        val duration = snapshot.durationMs?.let { " · $it ms" } ?: ""
        val counts = listOfNotNull(report.moduleCount?.let { SillbeamBundle.message("modules", it) }, report.projectCount?.let { SillbeamBundle.message("projects", it) }).joinToString(" · ")
        return "$outcome\n" + SillbeamBundle.message("counts", report.findings.size, report.findings.count { it.severity == "fatal" }) + " · " +
            (if (report.complete) SillbeamBundle.message("complete") else SillbeamBundle.message("incomplete")) + (if (counts.isEmpty()) "" else " · $counts") + duration
    }
    fun metrics(snapshot: Snapshot): String = listOfNotNull(
        SillbeamBundle.message("finding.count", snapshot.report.findings.size),
        snapshot.report.moduleCount?.let { SillbeamBundle.message("modules", it) },
        snapshot.report.projectCount?.let { SillbeamBundle.message("projects", it) },
        snapshot.durationMs?.let { "$it ms" },
    ).joinToString(" · ")
    fun fileName(file: String?): String = file?.replace('\\', '/')?.substringAfterLast('/') ?: SillbeamBundle.message("general")
    fun locationRow(finding: Finding): String = listOfNotNull(
        finding.line?.let { SillbeamBundle.message("location.line", it) }, finding.rule
    ).joinToString(" — ")
    fun fileLabel(root: Path, file: String?): String {
        if (file == null) return SillbeamBundle.message("general")
        val label = try {
            val path = root.resolve(file).normalize()
            if (path.startsWith(root.normalize())) root.normalize().relativize(path).toString() else file
        } catch (_: Exception) { file }
        return label
    }
    fun location(root: Path, finding: Finding): String {
        return fileLabel(root, finding.file) + (finding.line?.let { ":$it" } ?: "")
    }
    /** Only remove an exact metadata prefix; never interpret rules or infer diagnoses. */
    fun message(finding: Finding, root: Path? = null): String {
        if (finding.file == null || finding.line == null) return finding.message
        val paths = listOfNotNull(finding.file, root?.resolve(finding.file)?.normalize()?.toString())
        val prefix = paths.map { "$it:${finding.line}: " }.firstOrNull { finding.message.startsWith(it) }
        return prefix?.let(finding.message::removePrefix) ?: finding.message
    }
    private fun contextFields(finding: Finding): List<Pair<String, String>> =
        listOf("module", "target", "class", "project").map { it to SillbeamBundle.message("field.$it") }
            .mapNotNull { (key, label) -> finding.context[key]?.takeIf { it.isNotBlank() }?.let { label to it } }

    fun explanation(finding: Finding): String = buildString {
        append("${SillbeamBundle.message("finding.reported")}\n${message(finding)}\n")
        contextFields(finding).forEach { (label, value) -> append("\n$label: $value") }
        finding.suggestion?.takeIf { it.isNotBlank() }?.let { append("\n\n${SillbeamBundle.message("finding.hint")}\n$it") }
    }
    fun tooltip(finding: Finding, modules: List<CoreModule> = emptyList(), root: Path? = null): String {
        fun html(value: String) = com.intellij.openapi.util.text.StringUtil.escapeXmlEntities(value)
        fun flowing(value: String): String = buildString {
            // Swing HTML does not reliably wrap zero-width spaces or wbr.
            // Only very long lexical tokens receive explicit visual line breaks.
            val limit = maxOf(4, (260f / SillbeamUi.font().size2D).toInt())
            for (part in Regex("""\S+|\s+""").findAll(value.replace("\r\n", "\n"))) {
                val token = part.value
                if (token.codePointCount(0, token.length) <= limit + limit / 2 || token.all { it.isWhitespace() }) {
                    append(html(token).replace("\n", "<br>"))
                } else {
                    val points = token.codePoints().toArray()
                    var length = 0
                    points.forEachIndexed { index, point ->
                        append(html(String(Character.toChars(point))))
                        length++
                        if (index < points.lastIndex && (length >= limit || (point == 92 || point == 47) && length >= limit / 2)) {
                            append("<br>"); length = 0
                        }
                    }
                }
            }
        }
        fun identifier(value: String): String {
            val match = modules.singleOrNull { it.className == value }
            val label = match?.id?.takeIf { id -> modules.count { it.id == id } == 1 } ?: value
            return "<span title='${html(value)}'>${flowing(label)}</span>"
        }
        val module = finding.context["module"]?.takeIf { it.isNotBlank() }
        val target = finding.context["target"]?.takeIf { it.isNotBlank() }
        return buildString {
            append("<html><body><div style='width: 320px'>${html(SillbeamBundle.message("hover.source"))}")
            append("<p><b title='${html(message(finding, root))}'>${flowing(message(finding, root))}</b></p>")
            if (module != null && target != null) {
                append("<p><small>${html(SillbeamBundle.message("field.module"))} → ${html(SillbeamBundle.message("field.target"))}</small><br>")
                append("${identifier(module)} → ${identifier(target)}</p>")
            } else {
                listOfNotNull(module?.let { "module" to it }, target?.let { "target" to it }).forEach { (key, value) ->
                    append("<p>${html(SillbeamBundle.message("field.$key"))}: ${identifier(value)}</p>")
                }
            }
            finding.suggestion?.takeIf { it.isNotBlank() }?.let {
                append("<p><b>${html(SillbeamBundle.message("finding.hint"))}</b><br><span title='${html(it)}'>${flowing(it)}</span></p>")
            }
            append("<p><small>${html(SillbeamBundle.message("field.rule"))}: ${flowing(finding.rule)} · ${html(SillbeamBundle.message("field.severity"))}: ${html(finding.severity)}</small></p>")
            append("</div></body></html>")
        }
    }
    fun detail(finding: Finding): String = buildString {
        append(explanation(finding))
        append("\n\n${SillbeamBundle.message("technical")}\n\n")
        append("${SillbeamBundle.message("finding.original")}\n${finding.message}\n\n")
        append("${SillbeamBundle.message("field.rule")}: ${finding.rule}\n${SillbeamBundle.message("field.severity")}: ${finding.severity}\n")
        finding.file?.let { append("${SillbeamBundle.message("field.file")}: $it\n") }
        finding.line?.let { append("${SillbeamBundle.message("field.line")}: $it\n") }
        if (finding.context.isNotEmpty()) {
            append("\n${SillbeamBundle.message("finding.context")}\n")
            finding.context.forEach { (key, value) -> append("$key: ${value ?: "null"}\n") }
        }
    }
}
