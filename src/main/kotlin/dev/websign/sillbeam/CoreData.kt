package dev.websign.sillbeam

import com.google.gson.Gson
import java.util.Locale
import java.util.concurrent.CancellationException

/** Protocol orchestration only: Core supplies every verdict, explanation and association. */
object CoreData {
    private val gson = Gson()
    fun usesLiveDiagnostics(version: String) = !Regex("^v?0\\.3\\.").containsMatchIn(version)
    fun diagnosisLocale(configured: String, editor: String): String =
        configured.takeIf { it in setOf("de", "en") } ?: editor

    fun selectLiveLocale(result: LocalProcess.Output, language: String): String {
        require(result.exit == 0) { "Core capabilities failed (exit ${result.exit})" }
        val json = CoreSchema.read(result.stdout, "core-data-capabilities.v1.schema.json", "capabilities", result.exit)
        val capabilities = gson.fromJson(json, CoreCapabilities::class.java)
        val live = capabilities.profiles.live
        require(1L in live.schemaVersions && live.supportsLocaleSelection &&
            live.domains.containsAll(listOf("architecture", "diagnostics", "references"))) {
            "Core capabilities do not support Live v1 with locale selection and the required domains"
        }
        require(capabilities.defaultLocale in capabilities.availableLocales) { "Core capabilities default locale is not available" }
        val normalized = language.lowercase(Locale.ROOT)
        return capabilities.availableLocales.firstOrNull { it.lowercase(Locale.ROOT) == normalized }
            ?: capabilities.availableLocales.firstOrNull { it.lowercase(Locale.ROOT) == normalized.substringBefore('-') }
            ?: capabilities.defaultLocale
    }

    fun <T> translation(translations: Map<String, T>, locale: String): T? = translations[locale] ?: translations["en"]

    fun parseLive(result: LocalProcess.Output, locale: String): Report {
        require(result.exit in 0..3) { "Core Live failed (exit ${result.exit})" }
        val json = CoreSchema.read(result.stdout, "core-data-live.v1.schema.json", "Live", result.exit)
        val data = gson.fromJson(json, CoreLiveDocument::class.java)
        val analysis = data.analysis
        val exported = data.exportState.status
        val expected = when {
            analysis.status == "unavailable" -> 2
            exported == "partial" -> 3
            analysis.status == "violations" -> 1
            else -> 0
        }
        require(result.exit == expected && !(analysis.complete && exported == "unavailable")) {
            "Core Live analysis status, export status and exit code disagree"
        }
        val domainsComplete = data.completeness.let { listOf(it.architecture, it.diagnostics, it.references).all { state -> state == "complete" } }
        require(!(exported == "complete" && (!domainsComplete || !analysis.complete)) && !(exported == "partial" && domainsComplete)) {
            "Core Live export status and domain completeness disagree"
        }
        require(data.i18n.requestedLocale == locale && data.i18n.includedLocales == listOf(locale) && locale in data.i18n.availableLocales) {
            "Core Live response locale does not match the requested locale"
        }
        val summary = data.summary
        require(listOf(summary.moduleCount, summary.projectCount, summary.findingCount, summary.diagnosisCount,
            summary.moduleReferenceCount, summary.applicationReferenceCount) == listOf(data.architecture.modules.size,
            data.architecture.projects.size, data.diagnostics.findings.size, data.diagnostics.diagnoses.size,
            data.references.module.size, data.references.application.size).map(Int::toLong)) {
            "Core Live summary counts do not match the exported data"
        }
        val findings = data.diagnostics.findings.mapIndexed { index, finding ->
            require(finding.index == index.toLong()) { "Core Live finding index does not match its position" }
            val context = finding.context.mapValues { (_, value) -> if (value == null || value.isJsonNull) null else value.asString }.toMutableMap()
            context.remove("file"); context.remove("line")
            finding.location?.let { context["file"] = it.path; context["line"] = it.line.toString() }
            val text = translation(finding.translations, locale)
            text?.hint?.takeIf(String::isNotEmpty)?.let { context["suggestion"] = it }
            Finding(finding.rule, finding.severity, text?.message ?: finding.message,
                finding.location?.path, finding.location?.line?.takeIf { it <= Int.MAX_VALUE }?.toInt(),
                context["suggestion"], context, index, finding.diagnosisId)
        }
        validateAssociations(data)
        return Report(analysis.valid, analysis.complete, findings, data.architecture.modules.size, data.architecture.projects.size,
            data.architecture.modules, data.architecture.projects, data, json)
    }

    private fun validateAssociations(data: CoreLiveDocument) {
        val findings = data.diagnostics.findings
        val diagnoses = data.diagnostics.diagnoses
        require(diagnoses.map { it.id }.toSet().size == diagnoses.size) { "Core Live duplicate diagnosis ID" }
        val byId = diagnoses.associateBy { it.id }
        findings.forEach { finding ->
            require(data.completeness.diagnostics != "complete" || finding.diagnosisId != null) {
                "Core Live complete diagnostics leave a finding without a diagnosis"
            }
            finding.diagnosisId?.let { id ->
                require(byId[id]?.findingIndexes?.contains(finding.index) == true) { "Core Live finding diagnosis association disagrees" }
            }
        }
        diagnoses.forEach { diagnosis ->
            diagnosis.findingIndexes.forEach { index ->
                require(index < findings.size && findings[index.toInt()].diagnosisId == diagnosis.id) { "Core Live diagnosis finding association disagrees" }
            }
            require(diagnosis.severity == "fatal" || diagnosis.findingIndexes.none { findings[it.toInt()].severity == "fatal" }) {
                "Core Live diagnosis severity disagrees with a fatal finding"
            }
            diagnosis.details.forEach { detail ->
                require(detail.findingIndex in diagnosis.findingIndexes) { "Core Live detail finding association disagrees" }
            }
        }
    }

    fun runArchitectureCheck(version: String, language: String, cancelled: () -> Boolean = { false }, run: (List<String>) -> LocalProcess.Output): Report {
        fun execute(args: List<String>): LocalProcess.Output {
            if (cancelled()) throw CancellationException()
            val output = run(args)
            if (cancelled()) throw CancellationException()
            return output
        }
        if (!usesLiveDiagnostics(version)) {
            val legacy = execute(listOf("sillbeam:architecture", "--format=json"))
            return ReportParser.parse(legacy.stdout, legacy.exit)
        }
        val capabilities = execute(listOf("sillbeam:api:capabilities", "--format=json"))
        val locale = selectLiveLocale(capabilities, language)
        return parseLive(execute(listOf("sillbeam:api", "--profile=live", "--locale=$locale", "--schema-version=1")), locale)
    }
}
