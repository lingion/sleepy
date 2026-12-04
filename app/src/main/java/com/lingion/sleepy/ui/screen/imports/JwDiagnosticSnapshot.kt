package com.lingion.sleepy.ui.screen.imports

internal data class JwDiagnosticSnapshot(
    val result: FrameCaptureResult,
    val domInventoryJson: String? = null,
    val cookiesFull: String? = null,
    val storageJson: String? = null,
    val linksJson: String? = null,
    val resourceReplayJson: String? = null,
    val networkLiveJson: String? = null,
)
