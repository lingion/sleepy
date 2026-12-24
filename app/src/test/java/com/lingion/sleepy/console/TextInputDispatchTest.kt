package com.lingion.sleepy.console

import android.content.Context
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import androidx.test.core.app.ApplicationProvider
import com.lingion.sleepy.console.ui.typeInto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 文本输入要么完整送达, 要么如实失败。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TextInputDispatchTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private class KeyView(context: Context) : View(context) {
        val downs = mutableListOf<Pair<Int, Boolean>>()
        override fun dispatchKeyEvent(event: KeyEvent): Boolean {
            if (event.action == KeyEvent.ACTION_DOWN) downs += event.keyCode to event.isShiftPressed
            return true
        }
    }

    @Test
    fun input_connection_receives_the_whole_text() {
        val committed = StringBuilder()
        val view = object : View(context) {
            override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection =
                object : BaseInputConnection(this, false) {
                    override fun commitText(text: CharSequence, newCursorPosition: Int): Boolean {
                        committed.append(text)
                        return true
                    }
                }
        }
        assertTrue(typeInto(view, "高数_A"))
        assertEquals("高数_A", committed.toString())
    }

    @Test
    fun key_fallback_is_all_or_nothing_and_shifts_underscore() {
        val view = KeyView(context)
        assertFalse(typeInto(view, "a高"))
        assertTrue(view.downs.isEmpty())
        assertTrue(typeInto(view, "_-"))
        assertEquals(listOf(KeyEvent.KEYCODE_MINUS to true, KeyEvent.KEYCODE_MINUS to false), view.downs)
    }
}
