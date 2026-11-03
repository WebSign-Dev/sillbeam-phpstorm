package dev.websign.sillbeam

/** An opaque Core document, never interpreted as plugin-owned diagnosis objects. */
enum class OriginalPhase { NOT_LOADED, LOADING, READY, ERROR, CANCELLED }
data class OriginalView(
    val owner: Snapshot? = null,
    val phase: OriginalPhase = OriginalPhase.NOT_LOADED,
    val text: String = "",
    val durationMs: Long? = null,
    val error: String? = null,
)
/** Identity belongs to one load attempt, including retries of the same snapshot. */
class OriginalRequest internal constructor(val owner: Snapshot, val generation: Long)

class OriginalDiagnosticsCache(private val snapshots: SnapshotStore) {
    private var value = OriginalView()
    private var generation = 0L
    private var active: OriginalRequest? = null
    val view: OriginalView @Synchronized get() = value.takeIf { it.owner != null && it.owner === snapshots.current } ?: OriginalView()
    @Synchronized fun begin(owner: Snapshot): OriginalRequest? {
        if (snapshots.current !== owner) return null
        if (value.owner === owner && value.phase in setOf(OriginalPhase.LOADING, OriginalPhase.READY)) return null
        val request = OriginalRequest(owner, ++generation)
        active = request
        value = OriginalView(owner, OriginalPhase.LOADING)
        return request
    }
    @Synchronized fun isCurrent(request: OriginalRequest): Boolean =
        active === request && snapshots.current === request.owner && value.phase == OriginalPhase.LOADING

    @Synchronized fun complete(request: OriginalRequest, text: String, durationMs: Long): Boolean {
        if (!isCurrent(request)) return false
        active = null
        value = OriginalView(request.owner, OriginalPhase.READY, text, durationMs)
        return true
    }
    @Synchronized fun fail(request: OriginalRequest, error: String): Boolean {
        if (!isCurrent(request)) return false
        active = null
        value = OriginalView(request.owner, OriginalPhase.ERROR, error = error)
        return true
    }
    @Synchronized fun cancel(): Boolean {
        val request = active ?: return false
        if (!isCurrent(request)) return false
        active = null
        value = OriginalView(request.owner, OriginalPhase.CANCELLED)
        return true
    }
    @Synchronized fun invalidate() { active = null; value = OriginalView() }
}
