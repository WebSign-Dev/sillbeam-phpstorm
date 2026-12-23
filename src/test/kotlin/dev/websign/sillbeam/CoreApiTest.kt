package dev.websign.sillbeam

import com.google.gson.JsonParser
import org.junit.Assert.*
import org.junit.Test
import java.nio.file.Files

class CoreApiTest {
    @Test fun designatedDevelopmentBranchesAreApiCandidates() {
        val root = Files.createTempDirectory("core-api-detection")
        Files.createDirectories(root.resolve("vendor/composer"))
        Files.createDirectories(root.resolve("vendor/websign-dev/sillbeam-core"))
        Files.writeString(root.resolve("vendor/websign-dev/sillbeam-core/composer.json"), """{"name":"websign-dev/sillbeam-core"}""")
        for (version in listOf("dev-v0.4.x", "dev-dev-v0.4.x")) {
            Files.writeString(root.resolve("vendor/composer/installed.json"), """[{"name":"websign-dev/sillbeam-core","version":"$version"}]""")
            assertTrue(version, CoreDetector.detect(root).supported)
        }
    }

    private fun fixture(name: String) = javaClass.getResource("/core-data/$name.json")!!.readText()
    private fun live() = JsonParser.parseString(fixture("live.de")).asJsonObject
    private fun output(exit: Int, body: Any? = null) = LocalProcess.Output(exit, body?.toString() ?: "", "PRIVATE_STDERR")
    private fun parse(body: com.google.gson.JsonObject = live(), exit: Int = 1, locale: String = "de") = CoreData.parseLive(output(exit, body), locale)

    @Test fun adaptsIdenticalOfficialFixtureAndRetainsTypedCoreMetadata() {
        val report = parse()
        assertEquals("violations", report.status)
        assertEquals(live(), report.coreDocument)
        assertEquals(2, report.modules.size)
        assertEquals("billing", report.modules[0].id)
        assertNull(report.modules[0].active)
        assertEquals("shared:billing", report.modules[0].configuration!!.key)
        assertEquals(listOf("App\\Module\\Catalog\\CatalogModule"), report.modules[0].observedDependencies)
        val finding = report.findings.single()
        assertEquals("Das Modul billing verwendet eine nicht deklarierte Modulabhängigkeit.", finding.message)
        assertEquals("src/Module/Billing/BillingService.php", finding.file)
        assertEquals(42, finding.line)
        assertEquals(0, finding.index)
        assertEquals("D1", finding.diagnosisId)
        assertEquals("42", finding.context["line"])
        assertEquals("Deklariere die direkte Abhängigkeit im Modul-Descriptor.", finding.suggestion)
        val diagnosis = report.diagnoses.single()
        assertSame(finding, report.findingsFor(diagnosis).single())
        assertEquals("observed_reference", diagnosis.basis)
        assertEquals(listOf(0L), diagnosis.findingIndexes)
        assertEquals(0L, diagnosis.details.single().findingIndex)
        assertEquals("R1", diagnosis.resolutions.single().id)
        assertEquals("technical", diagnosis.resolutions.single().kind)
        assertEquals(2, diagnosis.resolutions.single().translations.getValue("de").steps.size)
        assertEquals(1, report.coreData!!.references.module.size)
        assertEquals("informational", report.coreData.references.application.single().classification)
        assertTrue(report.coreData.diagnostics.findings.single().context.getValue("line")!!.asJsonPrimitive.isNumber)
    }

    @Test fun exportCompletenessAndAllFourExitCodesRemainDistinct() {
        val partial = live().apply {
            getAsJsonObject("export").addProperty("status", "partial")
            getAsJsonObject("completeness").addProperty("references", "partial")
        }
        assertTrue(parse(partial, 3).complete)
        assertEquals("partial", parse(partial, 3).exportStatus)
        assertThrows(IllegalArgumentException::class.java) { parse(partial) }
        val unavailable = partial.deepCopy().apply {
            getAsJsonObject("analysis").apply { addProperty("status", "unavailable"); addProperty("valid", false); addProperty("complete", false) }
        }
        assertFalse(parse(unavailable, 2).complete)
        val valid = live().apply {
            getAsJsonObject("analysis").apply { addProperty("status", "valid"); addProperty("valid", true) }
            getAsJsonObject("diagnostics").apply { add("findings", com.google.gson.JsonArray()); add("diagnoses", com.google.gson.JsonArray()) }
            getAsJsonObject("summary").apply { addProperty("finding_count", 0); addProperty("diagnosis_count", 0) }
        }
        assertTrue(parse(valid, 0).valid)
        for (exit in listOf(-1, 4, 127)) assertThrows(IllegalArgumentException::class.java) { parse(valid, exit) }
        for (state in listOf("partial", "unavailable", "not_collected")) {
            val doc = partial.deepCopy().apply { getAsJsonObject("completeness").addProperty("references", state) }
            assertEquals(state, parse(doc, 3).coreData!!.completeness.references)
        }
        assertThrows(IllegalArgumentException::class.java) { parse(live().apply { getAsJsonObject("export").addProperty("status", "unavailable") }) }
        assertThrows(IllegalArgumentException::class.java) { parse(live().apply { getAsJsonObject("export").addProperty("status", "partial") }, 3) }
        assertThrows(IllegalArgumentException::class.java) { parse(live().apply { getAsJsonObject("completeness").addProperty("references", "partial") }) }
    }

