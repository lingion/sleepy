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

/** 底部弹层统一标题: 同一字号, 不加底色带; 上方留白由拖动条提供。外层已带内边距时传零内边距。 */
@Composable
internal fun SleepySheetTitle(
    title: String,
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(
        start = SleepyTheme.Spacing.md, top = 0.dp,
        end = SleepyTheme.Spacing.md, bottom = SleepyTheme.Spacing.sm,
    ),
    maxLines: Int = 3,
) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.fillMaxWidth().padding(padding),
    )
}
