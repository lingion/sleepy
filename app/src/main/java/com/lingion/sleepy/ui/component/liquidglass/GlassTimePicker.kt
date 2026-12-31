package com.lingion.sleepy.ui.component.liquidglass

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import io.github.neoruaa.glasmio.ui.GlasmioDatePicker
import io.github.neoruaa.glasmio.ui.GlasmioDatePickerMode
import io.github.neoruaa.glasmio.ui.GlasmioDatePickerStyle
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GlassTimePicker(state: TimePickerState) {
    if (!glasmioChromeEnabled() || LocalGlassHost.current == null) {
        TimePicker(state = state)
        return
    }
    Box(Modifier.fillMaxWidth().testTag("glass-time-wheels"), contentAlignment = Alignment.Center) {
        // Glasmio takes a date even in time-only mode. Keep the anchor stable across midnight.
        GlasmioDatePicker(
            date = LocalDate.of(2000, 1, 1).atTime(state.hour, state.minute),
            onDateChange = { time ->
                state.hour = time.hour
                state.minute = time.minute
            },
            modifier = Modifier.fillMaxWidth(),
            mode = GlasmioDatePickerMode.Time,
            style = GlasmioDatePickerStyle.Wheels,
            minuteInterval = 1,
            locale = LocalConfiguration.current.locales[0],
            is24Hour = state.is24hour,
        )
        if (state.is24hour) {
            Text(":", Modifier.clearAndSetSemantics {}, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}
