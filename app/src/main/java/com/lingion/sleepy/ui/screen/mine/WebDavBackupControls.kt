package com.lingion.sleepy.ui.screen.mine

import com.lingion.sleepy.ui.component.cancelSettingsRowSwipe
import com.lingion.sleepy.ui.component.liquidglass.GlassTextField
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.lingion.sleepy.R
import com.lingion.sleepy.data.backup.SavedWebDavSettings
import com.lingion.sleepy.data.backup.WebDavConfig
import com.lingion.sleepy.data.backup.WebDavRemoteBackup
import com.lingion.sleepy.ui.component.DialogActionButtons
import com.lingion.sleepy.ui.component.liquidglass.LocalGlassHost
import com.lingion.sleepy.ui.component.SettingsLayout
import com.lingion.sleepy.ui.component.SettingsGroupedList
import com.lingion.sleepy.ui.component.SettingsListRow
import com.lingion.sleepy.ui.component.SettingsRowDivider
import com.lingion.sleepy.ui.component.liquidglass.GlassAlertDialog as AlertDialog
import com.lingion.sleepy.ui.component.liquidglass.GlassIconButton as IconButton
import com.lingion.sleepy.ui.component.liquidglass.GlassTextButton as TextButton
import com.lingion.sleepy.ui.theme.SleepyTheme
import com.lingion.sleepy.ui.theme.noRippleClickable
import com.lingion.sleepy.ui.component.liquidglass.GlasmioIsolatedIconButton
import com.lingion.sleepy.ui.component.liquidglass.SleepyGlassActionButton
import com.lingion.sleepy.ui.component.liquidglass.glasmioChromeEnabled
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import com.lingion.sleepy.ui.theme.LocalUiStyle
import com.lingion.sleepy.ui.theme.UiStyle

@Composable
internal fun WebDavBackupCard(
    settings: SavedWebDavSettings?,
    busy: Boolean,
    onConfigure: () -> Unit,
    onUpload: () -> Unit,
    onRestore: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    if (SettingsLayout.isGlasmioSettings) {
        SettingsGroupedList {
            SettingsListRow(
                title = stringResource(R.string.webdav_section_title),
                subtitle = if (settings == null) stringResource(R.string.webdav_section_sub)
                else stringResource(R.string.webdav_configured_sub, settings.config.serverUrl),
                onClick = onConfigure,
                showTopSeparator = false,
            )
            if (settings != null) {
                if (settings.passwordNeedsReentry) {
                    SettingsListRow(
                        title = stringResource(R.string.webdav_password_reentry_notice),
                        titleColor = colors.error,
                        showDisclosure = false,
                    )
                }
                SettingsListRow(
                    title = if (busy) stringResource(R.string.webdav_working) else stringResource(R.string.webdav_upload),
                    trailing = if (busy) {
                        { CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp) }
                    } else null,
                    onClick = onUpload,
                    enabled = !busy && !settings.passwordNeedsReentry,
                    showDisclosure = false,
                )
                SettingsListRow(
                    title = stringResource(R.string.webdav_restore),
                    onClick = onRestore,
                    enabled = !busy && !settings.passwordNeedsReentry,
                    showDisclosure = false,
                )
            }
        }
        return
    }
    Column(
        modifier = Modifier.fillMaxWidth()
            .clip(if (LocalUiStyle.current == UiStyle.LiquidGlass) SleepyTheme.glassCardShape else SleepyTheme.shapes.large)
            .background(colors.surfaceContainer)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth()
                .cancelSettingsRowSwipe().noRippleClickable(onConfigure)
                .heightIn(min = SettingsLayout.minRowHeight)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SettingsLayout.controlGap)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(SettingsLayout.descriptionGap)
            ) {
                Text(
                    text = stringResource(R.string.webdav_section_title),
                    style = SettingsLayout.itemStyle,
                    color = colors.onSurface,
                )
                Text(
                    text = if (settings == null) stringResource(R.string.webdav_section_sub)
                    else stringResource(R.string.webdav_configured_sub, settings.config.serverUrl),
                    style = SettingsLayout.descriptionStyle,
                    color = colors.onSurfaceVariant,
                )
            }
            Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = colors.onSurfaceVariant)
        }
        if (settings != null) {
            SettingsRowDivider(SettingsLayout.dividerInset)
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (settings.passwordNeedsReentry) {
                    Text(
                        stringResource(R.string.webdav_password_reentry_notice),
                        style = SettingsLayout.descriptionStyle,
                        color = colors.error,
                    )
                }
                SleepyGlassActionButton(onClick = onUpload, enabled = !busy && !settings.passwordNeedsReentry, modifier = Modifier.fillMaxWidth()) {
                    if (busy) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    else Text(stringResource(R.string.webdav_upload))
                    if (busy) {
                        Spacer(Modifier.size(8.dp))
                        Text(stringResource(R.string.webdav_working))
                    }
                }
                SettingsRowDivider()
                TextButton(onClick = onRestore, enabled = !busy && !settings.passwordNeedsReentry, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.webdav_restore))
                }
            }
        }
    }
}

