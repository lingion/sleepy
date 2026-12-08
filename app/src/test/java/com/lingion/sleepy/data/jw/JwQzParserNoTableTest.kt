package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * T8 — JwQzParser 找不到 #kbtable 必须抛 JwParseException，不再静默返回空。
 */
class JwQzParserNoTableTest {

    @Test
    fun `missing timetable reports the common QZ error for every variant`() {
        val html = "<html><body>no timetable</body></html>"
        val parsers = listOf(JwQzParser(html), JwQzBrParser(html), JwQzWithNodeParser(html), JwQzCrazyParser(html))
        for (parser in parsers) {
            val name = parser.javaClass.simpleName
            val error = assertThrows(name, JwParseException::class.java) { parser.generateCourseList() }
            val attempt = error.attempts.first()
            assertEquals(name, 0, attempt.courseCount)
            assertEquals(name, "NO_TABLE_CONTAINER_MARKER", attempt.exception)
            assertEquals(name, "JwQzParser", attempt.parserName)
        }
    }

    @Test
    fun `mockQzHtml with kbtable still parses regression`() {
        val mockQzHtml = """
<html><body>
<table id="kbtable">
  <tr><td></td><td></td><td></td><td></td><td></td><td></td><td></td><td></td></tr>
  <tr>
    <td>1</td>
    <td>
      <div>
        <div class="kbcontent">
          高数<br>
          <span title="老师">张三</span><br>
          <span title="教室">A101</span><br>
          <span title="周次(节次)">1-16周</span>
        </div>
      </div>
    </td>
    <td></td><td></td><td></td><td></td><td></td><td></td>
  </tr>
</table>
</body></html>
        """.trimIndent()
        val courses = JwQzParser(mockQzHtml).generateCourseList()
        assertTrue("至少 1 门课", courses.isNotEmpty())
    }
}
