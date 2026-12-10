package com.lingion.sleepy.widget

import com.lingion.sleepy.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse

import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate

/**
 * 每日课程小组件日期导航 — wiring 级单测。
 *
 * 仓库无 Robolectric, 这里覆盖:
 * 1) Action 常量字符串稳定契约 + navDelta / navRequestCode 算术 (R2 PendingIntent 带参
 *    在 Android 端只靠这两个常量 + companion 方法做反 disambiguation; 在 JVM 端以
 *    纯函数形式断言);
 * 2) WidgetData.isToday 默认值 + 标题头渲染 (todayHeaderParts) 在 JVM 上的字符串分支
 *    (R1/R3/R6: 今日 vs 导航态显示差异);
 * 3) 源码级守卫 (沿用 [[WidgetBitmapLifecycleTest]] 风格): TodayWidget.kt 必须接
 * 3) 源码级守卫: TodayWidget 管线 + 布局白名单 + emptyHeader/stripHeaderless 透传; StackView 机制全清除 + 低对比三角按钮渲染守卫在 TodayDateNavHeaderWiringTest。
 */
class TodayDateNavWiringTest {

    // ---- Action 常量 + delta 映射 ----

    @Test
    fun `action constants are distinct and well-formed`() {
        val a = TodayWidgetReceiver.ACTION_PREV_DAY
        val b = TodayWidgetReceiver.ACTION_NEXT_DAY
        val c = TodayWidgetReceiver.ACTION_RESET_DAY
        assertTrue("action 须含 widget 包路径", a.startsWith("com.lingion.sleepy.widget"))
        assertTrue("action 须含 widget 包路径", b.startsWith("com.lingion.sleepy.widget"))
        assertTrue("action 须含 widget 包路径", c.startsWith("com.lingion.sleepy.widget"))
        assertFalse(a == b); assertFalse(a == c); assertFalse(b == c)
    }

    @Test
    fun `navDelta maps prev next and unknown actions`() {
        assertEquals(-1L, TodayWidgetReceiver.navDelta(TodayWidgetReceiver.ACTION_PREV_DAY))
        assertEquals(+1L, TodayWidgetReceiver.navDelta(TodayWidgetReceiver.ACTION_NEXT_DAY))
        assertNull(TodayWidgetReceiver.navDelta(TodayWidgetReceiver.ACTION_RESET_DAY))
        assertNull(TodayWidgetReceiver.navDelta(null))
        assertNull(TodayWidgetReceiver.navDelta("android.appwidget.action.APPWIDGET_UPDATE"))
    }

    @Test
    fun `center button toggles nearest busy day and today`() {
        val today = LocalDate.of(2026, 12, 10)
        val nearest = LocalDate.of(2026, 12, 12)
        assertEquals(today, TodayWidgetReceiver.resolveCenterButtonTarget(nearest, nearest, today))
        assertEquals(nearest, TodayWidgetReceiver.resolveCenterButtonTarget(today, nearest, today))
        assertNull(TodayWidgetReceiver.resolveCenterButtonTarget(today, null))
    }

    // ---- R2 PendingIntent requestCode 反碰撞: (widgetId, zoneOrdinal) 全空间唯一 ----

    @Test
    fun `navRequestCode distinct for each widgetId and zone ordinal`() {
        val pairs = (1..6).flatMap { id -> (0..2).map { ord -> id to ord } }
        val codes = pairs.map { (id, ord) -> TodayWidgetReceiver.navRequestCode(id, ord) }
        assertEquals("每个 (widgetId, zoneOrdinal) 组合必须唯一", pairs.size, codes.toSet().size)
        // 与 open-app PI 的 requestCode (= widgetId) 不冲突: open-app 不同 ComponentName
        // → filterEquals 不同, 本断言只保证 nav 之间互不撞
        assertFalse("navRequestCode 不能等于 widgetId 本身(会与别的 widget 撞同一个整数池)",
            TodayWidgetReceiver.navRequestCode(42, 0) == 42)
    }

    // ---- WidgetData.isToday 字段 (R6 标题渲染需) ----

    @Test
    fun `WidgetData isToday defaults to true and can be overridden`() {
        val d = WidgetData(date = LocalDate.of(2026, 9, 9), courses = emptyList(),
            timeJson = "", hasTable = false)
        assertTrue("默认 isToday=true; 已有调用方不加这个字段也能正确渲染今日态", d.isToday)
        val nav = d.copy(isToday = false)
        assertFalse(nav.isToday)
    }

    // ---- R3: todayHeaderParts 渲染字符串分支 ----

