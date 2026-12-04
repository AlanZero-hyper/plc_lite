package com.plclite.usb

import android.hardware.usb.UsbDevice
import java.util.Locale

/**
 * UI-facing snapshot of a USB device.
 *
 * Kept separate from [UsbDevice] so Compose state does not hold platform objects that
 * can disappear on detach.
 */
data class UsbDeviceSummary(
    val deviceId: Int,
    val vendorId: Int,
    val productId: Int,
    val displayName: String,
    val manufacturer: String?,
    val vidPid: String,
    val driverName: String,
    val supported: Boolean,
    val supportNote: String?,
    val interfaceCount: Int,
    val hasPermission: Boolean,
    val devicePath: String,
) {
    val subtitle: String
        get() = buildString {
            append(vidPid)
            append(" · ")
            append(driverName)
            if (interfaceCount > 1) {
                append(" · ")
                append(interfaceCount)
                append(" 接口")
            }
        }
}

internal fun UsbDevice.toSummary(hasPermission: Boolean): UsbDeviceSummary {
    val match = DriverCatalog.match(this)
    val product = runCatching { productName }.getOrNull()?.takeIf { it.isNotBlank() }
    val maker = runCatching { manufacturerName }.getOrNull()?.takeIf { it.isNotBlank() }
    val title = product ?: maker ?: "USB 串口设备"
    return UsbDeviceSummary(
        deviceId = deviceId,
        vendorId = vendorId,
        productId = productId,
        displayName = title,
        manufacturer = maker,
        vidPid = String.format(Locale.US, "%04X:%04X", vendorId, productId),
        driverName = match.driverName,
        supported = match.supported,
        supportNote = match.note,
        interfaceCount = interfaceCount,
        hasPermission = hasPermission,
        devicePath = deviceName,
    )
}
