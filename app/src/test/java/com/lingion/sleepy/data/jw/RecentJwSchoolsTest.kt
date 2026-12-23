package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Test

/** 最近导入的学校:最新在前、去重、最多三所,目录里已删除的不显示。 */
class RecentJwSchoolsTest {
    @Test
    fun `history keeps the three most recent distinct schools`() {
        for ((history, imported, expected) in listOf(
            Triple(listOf("A", "B", "C"), "B", listOf("B", "A", "C")),
            Triple(listOf("A", "B", "C", "D"), "E", listOf("E", "A", "B")),
            Triple(listOf("A", "A"), "A", listOf("A")),
            Triple(listOf("A", "B"), " ", listOf("A", "B")),
        )) assertEquals("$history + $imported", expected, RecentJwSchools.merge(history, imported))
        assertEquals(listOf("A", "B", "C"), RecentJwSchools.sanitize(listOf("", "A", "A", "  ", "B", "C", "D")))

        val schools = listOf("A", "B", "C", "D").map { JwSchoolInfo("X", it, catalogId = it) }
        assertEquals(listOf("C", "A"), RecentJwSchools.resolve(listOf("C", "已下架", "A"), schools).map { it.name })
        assertEquals(listOf("D", "C", "B"), RecentJwSchools.resolve(listOf("D", "C", "B", "A"), schools).map { it.name })
    }
}
