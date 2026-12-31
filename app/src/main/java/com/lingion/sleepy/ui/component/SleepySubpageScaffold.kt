package com.lingion.sleepy.ui.component

import androidx.compose.runtime.CompositionLocalProvider
import com.lingion.sleepy.ui.component.liquidglass.GlassSnackbarHost
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.lingion.sleepy.R
import com.lingion.sleepy.console.ui.dbgTag
import com.lingion.sleepy.ui.component.liquidglass.GlassIconButton
import com.lingion.sleepy.ui.component.liquidglass.GlassTopAppBar
import com.lingion.sleepy.ui.component.liquidglass.GlasmioIsolatedIconButton
import com.lingion.sleepy.ui.component.liquidglass.glasmioChromeEnabled
import com.lingion.sleepy.ui.theme.SleepyTheme

/**
 * Shared Level 2-4 subpage scaffold that guarantees consistent TopAppBar colors,
 * pinned scroll behavior + nestedScroll wiring (activating M3 tonal elevation and
 * Glasmio top fade on scroll), and 44/48dp back button ergonomics across themes.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SleepySubpageScaffold(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    backDbgTag: String? = null,
    snackbarHost: @Composable () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
    subtitle: String? = null,
    backEnabled: Boolean = true,
    messages: SleepyMessages = rememberSleepyMessages(),
    content: @Composable (PaddingValues) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val backLabel = stringResource(R.string.back)
    val backModifier = backDbgTag?.let { Modifier.dbgTag(it, role = "button") } ?: Modifier

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = colors.background,
        snackbarHost = {
            snackbarHost()
            GlassSnackbarHost(messages.host)
        },
        bottomBar = bottomBar,
        topBar = {
            GlassTopAppBar(
                title = {
                    Column {
                        Text(
                            text = title,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        subtitle?.let {
                            Text(
                                text = it,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                },
                navigationIcon = {
                    if (glasmioChromeEnabled()) {
                        GlasmioIsolatedIconButton(
                            icon = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = backLabel,
                            onClick = { if (backEnabled) onBack() },
                            // 与页面左右 16dp 的内容对齐; 顶栏自带 4dp。
                            modifier = Modifier.padding(start = 12.dp, end = 8.dp).then(backModifier),
                        )
                    } else {
                        GlassIconButton(onClick = onBack, modifier = backModifier, enabled = backEnabled) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = backLabel,
                            )
                        }
                    }
                },
                actions = {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(SleepyTheme.Spacing.xs),
                        verticalAlignment = Alignment.CenterVertically,
                        content = actions,
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colors.background,
                    scrolledContainerColor = colors.surfaceContainer,
                    titleContentColor = colors.onBackground,
                    navigationIconContentColor = colors.onBackground,
                    actionIconContentColor = colors.onBackground,
                ),
                scrollBehavior = scrollBehavior,
            )
        },
        content = { padding ->
            CompositionLocalProvider(LocalSleepyMessages provides messages) { content(padding) }
        },
    )
}
