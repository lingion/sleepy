package com.lingion.sleepy.ui.component

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lingion.sleepy.ui.theme.SleepyTheme

/** 底部弹层统一标题: 同一字号, 不加底色带。外层已带内边距时传零内边距。 */
@Composable
internal fun SleepySheetTitle(
    title: String,
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(
        start = SleepyTheme.Spacing.md, top = SleepyTheme.Spacing.md,
        end = SleepyTheme.Spacing.md, bottom = SleepyTheme.Spacing.sm,
    ),
) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 3,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.fillMaxWidth().padding(padding),
    )
}
