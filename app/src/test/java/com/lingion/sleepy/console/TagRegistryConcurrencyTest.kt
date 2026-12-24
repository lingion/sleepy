package com.lingion.sleepy.console

import android.view.View
import androidx.test.core.app.ApplicationProvider
import com.lingion.sleepy.console.ui.TagRegistry
import java.lang.ref.WeakReference
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 读者拿到的节点列表不受之后注册和注销的影响。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TagRegistryConcurrencyTest {

    @Before
    fun activate() {
        DebugGate.activate(debugBuild = true, releaseUnlocked = false)
        TagRegistry.clear()
    }

    @After
    fun deactivate() {
        TagRegistry.clear()
        DebugGate.deactivate()
    }

    @Test
    fun readers_keep_a_stable_list_while_the_registry_changes() {
        val views = List(2) { View(ApplicationProvider.getApplicationContext()) }
        fun entry(v: View) = TagRegistry.Entry(
            text = null, role = null, className = null, clickable = true, viewRef = WeakReference(v),
        )
        TagRegistry.put("t", entry(views[0]))
        val seen = TagRegistry.entriesFor("t")
        TagRegistry.put("t", entry(views[1]))
        assertEquals(1, seen.size)
        assertEquals(2, TagRegistry.entriesFor("t").size)
        TagRegistry.removeEntry("t", views[0], null)
        TagRegistry.removeEntry("t", views[1], null)
        assertEquals(1, seen.size)
        assertEquals(0, TagRegistry.entriesFor("t").size)
    }
}
