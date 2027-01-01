package com.lingion.sleepy.ui.component.liquidglass

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButtonColors
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Checkbox as MaterialCheckbox
import androidx.compose.material3.RadioButton as MaterialRadioButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SelectableChipColors
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.SelectableChipElevation
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.material3.FilterChip as MaterialFilterChip
import com.lingion.sleepy.ui.theme.LocalUiStyle
import com.lingion.sleepy.ui.theme.SleepyTheme
import com.lingion.sleepy.ui.theme.UiStyle

/** Preserve Material selection colors while the carrier supplies optical motion. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlassFilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    shape: Shape = if (liquidGlassControlsEnabled()) SleepyTheme.pillShape else FilterChipDefaults.shape,
    colors: SelectableChipColors = FilterChipDefaults.filterChipColors(),
    elevation: SelectableChipElevation? = FilterChipDefaults.filterChipElevation(),
    border: BorderStroke? = FilterChipDefaults.filterChipBorder(enabled, selected),
    interactionSource: MutableInteractionSource? = null,
) {
    val glass = LocalUiStyle.current == UiStyle.LiquidGlass && LocalGlassHost.current != null
    MaterialFilterChip(
        // The chip itself paints the exact caller-supplied selected Material colors.
        // Its optical carrier remains neutral instead of adding a primary selection tint.
        selected, onClick, label, modifier.glassControl(shape, enabled = enabled),
        enabled, leadingIcon, trailingIcon, shape,
        if (glass) colors.copy(
            containerColor = Color.Transparent,
            disabledContainerColor = Color.Transparent,
        ) else colors,
        elevation = if (glass) null else elevation,
        border = if (glass) null else border,
        interactionSource = interactionSource,
    )
}

/** 单选标记: 经典风格是材质圆钮, 液态玻璃风格是对勾, 与设置页单选行一致。 */
@Composable
fun GlassRadioButton(
    selected: Boolean,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: RadioButtonColors = RadioButtonDefaults.colors(),
) {
    val glass = LocalUiStyle.current == UiStyle.LiquidGlass && LocalGlassHost.current != null
    if (!glass) {
        MaterialRadioButton(selected, onClick, modifier, enabled, colors)
        return
    }
    val input = if (onClick == null) Modifier else Modifier
        .minimumInteractiveComponentSize()
        .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
    SelectionMark(if (selected) Icons.Rounded.Check else null, selected, enabled, modifier.then(input))
}

/** 复选标记: 经典风格是材质复选框, 液态玻璃风格是圆形勾选。 */
@Composable
fun GlassCheckbox(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val glass = LocalUiStyle.current == UiStyle.LiquidGlass && LocalGlassHost.current != null
    if (!glass) {
        MaterialCheckbox(checked, onCheckedChange, modifier, enabled)
        return
    }
    val input = if (onCheckedChange == null) Modifier else Modifier
        .minimumInteractiveComponentSize()
        .toggleable(value = checked, enabled = enabled, role = Role.Checkbox, onValueChange = onCheckedChange)
    SelectionMark(
        if (checked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
        checked, enabled, modifier.then(input),
    )
}

@Composable
private fun SelectionMark(icon: ImageVector?, active: Boolean, enabled: Boolean, modifier: Modifier) {
    val tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Box(modifier.size(24.dp), contentAlignment = Alignment.Center) {
        if (icon != null) Icon(icon, contentDescription = null, tint = tint.copy(alpha = if (enabled) 1f else .38f))
    }
}

