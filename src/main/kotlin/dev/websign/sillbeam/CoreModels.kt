package dev.websign.sillbeam

import com.google.gson.JsonElement
import com.google.gson.annotations.SerializedName

/** Wire models for the bundled official Core Data v1 schemas. No inferred domain state. */
data class CoreMetadata(
    @SerializedName("core_version") val coreVersion: String,
    @SerializedName("analysis_run_id") val analysisRunId: String,
    @SerializedName("analyzed_at") val analyzedAt: String,
    @SerializedName("duration_ms") val durationMs: Long,
    @SerializedName("php_version") val phpVersion: String?,
    @SerializedName("symfony_version") val symfonyVersion: String?,
    @SerializedName("architecture_fingerprint") val architectureFingerprint: String?,
    @SerializedName("fingerprint_version") val fingerprintVersion: Long?
)

data class CoreFallback(
    @SerializedName("resource_key") val resourceKey: String,
    @SerializedName("locale") val locale: String,
    @SerializedName("source_locale") val sourceLocale: String
)

data class CoreI18n(
    @SerializedName("default_locale") val defaultLocale: String,
    @SerializedName("available_locales") val availableLocales: List<String>,
    @SerializedName("included_locales") val includedLocales: List<String>,
    @SerializedName("requested_locale") val requestedLocale: String?,
    @SerializedName("fallbacks") val fallbacks: List<CoreFallback>
)

data class CoreAnalysis(
    @SerializedName("status") val status: String,
    @SerializedName("valid") val valid: Boolean,
    @SerializedName("complete") val complete: Boolean
)

data class CoreExport(
    @SerializedName("status") val status: String
)

data class CoreCompleteness(
    @SerializedName("architecture") val architecture: String,
    @SerializedName("diagnostics") val diagnostics: String,
    @SerializedName("references") val references: String
)

data class CoreSummary(
    @SerializedName("module_count") val moduleCount: Long,
    @SerializedName("project_count") val projectCount: Long,
    @SerializedName("finding_count") val findingCount: Long,
    @SerializedName("diagnosis_count") val diagnosisCount: Long,
    @SerializedName("module_reference_count") val moduleReferenceCount: Long,
    @SerializedName("application_reference_count") val applicationReferenceCount: Long
)

data class CoreConfiguration(
    @SerializedName("key") val key: String?,
    @SerializedName("override_source") val overrideSource: String?,
    @SerializedName("enabled_override") val enabledOverride: Boolean?
)

data class CoreProjectState(
    @SerializedName("project_class") val projectClass: String,
    @SerializedName("state") val state: String
)

data class CoreModule(
    @SerializedName("id") val id: String,
    @SerializedName("class") val className: String,
    @SerializedName("description") val description: String?,
    @SerializedName("namespace") val namespace: String?,
    @SerializedName("scope") val scope: String,
    @SerializedName("project") val project: String?,
    @SerializedName("directory") val directory: String,
    @SerializedName("descriptor") val descriptor: String,
    @SerializedName("enabled") val enabled: Boolean?,
    @SerializedName("active") val active: Boolean?,
    @SerializedName("inactive_reason") val inactiveReason: String?,
    @SerializedName("declared_dependencies") val declaredDependencies: List<String>,
    @SerializedName("observed_dependencies") val observedDependencies: List<String>,
    @SerializedName("activation_reasons") val activationReasons: List<String>?,
    @SerializedName("controllers") val controllers: List<String>,
    @SerializedName("entities") val entities: List<String>,
    @SerializedName("configuration") val configuration: CoreConfiguration?,
    @SerializedName("project_states") val projectStates: List<CoreProjectState>?,
    @SerializedName("references") val references: List<LegacyModuleReference>?,
    @SerializedName("application_dependencies") val applicationDependencies: List<String>?,
    @SerializedName("application_references") val applicationReferences: List<LegacyApplicationReference>?
)

