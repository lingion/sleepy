package com.lingion.sleepy.data.jw

import org.junit.Test

/** 南京艺术学院：第 5 节是中午，下午节次顺延。 */
class JwNuaParserTest {
    private fun row(name: String, time: String, teacher: String = "张", room: String = "画室") =
        "<tr><td>$name</td><td>$teacher</td><td>未用</td><td>$time</td><td>$room</td></tr>"
    private fun page(vararg rows: String) = "<table><tr><th>表头</th></tr>${rows.joinToString("")}</table>"

    @Test fun `midday is its own period and every separated weekday and node is preserved`() {
        assertDeclaredOnly("nua", "<table><tr><td>装饰表</td></tr></table>" +
            page(row("绘画", "1-3周 周一4,中午,5 周三1,3"), row("绘画", "6周 周日中午", "李", "工坊")),
            meetings("绘画", "画室", "张", 1..3, 1, 4..6), meetings("绘画", "画室", "张", 1..3, 3, listOf(1, 3)),
            meetings("绘画", "工坊", "李", 6..6, 7, 5..5))
    }

    @Test fun `unspecified schedules never become Saturday periods one and two for twenty weeks`() {
        assertDeclaredOnly("nua", page(row("待定", "另行通知"), row("坏周", "-1-4周 周一1,2"), row("坏节", "1-4周 周一0,2"), row("坏日", "1-4周 周九1,2")))
    }
}
