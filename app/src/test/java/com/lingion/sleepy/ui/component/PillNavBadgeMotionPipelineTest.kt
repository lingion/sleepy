package com.lingion.sleepy.ui.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Home
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.unit.dp
import com.lingion.sleepy.ui.theme.SleepyThemeProvider
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 底栏徽标圆点: 贴底与悬浮两种底栏都能弹入, 收起后节点真的移除。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "zh-rUS-w360dp-h640dp-port-xhdpi")
class PillNavBadgeMotionPipelineTest {
    @get:Rule val compose = createComposeRule()

    @Test fun badge_dot_appears_and_disappears_in_flat_and_dock_bars() {
        var badge by mutableStateOf(false)
        compose.setContent {
            SleepyThemeProvider(darkTheme = false, themeKey = "default") {
                Column {
                    for (dock in listOf(false, true)) PillNavigationBar(
                        items = listOf(PillNavItemSpec(Icons.Filled.Home, "课表", badge = badge), PillNavItemSpec(Icons.Filled.Check, "我的")),
                        selectedIndex = 0,
                        onSelect = {},
                        dock = dock,
                        modifier = Modifier.fillMaxWidth().height(200.dp),
                    )
                }
            }
        }
        for (shown in listOf(false, true, false)) {
            compose.runOnIdle { badge = shown }
            compose.waitForIdle()
            compose.onAllNodesWithTag("nav-badge", useUnmergedTree = true).assertCountEquals(if (shown) 2 else 0)
        }
    }
}