data class CoreProject(
    @SerializedName("id") val id: String,
    @SerializedName("class") val className: String,
    @SerializedName("description") val description: String,
    @SerializedName("namespace") val namespace: String,
    @SerializedName("directory") val directory: String,
    @SerializedName(value = "descriptor", alternate = ["descriptorFile"]) val descriptor: String,
    @SerializedName(value = "declared_modules", alternate = ["declaredModules"]) val declaredModules: List<String>,
    @SerializedName("modules") val modules: List<String>?,
    @SerializedName("hosts") val hosts: List<String>,
    @SerializedName(value = "controllers", alternate = ["controllerDirectories"]) val controllers: List<String>,
    @SerializedName(value = "entities", alternate = ["entityDirectories"]) val entities: List<String>
)

data class CoreArchitecture(
    @SerializedName("modules") val modules: List<CoreModule>,
    @SerializedName("projects") val projects: List<CoreProject>
)

data class CoreLocation(
    @SerializedName("path") val path: String,
    @SerializedName("line") val line: Long,
    @SerializedName("column") val column: Long?
)

data class CoreFindingTranslation(
    @SerializedName("message") val message: String,
    @SerializedName("hint") val hint: String?
)

data class CoreFinding(
    @SerializedName("index") val index: Long,
    @SerializedName("rule") val rule: String,
    @SerializedName("severity") val severity: String,
    @SerializedName("message") val message: String,
    @SerializedName("context") val context: Map<String, JsonElement?>,
    @SerializedName("location") val location: CoreLocation?,
    @SerializedName("diagnosis_id") val diagnosisId: String?,
    @SerializedName("translations") val translations: Map<String, CoreFindingTranslation>
)

data class CoreDetailTranslation(
    @SerializedName("problem") val problem: String,
    @SerializedName("impact") val impact: String
)

data class CoreDiagnosisDetail(
    @SerializedName("finding_index") val findingIndex: Long,
    @SerializedName("caution") val caution: Boolean,
    @SerializedName("translations") val translations: Map<String, CoreDetailTranslation>
)

data class CoreDiagnosisTranslation(
    @SerializedName("title") val title: String,
    @SerializedName("category") val category: String,
    @SerializedName("problem") val problem: String,
    @SerializedName("impact") val impact: String,
    @SerializedName("caution") val caution: String?
)

data class CoreResolutionTranslation(
    @SerializedName("steps") val steps: List<String>
)

data class CoreResolution(
    @SerializedName("id") val id: String,
    @SerializedName("kind") val kind: String,
    @SerializedName("files") val files: List<String>,
    @SerializedName("configuration") val configuration: List<String>,
    @SerializedName("translations") val translations: Map<String, CoreResolutionTranslation>
)

data class CoreDiagnosis(
    @SerializedName("id") val id: String,
    @SerializedName("correlation_key") val correlationKey: String?,
    @SerializedName("correlation_version") val correlationVersion: Long?,
    @SerializedName("basis") val basis: String,
    @SerializedName("severity") val severity: String,
    @SerializedName("rule_codes") val ruleCodes: List<String>,
    @SerializedName("finding_indexes") val findingIndexes: List<Long>,
    @SerializedName("modules") val modules: List<String>,
    @SerializedName("descriptors") val descriptors: Map<String, String>,
    @SerializedName("details") val details: List<CoreDiagnosisDetail>,
    @SerializedName("translations") val translations: Map<String, CoreDiagnosisTranslation>,
    @SerializedName("resolutions") val resolutions: List<CoreResolution>
)

data class CoreDiagnostics(
    @SerializedName("findings") val findings: List<CoreFinding>,
    @SerializedName("diagnoses") val diagnoses: List<CoreDiagnosis>
)

data class CoreModuleReference(
    @SerializedName("id") val id: String,
    @SerializedName("source_module") val sourceModule: String,
    @SerializedName("target_module") val targetModule: String,
    @SerializedName("target_class") val targetClass: String,
    @SerializedName("source_file") val sourceFile: String,
    @SerializedName("source_line") val sourceLine: Long,
    @SerializedName("declared") val declared: Boolean,
    @SerializedName("observed") val observed: Boolean
)

