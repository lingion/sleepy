package com.lingion.sleepy.console

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.lingion.sleepy.R
import com.lingion.sleepy.console.ui.dbgTag
import com.lingion.sleepy.ui.component.liquidglass.GlassTextButton
import com.lingion.sleepy.ui.theme.SleepyTheme
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.delay

private const val EXPIRY_CHECK_MS = 15_000L

/**
 * 关于页的调试会话面板: 本机解锁后电脑端客户端需要的令牌只能从这里取得
 * (release 的探活接口不回显)。令牌默认遮挡, 复制时标记为敏感内容。
 */
@Composable
fun DebugSessionPanel() {
    val context = LocalContext.current
    val status by DebugGate.status.collectAsState()
    // 调试包探活会重签令牌而不改变 status, 所以还要跟随令牌版本号。
    val revision by TokenStore.revision.collectAsState()
    val token = remember(status, revision) { TokenStore.issue() }
    val expiresAt = remember(status, revision) { TokenStore.expiresAtMs() }
    // 页面停留期间到期没有事件通知: 定期检查, issue() 清掉过期令牌时版本号随之变化。
    LaunchedEffect(token) {
        while (TokenStore.issue() != null) delay(EXPIRY_CHECK_MS)
    }
    var copied by remember(token) { mutableStateOf(false) }
    var confirmingStop by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(SleepyTheme.Spacing.xxs)) {
        Text(
            stringResource(R.string.debug_unlock_active),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        val detailColor = MaterialTheme.colorScheme.onSurfaceVariant
        if (token == null) {
            Text(stringResource(R.string.debug_token_expired), style = MaterialTheme.typography.bodySmall, color = detailColor)
        } else {
            Text(
                stringResource(R.string.debug_token_label, "••••••••" + token.takeLast(4)),
                style = MaterialTheme.typography.bodySmall,
                color = detailColor,
            )
            expiresAt?.let {
                val time = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(it))
                Text(stringResource(R.string.debug_token_expires, time), style = MaterialTheme.typography.bodySmall, color = detailColor)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(SleepyTheme.Spacing.xs)) {
            if (token != null) {
                GlassTextButton(
                    onClick = {
                        copySensitive(context, token)
                        copied = true
                    },
                    modifier = Modifier.dbgTag("debug_token_copy", role = "button"),
                ) {
                    Text(stringResource(if (copied) R.string.debug_token_copied else R.string.debug_token_copy))
                }
            }
            GlassTextButton(
                onClick = { confirmingStop = true },
                modifier = Modifier.dbgTag("debug_session_stop", role = "button"),
            ) {
                Text(stringResource(R.string.debug_unlock_stop))
            }
        }
    }
    if (confirmingStop) {
        StopDebugConfirmDialog(
            confirmDbgTag = "debug_session_stop_confirm",
            onDismiss = { confirmingStop = false },
        )
    }
}

private fun copySensitive(context: Context, value: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    val clip = ClipData.newPlainText("debug_token", value)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        clip.description.extras = PersistableBundle().apply {
            putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
        }
    }
    clipboard.setPrimaryClip(clip)
}
