package com.lingion.sleepy.ui.screen.manage

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lingion.sleepy.R
import com.lingion.sleepy.SleepyApp
import com.lingion.sleepy.console.ui.dbgTag
import com.lingion.sleepy.data.entity.ImportDraftEntity
import com.lingion.sleepy.data.jw.JwImportDraftCodec
import com.lingion.sleepy.ui.component.DialogActionButtons
import com.lingion.sleepy.ui.component.SettingsLayout
import com.lingion.sleepy.ui.component.liquidglass.GlassAlertDialog
import com.lingion.sleepy.ui.component.liquidglass.GlassIconButton
import com.lingion.sleepy.ui.component.liquidglass.GlasmioIsolatedIconButton
import com.lingion.sleepy.ui.component.liquidglass.LocalGlassHost
import com.lingion.sleepy.ui.component.liquidglass.glasmioChromeEnabled
import com.lingion.sleepy.ui.theme.LocalUiStyle
import com.lingion.sleepy.ui.theme.UiStyle
import com.lingion.sleepy.ui.theme.noRippleClickable
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

/** 课表管理页上的一份未完成导入。 */
internal data class ImportDraftItem(val id: String, val schoolName: String, val savedAt: Long)

/** 读不出内容的草稿无法继续导入，不列出来。 */
internal fun ImportDraftEntity.toDraftItem(): ImportDraftItem? =
    JwImportDraftCodec.fromJson(payloadJson)?.let { ImportDraftItem(id, it.school.name, updatedAt) }

/** 导入页保存、更新或删除草稿后，列表随数据库更新。 */
@Composable
internal fun rememberImportDrafts(): State<List<ImportDraftItem>> = remember {
    SleepyApp.get().importDraftRepository.observeAll()
        .map { drafts -> drafts.mapNotNull { it.toDraftItem() } }
        .flowOn(Dispatchers.Default)
}.collectAsState(initial = emptyList())

@Composable
internal fun ImportDraftCard(
    drafts: List<ImportDraftItem>,
    onRestore: (String) -> Unit,
    onDelete: (String) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    var pendingDeleteId by rememberSaveable { mutableStateOf<String?>(null) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(SettingsLayout.groupShape())
            .background(colors.surfaceContainer)
            .padding(vertical = SettingsLayout.rowInset),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.import_drafts),
            style = SettingsLayout.cardTitleStyle,
            color = colors.onSurface,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        drafts.forEachIndexed { index, draft ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .noRippleClickable { onRestore(draft.id) }
                        .padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                ) {
                    Text(
                        text = draft.schoolName,
                        style = SettingsLayout.itemStyle,
                        color = colors.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(SettingsLayout.descriptionGap))
                    Text(
                        text = savedAtText(draft.savedAt),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
                DraftAction(
                    icon = Icons.Outlined.Restore,
                    glassIcon = Icons.Rounded.Restore,
                    label = stringResource(R.string.import_draft_restore),
                    tag = "import_draft_restore#$index",
                    onClick = { onRestore(draft.id) },
                )
                DraftAction(
                    icon = Icons.Outlined.Delete,
                    glassIcon = Icons.Rounded.Delete,
                    label = stringResource(R.string.import_draft_delete),
                    tag = "import_draft_delete#$index",
                    onClick = { pendingDeleteId = draft.id },
                )
            }
        }
    }

    drafts.find { it.id == pendingDeleteId }?.let { draft ->
        DeleteDraftDialog(
            draft = draft,
            onDismiss = { pendingDeleteId = null },
            onConfirm = {
                pendingDeleteId = null
                onDelete(draft.id)
            },
        )
    }
}

@Composable
private fun DraftAction(
    icon: ImageVector,
    glassIcon: ImageVector,
    label: String,
    tag: String,
    onClick: () -> Unit,
) {
    val tint = MaterialTheme.colorScheme.onSurfaceVariant
    val modifier = Modifier.dbgTag(tag, text = label, role = "button")
    if (glasmioChromeEnabled()) {
        GlasmioIsolatedIconButton(
            icon = glassIcon,
            contentDescription = label,
            onClick = onClick,
            modifier = modifier,
            tint = tint,
        )
    } else {
        GlassIconButton(onClick = onClick, modifier = modifier) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun DeleteDraftDialog(draft: ImportDraftItem, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    val nativeActions = LocalUiStyle.current == UiStyle.LiquidGlass && LocalGlassHost.current != null
    val actions: @Composable () -> Unit = {
        DialogActionButtons(
            confirmText = stringResource(R.string.delete),
            onConfirm = onConfirm,
            dismissText = stringResource(R.string.cancel),
            onDismiss = onDismiss,
            destructive = true,
            dbgTagPrefix = "import_draft_delete",
        )
    }
    GlassAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.import_draft_delete)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(SettingsLayout.descriptionGap)) {
                Text(draft.schoolName)
                Text(savedAtText(draft.savedAt))
                if (!nativeActions) {
                    Spacer(Modifier.height(SettingsLayout.descriptionGap))
                    actions()
                }
            }
        },
        confirmButton = { if (nativeActions) actions() },
        dismissButton = {},
    )
}

@Composable
private fun savedAtText(savedAt: Long): String {
    val locale = LocalConfiguration.current.locales[0]
    val time = remember(savedAt, locale) {
        Instant.ofEpochMilli(savedAt).atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM).withLocale(locale))
    }
    return stringResource(R.string.import_draft_saved_at, time)
}