    @Test fun liveRejectsContradictoryArchitectureVerdicts() {
        val validWithFinding = live().apply {
            getAsJsonObject("analysis").apply { addProperty("status", "valid"); addProperty("valid", true) }
        }
        assertThrows(IllegalArgumentException::class.java) { parse(validWithFinding, 0) }
        val completeWithFatal = live().apply {
            getAsJsonObject("diagnostics").apply {
                getAsJsonArray("findings")[0].asJsonObject.addProperty("severity", "fatal")
                getAsJsonArray("diagnoses")[0].asJsonObject.addProperty("severity", "fatal")
            }
        }
        assertThrows(IllegalArgumentException::class.java) { parse(completeWithFatal) }
        val violationsWithoutFindings = live().apply {
            getAsJsonObject("diagnostics").apply {
                getAsJsonArray("findings").remove(0)
                getAsJsonArray("diagnoses").remove(0)
            }
            getAsJsonObject("summary").apply { addProperty("finding_count", 0); addProperty("diagnosis_count", 0) }
        }
        assertThrows(IllegalArgumentException::class.java) { parse(violationsWithoutFindings) }
        val partial = violationsWithoutFindings.apply {
            getAsJsonObject("export").addProperty("status", "partial")
            getAsJsonObject("completeness").addProperty("diagnostics", "partial")
        }
        assertFalse(parse(partial, 3).hasCompleteEvidence)
    }

    @Test fun legacyRejectsCompleteFatalAndEmptyViolationReports() {
        fun report() = JsonParser.parseString(javaClass.getResource("/reports/violations.json")!!.readText()).asJsonObject
        val completeWithFatal = report().apply { getAsJsonArray("findings")[0].asJsonObject.addProperty("severity", "fatal") }
        assertThrows(IllegalArgumentException::class.java) { ReportParser.parse(completeWithFatal.toString(), 1) }
        val violationsWithoutFindings = report().apply { add("findings", com.google.gson.JsonArray()) }
        assertThrows(IllegalArgumentException::class.java) { ReportParser.parse(violationsWithoutFindings.toString(), 1) }
    }

    @Test fun localeSelectionUsesAdvertisedExactBaseThenDefaultAndSupportsOverrides() {
        val caps = output(0, fixture("capabilities"))
        for ((language, expected) in listOf("de-DE" to "de", "DE" to "de", "fr" to "en", "en-US" to "en"))
            assertEquals(expected, CoreData.selectLiveLocale(caps, language))
        assertEquals("de", CoreData.diagnosisLocale("de", "en"))
        assertEquals("en", CoreData.diagnosisLocale("en", "de"))
        assertEquals("de-DE", CoreData.diagnosisLocale("auto", "de-DE"))
        assertEquals("de", CoreData.diagnosisLocale("invalid", "de"))
        assertEquals("English", CoreData.translation(mapOf("en" to "English"), "de"))
        assertNull(CoreData.translation(mapOf("fr" to "French"), "de"))
        val exact = JsonParser.parseString(fixture("capabilities")).asJsonObject.apply {
            getAsJsonArray("available_locales").add("de-DE")
        }
        assertEquals("de-DE", CoreData.selectLiveLocale(output(0, exact), "de-DE"))
    }

