package com.lingion.sleepy.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lingion.sleepy.console.ui.dbgTag
import com.lingion.sleepy.ui.component.liquidglass.GlasmioProminentActionButton
import com.lingion.sleepy.ui.component.liquidglass.SleepyGlasmioTopBarHost
import com.lingion.sleepy.ui.component.liquidglass.glasmioChromeEnabled
import com.lingion.sleepy.ui.component.liquidglass.glassButtonShape
import com.lingion.sleepy.ui.theme.SleepyTheme
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import com.lingion.sleepy.ui.component.liquidglass.GlassButton as Button
import com.lingion.sleepy.ui.component.liquidglass.GlassTonalButton as FilledTonalButton

/** 空状态里的一个按钮; [tag] 供控制台定位。 */
class SleepyEmptyAction(val label: String, val tag: String? = null, val onClick: () -> Unit)

/**
 * 全应用统一的空状态/加载状态/失败状态卡片: 图标、标题、说明、可选主次按钮。
 * 只负责卡片本身, 整页场景由调用方居中放置。
 */
@Composable
fun SleepyEmptyState(
    modifier: Modifier = Modifier,
    title: String? = null,
    description: String? = null,
    icon: ImageVector = Icons.Outlined.Schedule,
    primaryAction: SleepyEmptyAction? = null,
    secondaryAction: SleepyEmptyAction? = null,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(SettingsLayout.groupShape())
            .background(colors.surfaceContainer)
            .padding(SleepyTheme.Spacing.lg),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(SleepyTheme.Spacing.sm),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.onSurfaceVariant,
            modifier = Modifier.size(48.dp),
        )
        if (title != null) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = colors.onSurface,
                textAlign = TextAlign.Center,
            )
        }
        if (description != null) {
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        val actions = listOfNotNull(primaryAction, secondaryAction)
        if (actions.isEmpty()) return@Column
        if (glasmioChromeEnabled()) {
            SleepyGlasmioTopBarHost(surfaceColor = colors.surfaceContainer) {
                Column(verticalArrangement = Arrangement.spacedBy(SleepyTheme.Spacing.sm)) {
                    actions.forEach { action ->
                        GlasmioProminentActionButton(
                            onClick = action.onClick,
                            emphasis = if (action === primaryAction) GlassEmphasis.Prominent else GlassEmphasis.Regular,
                            modifier = Modifier.fillMaxWidth().actionTag(action),
                        ) {
                            Text(action.label)
                        }
                    }
                }
            }
        } else {
            actions.forEach { action ->
                val buttonModifier = Modifier.fillMaxWidth().height(SleepyTheme.Buttons.ctaHeight).actionTag(action)
                val shape = glassButtonShape(SleepyTheme.Buttons.shape)
                if (action === primaryAction) {
                    Button(onClick = action.onClick, modifier = buttonModifier, shape = shape) { Text(action.label) }
                } else {
                    FilledTonalButton(onClick = action.onClick, modifier = buttonModifier, shape = shape) { Text(action.label) }
                }
            }
        }
    }
}

private fun Modifier.actionTag(action: SleepyEmptyAction): Modifier =
    if (action.tag == null) this else dbgTag(action.tag, role = "button")
