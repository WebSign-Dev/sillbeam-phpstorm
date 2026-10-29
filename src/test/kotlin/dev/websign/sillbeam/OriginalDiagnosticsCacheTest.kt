package dev.websign.sillbeam

import org.junit.Assert.*
import org.junit.Test

class OriginalDiagnosticsCacheTest {
    private fun publish(store: SnapshotStore): Snapshot {
        store.publish(store.invalidate(), Report(true, true, emptyList()), emptyMap())
        return store.current!!
    }
    @Test fun oneDemandPerSnapshotAndVerbatimText() {
        val store = SnapshotStore(); val owner = publish(store)
        val cache = OriginalDiagnosticsCache(store)
        assertTrue(cache.begin(owner))
        assertFalse(cache.begin(owner))
        val original = "  source stdout\n\n<literal> & \\ exact\n"
        assertTrue(cache.complete(owner, original, 42))
        assertEquals(original, cache.view.text)
        assertEquals(42L, cache.view.durationMs)
        assertFalse(cache.begin(owner))
    }
    @Test fun staleCompletionsCannotSurviveEditsOrNewRuns() {
        val store = SnapshotStore(); val old = publish(store)
        val cache = OriginalDiagnosticsCache(store)
        cache.begin(old)
        store.invalidate()
        assertEquals(OriginalPhase.NOT_LOADED, cache.view.phase)
        assertFalse(cache.complete(old, "old stdout", 10))
        val next = publish(store)
        assertFalse(cache.begin(old))
        assertTrue(cache.begin(next))
        assertTrue(cache.complete(next, "new stdout", 20))
        assertEquals("new stdout", cache.view.text)
    }
    @Test fun errorHasNoOldTextAndCanBeRetried() {
        val store = SnapshotStore(); val owner = publish(store)
        val cache = OriginalDiagnosticsCache(store)
        cache.begin(owner)
        assertTrue(cache.fail(owner, "timeout"))
        assertEquals(OriginalPhase.ERROR, cache.view.phase)
        assertEquals("", cache.view.text)
        assertTrue(cache.begin(owner))
        assertTrue(cache.complete(owner, "retry stdout", 20))
    }
    @Test fun obsoleteCliScanCannotInvalidateTheReplacementAnalysisToken() {
        val store = SnapshotStore()
        val scanned = publish(store)
        // A save arrives while the original CLI's source scan is in progress.
        val replacementToken = store.invalidate()
        assertFalse(store.invalidateIfCurrent(scanned))
        assertTrue(store.publish(replacementToken, Report(true, true, emptyList()), emptyMap()))
        val replacement = store.current!!
        assertFalse(store.invalidateIfCurrent(scanned))
        assertSame(replacement, store.current)
        assertTrue(store.invalidateIfCurrent(replacement))
        assertNull(store.current)
    }

}
