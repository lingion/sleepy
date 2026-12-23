package com.lingion.sleepy.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.Interaction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog as MaterialAlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu as MaterialDropdownMenu
import androidx.compose.material3.DropdownMenuItem as MaterialDropdownMenuItem
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton as MaterialTextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lingion.sleepy.ui.component.liquidglass.GlassAlertDialog
import com.lingion.sleepy.ui.component.liquidglass.GlassDatePickerDialog
import com.lingion.sleepy.ui.component.liquidglass.GlassDropdownMenu
import com.lingion.sleepy.ui.component.liquidglass.GlassDropdownMenuItem
import com.lingion.sleepy.ui.component.liquidglass.GlassHost
import com.lingion.sleepy.ui.component.liquidglass.GlassTextButton
import com.lingion.sleepy.ui.component.liquidglass.LocalGlassAlertAction
import com.lingion.sleepy.ui.component.liquidglass.NativeGlassAlertActionGroup
import com.lingion.sleepy.ui.theme.LocalDarkTheme
import com.lingion.sleepy.ui.theme.LocalUiStyle
import com.lingion.sleepy.ui.theme.UiStyle
import kotlinx.coroutines.flow.collect
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w600dp-h800dp-mdpi")
class GlassOverlayContentTest {
    @get:Rule val compose = createComposeRule()
    private var content: (@Composable () -> Unit)? by mutableStateOf(null)
    private val calls = mutableListOf<String>()

    @After fun restoreFontScale() { RuntimeEnvironment.setFontScale(1f) }

    /** 第一次建立组合, 之后只替换内容, 避免每种弹窗各起一次组合。 */
    private fun show(style: UiStyle = UiStyle.LiquidGlass, next: @Composable () -> Unit) {
        if (content == null) {
            content = next
            compose.setContent {
                MaterialTheme {
                    CompositionLocalProvider(LocalUiStyle provides style) { GlassHost { key(content) { content?.invoke() } } }
                }
            }
        } else compose.runOnIdle { content = next }
        compose.waitForIdle()
    }

    @Composable private fun Action(name: String, modifier: Modifier = Modifier, enabled: Boolean = true, label: String = name) =
        GlassTextButton({ calls += name }, modifier.testTag(name), enabled = enabled) { Text(label) }

    private fun bounds(tag: String): Rect = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
    private fun close(expected: Float, actual: Float) = assertEquals(expected, actual, 1f)
    private fun clickBoth(first: String = "cancel", second: String = "confirm") {
        calls.clear()
        compose.onNodeWithTag(first).performClick()
        compose.onNodeWithTag(second).performClick()
        assertEquals(listOf(first, second), calls)
    }

    /** 两个等宽按钮并排, 四周留 16dp, 中间隔 8dp。 */
    private fun assertActionRow(pane: String, cell: Float) {
        val (box, cancel, confirm) = listOf(pane, "cancel", "confirm").map(::bounds)
        close(cell, cancel.width)
        close(cell, confirm.width)
        close(48f, confirm.height)
        close(16f, cancel.left - box.left)
        close(8f, confirm.left - cancel.right)
        close(16f, box.right - confirm.right)
        close(16f, box.bottom - confirm.bottom)
    }

    private fun assertActionStack() {
        val (box, cancel, confirm) = listOf("alert", "cancel", "confirm").map(::bounds)
        close(288f, cancel.width)
        close(288f, confirm.width)
        close(16f, cancel.left - box.left)
        close(16f, cancel.top - box.top)
        close(8f, confirm.top - cancel.bottom)
        close(16f, box.bottom - confirm.bottom)
    }

