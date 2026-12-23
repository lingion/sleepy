package com.lingion.sleepy.data.jw

import java.util.concurrent.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Test

/** 先取年表分支，年表没有课程时才用脚本分支；失败原因不能丢。 */
class JwEcuplSuperParserTest {
    private val course = JwCourse("法学", "A101", "甲老师", 2, 3, 4, 1, 3)

    private fun parser(result: () -> List<JwCourse>) = object : JwParser("") {
        override fun generateCourseList() = result()
    }

    private fun run(annual: () -> List<JwCourse>, script: () -> List<JwCourse>) =
        JwEcuplSuperParser("", parser(annual), parser(script)).generateCourseList()

    @Test fun `metadata page falls back to its script timetable`() {
        val source = javaClass.classLoader!!.getResource("jw/ecupl_super_sample.html")!!.readText()
        val expected = listOf(
            JwCourse("民法(总则)", "明法楼A101", "张教授", 1, 1, 1, 1, 16, startTime="08:00", endTime="08:45"),
            JwCourse("刑法", "明法楼A102", "李教授", 2, 2, 2, 1, 16, startTime="08:55", endTime="09:40"),
            JwCourse("法理学", "明法楼A103", "王老师", 3, 3, 3, 1, 16, startTime="10:00", endTime="10:45"),
        )
        val parser = JwEcuplSuperParser(source)
        assertEquals(expected, parser.generateCourseList())
        assertEquals(95, parser.confidence())
        assertEquals(JwEcuplParser(source).matchedFeatures() + JwEcuplScriptParser(source).matchedFeatures(), parser.matchedFeatures())
        assertEquals(expected, JwParserRegistry.selectBest(source).first)
        for ((type, parserClass) in listOf(JwProtocol.TYPE_ECUPL_SCRIPT to JwEcuplScriptParser::class.java, JwProtocol.TYPE_ECUPL_SUPER to JwEcuplSuperParser::class.java))
            assertEquals(type, parserClass, JwParserRegistry.parserFor(type, source).javaClass)
    }

    @Test fun `first nonempty branch wins`() {
        assertEquals("年表已有课程", listOf(course), run({ listOf(course) }, { error("不应执行") }))
        assertEquals("年表失败", listOf(course), run({ throw IllegalArgumentException("annual") }, { listOf(course) }))
        assertEquals("两支都为空", emptyList<JwCourse>(), run({ emptyList() }, { emptyList() }))
    }

    @Test fun `failures without courses keep every cause`() {
        val annual = IllegalArgumentException("annual failure")
        val script = IllegalStateException("script failure")
        for ((message, branches, causes) in listOf(
            Triple("ECUPLParser: annual failure\nECUPLScriptParser: script failure",
                Pair({ throw annual }, { throw script }), listOf(annual, script)),
            Triple("ECUPLParser: annual failure", Pair({ throw annual }, { emptyList<JwCourse>() }), listOf(annual)),
            Triple("ECUPLScriptParser: script failure", Pair({ emptyList<JwCourse>() }, { throw script }), listOf(script)),
        ) as List<Triple<String, Pair<() -> List<JwCourse>, () -> List<JwCourse>>, List<Exception>>>) {
            val error = assertThrows(message, IllegalStateException::class.java) { run(branches.first, branches.second) }
            assertEquals(message, error.message)
            assertEquals(message, causes, error.suppressed.toList())
        }
    }

    @Test fun `fatal error and cancellation are never swallowed`() {
        for (thrown in listOf(StackOverflowError("parser exhausted stack"), CancellationException("cancel import"))) {
            assertSame(thrown, assertThrows(thrown.javaClass) { run({ throw thrown }, { listOf(course) }) })
        }
    }
}