@Composable
internal fun WebDavUploadConfirmationDialog(
    serverUrl: String,
    directory: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val nativeActions = LocalUiStyle.current == UiStyle.LiquidGlass && LocalGlassHost.current != null
    val actions: @Composable () -> Unit = {
        DialogActionButtons(
            confirmText = stringResource(R.string.webdav_confirm_upload),
            onConfirm = onConfirm,
            dismissText = stringResource(R.string.cancel),
            onDismiss = onDismiss,
        )
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.webdav_upload_confirm_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.webdav_upload_confirm_target, serverUrl, directory))
                Text(stringResource(R.string.webdav_privacy_notice), style = SettingsLayout.descriptionStyle)
                if (!nativeActions) actions()
            }
        },
        confirmButton = { if (nativeActions) actions() },
        dismissButton = {},
    )
}

@Composable
internal fun WebDavSettingsDialog(
    initial: SavedWebDavSettings?,
    busy: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onTestAndSave: (WebDavConfig, passwordForTest: String, passwordToSave: String?) -> Unit,
    onForget: () -> Unit,
) {
    var serverUrl by remember(initial?.config?.serverUrl) { mutableStateOf(initial?.config?.serverUrl.orEmpty()) }
    var directory by remember(initial?.config?.directory) { mutableStateOf(initial?.config?.directory ?: "Sleepy") }
    var username by remember(initial?.config?.username) { mutableStateOf(initial?.config?.username.orEmpty()) }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var showForgetConfirmation by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme

    val nativeActions = LocalUiStyle.current == UiStyle.LiquidGlass && LocalGlassHost.current != null
    val actions: @Composable () -> Unit = {
        DialogActionButtons(
            confirmText = stringResource(if (busy) R.string.webdav_testing else R.string.webdav_test_and_save),
            confirmEnabled = !busy,
            onConfirm = {
                val config = WebDavConfig(serverUrl, directory, username)
                val passwordForTest = when {
                    password.isNotEmpty() -> password
                    initial?.hasStoredPassword == true -> initial.password
                    else -> ""
                }
                val passwordToSave = when {
                    password.isNotEmpty() -> password
                    initial?.hasStoredPassword == true -> null
                    else -> ""
                }
                onTestAndSave(config, passwordForTest, passwordToSave)
            },
            dismissText = stringResource(R.string.cancel),
            onDismiss = onDismiss,
            dismissEnabled = !busy,
        )
    }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(R.string.webdav_config_title)) },
        text = {
            // 经典样式的动作行放在滚动区之外: 滚动列只占剩余高度, 保存与取消始终可见
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(
                    modifier = Modifier.weight(1f, fill = false).fillMaxWidth().heightIn(max = 520.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    GlassTextField(
                        value = serverUrl,
                        onValueChange = { serverUrl = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.webdav_server_url)) },
                        singleLine = true,
                        shape = SleepyTheme.fieldShape,
                        colors = SleepyTheme.fieldColors(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    )
                    GlassTextField(
                        value = directory,
                        onValueChange = { directory = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.webdav_directory)) },
                        supportingText = { Text(stringResource(R.string.webdav_directory_hint)) },
                        singleLine = true,
                        shape = SleepyTheme.fieldShape,
                        colors = SleepyTheme.fieldColors(),
                    )
                    GlassTextField(
                        value = username,
                        onValueChange = { username = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.webdav_username)) },
                        singleLine = true,
                        shape = SleepyTheme.fieldShape,
                        colors = SleepyTheme.fieldColors(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                    )
                    GlassTextField(
                        value = password,
                        onValueChange = { password = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.webdav_password)) },
                        supportingText = {
                            Text(
                                stringResource(
                                    if (initial?.hasStoredPassword == true) R.string.webdav_password_keep_hint
                                    else R.string.webdav_password_optional_hint
                                )
                            )
                        },
                        singleLine = true,
                        shape = SleepyTheme.fieldShape,
                        colors = SleepyTheme.fieldColors(),
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        trailingIcon = {
                            if (glasmioChromeEnabled()) {
                                GlasmioIsolatedIconButton(
                                    icon = if (passwordVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = stringResource(
                                        if (passwordVisible) R.string.webdav_password_hide else R.string.webdav_password_show
                                    ),
                                    onClick = { passwordVisible = !passwordVisible },
                                    modifier = Modifier,
                                )
                            } else {
                                IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                    Icon(
                                        imageVector = if (passwordVisible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                        contentDescription = stringResource(
                                            if (passwordVisible) R.string.webdav_password_hide else R.string.webdav_password_show
                                        ),
                                    )
                                }
                            }
                        },
                    )
                    Text(
                        text = stringResource(R.string.webdav_privacy_notice),
                        style = SettingsLayout.descriptionStyle,
                        color = colors.onSurfaceVariant,
                    )
                    Text(
                        text = stringResource(R.string.webdav_directory_create_notice),
                        style = SettingsLayout.descriptionStyle,
                        color = colors.onSurfaceVariant,
                    )
                    if (initial?.passwordNeedsReentry == true) {
                        Text(
                            text = stringResource(R.string.webdav_password_reentry_notice),
                            style = SettingsLayout.descriptionStyle,
                            color = colors.error,
                        )
                    }
                    if (errorMessage != null) {
                        Text(
                            text = errorMessage,
                            style = SettingsLayout.descriptionStyle,
                            color = colors.error,
                        )
                    }
                    if (initial != null) {
                        TextButton(onClick = { showForgetConfirmation = true }, enabled = !busy) {
                            Text(stringResource(R.string.webdav_forget_configuration), color = colors.error)
                        }
                    }
                    if (busy) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    }
                }
                if (!nativeActions) actions()
            }
        },
        confirmButton = { if (nativeActions) actions() },
        dismissButton = {},
    )

    if (showForgetConfirmation) {
        val forgetActions: @Composable () -> Unit = {
            DialogActionButtons(
                confirmText = stringResource(R.string.webdav_forget_configuration),
                onConfirm = {
                    showForgetConfirmation = false
                    onForget()
                },
                destructive = true,
                dismissText = stringResource(R.string.cancel),
                onDismiss = { showForgetConfirmation = false },
            )
        }
        AlertDialog(
            onDismissRequest = { showForgetConfirmation = false },
            title = { Text(stringResource(R.string.webdav_forget_title)) },
            text = {
                  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(stringResource(R.string.webdav_forget_warning))
                        if (!nativeActions) forgetActions()
                    }
                },
                confirmButton = { if (nativeActions) forgetActions() },
                dismissButton = {},
            )
        }
    }

    @Composable
    internal fun WebDavRemoteBackupDialog(
        backups: List<WebDavRemoteBackup>,
        busy: Boolean,
        onDismiss: () -> Unit,
        onSelect: (WebDavRemoteBackup) -> Unit,
    ) {
        val colors = MaterialTheme.colorScheme
        val nativeActions = LocalUiStyle.current == UiStyle.LiquidGlass && LocalGlassHost.current != null
        val actions: @Composable () -> Unit = {
            DialogActionButtons(
                confirmText = stringResource(R.string.cancel),
                onConfirm = onDismiss,
                confirmEnabled = !busy,
                confirmSecondary = true,
            )
        }
        AlertDialog(
            onDismissRequest = { if (!busy) onDismiss() },
            title = { Text(stringResource(R.string.webdav_remote_title)) },
            text = {
              Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (backups.isEmpty()) {
                    Text(stringResource(R.string.webdav_remote_empty))
                } else {
                    LazyColumn(modifier = Modifier.weight(1f, fill = false).fillMaxWidth().heightIn(max = 400.dp)) {
                        items(backups, key = WebDavRemoteBackup::fileName) { backup ->
                            TextButton(
                                onClick = { onSelect(backup) },
                                enabled = !busy,
                                modifier = Modifier.fillMaxWidth(),
                                shape = SleepyTheme.shapes.small,
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(backup.fileName, color = colors.onSurface)
                                    val modified = backup.lastModified.ifBlank {
                                        stringResource(R.string.webdav_date_unknown)
                                    }
                                    Text(
                                        stringResource(
                                            R.string.webdav_remote_file_detail,
                                            modified,
                                            android.text.format.Formatter.formatShortFileSize(LocalContext.current, backup.sizeBytes),
                                        ),
                                        style = SettingsLayout.descriptionStyle,
                                        color = colors.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
                if (!nativeActions) actions()
            }
        },
        confirmButton = { if (nativeActions) actions() },
        dismissButton = {},
    )
}