data class CoreApplicationReference(
    @SerializedName("id") val id: String,
    @SerializedName("source_module") val sourceModule: String,
    @SerializedName("target_class") val targetClass: String,
    @SerializedName("source_file") val sourceFile: String,
    @SerializedName("source_line") val sourceLine: Long,
    @SerializedName("target_file") val targetFile: String?,
    @SerializedName("classification") val classification: String
)

data class CoreReferences(
    @SerializedName("module") val module: List<CoreModuleReference>,
    @SerializedName("application") val application: List<CoreApplicationReference>
)

data class CoreErrorTranslation(
    @SerializedName("message") val message: String
)

data class CoreExportError(
    @SerializedName("code") val code: String,
    @SerializedName("domain") val domain: String,
    @SerializedName("severity") val severity: String,
    @SerializedName("path") val path: String?,
    @SerializedName("context") val context: Map<String, JsonElement?>,
    @SerializedName("translations") val translations: Map<String, CoreErrorTranslation>
)

data class CoreExtension(
    @SerializedName("schema_version") val schemaVersion: Long,
    @SerializedName("data") val data: JsonElement
)

data class CoreLiveDocument(
    @SerializedName("document_type") val documentType: String,
    @SerializedName("schema_version") val schemaVersion: Long,
    @SerializedName("profile") val profile: String,
    @SerializedName("metadata") val metadata: CoreMetadata,
    @SerializedName("i18n") val i18n: CoreI18n,
    @SerializedName("analysis") val analysis: CoreAnalysis,
    @SerializedName("export") val exportState: CoreExport,
    @SerializedName("completeness") val completeness: CoreCompleteness,
    @SerializedName("summary") val summary: CoreSummary,
    @SerializedName("architecture") val architecture: CoreArchitecture,
    @SerializedName("diagnostics") val diagnostics: CoreDiagnostics,
    @SerializedName("references") val references: CoreReferences,
    @SerializedName("errors") val errors: List<CoreExportError>,
    @SerializedName("extensions") val extensions: Map<String, CoreExtension>
)

data class CoreCapabilitiesProfilesLive(
    @SerializedName("schema_versions") val schemaVersions: List<Long>,
    @SerializedName("default_schema_version") val defaultSchemaVersion: Long,
    @SerializedName("supports_locale_selection") val supportsLocaleSelection: Boolean,
    @SerializedName("domains") val domains: List<String>
)

data class CoreCapabilitiesProfilesAnalysis(
    @SerializedName("schema_versions") val schemaVersions: List<Long>,
    @SerializedName("default_schema_version") val defaultSchemaVersion: Long,
    @SerializedName("supports_locale_selection") val supportsLocaleSelection: Boolean,
    @SerializedName("domains") val domains: List<String>
)

data class CoreCapabilitiesProfiles(
    @SerializedName("live") val live: CoreCapabilitiesProfilesLive,
    @SerializedName("analysis") val analysis: CoreCapabilitiesProfilesAnalysis?
)

data class CoreCapabilities(
    @SerializedName("document_type") val documentType: String,
    @SerializedName("schema_version") val schemaVersion: Long,
    @SerializedName("core_version") val coreVersion: String,
    @SerializedName("default_locale") val defaultLocale: String,
    @SerializedName("available_locales") val availableLocales: List<String>,
    @SerializedName("profiles") val profiles: CoreCapabilitiesProfiles,
    @SerializedName("operations") val operations: List<String>
)

data class LegacyModuleReference(
    val module: String, @SerializedName("class") val className: String, val file: String, val line: Long,
)
data class LegacyApplicationReference(
    @SerializedName("class") val className: String, val file: String, val line: Long,
    @SerializedName("target_file") val targetFile: String,
)
