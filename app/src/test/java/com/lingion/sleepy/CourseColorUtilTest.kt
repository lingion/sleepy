package com.lingion.sleepy

import androidx.compose.ui.graphics.Color
import com.lingion.sleepy.data.entity.CourseColorMode
import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.util.AppPrefs
import com.lingion.sleepy.util.CourseColorUtil
import com.lingion.sleepy.util.GoldenAngleColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 课程取色决策:自定义色优先于无色模式,再优先于按课程组派生的颜色。
 * 本机环境里系统的颜色解析恒返回 0,所以自定义分支只核对走向,不核对具体色值。
 */
class CourseColorUtilTest {
    private val neutral = Color(0xFF00FF00)
    private val neutralInt = 0xFF112233.toInt()

    private fun row(id: Long = 1, color: String = "", mode: Int = CourseColorMode.GROUP, group: String = "grp-A") = CourseEntity(
        id = id, groupId = group, tableId = 1L, courseName = "高等数学",
        day = 1, startNode = 1, step = 2, startWeek = 1, endWeek = 16, color = color, colorMode = mode,
    )

    private fun light(hue: Float) = CourseColorUtil.hslToColor(hue, 0.55f, 0.82f)

    @Test
    fun onlyNonSentinelColoursCountAsCustom() {
        for ((hex, custom) in listOf("#FF5722" to true, "#FF6750A4" to false, "#ff6750a4" to false, "" to false, "  " to false)) {
            assertEquals(hex, custom, CourseColorUtil.hasCustomColorHex(hex))
            assertEquals(hex, custom, CourseColorUtil.hasCustomColor(row(color = hex)))
        }
    }

    /** 界面和小组件各有一份色相换算,六个色相扇区都必须得到同一个标准色。 */
    @Test
    fun hueConversionIsTheSameOnScreenAndInWidgets() {
        val primaries = listOf(0xFFFF0000, 0xFFFFFF00, 0xFF00FF00, 0xFF00FFFF, 0xFF0000FF, 0xFFFF00FF)
        primaries.forEachIndexed { index, argb ->
            assertEquals(Color(argb), CourseColorUtil.hslToColor(index * 60f, 1f, 0.5f))
            assertEquals(argb.toInt(), CourseColorUtil.hslToColorInt(index * 60f, 1f, 0.5f))
        }
    }

    @Test
    fun derivedColourUsesPersistedHueElseTheStableGroupHue() {
        for (group in listOf("grp-A", "高等数学", "0")) {
            val course = row(color = "#FF6750A4", group = group)
            val stable = CourseColorUtil.stableHue(group)
            assertTrue("$group -> $stable", stable >= 0f && stable < 360f)
            for ((persisted, hue) in listOf(null to stable, 233f to 233f)) {
                assertEquals(light(hue), CourseColorUtil.pickCourseColorCompose(course, false, neutral, false, persisted))
                assertEquals(
                    "深色只改饱和度与明度", CourseColorUtil.hslToColor(hue, 0.40f, 0.28f),
                    CourseColorUtil.pickCourseColorCompose(course, true, neutral, false, persisted),
                )
                assertEquals(
                    CourseColorUtil.hslToColorInt(hue, 0.40f, 0.28f),
                    CourseColorUtil.pickCourseColorInt(course, true, neutralInt, false, persisted),
                )
            }
        }
    }

    @Test
    fun customColourBeatsColourlessWhichBeatsDerived() {
        val plain = row()
        assertEquals(neutral, CourseColorUtil.pickCourseColorCompose(plain, false, neutral, true, 100f))
        assertEquals(neutralInt, CourseColorUtil.pickCourseColorInt(plain, false, neutralInt, true, 100f))
        val custom = row(color = "#FF5722")
        val colours = listOf(false, true).map { CourseColorUtil.pickCourseColorCompose(custom, false, neutral, it, 100f) }
        assertEquals(colours[0], colours[1])
        assertTrue("$colours", colours[0] != neutral && colours[0] != light(100f))
    }

    @Test
    fun rowsOfOneGroupFollowTheirColourMode() {
        val rows = listOf(
            row(1, "#FF6750A4"), row(2, "", CourseColorMode.AUTO),
            row(3, "#FF00FF00", CourseColorMode.AUTO), row(4, "#FF112233", CourseColorMode.CUSTOM),
        )
        fun colour(index: Int, all: List<CourseEntity> = rows) =
            CourseColorUtil.pickCourseColorComposeWithGroupRows(all[index], all, false, neutral, false, persistedHue = 70f)
        assertEquals(light(70f), colour(0))
        // 自动行按行序走黄金角,忽略自己的颜色字段。
        assertEquals(light(207.508f), colour(1))
        assertEquals(light(345.016f), colour(2))
        assertNotEquals(neutral, colour(3))
        assertNotEquals(light(70f), colour(3))
        assertNotEquals("保存组颜色后不再用派生色", light(70f), colour(0, rows.map { it.copy(color = "#FF123456") }))
        assertEquals(
            "没有持久色相时沿用实时色相", light(CourseColorUtil.stableHue("grp-A")),
            CourseColorUtil.pickCourseColorComposeWithGroupRows(rows[0], rows, false, neutral),
        )
        for ((row, hue) in rows.zip(listOf(0f, 137.508f, 275.016f, 52.524f))) {
            assertEquals("第 ${row.id} 行", hue, GoldenAngleColor.forRow(row, rows, "#FFFF0000"), 0.01f)
        }
    }

    @Test
    fun groupSourceColourComesFromTheSmallestGroupRow() {
        val custom = row(1, "#FF00FF00", CourseColorMode.CUSTOM)
        assertEquals("#FFFF0000", CourseColorUtil.groupSourceColorHex(listOf(row(3, "#FF0000FF"), row(2, "#FFFF0000"), custom)))
        assertEquals("没有跟随组的行时取最小编号", "#FF00FF00", CourseColorUtil.groupSourceColorHex(listOf(row(2, "#FFFF0000", CourseColorMode.AUTO), custom)))
    }

    @Test
    fun anchorFollowsTheSelectedColourMode() {
        val theme = 0xFF6750A4.toInt()
        val themeHue = CourseColorUtil.hueOf(theme)
        assertEquals(themeHue, CourseColorUtil.hueOf(Color(0xFF6750A4)), 1.5f)
        for ((mode, seed, expected) in listOf(
            Triple(AppPrefs.COURSE_COLOR_MODE_CLASSIC, 120f, null),
            Triple(AppPrefs.COURSE_COLOR_MODE_FOLLOW_THEME, 120f, themeHue),
            Triple(AppPrefs.COURSE_COLOR_MODE_CUSTOM, 300f, 300f),
            Triple(AppPrefs.COURSE_COLOR_MODE_CUSTOM, AppPrefs.COURSE_COLOR_SEED_UNSET, themeHue),
        )) assertEquals("$mode $seed", expected, CourseColorUtil.resolveAnchor(mode, theme, seed))
    }
}