    @Test fun alertMeasuresItsHeaderAndEqualActionCells() {
        show {
            GlassAlertDialog({}, modifier = Modifier.testTag("alert"),
                title = { Text("Title", Modifier.fillMaxWidth().testTag("title")) },
                text = { Text("Message", Modifier.fillMaxWidth().testTag("message")) },
                dismissButton = { Action("cancel", enabled = false) }, confirmButton = { Action("confirm") })
        }
        val alert = bounds("alert")
        val title = bounds("title")
        close(320f, alert.width)
        close(30f, title.left - alert.left)
        close(260f, title.width)
        close(22f, title.top - alert.top)
        close(7f, bounds("message").top - title.bottom)
        assertActionRow("alert", 140f)
        compose.onNodeWithTag("cancel").assertIsNotEnabled()
        compose.onNodeWithTag("confirm").performClick()
        assertEquals(listOf("confirm"), calls)

        // 没有按钮时不留空行; 调用方没要求撑满的文字保持自身宽度, 靠起始边。
        val alignments = mutableMapOf<String, TextAlign>()
        show {
            GlassAlertDialog({}, modifier = Modifier.testTag("alert"), confirmButton = {},
                title = { alignments["title"] = LocalTextStyle.current.textAlign; Text("Short", Modifier.testTag("title")) },
                text = { alignments["message"] = LocalTextStyle.current.textAlign; Text("Short", Modifier.testTag("message")) })
        }
        for (tag in listOf("title", "message")) {
            close(30f, bounds(tag).left - bounds("alert").left)
            assertTrue(tag, bounds(tag).width < 260f)
            assertEquals(tag, TextAlign.Start, alignments[tag])
        }
        close(4f, bounds("alert").bottom - bounds("message").bottom)
    }

    @Test fun longActionsStackIntoEqualCellsAtTheRealDialogFontScale() {
        val label = "Save every change to this timetable before closing"
        RuntimeEnvironment.setFontScale(2f)
        show {
            GlassAlertDialog({}, modifier = Modifier.testTag("alert"),
                dismissButton = { Action("cancel", enabled = false) },
                confirmButton = { Action("confirm", label = label) })
        }
        assertActionStack()
        val confirm = bounds("confirm")
        close(bounds("cancel").height, confirm.height)
        assertTrue("长文案必须撑高两个按钮", confirm.height > 48f)
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(label).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val text = layouts.single()
        assertEquals(2f, text.layoutInput.density.fontScale, 0f)
        assertTrue(text.lineCount > 1)
        assertEquals(label.length, text.getLineEnd(text.lineCount - 1, visibleEnd = true))
        assertFalse(text.isLineEllipsized(text.lineCount - 1))
        assertTrue(text.size.height <= confirm.height)
        compose.onNodeWithTag("cancel").assertIsNotEnabled()
        compose.onNodeWithTag("confirm").performClick()
        assertEquals(listOf("confirm"), calls)
    }

    @Test fun customActionSlotsKeepTheirCompositionOrderAndExplicitStyle() {
        val compositions = mutableListOf<String>()
        show {
            GlassAlertDialog({}, modifier = Modifier.testTag("alert"),
                dismissButton = {
                    DisposableEffect(Unit) { compositions += "cancel"; onDispose { } }
                    GlassTextButton({ calls += "cancel" }, Modifier.testTag("cancel")) { BoxWithConstraints { Text("Cancel") } }
                },
                confirmButton = {
                    DisposableEffect(Unit) { compositions += "confirm"; onDispose { } }
                    Action("confirm")
                })
        }
        assertActionRow("alert", 140f)
        clickBoth()
        assertEquals("测量不能让按钮重复进入组合", listOf("cancel", "confirm"), compositions.sorted())

        show {
            GlassAlertDialog({}, title = { Text("Custom") }, confirmButton = { Action("first"); Action("second") })
        }
        assertTrue(bounds("first").bottom <= bounds("second").top)
        clickBoth("first", "second")

        show {
            GlassAlertDialog({}, modifier = Modifier.testTag("alert"), confirmButton = {
                NativeGlassAlertActionGroup(stacked = true,
                    dismissButton = { Action("cancel") }, confirmButton = { Action("confirm") })
            })
        }
        assertActionStack()

        var contentColor = Color.Unspecified
        show {
            GlassAlertDialog({}, title = { Text("Overrides") }, confirmButton = {
                GlassTextButton({}, Modifier.width(96.dp).height(56.dp).testTag("custom"),
                    colors = ButtonDefaults.textButtonColors(containerColor = Color.Magenta, contentColor = Color.Green)) {
                    contentColor = LocalContentColor.current
                    Text("Custom")
                }
            })
        }
        close(96f, bounds("custom").width)
        close(56f, bounds("custom").height)
        assertEquals(Color.Green, contentColor)
    }

