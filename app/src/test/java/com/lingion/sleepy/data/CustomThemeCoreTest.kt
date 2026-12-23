package com.lingion.sleepy.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 自定义主题的存储格式、容错与增删改;SharedPreferences 门面不含逻辑。 */
class CustomThemeCoreTest {
    private val sample = CustomTheme(
        id = "11111111-2222-3333-4444-555555555555",
        name = "主题 1",
        primary = "#AABBCC",
        secondary = "#112233",
        tertiary = "#445566",
        surfaceHue = 120.0,
        surfaceChroma = 4.0,
        createdAt = 1700000000L
    )
    private val other = sample.copy(id = "aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee", name = "主题 2")

    @Test
    fun storedJsonRoundTripsWithStableFieldNames() {
        val json = CustomThemeCore.toJson(listOf(sample, other))
        assertEquals(listOf(sample, other), CustomThemeCore.parse(json))
        // 字段名是跨版本存储契约:改名会让老用户的主题全部丢失。
        val stored = """[{"id":"${sample.id}","name":"主题 1","primary":"#AABBCC","secondary":"#112233",
            "tertiary":"#445566","surfaceHue":120.0,"surfaceChroma":4.0,"createdAt":1700000000}]"""
        assertEquals(listOf(sample), CustomThemeCore.parse(stored))
    }

    @Test
    fun damagedDataLosesOnlyTheDamagedRows() {
        for (text in listOf("{not json", "", "null", """{"id":"x"}""")) assertEquals(text, 0, CustomThemeCore.parse(text).size)
        val colors = """"primary":"#AABBCC","secondary":"#112233","tertiary":"#445566""""
        val parsed = CustomThemeCore.parse(
            """[{"id":"a","name":"旧版",$colors},{"name":"缺 id",$colors},{"id":"b","name":"也好",$colors,"surfaceHue":120.0,"surfaceChroma":4.0,"createdAt":3}]""",
        )
        assertEquals(
            "旧版缺少的字段用默认值补齐",
            listOf(listOf("a", 265.0, 8.0, 0L), listOf("b", 120.0, 4.0, 3L)),
            parsed.map { listOf(it.id, it.surfaceHue, it.surfaceChroma, it.createdAt) },
        )
    }

    @Test
    fun editsAndDeletesTouchOnlyTheMatchingTheme() {
        val list = mutableListOf<CustomTheme>()
        CustomThemeCore.upsert(list, sample)
        CustomThemeCore.upsert(list, other)
        val renamed = sample.copy(name = "改名了", secondary = "#999999")
        CustomThemeCore.upsert(list, renamed)
        assertEquals(listOf(renamed, other), list)
        assertEquals(other, CustomThemeCore.getById(list, other.id))
        assertNull(CustomThemeCore.getById(list, "missing"))
        assertFalse(CustomThemeCore.delete(list, "missing"))
        assertTrue(CustomThemeCore.delete(list, sample.id))
        assertEquals(listOf(other), list)
    }
}
