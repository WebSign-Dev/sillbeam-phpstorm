package dev.websign.sillbeam

import org.junit.Assert.*
import org.junit.Test
import java.util.Locale
import java.util.ResourceBundle

class ArchitecturePresentationTest {
    @Test fun statesDistinguishStaleCancellationConfigurationAndIncompleteEvidence() {
        val valid = Snapshot(Report(true, true, emptyList()), emptyMap())
        val cases = mapOf(
            "Not installed: Core not installed" to ArchitecturePhase.MISSING,
            "Execution error: Unsupported Core version: 0.2.0" to ArchitecturePhase.UNSUPPORTED,
            "Execution error: Configure a local PHP interpreter" to ArchitecturePhase.CONFIGURATION,
            "Ready" to ArchitecturePhase.READY,
            "Analysis running" to ArchitecturePhase.RUNNING,
            "Ready — cancelled" to ArchitecturePhase.CANCELLED,
            "Stale — changes pending save" to ArchitecturePhase.STALE,
            "Ready — source files changed during analysis; save or run again" to ArchitecturePhase.STALE,
            "Execution error: timed out" to ArchitecturePhase.ERROR,
        )
        for ((status, expected) in cases) assertEquals(status, expected, ArchitecturePresentation.from(status, null).phase)
        assertEquals(ArchitecturePhase.VALID, ArchitecturePresentation.from("", valid).phase)
        assertEquals(ArchitecturePhase.VIOLATIONS, ArchitecturePresentation.from("", valid.copy(report = Report(false, true, emptyList()))).phase)
        assertEquals(ArchitecturePhase.INCOMPLETE, ArchitecturePresentation.from("", valid.copy(report = Report(false, false, emptyList()))).phase)
        assertEquals(ArchitecturePhase.STALE, ArchitecturePresentation.from("Stale — changes pending save", valid).phase)
    }
    @Test fun englishFallbackAndGermanChromeCoverTheSameKeysWithoutTranslatingCore() {
        val base = ResourceBundle.getBundle("messages.SillbeamBundle", Locale.ROOT)
        val german = ResourceBundle.getBundle("messages.SillbeamBundle", Locale.GERMAN)
        assertEquals(base.keySet(), german.keySet())
        assertEquals("Run Check", base.getString("run"))
        assertEquals("Prüfen", german.getString("run"))
        val unknownLocale = ResourceBundle.getBundle("messages.SillbeamBundle", Locale.forLanguageTag("zz"))
        assertEquals(base.getString("state.stale"), unknownLocale.getString("state.stale"))
        val original = "Original Core message <Target> & details"
        val finding = Finding("future.rule", "error", original, null, null, "Original Core hint")
        assertTrue(DiagnosticsPresentation.explanation(finding).contains(original))
        assertTrue(DiagnosticsPresentation.tooltip(finding).contains("Original Core message &lt;Target&gt; &amp; details"))
    }
}
