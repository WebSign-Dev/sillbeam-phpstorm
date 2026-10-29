package dev.websign.sillbeam

/** An opaque Core document, never interpreted as plugin-owned diagnosis objects. */
enum class OriginalPhase { NOT_LOADED, LOADING, READY, ERROR }
data class OriginalView(
    val owner: Snapshot? = null,
    val phase: OriginalPhase = OriginalPhase.NOT_LOADED,
    val text: String = "",
    val durationMs: Long? = null,
    val error: String? = null,
)
class OriginalDiagnosticsCache(private val snapshots: SnapshotStore) {
    private var value = OriginalView()
    val view: OriginalView @Synchronized get() = value.takeIf { it.owner != null && it.owner === snapshots.current } ?: OriginalView()
    @Synchronized fun begin(owner: Snapshot): Boolean {
        if (snapshots.current !== owner) return false
        if (value.owner === owner && value.phase in setOf(OriginalPhase.LOADING, OriginalPhase.READY)) return false
        value = OriginalView(owner, OriginalPhase.LOADING)
        return true
    }
    @Synchronized fun complete(owner: Snapshot, text: String, durationMs: Long): Boolean {
        if (snapshots.current !== owner) return false
        value = OriginalView(owner, OriginalPhase.READY, text, durationMs)
        return true
    }
    @Synchronized fun fail(owner: Snapshot, error: String): Boolean {
        if (snapshots.current !== owner) return false
        value = OriginalView(owner, OriginalPhase.ERROR, error = error)
        return true
    }
    @Synchronized fun invalidate() { value = OriginalView() }
}
