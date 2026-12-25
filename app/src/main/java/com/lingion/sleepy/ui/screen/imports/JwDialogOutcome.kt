package com.lingion.sleepy.ui.screen.imports

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

/** 页面提示条在弹窗下层，弹窗内操作引出的提示要在弹窗里另显示一份。 */
internal class DialogOutcome {
    private var requested = false
    var message by mutableStateOf<String?>(null)
        private set

    /** 执行弹窗内操作前调用，之后出现的第一条页面提示记为本弹窗的结果。 */
    fun expect() {
        requested = true
    }

    fun receive(status: String?) {
        if (requested && status != null) {
            message = status
            requested = false
        }
    }
}

@Composable
internal fun rememberDialogOutcome(status: String?, key: Any?): DialogOutcome {
    val outcome = remember(key) { DialogOutcome() }
    LaunchedEffect(outcome, status) { outcome.receive(status) }
    return outcome
}
