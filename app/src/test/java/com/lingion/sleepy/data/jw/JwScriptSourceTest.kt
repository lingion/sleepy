package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/** 静态脚本读取器:正则字面量当作数据屏蔽,字符串只在有限的静态形式内求值,从不执行函数。 */
class JwScriptSourceTest {

    @Test
    fun `regular expression literals are masked and division is not`() {
        val task = "new TaskActivity(1)"
        for (script in listOf(
            "const sample=/$task/g;",
            "if (ok) /$task/g;",
            "function f(){return /$task/g;",
            "const sample = ok ? /$task/g;",
            "const sample=/[{]$task[}]/gi;",
            "const sample=/\\/$task/;",
        )) assertFalse(script, JwScriptSource(script).matches(Regex("new\\s+TaskActivity")).any())
        for (code in listOf(
            "const ratio=4/2;", "ratio/=2;", "const ratio=(4+2)/2;", "const ratio={value:4}/2;", "const ratio=state.return/2;",
        )) assertEquals(code, JwScriptSource(code).code)
    }

    @Test
    fun `strings resolve only within the static domain`() {
        for (expression in listOf("'x'+1", "makeTitle()", "missing", "(".repeat(70) + "'x'" + ")".repeat(70))) {
            assertNull(expression, JwScriptSource("").string(expression))
        }
        val script = JwScriptSource("const 旧title='其他学期';")
        assertEquals("其他学期", script.resolveString("旧title", script.text.length, script.text.length))
        assertNull("短名不得借用长变量名的值", script.resolveString("title", script.text.length, script.text.length))
    }
}
