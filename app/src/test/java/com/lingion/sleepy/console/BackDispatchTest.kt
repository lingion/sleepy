package com.lingion.sleepy.console

import android.app.Activity
import android.app.Application
import android.content.Context
import android.view.KeyEvent
import android.view.View
import androidx.activity.ComponentDialog
import androidx.activity.addCallback
import com.lingion.sleepy.console.ui.dispatchBack
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** 返回动作要送到弹窗自己的返回回调, 不能依赖 Android 13 起失效的合成 BACK 键。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class BackDispatchTest {
    private class KeyView(context: Context) : View(context) {
        val downs = mutableListOf<Int>()
        override fun dispatchKeyEvent(event: KeyEvent): Boolean {
            if (event.action == KeyEvent.ACTION_DOWN) downs += event.keyCode
            return true
        }
    }

    @Test
    fun component_dialog_receives_back_through_its_dispatcher() {
        val controller = Robolectric.buildActivity(Activity::class.java).setup()
        try {
            val activity = controller.get()
            val dialog = ComponentDialog(activity)
            var backs = 0
            dialog.onBackPressedDispatcher.addCallback { backs++ }
            dialog.setContentView(View(activity))
            dialog.show()
            shadowOf(activity.mainLooper).idle()
            dispatchBack(activity, dialog.window!!.decorView)
            assertEquals(1, backs)
            dialog.dismiss()
        } finally {
            controller.pause().stop().destroy()
        }
    }

    @Test
    fun window_without_dispatcher_receives_escape() {
        val controller = Robolectric.buildActivity(Activity::class.java).setup()
        try {
            val view = KeyView(controller.get())
            dispatchBack(controller.get(), view)
            assertEquals(listOf(KeyEvent.KEYCODE_ESCAPE), view.downs)
        } finally {
            controller.pause().stop().destroy()
        }
    }
}
