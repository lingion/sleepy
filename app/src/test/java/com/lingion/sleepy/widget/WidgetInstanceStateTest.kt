package com.lingion.sleepy.widget

import android.content.Intent
import com.lingion.sleepy.R
import com.lingion.sleepy.data.entity.TimeTableEntity
import com.lingion.sleepy.ui.screen.widget.WidgetEditAppearanceSection
import com.lingion.sleepy.ui.screen.widget.WidgetEditCompactWindowSection
import com.lingion.sleepy.ui.screen.widget.WidgetEditWideGridSection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** 单个桌面小组件实例的状态：绑定课表、独立开关、编辑页可用项、已放置列表与渲染世代。 */
class WidgetInstanceStateTest {

    /** 键名已写进用户设备，改名会让所有已放置的小组件丢绑定。 */
    @Test
    fun `table bindings are isolated per widget and keep their on-disk keys`() {
        val raw = mutableMapOf("other_key" to 9L, "app_widget_abc" to 9L)
        WidgetBindingCore.write(raw, 42, 7L)
        WidgetBindingCore.write(raw, 43, 0L)
        assertEquals(7L, raw["app_widget_42"])
        assertEquals("跟随默认课表的哨兵值也要原样读回", 0L, WidgetBindingCore.read(raw, 43))
        assertEquals("外来键必须忽略", mapOf(42 to 7L, 43 to 0L), WidgetBindingCore.parseAll(raw))

        WidgetBindingCore.delete(raw, 42)
        assertNull(WidgetBindingCore.read(raw, 42))
        assertEquals(mapOf(43 to 0L), WidgetBindingCore.parseAll(raw))
        assertEquals("widget_bindings", WidgetBindingCore.PREFS_NAME)
    }

    @Test
    fun `per-widget switches are isolated and fall back to the legacy global value`() {
        val compact = mutableMapOf<String, Boolean>()
        WidgetCompactWindowCore.write(compact, 1, todayFirst = false)
        WidgetCompactWindowCore.write(compact, 2, todayFirst = true)
        assertEquals(setOf("compact_today_first_1", "compact_today_first_2"), compact.keys)
        WidgetCompactWindowCore.delete(compact, 1)
        assertNull(WidgetCompactWindowCore.read(compact, 1))
        assertEquals(true, WidgetCompactWindowCore.read(compact, 2))

        val scroll = mutableMapOf<String, Boolean>()
        WidgetScrollCore.write(scroll, 7, false)
        WidgetScrollCore.write(scroll, 8, true)
        assertEquals(setOf("scroll_7", "scroll_8"), scroll.keys)
        WidgetScrollCore.delete(scroll, 7)
        assertNull(WidgetScrollCore.read(scroll, 7))
        assertEquals(true, WidgetScrollCore.read(scroll, 8))

        for ((name, resolve) in listOf("三天窗口" to WidgetCompactWindowCore::resolve, "滚动" to WidgetScrollCore::resolve)) {
            assertTrue(name, resolve(null, true))
            assertFalse(name, resolve(null, false))
            assertTrue(name, resolve(true, false))
            assertFalse(name, resolve(false, true))
        }
    }

    @Test
    fun `edit sections only appear for the receivers they configure`() {
        val names = ALL_WIDGET_VARIANTS.map { it.receiverClass.simpleName } +
            listOf(null, "UnknownWidgetProvider", "WeekGridWideWidgetProvider")
        assertEquals(
            listOf("WeekListSmallWidgetReceiver", "WeekViewSmallWidgetReceiver"),
            names.filter(WidgetEditCompactWindowSection::appliesTo)
        )
        assertEquals(
            setOf("WeekGridVerticalWidgetProvider", "WeekGridHorizontalWidgetProvider"),
            names.filter(WidgetEditWideGridSection::appliesTo).toSet()
        )
        assertEquals(
            ALL_WIDGET_VARIANTS.map { it.receiverClass.simpleName },
            names.filter(WidgetEditAppearanceSection::appliesTo)
        )
    }

    @Test
    fun `editor distinguishes first add from follow-default and hides empty tables`() {
        assertTrue(WidgetConfigureCore.isFirstAdd(null))
        assertFalse(WidgetConfigureCore.isFirstAdd(null, reedit = true))
        assertFalse(WidgetConfigureCore.isFirstAdd(WidgetConfigureCore.FIRST_ADD_BINDING))
        assertFalse(WidgetConfigureCore.isFirstAdd(7L))
        assertEquals(listOf(null, null, null, 7L), listOf(null, 0L, -3L, 7L).map(WidgetEditCore::displayBinding))

        val tables = listOf(3L, 1L, 2L).map { TimeTableEntity(id = it, name = "T$it", startDate = "2026-09-07") }
        val kept = WidgetEditCore.filterAvailableTables(tables) { id -> if (id == 1L) 0 else 4 }
        assertEquals(listOf(3L, 2L), kept.map { it.id })
    }

    @Test
    fun `placed widgets are listed by variant with the bound table name`() {
        val grid = WidgetVariantInfo(WeekGridWidgetProvider::class.java, R.string.widget_week_grid_label)
        val today = WidgetVariantInfo(TodayWidgetReceiver::class.java, R.string.widget_today_label)
        val twoDay = WidgetVariantInfo(TwoDayWidgetReceiver::class.java, R.string.widget_twoday_label)
        val lookedUp = mutableListOf<Long>()
        val rows = WidgetManagementCore.buildPlacedItems(
            variants = listOf(grid, today, twoDay),
            idsFor = {
                when (it) {
                    today -> intArrayOf(11, 7)
                    twoDay -> intArrayOf(3, 4)
                    else -> intArrayOf()
                }
            },
            bindingFor = { mapOf(11 to 10L, 3 to 20L, 4 to 404L)[it] },
            tableNameFor = { lookedUp += it; mapOf(10L to "本人课表", 20L to "室友课表")[it] }
        )
        assertEquals(
            listOf(
                Triple(today, 11, "本人课表"),
                Triple(today, 7, null),
                Triple(twoDay, 3, "室友课表"),
                Triple(twoDay, 4, null)
            ),
            rows.map { Triple(it.variant, it.widgetId, it.tableName) }
        )
        assertEquals("未绑定的实例不查课表", listOf(10L, 20L, 404L), lookedUp)
    }

    @Test
    fun `a newer resize makes older renders stale only for the same widget`() {
        val id = 990_001
        val first = WidgetResizeCore.bump(id)
        WidgetResizeCore.bump(990_002)
        assertFalse(WidgetResizeCore.isStale(id, first))
        WidgetResizeCore.bump(id)
        assertTrue(WidgetResizeCore.isStale(id, first))
        WidgetResizeCore.remove(id)
        assertEquals("系统会复用实例编号，删除后须归零", 0L, WidgetResizeCore.current(id))
    }

    @Test
    fun `concurrent resizes never lose a generation`() {
        val id = 990_003
        val pool = Executors.newFixedThreadPool(8)
        val jobs = List(8) { pool.submit { repeat(50) { WidgetResizeCore.bump(id) } } }
        jobs.forEach { it.get(10, TimeUnit.SECONDS) }
        pool.shutdown()
        assertEquals(400L, WidgetResizeCore.current(id))
        WidgetResizeCore.remove(id)
    }

    /** 请求码相同会让系统复用同一个 PendingIntent，多个小组件互相覆盖。 */
    @Test
    fun `each widget has its own tap request code and reuses the running task`() {
        assertEquals(3, listOf(0, 1, 42).map(WidgetRoutes::tapRequestCode).toSet().size)
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP, WidgetRoutes.TAP_FLAGS)
    }
}
