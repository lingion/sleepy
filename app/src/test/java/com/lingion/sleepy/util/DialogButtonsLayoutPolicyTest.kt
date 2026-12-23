package com.lingion.sleepy.util

import org.junit.Assert.assertEquals
import org.junit.Test

/** 弹窗按钮：一行放得下才横排，放不下就竖排，文字必须完整。按 14sp 汉字宽 14dp 估算。 */
class DialogButtonsLayoutPolicyTest {
    @Test
    fun row_isUsedOnlyWhenEveryLabelFits() {
        for ((case, expected) in listOf(
            // 用户报障原样：4、7、7 个字放进 280dp 会被截断
            (listOf("继续导入", "退出并保留草稿", "退出并删除草稿") to 280f) to false,
            // 两键各 60dp 加间距 8dp，恰好 128dp
            (listOf("取消", "确定") to 128f) to true,
            (listOf("取消", "确定") to 127f) to false,
            (emptyList<String>() to 0f) to true,
        )) {
            assertEquals("$case", expected, DialogActionsLayoutPolicyBridge.fit(case.first, case.second))
        }
    }

    @Test
    fun weights_followRequiredWidthsAndSumToOne() {
        // 两字需要 60dp，七字需要 130dp
        val weights = DialogButtonsLayoutPolicy.normalizedWeights(listOf("取消", "退出并保留草稿"), 14f)
        assertEquals(60f / 190f, weights[0], 0.0001f)
        assertEquals(130f / 190f, weights[1], 0.0001f)
    }
}
