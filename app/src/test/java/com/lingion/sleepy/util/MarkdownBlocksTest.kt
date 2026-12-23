package com.lingion.sleepy.util

import com.lingion.sleepy.util.MarkdownBlocks.Block
import com.lingion.sleepy.util.MarkdownBlocks.Inline
import org.junit.Assert.assertEquals
import org.junit.Test

/** 更新日志用到的 Markdown 子集。 */
class MarkdownBlocksTest {
    @Test
    fun blocks_groupListsAndParagraphsAroundHeadings() {
        val body = """
            # 一级
            第一行,
            第二行
            ###### 六级
            ####### 七个井号不是标题
            - a
              - 缩进项拍平
            * 星号
            + 加号
            收尾段

            - 新的一组
        """.trimIndent() + "\n\t- tab 开头"
        assertEquals(
            listOf(
                Block.Heading(1, "一级"),
                Block.Paragraph("第一行, 第二行"),
                Block.Heading(6, "六级"),
                Block.Paragraph("####### 七个井号不是标题"),
                Block.Bullet(listOf("a", "缩进项拍平", "星号", "加号")),
                Block.Paragraph("收尾段"),
                Block.Bullet(listOf("新的一组", "tab 开头")),
            ),
            MarkdownBlocks.parse(body),
        )
    }

    @Test
    fun inline_splitsSpansAndKeepsMalformedText() {
        for ((text, expected) in listOf(
            "看 **加粗** 和 `code` 与 [链接](https://x.y)" to listOf(
                Inline.Text("看 "), Inline.Bold("加粗"), Inline.Text(" 和 "), Inline.Code("code"),
                Inline.Text(" 与 "), Inline.Link("链接", "https://x.y"),
            ),
            "**未闭合" to listOf(Inline.Text("**未闭合")),
            "单个 ` 与 []()" to listOf(Inline.Text("单个 ` 与 []()")),
        )) {
            assertEquals(text, expected, MarkdownBlocks.parseInline(text))
        }
    }

    /** 发布说明里的锚点标签不显示，代码里的尖括号要保留。 */
    @Test
    fun rawHtml_isDroppedButCodeIsKept() {
        assertEquals(
            listOf(Block.Bullet(listOf("visible fix"))),
            MarkdownBlocks.parse("<a id=\"zh-glass-menu\"></a>\n\n- visible fix"),
        )
        assertEquals(
            listOf(Inline.Text("visible"), Inline.Text(" text and "), Inline.Code("<tag>")),
            MarkdownBlocks.parseInline("<span>visible</span> text and `<tag>`"),
        )
    }
}