    @Test fun capabilitiesRequireSchemaSupportLocaleSelectionRequiredDomainsAndAvailableDefault() {
        val mutations: List<(com.google.gson.JsonObject) -> Unit> = listOf(
            { it.addProperty("schema_version", 2) },
            { it.addProperty("unexpected", true) },
            { it.addProperty("default_locale", "fr") },
            { it.getAsJsonObject("profiles").getAsJsonObject("live").add("schema_versions", JsonParser.parseString("[2]")) },
            { it.getAsJsonObject("profiles").getAsJsonObject("live").addProperty("supports_locale_selection", false) },
            { it.getAsJsonObject("profiles").getAsJsonObject("live").add("domains", JsonParser.parseString("[\"architecture\"]")) },
            { it.getAsJsonArray("available_locales").add("de") },
        )
        mutations.forEach { mutation ->
            val doc = JsonParser.parseString(fixture("capabilities")).asJsonObject
            mutation(doc)
            assertThrows(IllegalArgumentException::class.java) { CoreData.selectLiveLocale(output(0, doc), "de") }
        }
        assertThrows(IllegalArgumentException::class.java) { CoreData.selectLiveLocale(output(1, fixture("capabilities")), "de") }
    }

    @Test fun validatesEntireOfficialSchemaIncludingNonProjectedSections() {
        val mutations: List<(com.google.gson.JsonObject) -> Unit> = listOf(
            { it.add("references", JsonParser.parseString("{}")) },
            { it.getAsJsonObject("metadata").addProperty("analysis_run_id", "not-a-uuid") },
            { it.getAsJsonObject("metadata").addProperty("analyzed_at", "not-a-date") },
            { it.getAsJsonObject("metadata").addProperty("architecture_fingerprint", "bad") },
            { it.getAsJsonObject("architecture").getAsJsonArray("modules")[0].asJsonObject.addProperty("descriptor", "../outside.php") },
            { it.getAsJsonObject("architecture").getAsJsonArray("modules")[0].asJsonObject.addProperty("enabled", "yes") },
            { it.getAsJsonObject("references").getAsJsonArray("module")[0].asJsonObject.addProperty("observed", false) },
            { it.getAsJsonObject("references").getAsJsonArray("application")[0].asJsonObject.addProperty("source_line", 0) },
            { it.getAsJsonObject("diagnostics").getAsJsonArray("findings")[0].asJsonObject.getAsJsonObject("context").addProperty("nested", true) },
            { it.getAsJsonObject("diagnostics").getAsJsonArray("findings")[0].asJsonObject.getAsJsonObject("translations").add("invalid", JsonParser.parseString("{}")) },
            { it.getAsJsonObject("diagnostics").getAsJsonArray("diagnoses")[0].asJsonObject.getAsJsonArray("resolutions")[0].asJsonObject.addProperty("kind", "guess") },
            { it.getAsJsonObject("analysis").addProperty("valid", true) },
            { it.getAsJsonObject("analysis").addProperty("complete", false) },
            { it.getAsJsonObject("extensions").add("invalid", JsonParser.parseString("{}")) },
            { it.addProperty("unexpected", 1) },
        )
        mutations.forEachIndexed { index, mutation ->
            val doc = live(); mutation(doc)
            val error = assertThrows("mutation $index", IllegalArgumentException::class.java) { parse(doc) }
            assertTrue(error.message, error.message!!.contains("schema"))
        }
    }

    @Test fun localeSummaryAndFindingPositionsMustMatch() {
        assertThrows(IllegalArgumentException::class.java) { parse(locale = "en") }
        assertThrows(IllegalArgumentException::class.java) { parse(live().apply { getAsJsonObject("summary").addProperty("diagnosis_count", 0) }) }
        assertThrows(IllegalArgumentException::class.java) {
            parse(live().apply { getAsJsonObject("diagnostics").getAsJsonArray("findings")[0].asJsonObject.addProperty("index", 1) })
        }
        val noLocation = live().apply { getAsJsonObject("diagnostics").getAsJsonArray("findings")[0].asJsonObject.add("location", com.google.gson.JsonNull.INSTANCE) }
        val finding = parse(noLocation).findings.single()
        assertNull(finding.file); assertNull(finding.line)
        assertFalse(finding.context.containsKey("file")); assertFalse(finding.context.containsKey("line"))
        assertEquals("src/Module/Billing/BillingService.php", parse(noLocation).coreData!!.diagnostics.findings.single().context["file"]!!.asString)
    }

