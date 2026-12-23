package com.lingion.sleepy.data.jw

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Test

/** 多个定位来源并行:第一个合格结果胜出,其余立即取消。 */
class SchoolLocationLookupTest {

    private val index = SchoolBoundaryFixture.parse("""{"areas":[
        {"name":"A","polygons":[[[[0,0],[1,0],[1,1],[0,1],[0,0]]]]}]}""")
    private val sample = SchoolLocationFix(0.5, 0.5, 30.0, 0)

    private suspend fun find(cached: List<SchoolLocationFix> = emptyList(), locate: suspend (String) -> SchoolLocationFix?) =
        SchoolLocationLookup.findCity(SchoolLocationMode.PRECISE, listOf("gps", "network"), cached, { index }, locate)

    @Test
    fun `a qualified network fix or cache wins and cancels GPS`() = runBlocking {
        val cancelled = mutableListOf<String>()
        val live = withTimeout(2_000) {
            find { provider ->
                if (provider == "network") sample
                else try { awaitCancellation() } finally { cancelled += provider }
            }
        }
        assertEquals(SchoolLocationState.Ready("A"), live)
        assertEquals(listOf("gps"), cancelled)
        assertEquals(SchoolLocationState.Ready("A"), withTimeout(2_000) { find(listOf(sample)) { awaitCancellation() } })
    }

    @Test
    fun `a fast inaccurate or stale fix cannot beat a slower precise one`() = runBlocking {
        val networkReturned = CompletableDeferred<Unit>()
        val result = find(listOf(sample.copy(ageNanos = 60_000_000_000))) { provider ->
            if (provider == "network") {
                networkReturned.complete(Unit)
                sample.copy(accuracyMeters = 5_000.0)
            } else {
                networkReturned.await()
                sample
            }
        }
        assertEquals(SchoolLocationState.Ready("A"), result)
    }

    @Test
    fun `approximate permission never starts GPS`() = runBlocking {
        val requested = mutableListOf<String>()
        val state = SchoolLocationLookup.findCity(SchoolLocationMode.APPROXIMATE, listOf("gps", "network"), emptyList(), { index }) {
            requested += it
            sample
        }
        assertEquals(SchoolLocationState.Ready("A") to listOf("network"), state to requested)
    }

    @Test
    fun `leaving the page cancels every pending provider`() = runBlocking {
        val started = CompletableDeferred<Unit>()
        var starts = 0
        var cancellations = 0
        val job = launch {
            find {
                if (++starts == 2) started.complete(Unit)
                try { awaitCancellation() } finally { cancellations++ }
            }
        }
        withTimeout(2_000) { started.await() }
        job.cancelAndJoin()
        assertEquals(2, cancellations)
    }

    @Test
    fun `failures distinguish outside, imprecise and missing fixes`() = runBlocking {
        for ((fix, expected) in listOf(
            sample.copy(latitude = 20.0) to SchoolLocationState.Unavailable,
            sample.copy(accuracyMeters = 5_000.0) to SchoolLocationState.AccuracyInsufficient,
            sample.copy(longitude = 0.999, accuracyMeters = 500.0) to SchoolLocationState.AccuracyInsufficient,
            null to SchoolLocationState.PositionUnavailable,
        )) assertEquals("$fix", expected, find { fix })
    }
}
