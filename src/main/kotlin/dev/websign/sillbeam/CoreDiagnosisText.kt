package dev.websign.sillbeam

/** Minimal adapter for the existing read-only document view, using Core prose verbatim. */
internal object CoreDiagnosisText {
    fun render(report: Report): String = buildString {
        val data = report.coreData ?: return@buildString
        val locale = data.i18n.requestedLocale ?: return@buildString
        data.diagnostics.diagnoses.forEach { diagnosis ->
            CoreData.translation(diagnosis.translations, locale)?.let { text ->
                appendLine(text.title)
                appendLine(text.category)
                appendLine(text.problem)
                appendLine(text.impact)
                text.caution?.let { appendLine(it) }
            }
            diagnosis.details.forEach { detail ->
                CoreData.translation(detail.translations, locale)?.let { appendLine(it.problem); appendLine(it.impact) }
            }
            diagnosis.resolutions.forEach { resolution ->
                CoreData.translation(resolution.translations, locale)?.steps?.forEach { appendLine(it) }
            }
            appendLine()
        }
        // Unassociated findings and export errors remain visible even without diagnosis groups.
        report.findings.filter { it.diagnosisId == null }.forEach { appendLine(it.message); it.suggestion?.let { hint -> appendLine(hint) } }
        data.errors.forEach { error -> CoreData.translation(error.translations, locale)?.let { appendLine(it.message) } }
    }
}
