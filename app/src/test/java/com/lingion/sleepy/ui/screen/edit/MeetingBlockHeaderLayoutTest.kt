package com.lingion.sleepy.ui.screen.edit

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.lingion.sleepy.R
import com.lingion.sleepy.SleepyApp
import com.lingion.sleepy.ui.component.AccordionHeaderChevronTag
import com.lingion.sleepy.ui.component.liquidglass.GlassHost
import com.lingion.sleepy.ui.theme.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "zh-rCN-w360dp-h800dp-port-xhdpi", application = SleepyApp::class)
class MeetingBlockHeaderLayoutTest {
    @get:Rule val compose = createComposeRule()
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private var renderedTitle by mutableStateOf("时段 1")
    private fun delete() = compose.onNodeWithContentDescription(context.getString(R.string.delete_slot))
    private fun headerMatcher() = hasClickAction() and hasAnyDescendant(hasText(renderedTitle))
    private fun chevron() = compose.onNode(
        hasTestTag(AccordionHeaderChevronTag) and hasAnyAncestor(headerMatcher()),
        useUnmergedTree = true,
    )
    private fun assertToggleState(expanded: Boolean) {
        val label = context.getString(if (expanded) R.string.collapse else R.string.expand)
        val toggle = headerMatcher() and SemanticsMatcher("Header toggle action: $label") {
            it.config.contains(SemanticsActions.OnClick) && it.config[SemanticsActions.OnClick].label == label
        }
        compose.onAllNodes(toggle, useUnmergedTree = true).assertCountEquals(1)
        compose.onNode(toggle, useUnmergedTree = true).assert(
            SemanticsMatcher.expectValue(
                SemanticsProperties.StateDescription,
                context.getString(if (expanded) R.string.accordion_expanded else R.string.accordion_collapsed),
            ),
        )
        chevron().assert(SemanticsMatcher.keyNotDefined(SemanticsActions.OnClick))
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.ContentDescription))
    }
    private val block = MeetingBlockDraft(id = 1, days = mutableStateListOf(1), startNode = 1, step = 2, startTime = "08:00", endTime = "09:40")

    private fun assertHeader(removable: Boolean = true) {
        assertToggleState(expanded = false)
        val text = compose.onNodeWithText(renderedTitle, useUnmergedTree = true).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val arrow = chevron().assertIsDisplayed().fetchSemanticsNode()
        val actions = if (removable) listOf(delete().assertIsDisplayed().fetchSemanticsNode(), arrow) else listOf(arrow)
        actions.fold(text) { previous, next ->
            assertTrue("标题、删除、箭头从左到右不重叠: $renderedTitle", previous.right <= next.boundsInRoot.left)
            next.boundsInRoot
        }
        val minimum = 48f * compose.density.density - 1f
        actions.forEach { assertTrue("48dp action target", it.touchBoundsInRoot.width >= minimum && it.touchBoundsInRoot.height >= minimum) }
        assertEquals(actions.first().boundsInRoot.width, arrow.boundsInRoot.width, .5f)
        assertEquals(actions.first().boundsInRoot.height, arrow.boundsInRoot.height, .5f)
    }

    @Test fun titleAndChevronToggleWhileSeparateDeleteOnlyRemoves() {
        var removals = 0
        var narrow by mutableStateOf(false)
        var removable by mutableStateOf(true)
        compose.setContent {
            SleepyThemeProvider(darkTheme = false, themeKey = "default") {
                CompositionLocalProvider(
                    LocalDensity provides Density(LocalDensity.current.density, if (narrow) 1.5f else 1f),
                    LocalUiStyle provides UiStyle.LiquidGlass,
                ) {
                    GlassHost {
                        Surface(Modifier.width(if (narrow) 280.dp else 360.dp)) {
                            MeetingBlockEditor(
                                title = renderedTitle, block = block, groupSourceColorHex = "#FF6750A4", canRemove = removable,
                                issues = emptyList(), fieldShape = SleepyTheme.shapes.medium, fieldColors = TextFieldDefaults.colors(),
                                maxStd = 12, maxWeek = 20, timeJson = "", candidates = emptyList(), onRemove = { removals++ },
                                onPickEdge = {}, onEditSlot = { _, _, _ -> }, onDeselectEdge = {},
                            )
                        }
                    }
                }
            }
        }
        assertHeader()
        compose.onNodeWithText(renderedTitle, useUnmergedTree = true).performTouchInput { click() }
        assertTrue(block.expanded)
        assertToggleState(expanded = true)
        delete().performTouchInput { click() }
        assertEquals(1, removals)
        assertTrue("删除不改变展开状态", block.expanded)
        chevron().performTouchInput { click() }
        assertFalse(block.expanded)
        delete().performTouchInput { click() }
        assertEquals(2, removals)
        assertFalse(block.expanded)

        narrow = true
        renderedTitle = "长标题超长课程上课时段排版核验长文本换行不能挤压右侧按钮"
        compose.waitForIdle()
        assertHeader()

        removable = false // 只有一个时段时不能删除
        compose.waitForIdle()
        delete().assertDoesNotExist()
        assertHeader(removable = false)
    }
}
