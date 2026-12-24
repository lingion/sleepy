package com.lingion.sleepy.ui.screen.mine

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.lingion.sleepy.data.CustomThemeStore
import com.lingion.sleepy.ui.theme.ThemePresets
import com.lingion.sleepy.util.AppPrefs
import com.lingion.sleepy.widget.WidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** 自定义主题编辑页的落盘与应用: [themeId] 为空表示新建。 */
@Composable
fun CustomThemeEditorDestination(themeId: String?, onClose: () -> Unit) {
    val context = LocalContext.current.applicationContext
    // 只在进页面时读一次: 删除后退场动画期间仍保留原内容
    val existing = remember(themeId) { CustomThemeStore.getAll(context) }
    val editing = remember(existing) { existing.firstOrNull { it.id == themeId } }
    // 页面关闭后小组件刷新仍要跑完, 不能用页面级作用域
    val widgetScope = remember { CoroutineScope(SupervisorJob() + Dispatchers.Default) }
    fun refreshWidgets() {
        widgetScope.launch { WidgetUpdater.notifyDataChanged(context) }
    }

    CustomThemeEditorScreen(
        editing = editing,
        nextThemeNumber = existing.size + 1,
        onBack = onClose,
        onSaved = { saved ->
            CustomThemeStore.save(context, saved)
            // 保存即应用: themeKeyFlow 只听 theme_key, 只写主题文件不会触发重组
            AppPrefs.setThemeKey(context, ThemePresets.CUSTOM_KEY_PREFIX + saved.id)
            refreshWidgets()
            onClose()
        },
        onDeleted = { id ->
            CustomThemeStore.delete(context, id)
            // 删除的正是当前应用主题时写回 default(与 unknown-key 回落语义一致)
            if (AppPrefs.getThemeKey(context) == ThemePresets.CUSTOM_KEY_PREFIX + id) {
                AppPrefs.setThemeKey(context, ThemePresets.KEY_DEFAULT)
                refreshWidgets()
            }
            onClose()
        },
    )
}
