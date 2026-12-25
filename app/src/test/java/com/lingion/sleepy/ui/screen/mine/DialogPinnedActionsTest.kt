package com.lingion.sleepy.ui.screen.mine

import android.app.Application
import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.lingion.sleepy.R
import com.lingion.sleepy.data.backup.SavedWebDavSettings
import com.lingion.sleepy.data.backup.WebDavConfig
import com.lingion.sleepy.util.HolidayManager
import com.lingion.sleepy.util.HolidayRange
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/** 经典样式 (LocalUiStyle 默认值) 在矮屏上, 弹窗的保存与取消不需要滚动就能看到。 */
// 宽度保持 320dp: Robolectric #8460, Dialog + TextField 在改宽度时布局死循环
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-w320dp-h360dp-mdpi", application = Application::class)
class DialogPinnedActionsTest {
    @get:Rule val compose = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test fun webDavSettingsActionsStayVisibleOnShortScreen() {
        val initial = SavedWebDavSettings(
            config = WebDavConfig("https://dav.example.com", "Sleepy", "user"),
            password = "",
            hasStoredPassword = false,
        )
        compose.setContent {
            MaterialTheme {
                WebDavSettingsDialog(initial, busy = false, errorMessage = null, onDismiss = {},
                    onTestAndSave = { _, _, _ -> }, onForget = {})
            }
        }
        compose.onNodeWithText(context.getString(R.string.webdav_test_and_save)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.cancel)).assertIsDisplayed()
    }

    @Test fun holidayRangeEditorActionsStayVisibleOnShortScreen() {
        val target = HolidayRange(
            "custom", "School group", LocalDate.of(2026, 5, 10), LocalDate.of(2026, 5, 11),
            HolidayManager.TYPE_PUBLIC_HOLIDAY, null,
        )
        compose.setContent {
            MaterialTheme {
                HolidayRangeEditDialog(target, isNew = false, onDismiss = {}, onSave = {}, onDelete = {})
            }
        }
        compose.onNodeWithTag("holiday_edit_confirm").assertIsDisplayed()
        compose.onNodeWithTag("holiday_edit_dismiss").assertIsDisplayed()
    }
}
