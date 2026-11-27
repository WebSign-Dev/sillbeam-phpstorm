package dev.websign.sillbeam

import com.google.gson.JsonParser
import org.junit.Assert.*
import org.junit.Test

class CoreDiagnosisPresentationTest {
    private fun data() = CoreData.parseLive(LocalProcess.Output(1, javaClass.getResource("/core-data/live.de.json")!!.readText(), ""), "de").coreData!!
    @Test fun projectsTheOfficialFixtureWithoutInventingSolutionsOrChangingFindingIdentity() {
        val group = CoreDiagnosisPresentation.present(data()).single()
        assertEquals("D1", group.id)
        assertEquals("Nicht deklarierte Modulabhängigkeit", group.title)
        assertEquals(listOf("billing", "catalog"), group.modules)
        assertEquals("R1", group.resolution!!.id)
        assertEquals(listOf("Prüfe die benötigte Abhängigkeitsrichtung.", "Deklariere die direkte Modulabhängigkeit im Billing-Descriptor."), group.resolution.steps)
        assertEquals(listOf("src/Module/Billing/BillingModule.php", "src/Module/Catalog/CatalogModule.php"), group.files)
        assertEquals(0L, group.findings.single().index)
        assertEquals(42L, group.findings.single().location!!.line)
        assertEquals("observed_reference", group.basis)
    }
    @Test fun selectsFirstUsableResolutionOnlyInExportedLocaleAndKeepsEveryStep() {
        val core = data()
        val original = core.diagnostics.diagnoses.single()
        val resolution = original.resolutions.single()
        val changed = original.copy(resolutions = listOf(
            resolution.copy(id = "english-only", translations = mapOf("en" to CoreResolutionTranslation(listOf("English")))),
            resolution.copy(id = "empty", translations = mapOf("de" to CoreResolutionTranslation(listOf(" ")))),
            resolution.copy(id = "chosen", translations = mapOf("de" to CoreResolutionTranslation(listOf("First", "", "Third")))), resolution))
        val group = CoreDiagnosisPresentation.present(core.copy(diagnostics = core.diagnostics.copy(diagnoses = listOf(changed)))).single()
        assertEquals("chosen", group.resolution!!.id)
        assertEquals(listOf("First", "", "Third"), group.resolution.steps)
        assertNull(CoreDiagnosisPresentation.present(core.copy(diagnostics = core.diagnostics.copy(diagnoses = listOf(changed.copy(resolutions = emptyList()))))).single().resolution)
    }
    @Test fun removesOnlyExactRepeatedContextAndRetainsAmbiguousModuleIdentities() {
        val core = data()
        val diagnosis = core.diagnostics.diagnoses.single()
        val text = diagnosis.translations.getValue("de")
        val changed = diagnosis.copy(translations = mapOf("de" to text.copy(caution = text.impact)), details = diagnosis.details.map {
            it.copy(translations = mapOf("de" to CoreDetailTranslation(text.problem, text.impact)))
        })
        val duplicated = core.architecture.modules.map { it.copy(id = "same") }
        val group = CoreDiagnosisPresentation.present(core.copy(architecture = core.architecture.copy(modules = duplicated), diagnostics = core.diagnostics.copy(diagnoses = listOf(changed)))).single()
        assertEquals(changed.modules, group.modules)
        assertEquals(text.impact, group.caution)
        assertNull(group.impact)
        assertNull(group.findings.single().detail!!.problem)
        assertNull(group.findings.single().detail!!.impact)
        assertEquals(diagnosis.descriptors, group.descriptors)
        assertEquals(diagnosis.ruleCodes, group.ruleCodes)
    }
}
