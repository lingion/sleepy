package com.lingion.sleepy.ui.screen.imports

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 排查全量包导出进度模型 (2026-09-21 用户: 导出必须有原子步骤进度+百分比,
 * 禁止无止境"正在生成"黑箱)。
 *
 * 锁: 步骤数/顺序=管线真实顺序、百分比单调、终态=100%、超时也推进。
 */
class DiagDumpProgressTest {

    @Test
    fun pipeline_declares_nine_atomic_stages_in_real_capture_order() {
        // 顺序 = JwImportActivity.exportDiagnosticDump 的真实管线:
        // JS 现抓三段 → 网络快照 → 网络重放 → 资源重取 → Cookie → 打包 → 保存分享
        assertEquals(
            listOf(
                "DomInventory", "Storage", "Links",
                "NetworkSnapshot", "NetworkReplay", "ResourceReplay",
                "Cookies", "ZipAssembly", "SaveShare",
            ),
            DumpStage.entries.map { it.name }
        )
    }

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