    @Test fun exactAssociationsKeepIdenticalFindingsSeparateAndRejectDanglingLinks() {
        val doc = live()
        val diagnostics = doc.getAsJsonObject("diagnostics")
        val copy = diagnostics.getAsJsonArray("findings")[0].deepCopy().asJsonObject.apply { addProperty("index", 1) }
        diagnostics.getAsJsonArray("findings").add(copy)
        diagnostics.getAsJsonArray("diagnoses")[0].asJsonObject.getAsJsonArray("finding_indexes").add(1)
        doc.getAsJsonObject("summary").addProperty("finding_count", 2)
        val report = parse(doc)
        assertEquals(listOf(0, 1), report.findingsFor(report.diagnoses.single()).map { it.index })
        assertNotSame(report.findings[0], report.findings[1])
        diagnostics.getAsJsonArray("findings")[1].asJsonObject.addProperty("diagnosis_id", "missing")
        assertThrows(IllegalArgumentException::class.java) { parse(doc) }
        val dangling = live().apply { getAsJsonObject("diagnostics").getAsJsonArray("diagnoses")[0].asJsonObject.getAsJsonArray("finding_indexes").add(15) }
        assertThrows(IllegalArgumentException::class.java) { parse(dangling) }
    }

    @Test fun onlyLegacyVersionsRunArchitectureAndLiveNeverFallsBack() {
        val commands = mutableListOf<List<String>>()
        val report = CoreData.runArchitectureCheck("v0.3.0", "de") { args ->
            commands.add(args)
            output(0, """{"schema_version":1,"status":"valid","valid":true,"complete":true,"findings":[],"modules":[],"projects":[]}""")
        }
        assertTrue(report.valid); assertNull(report.coreData)
        assertEquals(listOf(listOf("sillbeam:architecture", "--format=json")), commands)
        for (version in listOf("0.4.0", "dev-v0.4.x", "dev-dev-v0.4.x")) {
            commands.clear()
            val live = CoreData.runArchitectureCheck(version, "de-DE") { args ->
                commands.add(args)
                if (commands.size == 1) output(0, fixture("capabilities")) else output(1, fixture("live.de"))
            }
            assertNotNull(live.coreData)
            assertEquals(listOf(listOf("sillbeam:api:capabilities", "--format=json"), listOf("sillbeam:api", "--profile=live", "--locale=de", "--schema-version=1")), commands)
        }
        for (bad in listOf(output(1), output(0, "{}"), output(0, "not JSON"))) {
            commands.clear()
            assertThrows(IllegalArgumentException::class.java) {
                CoreData.runArchitectureCheck("0.4.0", "de") { args -> commands.add(args); bad }
            }
            assertEquals(1, commands.size)
        }
        for (bad in listOf(output(4), output(1, "{}"), output(1, "not JSON"))) {
            commands.clear()
            assertThrows(IllegalArgumentException::class.java) {
                CoreData.runArchitectureCheck("0.4.0", "de") { args ->
                    commands.add(args); if (commands.size == 1) output(0, fixture("capabilities")) else bad
                }
            }
            assertEquals(2, commands.size)
        }
    }

    @Test fun cancellationBetweenCapabilitiesAndLiveStopsFurtherProcesses() {
        var cancelled = false
        var calls = 0
        assertThrows(java.util.concurrent.CancellationException::class.java) {
            CoreData.runArchitectureCheck("0.4.0", "de", { cancelled }) {
                calls++; cancelled = true; output(0, fixture("capabilities"))
            }
        }
        assertEquals(1, calls)
        assertThrows(java.util.concurrent.CancellationException::class.java) {
            CoreData.runArchitectureCheck("0.4.0", "de", { true }) { error("must not run") }
        }
    }

    @Test fun invalidJsonAndCommandErrorsNeverExposeProcessOutput() {
        val secret = LocalProcess.Output(1, "PRIVATE_STDOUT", "PRIVATE_STDERR")
        assertEquals("Invalid Core Architecture JSON (exit 1)", assertThrows(IllegalArgumentException::class.java) { ReportParser.parse(secret.stdout, 1) }.message)
        assertEquals("Invalid Core Live JSON (exit 1)", assertThrows(IllegalArgumentException::class.java) { CoreData.parseLive(secret, "de") }.message)
        assertEquals("Core capabilities failed (exit 1)", assertThrows(IllegalArgumentException::class.java) { CoreData.selectLiveLocale(secret, "de") }.message)
        for (bad in listOf("{unquoted: 1}", "{'single':1}", "{} trailing", fixture("live.de") + " trailing"))
            assertThrows(IllegalArgumentException::class.java) { CoreData.parseLive(output(1, bad), "de") }
    }

