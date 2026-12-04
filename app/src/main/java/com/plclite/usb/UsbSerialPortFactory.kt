package com.plclite.usb

import android.hardware.usb.UsbDevice

/** Single entry point used by the app to turn a USB device into a serial port. */
object UsbSerialPortFactory {
    fun create(device: UsbDevice, config: SerialConfig = SerialConfig()): UsbSerialPort =
        DriverCatalog.create(device, config)
}
