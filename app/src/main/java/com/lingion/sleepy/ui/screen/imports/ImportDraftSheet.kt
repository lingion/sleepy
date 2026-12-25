package com.lingion.sleepy.ui.screen.imports

import android.content.Intent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lingion.sleepy.R
import com.lingion.sleepy.SleepyApp
import com.lingion.sleepy.console.ui.dbgTag
import com.lingion.sleepy.data.entity.ImportDraftEntity
import com.lingion.sleepy.data.jw.JwImportDraftCodec
import com.lingion.sleepy.ui.component.DialogActionButtons
import com.lingion.sleepy.ui.component.SettingsLayout
import com.lingion.sleepy.ui.component.SleepySheetTitle
import com.lingion.sleepy.ui.component.liquidglass.GlassAlertDialog
import com.lingion.sleepy.ui.component.liquidglass.GlassIconButton
import com.lingion.sleepy.ui.component.liquidglass.GlassModalBottomSheet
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
import kotlinx.coroutines.launch

/** 一份未完成的教务导入。 */
private data class ImportDraftItem(val id: String, val schoolName: String, val savedAt: Long)

/** 读不出内容的草稿无法继续导入，不列出来。 */
private fun ImportDraftEntity.toDraftItem(): ImportDraftItem? =
    JwImportDraftCodec.fromJson(payloadJson)?.let { ImportDraftItem(id, it.school.name, updatedAt) }

/** 导入页保存、更新或删除草稿后，列表随数据库更新；还没读到时为 null，避免先闪一下空提示。 */
@Composable
private fun rememberImportDrafts(): State<List<ImportDraftItem>?> = remember {
    SleepyApp.get().importDraftRepository.observeAll()
        .map { drafts -> drafts.mapNotNull { it.toDraftItem() } }
        .flowOn(Dispatchers.Default)
}.collectAsState(initial = null)

/**
 * 添加课表页返回栏右上角的草稿入口，没有草稿时也显示。
 *
 * 导入页选了「保留草稿」后，只能从这里继续或删除，不能当成无用代码移除。
 */
@Composable
internal fun ImportDraftsButton(onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    DraftAction(
        icon = Icons.Outlined.Inventory2,
        glassIcon = Icons.Rounded.Inventory2,
        label = stringResource(R.string.import_drafts),
        tag = "import_drafts",
        onClick = onClick,
        // 与同一栏的返回图标同色
        tint = if (glasmioChromeEnabled()) colors.onSurfaceVariant else colors.onBackground,
        iconSize = 24.dp,
    )
}

/** 草稿列表。[onRestored] 在导入页已带着所选草稿打开后调用。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ImportDraftSheet(onDismiss: () -> Unit, onRestored: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val drafts by rememberImportDrafts()
    var pendingDeleteId by rememberSaveable { mutableStateOf<String?>(null) }
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )
    fun restore(id: String) {
        context.startActivity(
            Intent(context, JwImportActivity::class.java).putExtra(JwImportActivity.EXTRA_DRAFT_ID, id),
        )
        onRestored()
    }

    GlassModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(Modifier.fillMaxWidth().heightIn(min = 160.dp).padding(bottom = 24.dp)) {
            SleepySheetTitle(stringResource(R.string.import_drafts))
            val shown = drafts
            if (shown != null && shown.isEmpty()) {
                Box(Modifier.fillMaxWidth().heightIn(min = 96.dp), contentAlignment = Alignment.Center) {
                    Text(
                        text = stringResource(R.string.import_drafts_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
            } else if (shown != null) {
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 520.dp)) {
                    itemsIndexed(shown, key = { _, draft -> draft.id }) { index, draft ->
                        DraftRow(
                            draft = draft,
                            index = index,
                            onRestore = { restore(draft.id) },
                            onDelete = { pendingDeleteId = draft.id },
                        )
                    }
                }
            }
        }

        drafts?.find { it.id == pendingDeleteId }?.let { draft ->
            DeleteDraftDialog(
                draft = draft,
                onDismiss = { pendingDeleteId = null },
                onConfirm = {
                    pendingDeleteId = null
                    scope.launch { SleepyApp.get().importDraftRepository.delete(draft.id) }
                },
            )
        }
    }
}

@Composable
private fun DraftRow(draft: ImportDraftItem, index: Int, onRestore: () -> Unit, onDelete: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().padding(end = 8.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .noRippleClickable(onClick = onRestore)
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
            onClick = onRestore,
        )
        DraftAction(
            icon = Icons.Outlined.Delete,
            glassIcon = Icons.Rounded.Delete,
            label = stringResource(R.string.import_draft_delete),
            tag = "import_draft_delete#$index",
            onClick = onDelete,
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
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    iconSize: Dp = 20.dp,
) {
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
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(iconSize))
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
            Column {
                Text(draft.schoolName)
                Text(savedAtText(draft.savedAt))
                if (!nativeActions) {
                    Spacer(Modifier.height(20.dp))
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
