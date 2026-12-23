package com.lingion.sleepy.util

import com.lingion.sleepy.data.dao.CourseColorDao
import com.lingion.sleepy.data.entity.CourseColorEntity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 课程配色和谐化：色相避开主题色附近与正对面，课与课之间留够间距，重算时落库。 */
class CourseColorHarmonyTest {
    private val groupIds = (1..200).map {
        java.util.UUID.nameUUIDFromBytes("course-$it".toByteArray()).toString()
    }

    private class FakeDao : CourseColorDao {
        val written = mutableListOf<CourseColorEntity>()
        override suspend fun upsertAll(rows: List<CourseColorEntity>) { written += rows }
        override suspend fun upsert(row: CourseColorEntity) { written += row }
        override suspend fun getHueMap(tableKey: String): Map<String, Float> = emptyMap()
        override suspend fun getHue(tableKey: String, groupId: String): Float? = null
        override suspend fun clear(tableKey: String) = Unit
    }

    /** 允许带是 [30,150) 与 [210,330)，且色相已归一到 [0,360)。 */
    private fun assertAllowed(hue: Float, anchor: Float) {
        val dist = (hue - anchor + 360f) % 360f
        assertTrue("hue=$hue anchor=$anchor", hue >= 0f && hue < 360f &&
            (dist >= 30f && dist < 150f || dist >= 210f && dist < 330f))
    }

    private fun assertSpaced(hues: List<Float>, anchor: Float) {
        for (i in hues.indices) for (j in 0 until i) {
            val gap = Math.abs(hues[i] - hues[j]).let { minOf(it, 360f - it) }
            assertTrue("anchor=$anchor 第 $j 与 $i 门相距 $gap", gap >= 10f)
        }
    }

    @Test
    fun safeArcHue_avoidsForbiddenZonesForEveryAnchor() {
        for (anchor in 0 until 360 step 15) for (gid in groupIds) {
            assertAllowed(CourseColorUtil.safeArcHue(anchor.toFloat(), gid), anchor.toFloat())
        }
    }

    /** 弧上最多放 24 门，前 13 门必须两两隔开 10 度；超量后放弃间距但仍留在允许带。 */
    @Test
    fun resolveHue_keepsSpacingThenDegradesInsideArc() {
        for (anchor in listOf(45f, 180f, 264f, 280f)) {
            val hues = mutableListOf<Float>()
            for (gid in groupIds.take(40)) {
                hues += CourseColorUtil.resolveHueWithSpacing(anchor, gid, hues)
                assertAllowed(hues.last(), anchor)
            }
            assertSpaced(hues.take(13), anchor)
        }
    }

    @Test
    fun hueOf_convertsArgb() {
        for ((argb, hue) in listOf(
            0xFFFF0000 to 0f, 0xFFFFFF00 to 60f, 0xFF00FF00 to 120f, 0xFF0000FF to 240f,
            0xFF6750A4 to 256.43f, 0xFFFF0080 to 329.88f, 0xFF808080 to 0f,
        )) {
            assertEquals(argb.toString(16), hue, CourseColorUtil.hueOf(argb.toInt()), 0.01f)
        }
    }

    @Test
    fun recalc_persistsEachNonBlankGroupOnceAndFollowsAnchor() = runBlocking {
        val dao = FakeDao()
        val purple = CourseColorWriteGlue.recalcWithAnchor(280f, dao, listOf("g1", "g2", "  ", "", "g1", "g3"))
        assertEquals(setOf("g1", "g2", "g3"), purple.keys)
        assertEquals(
            purple.map { (gid, hue) -> CourseColorEntity(CourseColorEntity.GLOBAL_TABLE_KEY, gid, hue) },
            dao.written,
        )
        purple.values.forEach { assertAllowed(it, 280f) }
        // 重算时必须把已分配的色相逐门传下去，否则两门课会撞色
        assertSpaced(CourseColorWriteGlue.recalcWithAnchor(120f, FakeDao(), groupIds.take(13)).values.toList(), 120f)
        val warm = CourseColorWriteGlue.recalcWithAnchor(40f, FakeDao(), listOf("g1", "g2", "g3"))
        assertNotEquals("换主题必须整体重排", purple, warm)
    }

    /** 经典模式没有锚点，必须零写入，已有颜色保持不变。 */
    @Test
    fun recalc_classicModeWritesNothing() = runBlocking {
        val dao = FakeDao()
        assertEquals(emptyMap<String, Float>(), CourseColorWriteGlue.recalcWithAnchor(null, dao, listOf("g1")))
        assertEquals(emptyList<CourseColorEntity>(), dao.written)
    }
}
