package com.lingion.sleepy.ui.screen.imports

import org.junit.Assert.assertEquals
import org.junit.Test

/** 退出导入:没有在导入就直接退出;导入中先确认,继续、留草稿、删草稿三种选择各走各的。 */
class JwImportExitStateTest {
    @Test
    fun `exit asks first while importing and follows the chosen action`() {
        val active = ExitDraftState(activeImport = true)
        val asking = active.copy(confirmationVisible = true)
        fun choose(choice: ExitDraftChoice) = ExitDraftEvent.Choose(choice)
        for ((state, event, expected) in listOf(
            Triple(ExitDraftState(), ExitDraftEvent.RequestExit, ExitDraftState() to ExitDraftOutcome.FinishDirectly),
            Triple(active, ExitDraftEvent.RequestExit, asking to ExitDraftOutcome.None),
            Triple(asking, choose(ExitDraftChoice.Continue), active to ExitDraftOutcome.None),
            Triple(asking, choose(ExitDraftChoice.KeepDraft), active to ExitDraftOutcome.KeepDraft),
            Triple(asking, choose(ExitDraftChoice.DeleteDraft), active to ExitDraftOutcome.DeleteDraft),
        )) assertEquals("$state $event", expected, reduceExitDraftState(state, event).let { it.state to it.outcome })
    }
}
