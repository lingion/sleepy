package com.lingion.sleepy.ui.screen.imports

import com.lingion.sleepy.R
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * 提示词写在资源文件里,打包时会再解一次转义:少写一层反斜杠,给 AI 看的两个字符就变成真换行;
 * 多写一层实体,AI 就会收到 &lt; 字样。肉眼看资源文件看不出来,所以核对解码后的文字。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN")
class AiPromptTextTest {
    @Test
    fun promptReachesTheAiWithTheIntendedCharacters() {
        val prompt = RuntimeEnvironment.getApplication().getString(R.string.ai_prompt_text)
        for (entity in listOf("&lt;", "&gt;", "&amp;")) assertFalse(entity, prompt.contains(entity))
        for (text in listOf("输出第一行必须是 #sleepy-v1", "| \\ \\\" < { (", "写成 \\n 两个字符", "制表符写成 \\t\n")) {
            assertTrue(text, prompt.contains(text))
        }
    }
}
