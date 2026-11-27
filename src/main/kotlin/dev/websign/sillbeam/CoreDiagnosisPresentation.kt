package dev.websign.sillbeam

/** Display-only port of VS Code CoreDiagnosisPresentation.ts. Core owns all grouping and advice. */
data class PresentedResolution(val id: String, val kind: String, val files: List<String>, val configuration: List<String>, val steps: List<String>)
data class PresentedDetail(val problem: String?, val impact: String?, val caution: Boolean)
data class PresentedFinding(val index: Long, val message: String, val rule: String, val severity: String, val hint: String?, val location: CoreLocation?, val detail: PresentedDetail?)
data class PresentedDiagnosis(
    val id: String, val basis: String, val category: String?, val severity: String, val ruleCodes: List<String>,
    val moduleIdentities: List<String>, val descriptors: Map<String, String>, val files: List<String>, val locale: String,
    val title: String, val modules: List<String>, val problem: String?, val impact: String?, val caution: String?,
    val resolution: PresentedResolution?, val findings: List<PresentedFinding>,
)
object CoreDiagnosisPresentation {
    fun present(data: CoreLiveDocument): List<PresentedDiagnosis> {
        val locale = data.i18n.includedLocales.first()
        val moduleIds = data.architecture.modules.associate { it.className to it.id }
        val counts = data.architecture.modules.groupingBy { it.id }.eachCount()
        return data.diagnostics.diagnoses.map { diagnosis ->
            val text = CoreData.translation(diagnosis.translations, locale)
            val details = diagnosis.details.associateBy { it.findingIndex }
            val findings = diagnosis.findingIndexes.mapNotNull { index ->
                val finding = data.diagnostics.findings.getOrNull(index.toInt())?.takeIf { it.diagnosisId == diagnosis.id } ?: return@mapNotNull null
                val detail = details[index]
                val detailText = detail?.let { CoreData.translation(it.translations, locale) }
                val findingText = CoreData.translation(finding.translations, locale)
                PresentedFinding(index, findingText?.message ?: finding.message, finding.rule, finding.severity, findingText?.hint, finding.location,
                    if (detail != null && detailText != null) PresentedDetail(
                        detailText.problem.takeUnless { it == text?.problem },
                        detailText.impact.takeUnless { it == text?.impact || it == text?.caution }, detail.caution) else null)
            }
            val selected = diagnosis.resolutions.firstOrNull { resolution -> resolution.translations[locale]?.steps?.any { it.isNotBlank() } == true }
            val resolution = selected?.let { PresentedResolution(it.id, it.kind, it.files, it.configuration, it.translations.getValue(locale).steps) }
            PresentedDiagnosis(diagnosis.id, diagnosis.basis, text?.category, diagnosis.severity, diagnosis.ruleCodes, diagnosis.modules,
                diagnosis.descriptors, (resolution?.files.orEmpty() + diagnosis.descriptors.values).distinct(), locale,
                text?.title?.takeIf { it.isNotEmpty() } ?: diagnosis.ruleCodes.joinToString(", ").ifEmpty { diagnosis.id },
                diagnosis.modules.map { identity -> moduleIds[identity]?.takeIf { counts[it] == 1 } ?: identity },
                text?.problem, text?.impact?.takeUnless { it == text.caution }, text?.caution, resolution, findings)
        }
    }
}
