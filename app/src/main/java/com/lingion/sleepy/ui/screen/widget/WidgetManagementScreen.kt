package com.lingion.sleepy.ui.screen.widget

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.Card
import com.lingion.sleepy.ui.component.liquidglass.GlassTonalButton as FilledTonalButton
import androidx.compose.material3.Icon
import com.lingion.sleepy.ui.component.liquidglass.GlassIconButton as IconButton
import com.lingion.sleepy.ui.component.liquidglass.GlasmioIsolatedIconButton
import com.lingion.sleepy.ui.component.liquidglass.FlClashGlassShape
import com.lingion.sleepy.ui.component.liquidglass.SleepyGlassActionButton
import com.lingion.sleepy.ui.component.liquidglass.glasmioChromeEnabled
import com.lingion.sleepy.ui.theme.LocalUiStyle
import com.lingion.sleepy.ui.theme.UiStyle
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import com.lingion.sleepy.ui.component.liquidglass.GlassTopAppBar as TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.lingion.sleepy.R
import com.lingion.sleepy.ui.theme.SleepyTheme
import com.lingion.sleepy.widget.PlacedWidgetItem
import com.lingion.sleepy.widget.WidgetManagementViewModel

/**
 * Lists every Sleepy widget instance currently placed on the home screen,
 * across all variants. Tapping a row opens [WidgetEditScreen] for that
 * widget id, where the user can pick a per-widget schedule binding.
 *
 * 标题栏右上「＋」进画廊页直接添加(设计 §3)。pin 成功后返回列表时,
 * ON_RESUME 重扫桌面实例 → 新卡片即时可见,无需手动刷新。
 */
@Composable
fun WidgetManagementScreen(
    onBack: () -> Unit,
    onSelect: (Int) -> Unit,
    onOpenWidgetGallery: () -> Unit = {}
) {
    val vm = remember { WidgetManagementViewModel() }
    val items by vm.state.collectAsState()
    val colors = MaterialTheme.colorScheme

    // 画廊 pin → 返回本页: 重扫已放置实例(单一真源 = AppWidgetManager)
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) vm.reload()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.widget_manage_title)) },
                navigationIcon = {
                    if (glasmioChromeEnabled()) {
                        GlasmioIsolatedIconButton(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back), onBack)
                    } else {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                        }
                    }
                },
                actions = {
                    if (glasmioChromeEnabled()) {
                        GlasmioIsolatedIconButton(Icons.Rounded.Add, stringResource(R.string.widget_gallery_title), onOpenWidgetGallery)
                    } else {
                        IconButton(onClick = onOpenWidgetGallery) {
                            Icon(Icons.Outlined.Add, contentDescription = stringResource(R.string.widget_gallery_title))
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colors.background,
                    titleContentColor = colors.onBackground,
                    navigationIconContentColor = colors.onBackground
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (items.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = stringResource(R.string.widget_manage_empty_v2),
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.onSurfaceVariant
                        )
                        SleepyGlassActionButton(onClick = onOpenWidgetGallery,
                            tonal = true,
                            modifier = Modifier.padding(top = 16.dp)) {
                            Text(stringResource(R.string.widget_gallery_title))
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(items, key = { it.widgetId }) { item ->
                            PlacedWidgetRow(item = item, onClick = { onSelect(item.widgetId) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlacedWidgetRow(item: PlacedWidgetItem, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val isLiquidGlass = LocalUiStyle.current == UiStyle.LiquidGlass
    Card(
        shape = if (isLiquidGlass) FlClashGlassShape(26f) else MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(item.variant.displayNameRes),
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.onSurface
                )
                val tableLabel = item.tableName
                    ?: stringResource(R.string.widget_edit_default_label)
                Text(
                    text = tableLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant
                )
            }
            if (isLiquidGlass) {
                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = colors.onSurfaceVariant.copy(alpha = 0.65f))
            }
        }
    }
}
