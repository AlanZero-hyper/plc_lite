package com.plclite.ui

import com.plclite.capture.CaptureConfig
import com.plclite.capture.CaptureFileInfo
import com.plclite.capture.CaptureStats
import com.plclite.capture.CapturedFrame
import com.plclite.usb.UsbDeviceSummary

data class CaptureUiState(
    val devices: List<UsbDeviceSummary> = emptyList(),
    val selectedDeviceId: Int? = null,
    val connectedDeviceId: Int? = null,
    val connectedLabel: String? = null,
    val driverName: String? = null,
    val sessionLabel: String? = null,
    val sessionDriver: String? = null,
    val connecting: Boolean = false,
    val capturing: Boolean = false,
    val stopping: Boolean = false,
    val config: CaptureConfig = CaptureConfig(),
    val stats: CaptureStats = CaptureStats(),
    val frames: List<CapturedFrame> = emptyList(),
    val history: List<CaptureFileInfo> = emptyList(),
    val lastSession: CaptureFileInfo? = null,
    val message: String? = null,
    val autoScroll: Boolean = true,
) {
    val connected: Boolean get() = connectedDeviceId != null

    val selectedDevice: UsbDeviceSummary?
        get() = devices.firstOrNull { it.deviceId == selectedDeviceId }

    val canStart: Boolean
        get() = connected && !capturing && !connecting
}
