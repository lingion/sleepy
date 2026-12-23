package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Test

class JwSchoolNodeRangesTest {
    @Test
    fun `explicit nodes keep holes and one invalid coordinate rejects the arrangement`() {
        for ((raw, expected) in listOf(
            "31-32,60" to listOf(31 to 32, 60 to 60),
            "3-5,1-3,10-11,9,3" to listOf(1 to 5, 9 to 11),
            "1-2147483647,2-3" to listOf(1 to Int.MAX_VALUE),
            "2147483647" to listOf(Int.MAX_VALUE to Int.MAX_VALUE),
        ) + listOf("0", "3-2", "-1", "1,", "1,bad", "1.5", "2147483648").map { it to emptyList() }) {
            assertEquals(raw, expected, schoolNodeRanges(raw))
        }
    }
}
