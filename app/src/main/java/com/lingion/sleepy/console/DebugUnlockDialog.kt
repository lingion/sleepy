package com.lingion.sleepy.console

import com.lingion.sleepy.ui.component.liquidglass.GlassTextField
import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.lingion.sleepy.R
import com.lingion.sleepy.console.handlers.EnableFlow
import com.lingion.sleepy.ui.component.DialogActionButtons
import com.lingion.sleepy.ui.component.liquidglass.GlasmioIsolatedIconButton
import com.lingion.sleepy.ui.component.liquidglass.GlassAlertDialog as AlertDialog
import com.lingion.sleepy.ui.component.liquidglass.LocalGlassHost
import com.lingion.sleepy.ui.component.liquidglass.glasmioChromeEnabled
import com.lingion.sleepy.ui.theme.LocalUiStyle
import com.lingion.sleepy.ui.theme.UiStyle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 密钥只保存在弹窗内存中，关闭即丢弃，不进入可保存状态。 */
@Composable
fun DebugUnlockDialog(
    onDismiss: () -> Unit,
    onUnlocked: () -> Unit,
    prepare: suspend (Application) -> Boolean = { ConsoleBootstrap.armForUnlock(it) },
    unlock: suspend (String) -> EnableFlow.Result = { ConsoleBootstrap.unlock(it) },
) {
    val app = LocalContext.current.applicationContext as Application
    val nativeActions = LocalUiStyle.current == UiStyle.LiquidGlass && LocalGlassHost.current != null
    val scope = rememberCoroutineScope()
    var passphrase by remember { mutableStateOf("") }
    var ready by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Int?>(null) }
    val status by DebugGate.status.collectAsState()
    val currentOnUnlocked by rememberUpdatedState(onUnlocked)
    var armLeftMs by remember { mutableStateOf(DebugGate.armRemainingMs()) }
    var backoffLeftMs by remember { mutableStateOf(TokenStore.backoffRemainingMs()) }
    var showKey by remember { mutableStateOf(false) }
    // debug 构建解锁不看等待窗口, 不做过期处理
    val expired = armLeftMs == 0L && !DebugGate.debugBuild && !status.releaseUnlocked && !busy
    val canSubmit = ready && !busy && !expired && backoffLeftMs == 0L && passphrase.isNotEmpty()
    fun refreshCountdown() {
        armLeftMs = DebugGate.armRemainingMs()
        backoffLeftMs = TokenStore.backoffRemainingMs()
    }
    LaunchedEffect(Unit) {
        while (true) {
            refreshCountdown()
            delay(500)
        }
    }
    fun submit() {
        if (!canSubmit) return
        busy = true
        scope.launch {
            try {
                when (withContext(Dispatchers.IO) { unlock(passphrase) }) {
                    EnableFlow.Result.OK, EnableFlow.Result.ALREADY_ACTIVE -> {
                        passphrase = ""
                        onUnlocked()
                    }
                    EnableFlow.Result.WRONG_PASSPHRASE -> error = R.string.debug_unlock_wrong_key
                    EnableFlow.Result.BACKOFF -> error = R.string.debug_unlock_backoff
                    EnableFlow.Result.NOT_ARMED -> error = R.string.debug_unlock_expired
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                error = R.string.debug_unlock_service_failed
            } finally {
                refreshCountdown()
                busy = false
            }
        }
    }
    // 重新进入等待态, 保留已输入的密钥
    fun restart() {
        error = null
        ready = false
        DebugGate.armUnlock()
        refreshCountdown()
        scope.launch {
            ready = withContext(Dispatchers.IO) { prepare(app) }
            if (!ready) error = R.string.debug_unlock_service_failed
        }
    }
    // HTTP 也能完成解锁；本地提交期间等待装配返回，避免提前移除并取消提交协程。
    LaunchedEffect(status, busy) {
        if (status.active && status.releaseUnlocked && !busy) currentOnUnlocked()
    }
    LaunchedEffect(Unit) {
        ready = withContext(Dispatchers.IO) { prepare(app) }
        if (!ready) error = R.string.debug_unlock_service_failed
    }
    val actions: @Composable () -> Unit = {
        DialogActionButtons(
            confirmText = stringResource(
                if (expired) R.string.debug_unlock_restart else R.string.debug_unlock_action
            ),
            onConfirm = { if (expired) restart() else submit() },
            confirmEnabled = expired || canSubmit,
            dismissText = stringResource(R.string.cancel),
            onDismiss = onDismiss,
            dismissEnabled = !busy,
            confirmDbgTag = "debug_unlock_confirm",
            dismissDbgTag = "debug_unlock_cancel",
        )
    }
    AlertDialog(
        // 由 Compose 约束宽度，避免平台 Dialog 和输入框最小宽度互相触发重新测量。
        modifier = Modifier.testTag("debug_unlock_dialog").widthIn(max = 560.dp)
            .then(if (nativeActions) Modifier else Modifier.padding(horizontal = 24.dp)),
        properties = DialogProperties(usePlatformDefaultWidth = false),
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(R.string.debug_unlock_title)) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(R.string.debug_unlock_description), style = androidx.compose.material3.MaterialTheme.typography.bodyMedium)
                GlassTextField(
                    modifier = Modifier.fillMaxWidth().testTag("debug_unlock_key"),
                    value = passphrase,
                    onValueChange = { passphrase = it; error = null },
                    label = { Text(stringResource(R.string.debug_unlock_key)) },
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    trailingIcon = {
                        val icon = if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility
                        val label = stringResource(
                            if (showKey) R.string.debug_unlock_key_hide else R.string.debug_unlock_key_show
                        )
                        if (glasmioChromeEnabled()) {
                            GlasmioIsolatedIconButton(
                                icon = icon,
                                contentDescription = label,
                                onClick = { showKey = !showKey },
                            )
                        } else {
                            IconButton(onClick = { showKey = !showKey }) { Icon(icon, contentDescription = label) }
                        }
                    },
                    singleLine = true,
                    enabled = !busy,
                    isError = error != null,
                    shape = com.lingion.sleepy.ui.theme.SleepyTheme.fieldShape,
                    colors = com.lingion.sleepy.ui.theme.SleepyTheme.fieldColors(),
                )
                val message = when {
                    expired -> stringResource(R.string.debug_unlock_expired)
                    backoffLeftMs > 0L -> stringResource(R.string.debug_unlock_backoff_left, wholeSeconds(backoffLeftMs))
                    else -> error?.let { stringResource(it) }
                }
                message?.let {
                    Text(
                        it,
                        Modifier.testTag("debug_unlock_error"),
                        style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                        color = androidx.compose.material3.MaterialTheme.colorScheme.error,
                    )
                }
                if (armLeftMs > 0L && !DebugGate.debugBuild) {
                    Text(
                        stringResource(R.string.debug_unlock_window_left, wholeSeconds(armLeftMs)),
                        Modifier.testTag("debug_unlock_countdown"),
                        style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                        color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (!nativeActions) actions()
            }
        },
        confirmButton = { if (nativeActions) actions() },
        dismissButton = {},
    )
}

private fun wholeSeconds(ms: Long): Int = ((ms + 999L) / 1000L).toInt()

