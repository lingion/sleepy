package com.lingion.sleepy.data

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.util.TimeTableUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.junit.Test

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class CourseEntityFlagsTest {
    private val course = CourseEntity(
        groupId = "g1",
        tableId = 1L,
        courseName = "测试课程",
        day = 1,
        startNode = 3,
        step = 2,
        startWeek = 1,
        endWeek = 16,
        color = "#FF6750A4",
    )

    @Test
    fun 默认构造_flags_为_false() {
        assertFalse(course.isIrregularNode)
        assertFalse(course.isIrregularTime)
        assertFalse(course.ownTime)
        // issue#26: alias 默认值是空串 — 显示按 settings 走,空 = 原名, 行为不变
        assertEquals("", course.alias)
    }

    @Test
    fun migrationPreservesCustomTimeOnlyForLegacyOwnTimeCourses() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .callback(object : SupportSQLiteOpenHelper.Callback(4) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL("CREATE TABLE courses (ownTime INTEGER NOT NULL)")
                    db.execSQL("INSERT INTO courses (ownTime) VALUES (0), (1)")
                }
                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            }).build()

        FrameworkSQLiteOpenHelperFactory().create(config).use { helper ->
            val db = helper.writableDatabase
            MIGRATION_4_5.migrate(db)
            db.query("SELECT isIrregularNode, isIrregularTime FROM courses ORDER BY ownTime").use { rows ->
                val flags = buildList { while (rows.moveToNext()) add(rows.getInt(0) to rows.getInt(1)) }
                assertEquals(listOf(0 to 0, 0 to 1), flags)
            }
        }
    }

    @Test
    fun 非常规节次卡_normalizeNode_禁止时间重映射() {
        // issue#23: 边缘槽位卡的网格位置 = 槽位编号本身 (selectedEdgeNode), step 锁 1;
        // 即便覆盖时间恰好匹配标准节次窗口, 也不得被 timeToNode 重映射走
        val c = course.copy(
            ownTime = true,
            isIrregularNode = true,
            isIrregularTime = true,
            startNode = 0,
            step = 1,
            startTime = "08:00",
            endTime = "08:45",
        )
        val normalized = c.normalizeNode(TimeTableUtils.DEFAULT_TIME_JSON)
        assertEquals(0, normalized.startNode)
        assertEquals(1, normalized.step)
    }
}
