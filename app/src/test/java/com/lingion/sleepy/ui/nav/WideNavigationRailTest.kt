package com.lingion.sleepy.ui.nav

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import com.lingion.sleepy.Tab
import com.lingion.sleepy.ui.component.liquidglass.GlassHost
import com.lingion.sleepy.ui.component.rememberOfficialNavIconMotion
import com.lingion.sleepy.ui.theme.LocalUiStyle
import com.lingion.sleepy.ui.theme.UiStyle
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w900dp-h420dp-land-mdpi")
class WideNavigationRailTest {
    @get:Rule val compose = createComposeRule()

    @Test fun onlyRightDestinationsAreSelectableAndSwipingNeverChangesTabs() {
        val selected = mutableStateOf(Tab.Today)
        val style = mutableStateOf(UiStyle.LiquidGlass)
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalUiStyle provides style.value) {
                    GlassHost {
                        WideNavigationRail(selected.value, true,
                            rememberOfficialNavIconMotion(Tab.entries.map { it.motionKey }, selected.value.ordinal),
                        ) { selected.value = it }
                    }
                }
            }
        }
        compose.onNodeWithTag("glass-rail").assertIsDisplayed()
        compose.onNodeWithTag("rail-Schedule").assertDoesNotExist()
        for (mode in listOf(UiStyle.LiquidGlass, UiStyle.Classic)) {
            compose.runOnIdle { style.value = mode }
            val manage = compose.onNodeWithTag("rail-Manage")
            manage.performTouchInput { swipeRight() }
            compose.runOnIdle { assertEquals(Tab.Today, selected.value) }
            manage.performTouchInput { click() }
            manage.assertIsSelected()
            compose.onNodeWithTag("rail-Mine").performClick().assertIsSelected()
            compose.onNodeWithTag("rail-Today").performClick().assertIsSelected()
        }
        compose.onNodeWithTag("glass-rail").assertDoesNotExist()
    }

    @Test fun lastDestinationRemainsReachableInShortLandscapeWindows() {
        val selected = mutableStateOf(Tab.Today)
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalUiStyle provides UiStyle.LiquidGlass) {
                    GlassHost {
                        Box(Modifier.height(168.dp)) {
                            WideNavigationRail(selected.value, false,
                                rememberOfficialNavIconMotion(Tab.entries.map { it.motionKey }, selected.value.ordinal),
                            ) { selected.value = it }
                        }
                    }
                }
            }
        }
        compose.onNodeWithTag("rail-Mine").performScrollTo().assertIsDisplayed().performTouchInput { click() }
        compose.runOnIdle { assertEquals(Tab.Mine, selected.value) }
    }
}
