package com.lingion.sleepy.ui.nav

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lingion.sleepy.Tab
import com.lingion.sleepy.ui.component.OfficialNavIconMotion
import com.lingion.sleepy.ui.component.cancelSettingsRowSwipe
import com.lingion.sleepy.ui.component.liquidglass.glassControl
import com.lingion.sleepy.ui.component.liquidglass.liquidGlassControlsEnabled
import com.lingion.sleepy.ui.component.observePressTracker
import com.lingion.sleepy.ui.theme.SleepyTheme

private val rightTabs = listOf(Tab.Today, Tab.Manage, Tab.Mine)

/** Schedule stays on the left. Only the right pane is selectable. */
@Composable
internal fun WideNavigationRail(
    selected: Tab,
    showUpdateDot: Boolean,
    motion: OfficialNavIconMotion,
    onSelect: (Tab) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val glass = liquidGlassControlsEnabled()
    val items: @Composable () -> Unit = {
        rightTabs.forEach { tab ->
            val active = tab == selected
            val dot = tab == Tab.Mine && showUpdateDot
            val tracker = motion.pressTrackerFor(tab.ordinal)
            val modifier = Modifier.testTag("rail-${tab.name}")
                .then(if (tracker != null) Modifier.observePressTracker(tracker) else Modifier)
                .cancelSettingsRowSwipe()
            if (glass) {
                val tint by animateColorAsState(
                    if (active) colors.primaryContainer.copy(alpha = .85f) else Color.Transparent,
                    animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(), label = "railSelection",
                )
                Column(
                    modifier.fillMaxWidth().heightIn(min = 72.dp)
                        .clip(SleepyTheme.pillShape).background(tint)
                        .selectable(selected = active, role = Role.Tab, onClick = { onSelect(tab) })
                        .padding(vertical = 13.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                ) {
                    CompositionLocalProvider(LocalContentColor provides if (active) colors.onPrimaryContainer else colors.onSurfaceVariant) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (active) Icon(Tab.Schedule.icon, contentDescription = null, modifier = Modifier.size(20.dp))
                            NavigationTabIcon(tab, dot, motion)
                        }
                        Text(stringResource(tab.labelRes), modifier = Modifier.padding(horizontal = 5.dp),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            } else if (active) {
                Column(
                    modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        .width(56.dp).clip(SleepyTheme.pillShape).background(colors.primaryContainer)
                        .selectable(selected = true, role = Role.Tab, onClick = { onSelect(tab) })
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
                        Icon(Tab.Schedule.icon, stringResource(Tab.Schedule.labelRes), Modifier.size(22.dp), tint = colors.onPrimaryContainer)
                    }
                    HorizontalDivider(Modifier.padding(horizontal = 10.dp), thickness = .5.dp,
                        color = colors.onSurfaceVariant.copy(alpha = SleepyTheme.Alpha.hairline))
                    Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
                        CompositionLocalProvider(LocalContentColor provides colors.onPrimaryContainer) {
                            NavigationTabIcon(tab, dot, motion, contentDescription = stringResource(tab.labelRes), iconSize = 22.dp)
                        }
                    }
                }
            } else {
                NavigationRailItem(
                    modifier = modifier, selected = false, onClick = { onSelect(tab) },
                    icon = { NavigationTabIcon(tab, dot, motion) },
                    label = { Text(stringResource(tab.labelRes)) },
                )
            }
        }
    }
    if (glass) {
        // One stationary pane for all destinations. Short landscape windows can scroll the group.
        Box(Modifier.width(80.dp).fillMaxHeight().padding(start = 8.dp, top = 8.dp, bottom = 8.dp),
            contentAlignment = Alignment.Center) {
            Column(
                Modifier.fillMaxWidth().testTag("glass-rail")
                    .glassControl(shape = SleepyTheme.pillShape, enabled = false)
                    .clip(SleepyTheme.pillShape).background(colors.surfaceContainer.copy(alpha = .48f))
                    .selectableGroup().verticalScroll(rememberScrollState()).padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) { items() }
        }
    } else {
        NavigationRail { items() }
    }
}
