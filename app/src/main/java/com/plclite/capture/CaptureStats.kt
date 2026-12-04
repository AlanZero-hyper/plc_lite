package com.plclite.capture

data class CaptureStats(
    val totalBytes: Long = 0L,
    val frames: Long = 0L,
    val startedAtMillis: Long = 0L,
    val elapsedMs: Long = 0L,
    val bytesPerSecond: Double = 0.0,
    val fileBytes: Long = 0L,
    val uiDroppedFrames: Long = 0L,
    val error: String? = null,
)
