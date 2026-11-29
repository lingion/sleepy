package com.lingion.sleepy.ui.screen.edit

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.lingion.sleepy.R
import com.lingion.sleepy.ui.theme.SleepyThemeProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 同名课程提示本身 (同名课程新模式, 用户定令 2026-11-29): 两行字是红色, 「改名」在前,
 * 两个按钮各发各的动作; 点「改名」同时拉起键盘; 读屏软件盯的是「已存在同名课程」这一行。
 * 它在页面里永远紧跟课名输入框下方, 这一条由走完整页面的测试来锁。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h640dp-xhdpi")
class SameNameCoursePromptTest {
    @get:Rule val compose = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private var errorColor = 0
    private var otherTextColor = 0
    private var renamed = 0
    private var modified = 0

    /** 记下软键盘被拉起几次 (Robolectric 里没有真的软键盘)。 */
    private class KeyboardSpy : SoftwareKeyboardController {
        var shown = 0
        override fun hide() = Unit
        override fun show() { shown++ }
    }
    private val keyboard = KeyboardSpy()

    private fun text(id: Int): String = context.getString(id)

    @Before fun reset() {
        renamed = 0
        modified = 0
        keyboard.shown = 0
        compose.setContent {
            CompositionLocalProvider(LocalSoftwareKeyboardController provides keyboard) {
                SleepyThemeProvider(darkTheme = false, themeKey = "default") {
                    errorColor = MaterialTheme.colorScheme.error.toArgb()
                    otherTextColor = MaterialTheme.colorScheme.onSurface.toArgb()
                    // 宽度取手机上基础信息卡去掉内边距后的大致宽度
                    Column(Modifier.width(288.dp)) {
                        SameNameCoursePrompt(onRename = { renamed++ }, onModifyExisting = { modified++ })
                    }
                }
            }
        }
    }

    /** 图里出现次数最多的颜色是底色; 除它之外出现最多的就是字的颜色。 */
    private fun inkColorOf(text: Int): Int {
        val pixels = compose.onNodeWithText(text(text)).captureToImage().toPixelMap()
        val counts = HashMap<Int, Int>()
        for (y in 0 until pixels.height) for (x in 0 until pixels.width) {
            counts.merge(pixels[x, y].toArgb(), 1, Int::plus)
        }
        val background = counts.maxByOrNull { it.value }!!.key
        return counts.filterKeys { it != background }.maxByOrNull { it.value }!!.key
    }

    @Test fun bothLinesAreDrawnInTheErrorRed() {
        val warning = inkColorOf(R.string.course_name_exists)
        val ask = inkColorOf(R.string.course_name_exists_ask)
        assertEquals(errorColor, warning)
        assertEquals(errorColor, ask)
        assertTrue("红色不能和普通文字色相同", errorColor != otherTextColor)
    }

    @Test fun renameComesBeforeModifyingTheExistingCourse() {
        compose.onNodeWithText(text(R.string.course_name_exists)).assertIsDisplayed()
        val rename = compose.onNodeWithText(text(R.string.course_name_rename)).getBoundsInRoot()
        val modify = compose.onNodeWithText(text(R.string.course_name_modify_existing)).getBoundsInRoot()
        val renameFirst = rename.top < modify.top || (rename.top == modify.top && rename.left < modify.left)
        assertTrue("「改名」应排在「在同名课程基础上修改」之前", renameFirst)
    }

    @Test fun eachButtonSendsItsOwnAction() {
        // 每点一下马上核对: 两个按钮的动作对调时, 两个计数最后都是 1, 只看总数发现不了
        compose.onNodeWithText(text(R.string.course_name_modify_existing)).performClick()
        assertEquals("点了「在同名课程基础上修改」之后", 1, modified)
        assertEquals("点了「在同名课程基础上修改」之后", 0, renamed)

        compose.onNodeWithText(text(R.string.course_name_rename)).performClick()
        assertEquals(1, modified)
        assertEquals(1, renamed)
    }

    /** 用户把键盘收掉以后点「改名」: 光标回到课名框, 键盘也要回来, 不用再点一次输入框。 */
    @Test fun tappingRenameAlsoBringsTheKeyboardBack() {
        compose.onNodeWithText(text(R.string.course_name_modify_existing)).performClick()
        assertEquals("点「在同名课程基础上修改」不拉键盘", 0, keyboard.shown)

        compose.onNodeWithText(text(R.string.course_name_rename)).performClick()
        assertEquals("点「改名」应拉起键盘", 1, keyboard.shown)
    }

    /** 提示是打字过程中冒出来的: 读屏软件礼貌地读「已存在同名课程」这一行, 标记挂在这一行自己身上。 */
    @Test fun theScreenReaderWatchesTheWarningLineItself() {
        compose.onNodeWithText(text(R.string.course_name_exists))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
    }
}
