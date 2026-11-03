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
        val request = cache.begin(owner)!!
        assertNull(cache.begin(owner))
        val original = "  source stdout\n\n<literal> & \\ exact\n"
        assertTrue(cache.complete(request, original, 42))
        assertEquals(original, cache.view.text)
        assertEquals(42L, cache.view.durationMs)
        assertNull(cache.begin(owner))
    }
    @Test fun staleCompletionsCannotSurviveEditsOrNewRuns() {
        val store = SnapshotStore(); val old = publish(store)
        val cache = OriginalDiagnosticsCache(store)
        val request = cache.begin(old)!!
        store.invalidate()
        assertEquals(OriginalPhase.NOT_LOADED, cache.view.phase)
        assertFalse(cache.complete(request, "old stdout", 10))
        val next = publish(store)
        assertNull(cache.begin(old))
        val nextRequest = cache.begin(next)!!
        assertTrue(cache.complete(nextRequest, "new stdout", 20))
        assertEquals("new stdout", cache.view.text)
    }
    @Test fun errorHasNoOldTextAndCanBeRetried() {
        val store = SnapshotStore(); val owner = publish(store)
        val cache = OriginalDiagnosticsCache(store)
        val request = cache.begin(owner)!!
        assertTrue(cache.fail(request, "timeout"))
        assertEquals(OriginalPhase.ERROR, cache.view.phase)
        assertEquals("", cache.view.text)
        val retry = cache.begin(owner)!!
        assertTrue(cache.complete(retry, "retry stdout", 20))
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

    @Test fun lateFailureMustNotOverwriteTheSuccessfulRetryForTheSameSnapshot() {
        val store = SnapshotStore(); val owner = publish(store)
        val cache = OriginalDiagnosticsCache(store)
        val first = cache.begin(owner)!!
        assertTrue(cache.fail(first, "first failed"))
        val retry = cache.begin(owner)!!
        assertFalse(cache.complete(first, "obsolete result while retry is loading", 1))
        assertFalse(cache.fail(first, "obsolete error while retry is loading"))
        assertTrue(cache.isCurrent(retry))
        assertTrue(cache.complete(retry, "successful retry", 1))
        assertFalse("Late old callbacks must not change the retry", cache.fail(first, "late old failure"))
        assertEquals("successful retry", cache.view.text)
    }

    @Test fun cancellationRetainsSnapshotAndRejectsEveryOldAttemptAcrossImmediateRetries() {
        val store = SnapshotStore(); val owner = publish(store)
        val cache = OriginalDiagnosticsCache(store)
        val first = cache.begin(owner)!!
        assertTrue(cache.cancel())
        assertSame(owner, store.current)
        assertEquals(OriginalPhase.CANCELLED, cache.view.phase)
        assertFalse(cache.isCurrent(first))
        assertFalse(cache.complete(first, "late completed output", 1))
        assertFalse(cache.fail(first, "late failure"))
        val second = cache.begin(owner)!!
        assertNotEquals(first.generation, second.generation)
        assertFalse(cache.complete(first, "old output during retry", 1))
        assertTrue(cache.isCurrent(second))
        assertTrue(cache.complete(second, "retry output", 2))
        assertFalse(cache.cancel())
        assertFalse(cache.fail(second, "error after successful completion"))
        assertSame(owner, store.current)
        assertEquals(OriginalPhase.READY, cache.view.phase)
        assertEquals("retry output", cache.view.text)
    }
    @Test fun invalidationAndQueuedCancellationNeverLeaveALoadingAttemptActive() {
        val store = SnapshotStore(); val owner = publish(store)
        val cache = OriginalDiagnosticsCache(store)
        val queued = cache.begin(owner)!!
        cache.cancel()
        assertFalse(cache.isCurrent(queued))
        val next = cache.begin(owner)!!
        store.invalidate(); cache.invalidate()
        assertFalse(cache.isCurrent(next))
        assertFalse(cache.complete(next, "stale", 1))
        assertEquals(OriginalPhase.NOT_LOADED, cache.view.phase)
        val replacement = publish(store)
        val fresh = cache.begin(replacement)!!
        assertTrue(cache.complete(fresh, "fresh", 1))
    }

}
