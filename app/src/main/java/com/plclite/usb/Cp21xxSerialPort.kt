package com.plclite.usb

import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbInterface

/**
 * Silicon Labs CP210x vendor protocol.
 *
 * Request layout follows usb-serial-for-android's Cp21xxSerialDriver (Apache-2.0),
 * limited to the single-port configuration used by D2.
 */
internal class Cp21xxSerialPort(
    device: UsbDevice,
    dataInterface: UsbInterface,
    config: SerialConfig,
) : BaseUsbSerialPort(device, dataInterface, emptyList(), config) {

    override val driverName: String = "CP210x"

    override fun configure() {
        setConfigSingle(REQ_IFC_ENABLE, UART_ENABLE)
        // Deassert both modem lines: listen-only capture should leave a
        // hardware RTS/DE direction control in receive mode.
        setConfigSingle(REQ_SET_MHS, DTR_DISABLE or RTS_DISABLE)
        setBaudRate(config.baudRate)
        setLineControl(config)
    }

    private fun setConfigSingle(request: Int, value: Int) {
        val result = controlOut(REQTYPE_OUT, request, value, 0)
        if (result != 0) throw UsbSerialException("CP210x 控制请求 0x${request.toString(16)} 失败（rc=$result）")
    }

    private fun setBaudRate(baudRate: Int) {
        val data = byteArrayOf(
            (baudRate and 0xFF).toByte(),
            ((baudRate ushr 8) and 0xFF).toByte(),
            ((baudRate ushr 16) and 0xFF).toByte(),
            ((baudRate ushr 24) and 0xFF).toByte(),
        )
        val result = controlOut(REQTYPE_OUT, REQ_SET_BAUDRATE, 0, 0, data)
        if (result < 0) throw UsbSerialException("CP210x 设置波特率失败（rc=$result）")
    }

    private fun setLineControl(config: SerialConfig) {
        var value = when (config.dataBits) {
            5 -> 0x0500
            6 -> 0x0600
            7 -> 0x0700
            8 -> 0x0800
            else -> throw UsbSerialException("CP210x 不支持 ${config.dataBits} 数据位")
        }
        value = value or when (config.parity) {
            SerialParity.NONE -> 0x0000
            SerialParity.ODD -> 0x0010
            SerialParity.EVEN -> 0x0020
        }
        if (config.stopBits == 2) value = value or 0x0002
        setConfigSingle(REQ_SET_LINE_CTL, value)
    }

    private companion object {
        const val REQTYPE_OUT = 0x41

        const val REQ_IFC_ENABLE = 0x00
        const val REQ_SET_LINE_CTL = 0x03
        const val REQ_SET_MHS = 0x07
        const val REQ_SET_BAUDRATE = 0x1E

        const val UART_ENABLE = 0x0001
        const val DTR_DISABLE = 0x0100
        const val RTS_DISABLE = 0x0200
    }
}
