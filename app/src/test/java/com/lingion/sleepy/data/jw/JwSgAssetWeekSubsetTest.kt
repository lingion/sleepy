package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Test

/** 桥接脚本给出的任意离散周次集合，压缩成周段和单双周之后必须能原样展开回来。 */
class JwSgAssetWeekSubsetTest {
    @Test fun everySubsetOfNineWeeksSurvives() {
        for (mask in 1 until (1 shl 9)) {
            val weeks = (1..9).filter { mask and (1 shl (it - 1)) != 0 }
            assertEquals("$weeks", meetings("实验", "", "", weeks, 1, 1..2),
                JwSgAssetParser("""[{"name":"实验","day":1,"startSection":1,"endSection":2,"weeks":$weeks}]""").generateCourseList().occurrences().distinct())
        }
    }
}
