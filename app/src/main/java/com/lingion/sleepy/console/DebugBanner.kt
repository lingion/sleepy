package com.lingion.sleepy.console

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.lingion.sleepy.R
import com.lingion.sleepy.console.ui.dbgTag
import com.lingion.sleepy.ui.component.DialogActionButtons
import com.lingion.sleepy.ui.component.liquidglass.GlassAlertDialog
import com.lingion.sleepy.ui.component.liquidglass.GlassTextButton
import com.lingion.sleepy.ui.component.liquidglass.LocalGlassHost
import com.lingion.sleepy.ui.theme.LocalUiStyle
import com.lingion.sleepy.ui.theme.SleepyTheme
import com.lingion.sleepy.ui.theme.UiStyle

/**
 * release 解锁态顶栏红条（Task 7, SPEC §5.3 降级可见性）：
 * isReleaseUnlocked=true 时常驻显示解锁状态 + 带确认的关闭按钮。
 *
 * 接入：各 Activity 的根内容用 [DebugBannerHost] 包一层。
 * debug 构建不显示（debug 全开是常态, 红条只服务 release 的异常解锁态）。
 * 关闭走 [ConsoleBootstrap.stop] 单入口。
 */
@Composable
fun DebugModeBanner() {
    val status by DebugGate.status.collectAsState()
    if (!status.isBannerVisible()) return
    var confirming by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.errorContainer)
            .statusBarsPadding()
            .padding(horizontal = SleepyTheme.Spacing.sm, vertical = SleepyTheme.Spacing.xxs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(R.string.debug_unlock_active),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier
                .weight(1f)
                .dbgTag("debug_banner", role = "text")
        )
        GlassTextButton(
            onClick = { confirming = true },
            modifier = Modifier.dbgTag("debug_banner_deactivate", text = "DEACTIVATE", role = "button")
        ) {
            Text(
                text = stringResource(R.string.debug_unlock_stop),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
        }
    }
    if (confirming) {
        StopDebugConfirmDialog(
            confirmDbgTag = "debug_banner_deactivate_confirm",
            onDismiss = { confirming = false },
        )
    }
}

/** 关闭调试模式的确认弹窗, 红条与关于页面板共用。 */
@Composable
internal fun StopDebugConfirmDialog(confirmDbgTag: String, onDismiss: () -> Unit) {
    // 液态玻璃的动作组放在按钮槽; 经典风格的全宽按钮行放在正文末尾。
    val nativeActions = LocalUiStyle.current == UiStyle.LiquidGlass && LocalGlassHost.current != null
    val actions: @Composable () -> Unit = {
        DialogActionButtons(
            confirmText = stringResource(R.string.debug_unlock_stop),
            onConfirm = {
                onDismiss()
                ConsoleBootstrap.stop()
            },
            dismissText = stringResource(R.string.cancel),
            onDismiss = onDismiss,
            destructive = true,
            confirmDbgTag = confirmDbgTag,
        )
    }
    GlassAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.debug_unlock_stop)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(SleepyTheme.Spacing.md)) {
                Text(stringResource(R.string.debug_unlock_stop_confirm))
                if (!nativeActions) actions()
            }
        },
        confirmButton = { if (nativeActions) actions() },
    )
}

private fun DebugGate.Status.isBannerVisible(): Boolean = active && releaseUnlocked && !debugBuild

/**
 * Activity 根包装: 红条占据自己的高度, 页面整体下移。红条已经处理了状态栏内边距,
 * 所以对下方内容标记该内边距已消费, 避免顶栏重复留白。
 */
@Composable
fun DebugBannerHost(content: @Composable () -> Unit) {
    val status by DebugGate.status.collectAsState()
    Column(Modifier.fillMaxSize()) {
        DebugModeBanner()
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .then(
                    if (status.isBannerVisible()) Modifier.consumeWindowInsets(WindowInsets.statusBars)
                    else Modifier
                )
        ) { content() }
    }
}
