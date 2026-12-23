package com.lingion.sleepy.ui.screen.imports

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 排查包导出的进度条:每完成一步都要前进,全部完成时是百分之百。 */
class DiagDumpProgressTest {
    @Test
    fun percentageTracksCompletedStages() {
        val stages = DumpStage.entries
        assertEquals(0, DiagDumpProgress(stages.first(), 0).percent)
        var last = 0
        stages.forEachIndexed { index, stage ->
            val percent = DiagDumpProgress(stage, index + 1).percent
            assertTrue("$stage must advance progress", percent > last)
            last = percent
        }
        assertEquals(100, last)
    }
}