    @Test
    fun `todayHeaderParts today state shows literal title plus optional right date`() {
        val data = WidgetData(date = LocalDate.of(2026, 9, 9), courses = emptyList(),
            timeJson = "", hasTable = false, isToday = true)
        val withDate = WidgetBitmapRenderers.todayHeaderParts(
            data = data, dayName = "周三",
            showDate = true,
            resolve = { resId -> resNames.getValue(resId) }
        )
        assertEquals("today_today · 周三", withDate.title)
        assertEquals("9/9", withDate.rightText)
        assertFalse("today 右侧不是 action", withDate.rightIsAction)

        val withoutDate = withDate.let {
            WidgetBitmapRenderers.todayHeaderParts(
                data = data, dayName = "周三", showDate = false,
                resolve = { resId -> resNames.getValue(resId) }
            )
        }
        assertEquals("today_today · 周三", withoutDate.title)
        assertNull("showDate=false 时 today 右侧隐藏", withoutDate.rightText)
    }

    @Test
    fun `todayHeaderParts navigated state shows date plus dow and back-to-today affordance`() {
        val data = WidgetData(date = LocalDate.of(2026, 9, 10), courses = emptyList(),
            timeJson = "", hasTable = false, isToday = false)
        val header = WidgetBitmapRenderers.todayHeaderParts(
            data = data, dayName = "周四", showDate = true,
            resolve = { resId -> resNames.getValue(resId) }
        )
        assertEquals("9/10 · 周四", header.title)
        assertEquals("today_nav_back_to_today", header.rightText)
        assertTrue("导航态右侧必为可点击的 action 文本", header.rightIsAction)

        // showDate 不会关掉导航态右侧 (可发现性: 即便用户关了日期显示, 仍须能看到「回到今天」)
        val headerNoDate = WidgetBitmapRenderers.todayHeaderParts(
            data = data, dayName = "周四", showDate = false,
            resolve = { resId -> resNames.getValue(resId) }
        )
        assertEquals("today_nav_back_to_today", headerNoDate.rightText)
    }

    @Test
    fun `navigated state never renders date twice when back affordance is hidden`() {
        val data = WidgetData(date = LocalDate.of(2026, 9, 14), courses = emptyList(),
            timeJson = "", hasTable = false, isToday = false)
        val header = WidgetBitmapRenderers.todayHeaderParts(
            data = data, dayName = "周一", showDate = true,
            resolve = { resId -> resNames.getValue(resId) },
            showBackToToday = false
        )
        assertEquals("9/14 · 周一", header.title)
        assertNull("导航态日期已在标题中, 不得再画第二份 9/14", header.rightText)
    }

    private val resNames = mapOf(
        R.string.today_today to "today_today",
        R.string.today_nav_back_to_today to "today_nav_back_to_today"
    )

    // ---- 源码级守卫: TodayWidget.kt 确实接上了导航管线 ----

    private fun layoutFile(name: String): File {
        var dir: File? = File(".").absoluteFile
        while (dir != null) {
            val f = File(dir, "app/src/main/res/layout/$name")
            if (f.exists()) return f
            dir = dir.parentFile
        }
        error("$name not found")
    }

    @Test
    fun `nav zones in both today layouts use RemoteViews-whitelisted view classes`() {
        // launcher 端 RemoteViews.apply 只放行 @RemoteView 注解的 view 类
        // (AOSP RemoteViews.INFLATER_FILTER = clazz.isAnnotationPresent(RemoteView.class));
        // android.view.View 无 @RemoteView 注解 → 裸 <View> 在 launcher inflate 必炸
        // → 「载入窗口小组件时出现问题」(v1.0.53 回归: 两个今日变体都走 nav 布局,
        //   周课表布局无裸 View 所以只有今日挂)。
        listOf("widget_today_nav_static.xml", "widget_today_nav_static_compact.xml").forEach { name ->
            val xml = layoutFile(name).readText()
            assertFalse(
                "$name 禁止裸 <View> (无 @RemoteView 注解, launcher 端 inflate 抛异常)",
                Regex("<View\\b").containsMatchIn(xml)
            )
            mapOf(
                "widget_nav_more" to "ImageView",
                "widget_today_nav_today" to "ImageView",
                "widget_today_nav_prev" to "ImageView",
                "widget_today_nav_next" to "ImageView",
            ).forEach { (id, expect) ->
                val idIdx = xml.indexOf("android:id=\"@+id/$id\"")
                assertTrue("$name missing nav zone $id", idIdx >= 0)
                val tagStart = xml.lastIndexOf('<', idIdx)
                val tag = Regex("[A-Za-z][A-Za-z0-9.]*")
                    .find(xml.substring(tagStart + 1))?.value
                assertEquals("$name 的 $id 必须用 $expect (RemoteViews 白名单类)",
                    expect, tag)
            }
            // prev/refresh/next 大点击区 (40x28dp = 视图尺寸 = 热区; refresh 按钮 2×2 定稿)
            listOf("widget_today_nav_prev", "widget_today_nav_next",
                "widget_today_nav_today").forEach { id ->
                val idIdx = xml.indexOf("android:id=\"@+id/$id\"")
                val blockEnd = xml.indexOf('>', idIdx)
                val block = xml.substring(xml.lastIndexOf('<', idIdx), blockEnd + 1)
                assertTrue("$name 的 $id 必须保留 android:clickable=\"true\"",
                    block.contains("android:clickable=\"true\""))
            }
        }
    }

}