    @Test fun scrollableBodyKeepsAFiniteViewportAndItsOwnActions() {
        var bodyWasAction = true
        show {
            GlassAlertDialog({}, confirmButton = {}, title = { Text("Long form") }, text = {
                bodyWasAction = LocalGlassAlertAction.current
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                    repeat(60) { Text("Form field $it") }
                    Action("inside")
                }
            })
        }
        compose.onNodeWithTag("inside").performScrollTo().assertIsDisplayed().performClick()
        assertEquals(listOf("inside"), calls)
        assertFalse("正文里的按钮不能套用弹窗按钮样式", bodyWasAction)
    }

    @Test fun datePickerDialogStacksItsBodyAboveOneFullWidthActionGroup() {
        var bodyWasAction = true
        fun showPicker(dismiss: (@Composable () -> Unit)?, confirm: @Composable () -> Unit) = show {
            GlassDatePickerDialog({}, confirm, Modifier.testTag("alert"), dismiss) {
                bodyWasAction = LocalGlassAlertAction.current
                Box(Modifier.fillMaxWidth().height(100.dp).testTag("calendar"))
                Box(Modifier.fillMaxWidth().height(24.dp).testTag("footer"))
            }
        }
        showPicker({ Action("cancel") }) { Action("confirm") }
        close(360f, bounds("alert").width)
        assertActionRow("alert", 160f)
        clickBoth()

        showPicker(null) {
            DialogActionButtons("Confirm", { calls += "actions_confirm" }, dismissText = "Cancel",
                onDismiss = { calls += "actions_dismiss" }, dbgTagPrefix = "actions")
        }
        val pane = bounds("alert")
        val confirm = bounds("actions_confirm")
        close(bounds("calendar").bottom, bounds("footer").top)
        close(16f, bounds("actions_dismiss").top - bounds("footer").bottom)
        close(16f, bounds("actions_dismiss").left - pane.left)
        close(160f, confirm.width)
        close(16f, pane.bottom - confirm.bottom)
        assertFalse(bodyWasAction)
        clickBoth("actions_dismiss", "actions_confirm")
    }

    @OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
    @Test fun classicOverlaysMatchDirectMaterialLayouts() {
        @Composable fun Native(name: String) =
            MaterialTextButton({}, shapes = ButtonDefaults.shapes(), modifier = Modifier.testTag(name)) { Text(name) }
        val pane = Modifier.testTag("pane")
        val title = @Composable { Text("Title", Modifier.testTag("title")) }
        val message = @Composable { Text("Message", Modifier.testTag("message")) }
        val menu = Modifier.width(250.dp).testTag("pane")
        val row = Modifier.testTag("row")
        fun assertSame(tags: List<String>, wrapped: @Composable () -> Unit, native: @Composable () -> Unit) {
            show(UiStyle.Classic, native)
            val expected = tags.map(::bounds)
            show(UiStyle.Classic, wrapped)
            assertEquals(expected, tags.map(::bounds))
        }
        assertSame(listOf("pane", "title", "message", "cancel", "confirm"), {
            GlassAlertDialog({}, modifier = pane, title = title, text = message,
                dismissButton = { Action("cancel") }, confirmButton = { Action("confirm") })
        }, {
            MaterialAlertDialog({}, modifier = pane, title = title, text = message,
                dismissButton = { Native("cancel") }, confirmButton = { Native("confirm") })
        })
        assertSame(listOf("pane", "message", "cancel", "confirm"), {
            GlassDatePickerDialog({}, { Action("confirm") }, pane, { Action("cancel") }) { message() }
        }, {
            androidx.compose.material3.DatePickerDialog({}, { Native("confirm") }, pane, { Native("cancel") }) { message() }
        })
        assertSame(listOf("pane", "row"), {
            GlassDropdownMenu(true, {}, menu) { GlassDropdownMenuItem({ Text("Action") }, {}, row) }
        }, {
            MaterialDropdownMenu(true, {}, menu) { MaterialDropdownMenuItem({ Text("Action") }, {}, row) }
        })
    }

    @Test fun glassMenuUsesNative42PointRowsAnd10PointShellEdges() {
        show {
            GlassDropdownMenu(true, {}, Modifier.width(250.dp).testTag("menu")) {
                repeat(3) { index ->
                    GlassDropdownMenuItem({ Text("Action $index") }, { calls += "row$index" },
                        Modifier.testTag("row$index"), enabled = index != 1)
                }
            }
        }
        val menu = bounds("menu")
        val rows = (0..2).map { bounds("row$it") }
        close(250f, menu.width)
        close(146f, menu.height)
        rows.forEach { close(42f, it.height) }
        close(10f, rows.first().top - menu.top)
        close(10f, menu.bottom - rows.last().bottom)
        compose.onNodeWithTag("row1").assertIsNotEnabled()
        compose.onNodeWithTag("row0").performClick()
        assertEquals(listOf("row0"), calls)
    }

    @Test fun menuRowFillsOnPressReportsToTheCallerAndIgnoresInputWhenDisabled() {
        val source = MutableInteractionSource()
        val delivered = mutableListOf<Interaction>()
        val dark = mutableStateOf(false)
        val enabled = mutableStateOf(true)
        var clicks = 0
        show {
            run {
                val backing = if (dark.value) Color.Black else Color.White
                MaterialTheme(colorScheme = if (dark.value) darkColorScheme(onSurface = Color.White) else lightColorScheme(onSurface = Color.Black)) {
                    CompositionLocalProvider(LocalDarkTheme provides dark.value) {
                        LaunchedEffect(source) { source.interactions.collect { delivered += it } }
                        GlassDropdownMenuItem(
                            { Text("Action") }, { clicks++ }, Modifier.width(250.dp).background(backing).testTag("row"),
                            enabled = enabled.value, interactionSource = source,
                        )
                    }
                }
            }
        }
        val row = compose.onNodeWithTag("row")
        for (isDark in listOf(false, true)) {
            compose.runOnIdle { dark.value = isDark; delivered.clear() }
            val rest = row.captureToImage().toPixelMap()
            row.performTouchInput { down(center) }
            compose.waitForIdle()
            assertTrue(delivered.last() is PressInteraction.Press)
            val held = row.captureToImage().toPixelMap()
            val x = held.width - 40
            val y = held.height / 2
            if (isDark) assertTrue(held[x, y].red > rest[x, y].red + .1f)
            else assertTrue(held[x, y].red < rest[x, y].red - .02f)
            assertEquals("horizontal inset must stay untouched", rest[5, y], held[5, y])
            assertEquals("capsule corner must stay untouched", rest[11, 1], held[11, 1])
            row.performTouchInput { cancel() }
            compose.waitForIdle()
            assertTrue(delivered.last() is PressInteraction.Cancel)
            assertEquals(rest[x, y], row.captureToImage().toPixelMap()[x, y])
            assertEquals(0, clicks)
        }
        row.performTouchInput { down(center); up() }
        compose.waitForIdle()
        assertTrue(delivered.last() is PressInteraction.Release)
        assertEquals(1, clicks)

        compose.runOnIdle { enabled.value = false; delivered.clear() }
        row.assertIsNotEnabled()
        val rest = row.captureToImage().toPixelMap()
        row.performTouchInput { down(center) }
        compose.waitForIdle()
        assertEquals(rest[rest.width - 40, rest.height / 2], row.captureToImage().toPixelMap()[rest.width - 40, rest.height / 2])
        row.performTouchInput { up() }
        compose.runOnIdle {
            assertTrue(delivered.isEmpty())
            assertEquals(1, clicks)
        }
    }
}
