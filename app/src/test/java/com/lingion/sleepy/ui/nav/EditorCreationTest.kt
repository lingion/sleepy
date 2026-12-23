package com.lingion.sleepy.ui.nav

import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorCreationTest {
    @Test
    fun repeatedStartAndBackInsertDeleteAndCloseOnceInOrder() = runBlocking {
        withTimeout(5_000) {
            val started = CompletableDeferred<Unit>()
            val inserted = CompletableDeferred<Long>()
            val discardStarted = CompletableDeferred<Long>()
            val discarded = CompletableDeferred<Unit>()
            val closed = CompletableDeferred<Unit>()
            val events = mutableListOf<String>()
            val creation = EditorCreation(
                scope = this,
                create = {
                    events += "insert started"
                    started.complete(Unit)
                    inserted.await().also { events += "insert finished" }
                },
                discard = { id ->
                    events += "delete started"
                    discardStarted.complete(id)
                    discarded.await()
                    events += "delete finished"
                },
            )

            val onClosed = {
                events += "parent revealed"
                closed.complete(Unit)
                Unit
            }
            repeat(3) { creation.start() }
            started.await()
            assertSame(EditorCreationState.Initializing, creation.state.value)
            repeat(3) { creation.discardAndClose(onClosed) }
            yield()
            assertFalse(closed.isCompleted)
            assertFalse(discardStarted.isCompleted)

            inserted.complete(42L)
            assertEquals(42L, discardStarted.await())
            assertFalse(closed.isCompleted)
            discarded.complete(Unit)
            closed.await()
            creation.discardAndClose(onClosed)
            yield()
            assertEquals(
                listOf("insert started", "insert finished", "delete started", "delete finished", "parent revealed"),
                events,
            )
        }
    }

    @Test
    fun failedCreationRemainsClosableWithoutDeletingAnUnrelatedRecord() = runBlocking {
        withTimeout(5_000) {
            val failure = IOException("Insert failed")
            val closed = CompletableDeferred<Unit>()
            var createCalls = 0
            var discardCalls = 0
            val creation = EditorCreation(
                scope = this,
                create = {
                    createCalls++
                    throw failure
                },
                discard = { discardCalls++ },
            )

            creation.start()
            val failed = creation.state.first { it is EditorCreationState.Failed } as EditorCreationState.Failed
            assertSame(failure, failed.cause)
            creation.start()
            creation.discardAndClose { closed.complete(Unit) }
            closed.await()
            assertEquals(1, createCalls)
            assertEquals(0, discardCalls)
        }
    }

    @Test
    fun backBeforeFirstFramePreventsADeferredStartFromInserting() = runBlocking {
        withTimeout(5_000) {
            val closed = CompletableDeferred<Unit>()
            var createCalls = 0
            var discardCalls = 0
            val creation = EditorCreation(
                scope = this,
                create = {
                    createCalls++
                    42L
                },
                discard = { discardCalls++ },
            )

            creation.discardAndClose { closed.complete(Unit) }
            creation.start()
            closed.await()
            creation.start()
            yield()
            assertTrue(closed.isCompleted)
            assertEquals(0, createCalls)
            assertEquals(0, discardCalls)
        }
    }

    @Test
    fun failedDeletionKeepsItsRecordIdAndRetriesCleanupBeforeClosing() = runBlocking {
        withTimeout(5_000) {
            val failure = IOException("Delete failed")
            val deletedIds = mutableListOf<Long>()
            val closed = CompletableDeferred<Unit>()
            var closeCalls = 0
            val creation = EditorCreation(
                scope = this,
                restoredId = 42L,
                create = { error("Cleanup retry must not insert another record") },
                discard = { id ->
                    deletedIds += id
                    if (deletedIds.size == 1) throw failure
                },
            )

            creation.discardAndClose { closeCalls++ }
            val failed = creation.state.first { it is EditorCreationState.Failed } as EditorCreationState.Failed
            assertSame(failure, failed.cause)
            assertEquals(0, closeCalls)
            creation.discardAndClose {
                closeCalls++
                closed.complete(Unit)
            }
            closed.await()
            assertEquals(listOf(42L, 42L), deletedIds)
            assertEquals(1, closeCalls)
        }
    }

    @Test
    fun saveCompletionSurvivesTheEditorScopeBeingCancelled() = runBlocking {
        withTimeout(5_000) {
            val write = CompletableDeferred<Unit>()
            val editorJob = Job(coroutineContext[Job])
            val editorScope = CoroutineScope(coroutineContext + editorJob)
            var editorCompletionCalled = false
            var discardCalls = 0
            val creation = EditorCreation(
                scope = this,
                restoredId = 42L,
                create = { error("Saving must reuse its record") },
                discard = { discardCalls++ },
            )

            assertTrue(creation.tryBeginSave())
            creation.trackSave(write)
            editorScope.launch {
                write.join()
                editorCompletionCalled = true
                creation.completeSave()
            }
            yield()
            assertEquals(EditorCreationState.Ready(42L), creation.state.value)
            editorJob.cancelAndJoin()
            write.complete(Unit)

            assertEquals(EditorCreationState.Saved(42L), creation.state.first { it is EditorCreationState.Saved })
            assertFalse(editorCompletionCalled)
            creation.discardAndClose { error("A saved record must not be discarded") }
            creation.completeSave()
            yield()
            assertEquals(EditorCreationState.Saved(42L), creation.state.value)
            assertEquals(0, discardCalls)
        }
    }

    @Test
    fun failedWriteUnlocksBackAndRetainsTheIdForDiscard() = runBlocking {
        withTimeout(5_000) {
            val write = CompletableDeferred<Unit>()
            val failure = IOException("Write failed")
            val closed = CompletableDeferred<Unit>()
            val discarded = mutableListOf<Long>()
            val creation = EditorCreation(
                scope = this,
                restoredId = 42L,
                create = { error("A failed write must not reinsert its record") },
                discard = { discarded += it },
            )

            assertTrue(creation.tryBeginSave())
            creation.trackSave(write)
            write.completeExceptionally(failure)
            // Job.join does not propagate the write failure. A stale page callback
            // must not convert that failed write into a successful save.
            write.join()
            creation.completeSave()
            val failed = creation.state.first { it is EditorCreationState.Failed } as EditorCreationState.Failed
            assertSame(failure, failed.cause)
            assertFalse(creation.tryBeginSave())
            creation.discardAndClose { closed.complete(Unit) }
            closed.await()
            assertEquals(listOf(42L), discarded)
        }
    }

    @Test
    fun acceptedSaveBlocksBackAndCompletesOnce() = runBlocking {
        withTimeout(5_000) {
            val creation = EditorCreation(
                scope = this,
                restoredId = 42L,
                create = { error("A restored record must not be inserted again") },
                discard = { error("A record being saved must not be discarded") },
            )
            val rejectClose = { error("A save must not close through back") }

            assertTrue(creation.tryBeginSave())
            repeat(3) { creation.discardAndClose(rejectClose) }
            assertFalse(creation.tryBeginSave())
            yield()
            assertEquals(EditorCreationState.Ready(42L), creation.state.value)
            repeat(2) { creation.completeSave() }
            assertEquals(EditorCreationState.Saved(42L), creation.state.value)
            assertFalse(creation.tryBeginSave())
            creation.discardAndClose(rejectClose)
            yield()
        }
    }

    @Test
    fun acceptedBackOnARestoredRecordBlocksSavingDuringAndAfterDeletion() = runBlocking {
        withTimeout(5_000) {
            val discardStarted = CompletableDeferred<Long>()
            val deletionAllowed = CompletableDeferred<Unit>()
            val closed = CompletableDeferred<Unit>()
            val creation = EditorCreation(
                scope = this,
                restoredId = 73L,
                create = { error("A restored record must not be inserted again") },
                discard = { id ->
                    discardStarted.complete(id)
                    deletionAllowed.await()
                },
            )

            assertEquals(EditorCreationState.Ready(73L), creation.state.value)
            repeat(3) { creation.start() }
            yield()
            creation.discardAndClose { closed.complete(Unit) }
            assertFalse(creation.tryBeginSave())
            assertEquals(73L, discardStarted.await())
            assertFalse(creation.tryBeginSave())
            assertFalse(closed.isCompleted)
            deletionAllowed.complete(Unit)
            closed.await()
            assertFalse(creation.tryBeginSave())
        }
    }
}