    @Test fun retainsLiveProjectsAndLegacyProjectFieldAliases() {
        val doc = live()
        doc.getAsJsonObject("architecture").getAsJsonArray("projects").add(JsonParser.parseString("""{
            "id":"website","class":"App\\Project\\Website","description":"Website","namespace":"App\\Project",
            "directory":"src/Project","descriptor":"src/Project/Website.php","declared_modules":[],
            "modules":null,"hosts":["example.test"],"controllers":[],"entities":[]
        }"""))
        doc.getAsJsonObject("summary").addProperty("project_count", 1)
        val project = parse(doc).projects.single()
        assertEquals("src/Project/Website.php", project.descriptor)
        assertEquals(listOf("example.test"), project.hosts)
        assertNull(project.modules)
        val legacy = JsonParser.parseString(javaClass.getResource("/reports/private.json")!!.readText()).asJsonObject
        val legacyReport = ReportParser.parse(legacy.toString(), 1)
        assertEquals(legacy.getAsJsonArray("projects").size(), legacyReport.projects.size)
        legacyReport.projects.forEachIndexed { i, item ->
            assertEquals(legacy.getAsJsonArray("projects")[i].asJsonObject["descriptorFile"].asString, item.descriptor)
        }
        assertEquals("a", legacyReport.modules.first().id)
    }

    @Test fun oversizedIndexesCannotWrapToAnExistingFinding() {
        val doc = live()
        doc.getAsJsonObject("diagnostics").getAsJsonArray("findings")[0].asJsonObject.add("index", JsonParser.parseString("18446744073709551616"))
        assertThrows(IllegalArgumentException::class.java) { parse(doc) }
    }

    @Test fun completeDiagnosticsRequireEveryFindingToHaveOneReciprocalDiagnosis() {
        val doc = live()
        doc.getAsJsonObject("diagnostics").getAsJsonArray("findings")[0].asJsonObject.add("diagnosis_id", com.google.gson.JsonNull.INSTANCE)
        doc.getAsJsonObject("diagnostics").getAsJsonArray("diagnoses").remove(0)
        doc.getAsJsonObject("summary").addProperty("diagnosis_count", 0)
        assertThrows(IllegalArgumentException::class.java) { parse(doc) }
        doc.getAsJsonObject("export").addProperty("status", "partial")
        doc.getAsJsonObject("completeness").addProperty("diagnostics", "partial")
        assertNull(parse(doc, 3).findings.single().diagnosisId)
    }

    @Test fun partialDiagnosticsValidateTheMembersOfEveryEmittedGroup() {
        val source = javaClass.getResource("/core-data/contracts/live-unavailable-with-finding.json")!!.readText()
        val doc = JsonParser.parseString(source).asJsonObject
        assertEquals("fatal", parse(doc, 2, "en").diagnoses.single().severity)
        val mutations: List<(com.google.gson.JsonObject) -> Unit> = listOf(
            { it.getAsJsonArray("diagnoses")[0].asJsonObject.addProperty("severity", "error") },
            { it.getAsJsonArray("diagnoses")[0].asJsonObject.add("finding_indexes", com.google.gson.JsonArray()) },
            { it.getAsJsonArray("diagnoses")[0].asJsonObject.getAsJsonArray("rule_codes").set(0, com.google.gson.JsonPrimitive("other.rule")) },
            { it.getAsJsonArray("findings")[0].asJsonObject.add("diagnosis_id", com.google.gson.JsonNull.INSTANCE) },
            { it.getAsJsonArray("diagnoses")[0].asJsonObject.getAsJsonArray("details")[0].asJsonObject.addProperty("finding_index", 1) },
        )
        for (mutate in mutations) {
            val invalid = doc.deepCopy().apply { mutate(getAsJsonObject("diagnostics")) }
            assertThrows(IllegalArgumentException::class.java) { parse(invalid, 2, "en") }
        }
    }

    @Test fun liveRejectsMissingFingerprintPairAndContradictoryDomainEvidence() {
        val missingFingerprint = live().apply { getAsJsonObject("metadata").addProperty("fingerprint_version", 1) }
        assertThrows(IllegalArgumentException::class.java) { parse(missingFingerprint) }

        val source = javaClass.getResource("/core-data/contracts/live-unavailable-without-finding.json")!!.readText()
        val unavailable = JsonParser.parseString(source).asJsonObject
        val partialWithoutEvidence = unavailable.deepCopy().apply { getAsJsonObject("export").addProperty("status", "partial") }
        assertThrows(IllegalArgumentException::class.java) { parse(partialWithoutEvidence, 2, "en") }
        val unavailableWithEvidence = unavailable.deepCopy().apply { getAsJsonObject("completeness").addProperty("references", "complete") }
        assertThrows(IllegalArgumentException::class.java) { parse(unavailableWithEvidence, 2, "en") }
    }
}
