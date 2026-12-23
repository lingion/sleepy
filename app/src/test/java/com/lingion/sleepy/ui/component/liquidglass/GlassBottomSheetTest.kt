package com.lingion.sleepy.ui.component.liquidglass

import androidx.compose.ui.test.onRoot
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.offset
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import android.view.inspector.WindowInspector
import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.unit.dp
import com.lingion.sleepy.ui.theme.LocalUiStyle
import com.lingion.sleepy.ui.theme.UiStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import androidx.compose.material3.ModalBottomSheet as MaterialBottomSheet

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w400dp-h800dp-mdpi")
class GlassBottomSheetTest {
    @get:Rule val compose = createComposeRule()

    @Test fun glassFloatingMarginsDismissWhileCarrierRemainsInteractive() {
        val open = mutableStateOf(true)
        var dismissals = 0
        var contentClicks = 0
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalUiStyle provides UiStyle.LiquidGlass) {
                    GlassHost(Modifier.fillMaxSize(), background = Color.White) {
                        if (open.value) {
                            GlassModalBottomSheet(
                                onDismissRequest = { dismissals++; open.value = false },
                                sheetState = hiddenSheet(),
                                dragHandle = null,
                                contentWindowInsets = { WindowInsets(0) },
                            ) {
                                Box(Modifier.fillMaxWidth().height(300.dp)
                                    .clickable { contentClicks++ }.testTag("touch-content"))
                            }
                        }
                    }
                }
            }
        }
        repeat(3) { margin ->
            val bounds = compose.onNodeWithTag("touch-content").fetchSemanticsNode().boundsInRoot
            compose.onNodeWithTag("touch-content").performTouchInput {
                click(Offset(2f, height / 2f))
            }
            compose.runOnIdle { assertEquals(margin + 1, contentClicks) }
            val outside = when (margin) {
                0 -> Offset(bounds.left / 2f, bounds.center.y)
                1 -> Offset(bounds.right + 4f, bounds.center.y)
                else -> Offset(bounds.center.x, bounds.bottom + 4f)
            }
            compose.onNode(isDialog()).performTouchInput { click(outside) }
            compose.onNodeWithTag("touch-content").assertDoesNotExist()
            compose.runOnIdle {
                assertEquals("floating margin is outside the sheet's touch surface", margin + 1, dismissals)
                if (margin < 2) open.value = true
            }
        }
    }

    @Test fun glassInsetsItsCarrierAroundACustomHandle() {
        val useGlassWrapper = mutableStateOf(false)
        var materialScope: GlassMaterialScope? = null
        val body: @Composable ColumnScope.() -> Unit = {
            materialScope = LocalGlassMaterialBackdrop.current as? GlassMaterialScope
            Box(Modifier.fillMaxWidth().height(300.dp).background(Color.Magenta).testTag("geometry-content"))
        }
        val handle: @Composable () -> Unit = { Box(Modifier.size(80.dp, 48.dp).testTag("custom-handle")) }
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalUiStyle provides UiStyle.LiquidGlass) {
                    GlassHost(Modifier.fillMaxSize()) {
                        if (useGlassWrapper.value) {
                            GlassModalBottomSheet(
                                onDismissRequest = {}, dragHandle = handle,
                                sheetState = hiddenSheet(),
                                contentWindowInsets = { WindowInsets(bottom = 80) }, content = body,
                            )
                        } else {
                            MaterialBottomSheet(
                                onDismissRequest = {}, dragHandle = handle,
                                sheetState = hiddenSheet(),
                                contentWindowInsets = { WindowInsets(bottom = 80) }, content = body,
                            )
                        }
                    }
                }
            }
        }
        val materialBounds = compose.onNodeWithTag("geometry-content").fetchSemanticsNode().boundsInRoot
        compose.runOnIdle { useGlassWrapper.value = true }
        compose.onNodeWithTag("geometry-content").assertIsDisplayed()
        compose.onNodeWithTag("custom-handle", useUnmergedTree = true).assertIsDisplayed()
        val inset = 8f
        val expected = Rect(materialBounds.left + inset, materialBounds.top - inset,
            materialBounds.right - inset, materialBounds.bottom - inset)
        assertEquals("only glass's outer margins change Material's intrinsic geometry", expected,
            compose.onNodeWithTag("geometry-content").fetchSemanticsNode().boundsInRoot)
        compose.runOnIdle {
            val coordinates = requireNotNull(materialScope?.coordinates)
            val pane = coordinates.boundsInRoot()
            assertEquals("exported material starts at the actual inset carrier", expected.left, pane.left, 1f)
            assertEquals(expected.right, pane.right, 1f)
            assertEquals("bottom inset remains inside the optical carrier", expected.bottom + 80f, pane.bottom, 1f)
            assertEquals("the caller's handle sits inside the carrier", expected.top - 48f, pane.top, 1f)
        }
    }

    @Test fun glassRoundsEveryCornerUnlessTheCallerGivesAShape() {
        val explicit = mutableStateOf(false)
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalUiStyle provides UiStyle.LiquidGlass) {
                    GlassHost(Modifier.fillMaxSize(), background = Color.White) {
                        GlassModalBottomSheet(
                            onDismissRequest = {},
                            sheetState = hiddenSheet(),
                            shape = if (explicit.value) BottomSheetDefaults.ExpandedShape else null,
                            dragHandle = null,
                            contentWindowInsets = { WindowInsets(0) },
                        ) {
                            Box(Modifier.fillMaxWidth().height(300.dp).background(Color.Magenta).testTag("corner-content"))
                        }
                    }
                }
            }
        }
        for (topOnly in listOf(false, true)) {
            compose.runOnIdle { explicit.value = topOnly }
            val bounds = compose.onNodeWithTag("corner-content").fetchSemanticsNode().boundsInRoot
            val image = compose.onNode(isDialog()).captureToImage().asAndroidBitmap()
            fun filled(x: Int, y: Int) = image.getPixel(x, y) == android.graphics.Color.MAGENTA
            val top = bounds.top.toInt() + 1
            val bottom = bounds.bottom.toInt() - 2
            for (x in listOf(bounds.left.toInt() + 1, bounds.right.toInt() - 2)) {
                assertFalse("topOnly=$topOnly top corner at $x is clipped", filled(x, top))
                assertEquals("topOnly=$topOnly bottom corner at $x", topOnly, filled(x, bottom))
            }
            assertTrue("topOnly=$topOnly center", filled(bounds.center.x.toInt(), bounds.center.y.toInt()))
        }
    }

    @Test fun menuRimFollowsATopRoundedSheetInsteadOfDrawingAnOval() {
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalUiStyle provides UiStyle.LiquidGlass) {
                    GlassHost(Modifier.fillMaxSize(), background = Color(0xFFF0F0F2)) {
                        Box(Modifier.offset(40.dp, 200.dp).size(320.dp, 300.dp).glassControl(
                            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                            enabled = false, registerPane = false, role = GlassMaterialRole.Menu,
                        ))
                    }
                }
            }
        }
        val image = compose.onRoot().captureToImage().asAndroidBitmap()
        val nearSide = image.getPixel(78, 250)
        val inside = image.getPixel(100, 250)
        assertTrue("the side is straight here, so no rim may cross it: ${Integer.toHexString(nearSide)} ${Integer.toHexString(inside)}",
            listOf(16, 8, 0).all { kotlin.math.abs((nearSide shr it and 0xFF) - (inside shr it and 0xFF)) < 8 })
    }

    @Test fun glassHalfHeightSheetDrawsClosesAndReopens() {
        val open = mutableStateOf(true)
        val menuOpen = mutableStateOf(false)
        var sheetScene: GlassHostState? = null
        var menuSource: GlassHostState? = null
        var dismissals = 0
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalUiStyle provides UiStyle.LiquidGlass) {
                    GlassHost(Modifier.fillMaxSize(), background = Color.White) {
                        if (open.value) {
                            GlassModalBottomSheet(
                                onDismissRequest = { dismissals++; open.value = false },
                                sheetState = hiddenSheet(),
                                modifier = Modifier.testTag("sheet"),
                            ) {
                                sheetScene = LocalGlassPopupScene.current
                                Box(Modifier.fillMaxWidth().height(300.dp).testTag("sheet-content")) {
                                    Box(Modifier.size(80.dp).background(Color.Magenta).testTag("visible-marker"))
                                    if (menuOpen.value) {
                                        GlassDropdownMenu(expanded = true, onDismissRequest = { menuOpen.value = false }) {
                                            menuSource = LocalGlassOverlaySamplingHost.current
                                            Text("Nested sheet menu")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        repeat(2) { opening ->
            compose.onNodeWithTag("sheet-content").assertIsDisplayed()
            val bounds = compose.onNodeWithTag("sheet-content").fetchSemanticsNode().boundsInRoot
            assertEquals("half-height content must retain its intrinsic height", 300f, bounds.height, 1f)
            assertTrue("sheet must remain bottom aligned, not stretched to full screen", bounds.top > 300f)
            val image = compose.onNodeWithTag("visible-marker").captureToImage().asAndroidBitmap()
            assertEquals(
                "opening $opening: semantic visibility must also produce foreground pixels",
                android.graphics.Color.MAGENTA,
                image.getPixel(image.width / 2, image.height / 2),
            )

            compose.runOnIdle { menuOpen.value = true }
            compose.onNodeWithText("Nested sheet menu").assertIsDisplayed()
            compose.runOnIdle {
                assertNotNull(sheetScene)
                assertSame("nested glass menu samples the sheet, not the route", sheetScene, menuSource)
                menuOpen.value = false
            }
            compose.onNodeWithTag("sheet").performTouchInput { swipeDown(durationMillis = 150) }
            compose.waitForIdle()
            compose.onNodeWithTag("sheet-content").assertDoesNotExist()
            compose.runOnIdle {
                assertEquals(opening + 1, dismissals)
                if (opening == 0) open.value = true
            }
        }
    }

    /** 经典样式下三种浮层都退回 Material 实现,仍然显示内容并回传关闭请求。 */
    @Test fun classicStyleKeepsTheMaterialAlertMenuAndSheet() {
        val shown = mutableStateOf("alert")
        val dismissed = mutableListOf<String>()
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalUiStyle provides UiStyle.Classic) {
                    GlassHost(Modifier.fillMaxSize()) {
                        val dismiss = { dismissed += shown.value; shown.value = "none" }
                        val body = @Composable {
                            assertNull("$dismissed: Material overlays export no optical scope", LocalGlassMaterialBackdrop.current)
                            Box(Modifier.size(80.dp).testTag("body"))
                        }
                        when (shown.value) {
                            "alert" -> GlassAlertDialog(onDismissRequest = dismiss, confirmButton = {}, text = body)
                            "menu" -> GlassDropdownMenu(expanded = true, onDismissRequest = dismiss) { body() }
                            "sheet" -> GlassModalBottomSheet(onDismissRequest = dismiss, sheetState = hiddenSheet()) { body() }
                        }
                    }
                }
            }
        }
        for (kind in listOf("alert", "menu", "sheet")) {
            compose.runOnIdle { shown.value = kind }
            compose.onNodeWithTag("body").assertIsDisplayed()
            compose.runOnUiThread {
                val window = WindowInspector.getGlobalWindowViews().last()
                window.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK))
                window.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK))
            }
            compose.onNodeWithTag("body").assertDoesNotExist()
        }
        assertEquals(listOf("alert", "menu", "sheet"), dismissed)
    }

    @Composable private fun hiddenSheet() = rememberBottomSheetState(
        initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )
}
