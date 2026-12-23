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
        val domains = data.completeness.let { listOf(it.architecture, it.diagnostics, it.references) }
        val domainsComplete = domains.all { it == "complete" }
        val hasEvidence = domains.any { it == "complete" || it == "partial" }
        require((exported == "complete") == (domainsComplete && analysis.complete) &&
            (exported != "partial" || !domainsComplete && hasEvidence) &&
            (exported != "unavailable" || !hasEvidence)) {
            "Core Live export status and domain completeness disagree"
        }
        require((data.metadata.architectureFingerprint == null) == (data.metadata.fingerprintVersion == null)) {
            "Core Live fingerprint and fingerprint version disagree"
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
        validateArchitectureVerdict(
            analysis.valid, analysis.complete, data.completeness.diagnostics == "complete", data.diagnostics.findings.map { it.severity },
        )
        validateCatalogs(data)
        validateAssociations(data)
        val findings = data.diagnostics.findings.mapIndexed { index, finding ->
            val context = finding.context.mapValues { (_, value) -> if (value == null || value.isJsonNull) null else value.asString }.toMutableMap()
            context.remove("file"); context.remove("line")
            finding.location?.let { context["file"] = it.path; context["line"] = it.line.toString() }
            val text = translation(finding.translations, locale)
            text?.hint?.takeIf(String::isNotEmpty)?.let { context["suggestion"] = it }
            Finding(finding.rule, finding.severity, text?.message ?: finding.message,
                finding.location?.path, finding.location?.line?.takeIf { it <= Int.MAX_VALUE }?.toInt(),
                context["suggestion"], context, index, finding.diagnosisId)
        }
        return Report(analysis.valid, analysis.complete, findings, data.architecture.modules.size, data.architecture.projects.size,
            data.architecture.modules, data.architecture.projects, data, json)
    }

    private fun validateCatalogs(data: CoreLiveDocument) {
        val modules = data.architecture.modules
        val projects = data.architecture.projects
        val modulesByClass = modules.associateBy { it.className }
        val projectClasses = projects.mapTo(mutableSetOf()) { it.className }
        require(modulesByClass.size == modules.size && projectClasses.size == projects.size) {
            "Core Live contains duplicate catalog classes"
        }
        if (data.completeness.architecture == "complete") {
            require(modules.all { module ->
                (module.project == null || module.project in projectClasses) &&
                    module.projectStates.orEmpty().all { it.projectClass in projectClasses }
            } && projects.all { project -> project.modules.orEmpty().all { it in modulesByClass } }) {
                "Core Live module and project references disagree with the complete catalog"
            }
        }
        val references = data.references
        require(references.module.mapTo(mutableSetOf()) { it.id }.size == references.module.size &&
            references.application.mapTo(mutableSetOf()) { it.id }.size == references.application.size) {
            "Core Live contains duplicate reference IDs"
        }
        require(references.module.all { reference ->
            val source = modulesByClass[reference.sourceModule]
            source != null && reference.targetModule in modulesByClass && reference.targetModule in source.observedDependencies &&
                reference.declared == (reference.targetModule in source.declaredDependencies)
        } && references.application.all { it.sourceModule in modulesByClass }) {
            "Core Live reference sources or targets disagree with the module catalog"
        }
    }

    private fun validateAssociations(data: CoreLiveDocument) {
        val findings = data.diagnostics.findings
        val diagnoses = data.diagnostics.diagnoses
        val diagnosticsComplete = data.completeness.diagnostics == "complete"
        require(diagnoses.map { it.id }.toSet().size == diagnoses.size) { "Core Live duplicate diagnosis ID" }
        val byId = diagnoses.associateBy { it.id }
        findings.forEachIndexed { index, finding ->
            require(finding.index == index.toLong()) { "Core Live finding index does not match its position" }
            require(!diagnosticsComplete || finding.diagnosisId != null) {
                "Core Live complete diagnostics leave a finding without a diagnosis"
            }
            finding.diagnosisId?.let { id ->
                require(byId[id]?.findingIndexes?.contains(finding.index) == true) {
                    "Core Live finding diagnosis association disagrees"
                }
            }
        }
        diagnoses.forEach { diagnosis ->
            require(diagnosis.findingIndexes.isNotEmpty()) { "Core Live diagnosis contains no findings" }
            val members = diagnosis.findingIndexes.map { index ->
                require(index < findings.size && findings[index.toInt()].diagnosisId == diagnosis.id) {
                    "Core Live diagnosis finding association disagrees"
                }
                findings[index.toInt()]
            }
            require(diagnosis.ruleCodes.toSet() == members.mapTo(mutableSetOf()) { it.rule }) {
                "Core Live diagnosis rule codes disagree with its findings"
            }
            require((diagnosis.severity == "fatal") == members.any { it.severity == "fatal" }) {
                "Core Live diagnosis severity disagrees with its findings"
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
