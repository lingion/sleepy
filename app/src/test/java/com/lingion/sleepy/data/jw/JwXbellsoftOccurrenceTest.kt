package com.lingion.sleepy.data.jw

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** login_xbellsoft 的课程数组；数据按字段合成，单双周编码对照 WakeUp 字节码核过。 */
class JwXbellsoftOccurrenceTest {
    private fun row(vararg changes: Pair<String, Any?>) = JSONObject(
        """{"kcmc":"操作系统","xqj":7,"djj":5,"dsz":2,"qmz":"1-8;10-12","jsxm":"何老师","skdd":"E501","qz":99,"mz":99,"bjmc":"计科"}"""
    ).apply { for ((key, value) in changes) if (value == null) remove(key) else put(key, value) }

    /** 声明协议的三条入口与 jz 解析器必须一致，再展开成逐周逐节。 */
    private fun slots(vararg rows: JSONObject): Set<JwLessonSlot> {
        val source = rows.joinToString(",", "[", "]")
        val courses = JwJzParser(source).generateCourseList()
        assertJwRoutes("login_xbellsoft", source, courses)
        return jwLessonSlots(courses, source)
    }
    private fun lessons(weeks: Iterable<Int>, node: Int = 5, room: String = "E501", teacher: String = "何老师") =
        weeks.map { JwLessonSlot("操作系统", teacher, room, 7, it, node) }.toSet()

    @Test fun `单双周编码与分号分隔的稀疏周次`() {
        val weeks = (1..8) + (10..12)
        for ((code, expected) in listOf(0 to weeks.filter { it % 2 == 0 }, 1 to weeks.filter { it % 2 == 1 }, 2 to weeks, 6 to weeks.filter { it % 2 == 0 }))
            assertEquals("dsz=$code", lessons(expected), slots(row("dsz" to code)))
        assertEquals("末尾空段与空文本字段", lessons(listOf(1, 4, 10, 11, 12), room = "", teacher = ""),
            slots(row("qmz" to "1;4;10-12;", "jsxm" to JSONObject.NULL, "skdd" to JSONObject.NULL)))
        for ((week, code) in listOf("2" to 1, "3" to 0)) assertEquals("没有符合单双的周", lessons(emptyList()), slots(row("qmz" to week, "dsz" to code)))
    }

    @Test fun `高节次保留到资源上限，重叠周次只算一次而换教室另计`() {
        for (node in listOf(31, 366)) assertEquals(lessons(3..4, node), slots(row("djj" to node, "qmz" to "3-4")))
        assertEquals(lessons(1..9 step 2) + lessons(listOf(5), room = "另一教室"), slots(row("qmz" to "1-5;3-7", "dsz" to 1),
            row("qmz" to "5-9", "dsz" to 1), row("qmz" to "5", "skdd" to "另一教室", "dsz" to 1)))
    }

    @Test fun `缺失、小数、越界或残缺字段拒绝该行，不影响其他行`() {
        val bad = listOf("-1-8", "1.5-8", "1-3;bad;7-9", "0-8", "8-1", "1-367", "1-3-5", "999999999999999999", "").map { "qmz" to it } +
            listOf("xqj" to 7.9, "xqj" to 8, "djj" to 5.5, "djj" to 0, "djj" to 367, "dsz" to 1.5) + listOf("xqj", "djj", "dsz", "qmz").map { it to null }
        for (change in bad) assertEquals(change.toString(), lessons(3..4), slots(row("qmz" to "3-4"), row("kcmc" to "错误课", change)))
        assertTrue("声明本协议时不退到别的协议", JwParserRegistry.selectBest("""[{"courseName":"异协议","weekday":1,"beginSection":1,"weeks":[1]}]""", "login_xbellsoft").first.isEmpty())
    }
}
