package dev.websign.sillbeam

/** UI states only. Core findings and the opaque diagnostic document remain authoritative. */
enum class ArchitecturePhase { MISSING, UNSUPPORTED, CONFIGURATION, READY, RUNNING, VALID, VIOLATIONS, INCOMPLETE, CANCELLED, STALE, ERROR, TRUST_REQUIRED, SELECT_APPLICATION, DISCOVERING }
data class ArchitecturePresentation(val phase: ArchitecturePhase, val title: String, val detail: String) {
    companion object {
        fun from(status: String, snapshot: Snapshot?): ArchitecturePresentation {
            val phase = when {
                status.startsWith("Trust this project") -> ArchitecturePhase.TRUST_REQUIRED
                status.startsWith("Select a Sillbeam") -> ArchitecturePhase.SELECT_APPLICATION
                status.startsWith("Looking for Sillbeam") -> ArchitecturePhase.DISCOVERING
                status.startsWith("Analysis running") -> ArchitecturePhase.RUNNING
                status.startsWith("Ready — cancelled") -> ArchitecturePhase.CANCELLED
                status.startsWith("Ready — source files changed") || status.startsWith("Ready — changes pending") || status.startsWith("Ready — waiting for typing pause") || status.startsWith("Stale") -> ArchitecturePhase.STALE
                status.contains("Unsupported Core version") -> ArchitecturePhase.UNSUPPORTED
                status.startsWith("Not installed") -> ArchitecturePhase.MISSING
                status.startsWith("Execution error") && (status.contains("interpreter", true) || status.contains("bin/console")) -> ArchitecturePhase.CONFIGURATION
                status.startsWith("Execution error") -> ArchitecturePhase.ERROR
                snapshot != null && !snapshot.report.hasCompleteEvidence -> ArchitecturePhase.INCOMPLETE
                snapshot?.report?.valid == true -> ArchitecturePhase.VALID
                snapshot != null -> ArchitecturePhase.VIOLATIONS
                else -> ArchitecturePhase.READY
            }
            val title = when {
                phase == ArchitecturePhase.INCOMPLETE && snapshot?.report?.complete == true ->
                    SillbeamBundle.message(if (snapshot.report.valid) "state.partial_valid" else "state.partial_violations")
                else -> SillbeamBundle.message("state.${phase.name.lowercase()}")
            }
            val detail = when (phase) {
                ArchitecturePhase.SELECT_APPLICATION -> SillbeamBundle.message("state.select_application.detail")
                else -> status.takeUnless { it == "Ready" || it == "Analysis running" } ?: ""
            }
            return ArchitecturePresentation(phase, title, detail)
        }
    }
}
