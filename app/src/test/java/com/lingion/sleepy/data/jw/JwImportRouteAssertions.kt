package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals

/** 同一份来源经直接解析、声明协议裁决、导入页分发三条路径，必须得到逐字段一致的课程。 */
internal fun assertImportRoutes(type: String, source: String, expected: List<JwCourse>) {
    assertEquals("$type 直接解析：$source", expected, JwParserRegistry.parserFor(type, source).generateCourseList())
    assertEquals("$type 声明协议：$source", expected, JwParserRegistry.selectBest(source, type).first)
    assertEquals("$type 导入页：$source", expected, JwImportViewModel.parseHtmlStatic(source, type).first)
}

internal fun jwClasspathText(path: String): String =
    JwImportViewModel::class.java.classLoader!!.getResource(path)!!.readText()
