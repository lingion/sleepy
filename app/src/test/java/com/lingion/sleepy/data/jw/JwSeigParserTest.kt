package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** 广州软件学院固定七列网格：第 n 行固定为第 2n-1、2n 节，最后一个括号内是教师、周次与教室。 */
class JwSeigParserTest {
    private fun table(vararg rows: String) = "<table><tr><td>节次</td>${"一二三四五六日".map { "<td>星期$it</td>" }.joinToString("")}</tr>${rows.joinToString("")}</table>"
    private fun row(vararg courses: Pair<Int, String>) = "<tr><td>标签</td>${(1..7).joinToString("") { "<td>${courses.toMap()[it].orEmpty()}</td>" }}</tr>"
    private fun blank(count: Int) = row().repeat(count)
    private val good = "正确(A 王老师 9周 9周 [B])"
    private fun c(day: Int, start: Int, first: Int, last: Int = first, type: Int = 0, name: String = "正确", teacher: String = "王老师", room: String = "B") =
        JwCourse(name, room, teacher, day, start, start + 1, first, last, type)

    @Test fun `行序、星期、稀疏周次与带括号的课名原样保留`() {
        val html = table(row(1 to "程序设计(实验)(A 王老师 1周 3周 7周 [B201])", 7 to "体育(B 李老师 2周 6周 [操场])"), row(2 to "数据库(C 张老师 4周 5周 [C302])"))
        assertJwRoutes("seig", html, listOf(
            c(1, 1, 1, 3, 1, "程序设计(实验)", "王老师", "B201"), c(1, 1, 7, name = "程序设计(实验)", room = "B201"),
            c(7, 1, 2, name = "体育", teacher = "李老师", room = "操场"), c(7, 1, 6, name = "体育", teacher = "李老师", room = "操场"),
            c(2, 3, 4, 5, name = "数据库", teacher = "张老师", room = "C302"),
        ))
        assertFalse("页面没有专属标记，不参与自动识别", JwParserRegistry.allCandidates(html).any { it.first == "seig" })
    }

    @Test fun `高行号不截断，超过资源上限的行拒绝`() {
        assertJwRoutes("seig", table(blank(15), row(7 to good), blank(166), row(2 to good), row(3 to good)), listOf(c(7, 31, 9), c(2, 365, 9)), "第十六行与第一百八十三行")
    }

    @Test fun `坏格与空行不移动后面的节次，无法定位的表整体拒绝`() {
        val html = table(row(1 to "坏课", 2 to "坏周(A 李老师 -1周 [A])", 3 to "缺周(A 李老师 [A])", 4 to "超大(A 李老师 2147483647周 [A])"), blank(1), row(1 to good))
        assertJwRoutes("seig", html, listOf(c(1, 5, 9)), "坏格")
        assertJwRoutes("seig", html.replace("星期三", "其它"), emptyList(), "缺少星期三")
        assertJwRoutes("seig", html.replaceFirst("<td>标签", "<td rowspan='2'>标签"), emptyList(), "合并行")
    }
}
