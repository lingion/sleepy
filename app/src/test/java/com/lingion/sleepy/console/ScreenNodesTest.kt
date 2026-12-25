package com.lingion.sleepy.console

import android.app.Application
import android.view.View
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.lingion.sleepy.console.ui.Bounds
import com.lingion.sleepy.console.ui.UiNode
import com.lingion.sleepy.console.ui.mergeScreenNodes
import com.lingion.sleepy.console.ui.screenNodesUnder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 界面树要能按文字定位没有打 dbgTag 的控件。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class ScreenNodesTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun untagged_compose_button_is_listed_with_its_text() {
        lateinit var view: View
        compose.setContent {
            view = LocalView.current
            Button(onClick = {}) { Text("保存") }
        }
        val node = compose.runOnIdle { screenNodesUnder(view.rootView) }.single { it.text == "保存" }
        assertTrue(node.clickable)
        assertEquals("Button", node.role)
        assertTrue(node.bounds.right > node.bounds.left)
    }

    @Test
    fun tagged_node_takes_missing_text_instead_of_being_listed_twice() {
        val tagged = UiNode("save", null, "View", "button", true, true, Bounds(0, 0, 100, 40))
        val same = UiNode("save", "保存", "SemanticsNode", "Button", true, true, Bounds(0, 0, 100, 40))
        val other = UiNode(null, "取消", "SemanticsNode", null, true, true, Bounds(0, 50, 100, 90))
        val merged = mergeScreenNodes(listOf(tagged), listOf(same, other))
        assertEquals(listOf("保存", "取消"), merged.map { it.text })
        assertEquals(listOf(0, 1), merged.map { it.order })
    }
}
