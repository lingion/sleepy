package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Test

/** 学校搜索:校名、别名、首字母和全拼都能命中,别名完全相同的排在最前。 */
class SchoolSearchIndexTest {
    @Test
    fun `search supports every key and ranks an exact alias first`() {
        val pku = JwSchoolInfo("B", "北京大学", status = JwSchoolInfo.STATUS_PENDING, aliases = listOf("PKU", "北大"),
            sortKeyFull = "beijingdaxue", catalogId = "one")
        val graduate = pku.copy(name = "北京大学 - 研究生", catalogId = "two")
        val numbered = listOf(12, 1).map { JwSchoolInfo("T", "测试学校$it", aliases = listOf("school$it"), catalogId = "test:$it") }
        val all = listOf(pku, graduate) + numbered
        val index = SchoolSearchIndex(all)
        for (query in listOf("北京", " pKu ", "北大", "bjdx", "beijingdaxue")) assertEquals(query, listOf(pku, graduate), index.search(query))
        for ((query, expected) in mapOf("研究生" to listOf(graduate), "school1" to numbered.reversed(), "missing" to emptyList(), " " to all)) {
            assertEquals(query, expected, index.search(query))
        }
    }
}
