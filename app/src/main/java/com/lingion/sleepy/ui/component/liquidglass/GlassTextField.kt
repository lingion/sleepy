package com.lingion.sleepy.ui.component.liquidglass

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.VisualTransformation
import com.lingion.sleepy.R
import com.lingion.sleepy.ui.theme.SleepyTheme

/** Keep labels, hints and validation in the normal field layout. Only the input well is glass. */
@Composable
internal fun GlassTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    label: @Composable (() -> Unit)? = null,
    placeholder: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    suffix: @Composable (() -> Unit)? = null,
    supportingText: @Composable (() -> Unit)? = null,
    isError: Boolean = false,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    singleLine: Boolean = false,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    minLines: Int = 1,
    shape: Shape = SleepyTheme.fieldShape,
    colors: TextFieldColors = SleepyTheme.fieldColors(),
) {
    if (!liquidGlassControlsEnabled()) {
        TextField(
            value = value, onValueChange = onValueChange, modifier = modifier, enabled = enabled,
            label = label, placeholder = placeholder, trailingIcon = trailingIcon, suffix = suffix,
            supportingText = supportingText, isError = isError, visualTransformation = visualTransformation,
            keyboardOptions = keyboardOptions, keyboardActions = keyboardActions, singleLine = singleLine,
            maxLines = maxLines, minLines = minLines, shape = shape, colors = colors,
        )
        return
    }
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    val style = LocalTextStyle.current
    val errorMessage = if (isError) stringResource(R.string.field_invalid_input) else null
    CompositionLocalProvider(LocalTextSelectionColors provides colors.textSelectionColors) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = modifier
                .then(if (errorMessage == null) Modifier else Modifier.semantics { error(errorMessage) })
                .defaultMinSize(TextFieldDefaults.MinWidth, TextFieldDefaults.MinHeight),
            enabled = enabled,
            interactionSource = interactions,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            visualTransformation = visualTransformation,
            singleLine = singleLine,
            minLines = minLines,
            maxLines = maxLines,
            textStyle = style.copy(color = style.color.takeOrElse { colors.textColor(enabled, isError, focused) }),
            cursorBrush = SolidColor(colors.cursorColor(isError)),
            decorationBox = { input ->
                TextFieldDefaults.DecorationBox(
                    value = value, innerTextField = input, enabled = enabled, singleLine = singleLine,
                    visualTransformation = visualTransformation, interactionSource = interactions,
                    label = label, placeholder = placeholder, trailingIcon = trailingIcon, suffix = suffix,
                    supportingText = supportingText, isError = isError, colors = colors,
                    container = { Box(Modifier.fillMaxSize().glassFieldBackground(focused, isError)) },
                )
            },
        )
    }
}

internal val GlassFieldShape = FlClashGlassShape(16f)

/** A stationary pane keeps the caret and selection handles under the finger while dragging. */
@Composable
internal fun Modifier.glassFieldBackground(
    focused: Boolean,
    isError: Boolean = false,
    fallbackShape: Shape = SleepyTheme.fieldShape,
): Modifier {
    val palette = MaterialTheme.colorScheme
    if (!liquidGlassControlsEnabled()) {
        return background(palette.surfaceContainerHighest, fallbackShape)
    }
    val tint by animateColorAsState(
        when {
            isError -> palette.error.copy(alpha = .13f)
            focused -> palette.primary.copy(alpha = .12f)
            else -> palette.surfaceContainerHighest.copy(alpha = .40f)
        },
        label = "GlassFieldTint",
    )
    // Disable the pane's press motion only. BasicTextField owns all input and selection.
    return glassControl(shape = GlassFieldShape, enabled = false).background(tint, GlassFieldShape)
}
