package com.lingion.sleepy.ui.component.liquidglass

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.lingion.sleepy.ui.component.SettingToggleRow
import com.lingion.sleepy.ui.component.SettingsFlatCard
import com.lingion.sleepy.ui.theme.SleepyThemeProvider
import com.lingion.sleepy.ui.theme.UiStyle
import com.lingion.sleepy.util.AppPrefs
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/** 真实设置页控件:横向按住后再缓慢下移并停留,页面不得跟着滚动。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN-w360dp-h640dp-port-xhdpi")
class GlassSettingsHeldDragTest {
    @get:Rule val compose = createComposeRule()

    @Test fun settingsControlsHoldThePageDuringSlowVerticalDragAndPause() {
        AppPrefs.setUiStyle(ApplicationProvider.getApplicationContext<Context>(), UiStyle.LiquidGlass)
        lateinit var list: LazyListState
        var checked by mutableStateOf(false)
        var selected by mutableIntStateOf(0)
        compose.setContent {
            CompositionLocalProvider(LocalDockInputTimeNanos provides { compose.mainClock.currentTime * 1_000_000L }) {
                SleepyThemeProvider(darkTheme = false) {
                    list = rememberLazyListState(initialFirstVisibleItemIndex = 4)
                    LazyColumn(Modifier.fillMaxSize(), state = list) {
                        items(5) { Spacer(Modifier.height(100.dp)) }
                        item {
                            Column(Modifier.padding(16.dp)) {
                                SettingsFlatCard("Toggle") {
                                    SettingToggleRow("Toggle", checked, { checked = it }, dbg = "control")
                                }
                                SettingsFlatCard("Tabs", options = listOf("First", "Second"),
                                    selectedKey = selected, onSelect = { selected = it })
                            }
                        }
                        items(20) { Spacer(Modifier.height(100.dp)) }
                    }
                }
            }
        }
        val toggle = compose.onNodeWithTag("control")
        val tabs = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.SelectableGroup), useUnmergedTree = true)
        for ((name, control) in listOf("toggle" to toggle, "tabs" to tabs)) {
            fun position() = list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset
            fun committed() = if (name == "toggle") checked else selected == 1
            val origin = compose.runOnIdle { position() }
            fun assertHeld(moment: String) = compose.runOnIdle {
                assertEquals("$name: page jumped $moment", origin, position())
                assertFalse("$name: committed $moment", committed())
            }
            compose.mainClock.autoAdvance = false
            control.performTouchInput { down(Offset(width * .25f, centerY)) }
            compose.runOnIdle { }
            compose.mainClock.advanceTimeBy(100)
            control.performTouchInput { moveBy(Offset(width * .55f, 0f), 32) }
            compose.runOnIdle { }
            compose.mainClock.advanceTimeBy(100)
            repeat(40) { frame ->
                control.performTouchInput { moveBy(Offset(0f, 12f), 16) }
                compose.runOnIdle { }
                compose.mainClock.advanceTimeByFrame()
                assertHeld("at slow-move frame $frame")
            }
            compose.mainClock.advanceTimeBy(4_000)
            // Also flush Android Handler deadlines, independent of the Compose animation clock.
            compose.runOnUiThread { ShadowLooper.idleMainLooper(4_000) }
            assertHeld("during the pause")
            control.performTouchInput { up() }
            compose.mainClock.autoAdvance = true
            compose.runOnIdle {
                assertEquals("$name: page jumped on release", origin, position())
                assertTrue("$name: release commits", committed())
            }
        }
    }
}
