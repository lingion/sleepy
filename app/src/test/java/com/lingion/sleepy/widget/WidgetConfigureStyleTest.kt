package com.lingion.sleepy.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.sp
import androidx.test.core.app.ApplicationProvider
import com.lingion.sleepy.R
import com.lingion.sleepy.ui.theme.UiStyle
import com.lingion.sleepy.util.AppPrefs
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "night")
class WidgetConfigureStyleTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun reeditFromLauncherUsesAppSettingsTypeScale() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val previous = AppPrefs.getUiStyle(context)
        AppPrefs.setUiStyle(context, UiStyle.LiquidGlass)
        val intent = Intent(context, WidgetConfigureActivity::class.java)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 42)
            .putExtra(WidgetConfigureCore.EXTRA_REEDIT, true)
        val controller = Robolectric.buildActivity(WidgetConfigureActivity::class.java, intent)
        try {
            val activity = controller.setup().get()
            val label = activity.getString(R.string.widget_edit_default_label)
            compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(label))
            val layouts = mutableListOf<TextLayoutResult>()
            compose.onNodeWithText(label, useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            assertEquals(14.sp, layouts.single().layoutInput.style.fontSize)
        } finally {
            controller.pause().stop().destroy()
            AppPrefs.setUiStyle(context, previous)
        }
    }
}
