package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Test

/** 单双周与起止周冲突时起点后移;终点不得落在起点之前("6-6 周(单)" 曾得到 7 到 6)。 */
class JwParityTest {
    @Test
    fun `range starts on the first matching week and never inverts`() {
        for ((input, expected) in listOf(
            Triple(3, 16, 0) to (3 to 16),
            Triple(2, 15, 1) to (3 to 15),
            Triple(3, 15, 1) to (3 to 15),
            Triple(1, 16, 2) to (2 to 16),
            Triple(2, 16, 2) to (2 to 16),
            Triple(6, 6, 1) to (7 to 7),
            Triple(5, 5, 2) to (6 to 6),
        )) assertEquals("$input", expected, JwParity.adjustedRange(input.first, input.second, input.third))
    }
}
