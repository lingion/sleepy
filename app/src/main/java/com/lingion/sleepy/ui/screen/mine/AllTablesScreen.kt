package com.lingion.sleepy.ui.screen.mine

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Refresh
import com.lingion.sleepy.ui.component.liquidglass.GlassTonalButton as FilledTonalButton
import com.lingion.sleepy.ui.component.liquidglass.glassButtonShape
import androidx.compose.material3.Icon
import com.lingion.sleepy.ui.component.liquidglass.GlassIconButton as IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import com.lingion.sleepy.ui.component.liquidglass.GlassTopAppBar as TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lingion.sleepy.R
import com.lingion.sleepy.data.entity.TimeTableEntity
import com.lingion.sleepy.data.jw.JwImportDraftCodec
import com.lingion.sleepy.data.jw.JwImportViewModel
import com.lingion.sleepy.ui.component.CopyNameDialog
import com.lingion.sleepy.ui.component.liquidglass.GlassControlLayout
import com.lingion.sleepy.ui.screen.schedule.ScheduleViewModel
import com.lingion.sleepy.ui.theme.SleepyTheme
import com.lingion.sleepy.ui.theme.noRippleClickable
import com.lingion.sleepy.util.TimeTableUtils
import kotlinx.coroutines.launch
import com.lingion.sleepy.ui.component.liquidglass.GlasmioIsolatedIconButton
import com.lingion.sleepy.ui.component.liquidglass.SleepyGlassActionButton
import com.lingion.sleepy.ui.component.liquidglass.glasmioChromeEnabled
import androidx.compose.material.icons.rounded.Add
import com.lingion.sleepy.ui.component.liquidglass.FlClashGlassShape
import com.lingion.sleepy.ui.theme.LocalUiStyle
import com.lingion.sleepy.ui.theme.UiStyle

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun AllTablesScreen(
    onBack: () -> Unit,
    onCreateNewTable: () -> Unit,
    onOpenEditTable: (Long) -> Unit,
    onUpdateFromJw: (Long) -> Unit,
    viewModel: ScheduleViewModel = viewModel()
) {
    val liveState by viewModel.state.collectAsState()
    val state = com.lingion.sleepy.ui.nav.rememberNavigationEntrySnapshot(liveState)
    val periodTables by viewModel.allPeriodTables.collectAsState()
    val jwViewModel: JwImportViewModel = viewModel()
    val jwSchools by jwViewModel.schools.collectAsState()
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val scope = rememberCoroutineScope()
    var copyTarget by remember { mutableStateOf<TimeTableEntity?>(null) }
    var copyName by remember { mutableStateOf("") }
    var copying by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.all_tables)) },
                navigationIcon = {
                    if (glasmioChromeEnabled()) {
                        GlasmioIsolatedIconButton(icon = Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.back), onClick = onBack, modifier = Modifier)
                    } else {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colors.background,
                    titleContentColor = colors.onBackground,
                    navigationIconContentColor = colors.onBackground
                )
            )
        },
        containerColor = colors.background
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = padding.calculateTopPadding(),
                bottom = padding.calculateBottomPadding(),
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { Spacer(modifier = Modifier.height(4.dp)) }

            itemsIndexed(state.tables, key = { _, table -> table.id }) { _, table ->
                val isCurrent = table.id == state.selectedTableId
                val jwSourceSchool = remember(table.jwSchoolSourceJson, table.jwSchoolSourceVerified, jwSchools) {
                    JwImportDraftCodec.schoolFromSourceJson(
                        table.jwSchoolSourceJson, jwSchools, table.jwSchoolSourceVerified,
                    )
                }
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(if (LocalUiStyle.current == UiStyle.LiquidGlass) FlClashGlassShape(26f) else SleepyTheme.shapes.large)
                        .background(if (isCurrent) colors.primaryContainer else colors.surfaceContainer)
                        .noRippleClickable {
                            if (!isCurrent) {
                                // v7.10.16w 用户 2026-09-10: 选表后留在本页(选中态就地高亮),
                                // 不再强制弹回 — 用户可能还要复制/编辑其他副本。返回键/← 离开。
                                viewModel.selectTable(table.id)
                            }
                        }
                        .padding(14.dp),
                ) {
                    val titleStyle = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                    val minimumTitleWidth = with(density) {
                        textMeasurer.measure(table.name, style = titleStyle, softWrap = false, maxLines = 1)
                            .size.width.toDp().coerceAtMost((titleStyle.fontSize * 4f).toDp())
                    }
                    val actionsWidth = GlassControlLayout.touchTarget * 3
                    val regularHeaderFits = maxWidth >= 24.dp + 12.dp + minimumTitleWidth + actionsWidth
                    val markerSize = if (regularHeaderFits) 24.dp else 20.dp
                    val titleGap = if (regularHeaderFits) 12.dp else 8.dp
                    val actionsBelow = maxWidth < markerSize + titleGap + minimumTitleWidth + actionsWidth
                    val tableIdentity: @Composable (Modifier) -> Unit = { modifier ->
                        Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
                            if (isCurrent) {
                                Icon(
                                    Icons.Outlined.CheckCircle,
                                    contentDescription = null,
                                    tint = colors.primary,
                                    modifier = Modifier.size(markerSize)
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(markerSize)
                                        .clip(if (LocalUiStyle.current == UiStyle.LiquidGlass) FlClashGlassShape(12f) else SleepyTheme.shapes.medium)
                                        .background(colors.outlineVariant)
                                )
                            }
                            Spacer(modifier = Modifier.width(titleGap))
                            Column(modifier = Modifier.weight(1f)) {
                                // M3 对比度修正：当前行背景是 primaryContainer，文字/副标题应配对
                                // onPrimaryContainer 系（之前用 onSurface/onSurfaceVariant，自定义高对比主题下对比度不足）。
                                // 非当前行背景 surfaceContainer 维持 onSurface/onSurfaceVariant。
                                val (titleColor, subtitleColor) = if (isCurrent) {
                                    colors.onPrimaryContainer to colors.onPrimaryContainer.copy(alpha = SleepyTheme.Alpha.highContent)
                                } else {
                                    colors.onSurface to colors.onSurfaceVariant
                                }
                                Text(
                                    text = table.name,
                                    style = titleStyle,
                                    color = titleColor,
                                    maxLines = 2,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = if (isCurrent) stringResource(R.string.current_table_week, state.currentWeek) else stringResource(R.string.table_start_date, table.startDate),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = subtitleColor
                                )
                            }
                        }
                    }
                    val tableActions: @Composable (Modifier) -> Unit = { modifier ->
                        Row(
                            modifier = modifier,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            // 与复制作息表一致：先命名，确认后才创建副本。
                            val actionTint = if (isCurrent) colors.onPrimaryContainer else colors.onSurfaceVariant
                            if (glasmioChromeEnabled()) {
                                GlasmioIsolatedIconButton(icon = Icons.Rounded.ContentCopy, contentDescription = stringResource(R.string.all_tables_duplicate), onClick = {
                                copyName = TimeTableUtils.suggestUniqueName(
                                    table.name,
                                    state.tables.map { it.name },
                                    periodTables.map { it.name }
                                )
                                copyTarget = table
                            }, modifier = Modifier, tint = actionTint)
                            } else {
                            IconButton(onClick = {
                                copyName = TimeTableUtils.suggestUniqueName(
                                    table.name,
                                    state.tables.map { it.name },
                                    periodTables.map { it.name }
                                )
                                copyTarget = table
                            }) {
                                Icon(
                                    Icons.Outlined.ContentCopy,
                                    contentDescription = stringResource(R.string.all_tables_duplicate),
                                    tint = actionTint,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            }
                            if (jwSourceSchool != null) {
                                if (glasmioChromeEnabled()) {
                                    GlasmioIsolatedIconButton(icon = Icons.Rounded.Refresh, contentDescription = stringResource(R.string.update_from_jw), onClick = { onUpdateFromJw(table.id) }, modifier = Modifier, tint = actionTint)
                                } else {
                                IconButton(onClick = { onUpdateFromJw(table.id) }) {
                                    Icon(Icons.Outlined.Refresh, contentDescription = stringResource(R.string.update_from_jw), tint = actionTint, modifier = Modifier.size(20.dp))
                                }
                                }
                            }
                            if (glasmioChromeEnabled()) {
                                GlasmioIsolatedIconButton(icon = Icons.Rounded.Settings, contentDescription = stringResource(R.string.action_settings), onClick = { onOpenEditTable(table.id) }, modifier = Modifier, tint = actionTint)
                            } else {
                            IconButton(onClick = { onOpenEditTable(table.id) }) {
                                Icon(
                                    Icons.Outlined.Settings,
                                    contentDescription = stringResource(R.string.action_settings),
                                    tint = actionTint,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            }
                        }
                    }
                    Column(modifier = Modifier.fillMaxWidth()) {
                        if (actionsBelow) {
                            tableIdentity(Modifier.fillMaxWidth())
                            tableActions(Modifier.align(Alignment.End))
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                tableIdentity(Modifier.weight(1f))
                                tableActions(Modifier)
                            }
                        }
                        // The timestamp uses the card width instead of competing with three actions.
                        if (table.createdAt > 0) {
                            Text(
                                text = stringResource(
                                    R.string.table_created_at,
                                    java.time.Instant.ofEpochMilli(table.createdAt)
                                        .atZone(java.time.ZoneId.systemDefault())
                                        .format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")),
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isCurrent) colors.onPrimaryContainer.copy(alpha = SleepyTheme.Alpha.highContent) else colors.onSurfaceVariant,
                                modifier = Modifier.padding(start = markerSize + titleGap, top = 4.dp),
                            )
                        }
                    }
                }
            }

            item {
                SleepyGlassActionButton(
                    onClick = onCreateNewTable,
                    tonal = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = glassButtonShape(SleepyTheme.Buttons.shape)
                ) {
                    Icon(if (glasmioChromeEnabled()) Icons.Rounded.Add else Icons.Outlined.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.all_tables_new))
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    copyTarget?.let { target ->
        val candidate = copyName.trim()
        val nameTaken = candidate.isNotBlank() && TimeTableUtils.isTableNameTaken(
            candidate,
            state.tables.map { it.name },
            periodTables.map { it.name }
        )
        CopyNameDialog(
            title = stringResource(R.string.all_tables_duplicate),
            name = copyName,
            onNameChange = { copyName = it },
            nameLabel = stringResource(R.string.edit_table_name),
            nameTaken = nameTaken,
            enabled = !copying,
            onDismiss = { copyTarget = null },
            onConfirm = {
                if (!copying) {
                    copying = true
                    scope.launch {
                        try {
                            val newId = viewModel.duplicateTable(target.id, candidate)
                            if (newId > 0) copyTarget = null
                        } finally {
                            copying = false
                        }
                    }
                }
            },
            tagPrefix = "table_copy",
        )
    }
}
