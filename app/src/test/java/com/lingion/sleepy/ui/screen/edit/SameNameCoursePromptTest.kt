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
 * 同名课程提示本身 (同名课程新模式, 用户定令 2026-11-29): 单段统一字号红字, 「改名」在前,
 * 两个按钮各发各的动作; 点「改名」同时拉起键盘; 读屏软件盯的是提示文字自己。
 * 它在页面里永远紧跟课名输入框下方, 这一条由走完整页面的测试来锁。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h640dp-xhdpi")
class SameNameCoursePromptTest {
    @get:Rule val compose = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private var errorColor = 0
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
        compose.setContent {
            CompositionLocalProvider(LocalSoftwareKeyboardController provides keyboard) {
                SleepyThemeProvider(darkTheme = false, themeKey = "default") {
                    errorColor = MaterialTheme.colorScheme.error.toArgb()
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

    @Test fun promptIsRedAnnouncedPolitelyAndOffersRenamingFirst() {
        val warning = compose.onNodeWithText(text(R.string.course_name_exists)).assertIsDisplayed()
        val rename = compose.onNodeWithText(text(R.string.course_name_rename))
        val modify = compose.onNodeWithText(text(R.string.course_name_modify_existing))
        assertEquals(errorColor, inkColorOf(R.string.course_name_exists))
        // 提示是打字过程中冒出来的: 读屏标记挂在这一行自己身上
        warning.assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
        val first = rename.getBoundsInRoot()
        val second = modify.getBoundsInRoot()
        assertTrue("「改名」应排在前面", first.top < second.top || (first.top == second.top && first.left < second.left))

        // 每点一下马上核对: 动作对调时, 两个计数最后都是 1, 只看总数发现不了
        modify.performClick()
        assertEquals("改名次数, 修改次数, 键盘拉起次数", listOf(0, 1, 0), listOf(renamed, modified, keyboard.shown))
        rename.performClick()
        assertEquals("改名次数, 修改次数, 键盘拉起次数", listOf(1, 1, 1), listOf(renamed, modified, keyboard.shown))
    }
}
