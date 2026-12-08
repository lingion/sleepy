package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 2026-09 211 批量收录：EAMS5 (supwisdom 新版) 前缀自适应。
 *
 * 背景：合工大 = /eams5-student/for-std/...；安徽大学 / 矿大北京实测 =
 * /student/for-std/...（survey 211-survey.md A 档）。fetch JS 与 Kotlin
 * 推断逻辑共用同一前缀常量，前缀写死会让新增校 0 课。
 */
class Eams5PathPrefixTest {
    @Test fun deployedPathsAndUnknownEntriesResolveTheirFetchPrefix() {
        val cases = listOf(
            "https://jxglstu.hfut.edu.cn/" to "/eams5-student",
            "https://jxglstu.hfut.edu.cn/eams5-student/for-std/course-table" to "/eams5-student",
            "https://jw.ahu.edu.cn/student/for-std/course-table" to "/student",
            "https://jwxt.cumtb.edu.cn/student/for-std/course-table" to "/student",
            "" to "/eams5-student",
            "https://example.com/" to "/eams5-student",
        )
        for ((url, expected) in cases) {
            assertEquals(url, expected, eams5PathPrefixFor(url))
        }
    }
}
