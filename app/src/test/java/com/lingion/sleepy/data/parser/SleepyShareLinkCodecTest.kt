package com.lingion.sleepy.data.parser

import com.lingion.sleepy.data.entity.CourseEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SleepyShareLinkCodecTest {

    private val goldenBody = listOf(
        "#sleepy-v1",
        "T2026春季课表|2026-02-23|18|12|n=2",
        "Nd",
        "C高等数学|1|1-2|1-16|0|张教授|主楼201|#FF6750A4",
        "C计算机网络|3|3-4|1-16:2|0|李老师|实验楼B305|#FF00897B",
    ).joinToString("\n")

    private val goldenIv = byteArrayOf(
        0x00, 0x01, 0x02, 0x03, 0x04, 0x05,
        0x06, 0x07, 0x08, 0x09, 0x0a, 0x0b,
    )

    // Exact token produced by Sleepy Web (fflate deflateSync + WebCrypto AES-128-GCM)
    private val webGoldenToken =
        "AQABAgMEBQYHCAkKCyRY5DKQZuC1ZKNArdNtQZdNutgZIRM_vr5wy-UuxXk0bjGHbdYpAW9FoH6vwq9iucBGjSJFpIGckbMxaDiaEJZF35tuEMna0M08bwqyVEmyEEviRcpGrKq_33XmfXjz-5zdArGyZEGEZF5ATw03WWIZ21t3w5hMmV0mirEW5KSbU9la5K8FS0UVYJoo2FMsxISIiL7AnzI1qcxXfxbt_pFqj1R98n5NJ4ZQkZttSQjXrKv5uq_W_6PzIa9kQSE"

    @Test
    fun decodesWebProducedGoldenTokenExactly() {
        val decoded = SleepyShareLinkCodec.decodeToken(webGoldenToken)
        assertEquals(goldenBody, decoded)
    }

    @Test
    fun roundTripsScheduleLinkAndHidesPlaintext() {
        val courses = listOf(
            CourseEntity(
                id = 1,
                groupId = "g1",
                tableId = 1,
                courseName = "操作系统",
                teacher = "王老师",
                room = "计科楼101",
                day = 2,
                startNode = 1,
                step = 2,
                startWeek = 1,
                endWeek = 16,
                type = 0,
                color = "#FF6750A4",
            ),
        )
        val link = SleepyShareLinkCodec.encodeScheduleLink(
            tableName = "计算机科学2026春",
            startDate = "2026-02-23",
            maxWeek = 18,
            nodesPerDay = 12,
            timeJson = "",
            courses = courses,
        )
        assertTrue(link.startsWith("https://sleepy.is-my.app/preview/#share="))
        val token = SleepyShareLinkCodec.extractToken(link)!!
        assertTrue(token.matches(Regex("^[A-Za-z0-9_-]+$")))
        assertTrue(!token.contains("操作系统"))
        assertTrue(!token.contains("sleepy-v1"))

        val decoded = SleepyShareLinkCodec.decodeToken(token)
        assertTrue(decoded.startsWith("#sleepy-v1\n"))
        assertTrue(decoded.contains("操作系统"))
        assertTrue(decoded.contains("计科楼101"))
    }

    @Test
    fun producesFreshCiphertextEachTimeDueToRandomIv() {
        val t1 = SleepyShareLinkCodec.encodeToken(goldenBody)
        val t2 = SleepyShareLinkCodec.encodeToken(goldenBody)
        assertNotEquals(t1, t2)
        assertEquals(goldenBody, SleepyShareLinkCodec.decodeToken(t1))
        assertEquals(goldenBody, SleepyShareLinkCodec.decodeToken(t2))
    }

    @Test
    fun extractsTokenFromHashVariants() {
        assertEquals("abc_123-XYZ", SleepyShareLinkCodec.extractToken("https://sleepy.is-my.app/preview/#share=abc_123-XYZ"))
        assertEquals("abc_123-XYZ", SleepyShareLinkCodec.extractToken("https://sleepy.is-my.app/preview#share=abc_123-XYZ"))
        assertEquals("abc_123-XYZ", SleepyShareLinkCodec.extractToken("#/share=abc_123-XYZ"))
        assertNull(SleepyShareLinkCodec.extractToken("https://sleepy.is-my.app/preview/#/课表"))
    }

    @Test(expected = Exception::class)
    fun rejectsTamperedToken() {
        val token = SleepyShareLinkCodec.encodeToken(goldenBody, iv = goldenIv)
        val flipped = token.dropLast(1) + if (token.last() == 'A') 'B' else 'A'
        SleepyShareLinkCodec.decodeToken(flipped)
    }

    @Test
    fun printsAndVerifiesAndroidDeterministicGoldenToken() {
        val androidToken = SleepyShareLinkCodec.encodeToken(goldenBody, iv = goldenIv)
        println("ANDROID_GOLDEN_TOKEN=$androidToken")
        assertEquals(goldenBody, SleepyShareLinkCodec.decodeToken(androidToken))
    }
}
