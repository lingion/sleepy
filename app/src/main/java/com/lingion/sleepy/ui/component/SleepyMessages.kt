package com.lingion.sleepy.ui.component

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.padding
import com.lingion.sleepy.ui.component.liquidglass.GlassSnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.window.Popup
import com.lingion.sleepy.ui.component.liquidglass.LocalGlassOverlay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 页面内操作结果的统一出口: 页面还在时用提示条, 页面已离开时退回系统吐司。
 * 表单校验错误用行内文字, 不走这里。
 */
@Stable
class SleepyMessages(
    private val context: Context,
    private val scope: CoroutineScope,
) {
    val host = SnackbarHostState()

    fun show(message: String) {
        if (!scope.isActive) {
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            return
        }
        scope.launch {
            host.currentSnackbarData?.dismiss()
            host.showSnackbar(message)
        }
    }
}

@Composable
fun rememberSleepyMessages(): SleepyMessages {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    return remember(context, scope) { SleepyMessages(context, scope) }
}

/** 由 [SleepySubpageScaffold] 提供; 不在脚手架里时为空。 */
val LocalSleepyMessages = staticCompositionLocalOf<SleepyMessages?> { null }

/** 给没有脚手架的整页使用: 提示条浮在底部, 不占页面布局。 */
@Composable
fun SleepyMessagesPopup(messages: SleepyMessages) {
    if (messages.host.currentSnackbarData == null) return
    val bottom = LocalNavExtraBottomPadding.current
    Popup(alignment = Alignment.BottomCenter) {
        CompositionLocalProvider(LocalGlassOverlay provides true) {
            GlassSnackbarHost(messages.host, Modifier.padding(bottom = bottom))
        }
    }
}
