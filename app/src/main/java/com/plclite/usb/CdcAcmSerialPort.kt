package com.plclite.usb

import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbInterface

/**
 * Standard USB CDC-ACM serial port.
 *
 * Uses class requests on the communication interface and bulk endpoints on the data
 * interface. No vendor-specific knowledge is required.
 */
internal class CdcAcmSerialPort(
    device: UsbDevice,
    commInterface: UsbInterface,
    dataInterface: UsbInterface,
    config: SerialConfig,
) : BaseUsbSerialPort(device, dataInterface, listOf(commInterface), config) {

    override val driverName: String = "CDC-ACM"

    override fun configure() {
        // Keep both lines deasserted for listen-only capture.
        setControlLineState(dtr = false, rts = false)
        setLineCoding(config)
    }

    private fun setControlLineState(dtr: Boolean, rts: Boolean) {
        val value = (if (dtr) 0x01 else 0) or (if (rts) 0x02 else 0)
        val result = controlOut(REQTYPE_OUT, REQ_SET_CONTROL_LINE_STATE, value, 0)
        if (result < 0) throw UsbSerialException("CDC-ACM 设置 DTR/RTS 失败（rc=$result）")
    }

    private fun setLineCoding(config: SerialConfig) {
        val data = ByteArray(7)
        data[0] = (config.baudRate and 0xFF).toByte()
        data[1] = ((config.baudRate ushr 8) and 0xFF).toByte()
        data[2] = ((config.baudRate ushr 16) and 0xFF).toByte()
        data[3] = ((config.baudRate ushr 24) and 0xFF).toByte()
        data[4] = when (config.stopBits) {
            1 -> 0
            2 -> 2
            else -> throw UsbSerialException("CDC-ACM 不支持 ${config.stopBits} 停止位")
        }.toByte()
        data[5] = when (config.parity) {
            SerialParity.NONE -> 0
            SerialParity.ODD -> 1
            SerialParity.EVEN -> 2
        }.toByte()
        data[6] = config.dataBits.toByte()

        val result = controlOut(REQTYPE_OUT, REQ_SET_LINE_CODING, 0, 0, data)
        if (result < 0) throw UsbSerialException("CDC-ACM 设置线路参数失败（rc=$result）")
    }

    private companion object {
        // bmRequestType = class | host-to-device | recipient=interface (0x01).
        // UsbConstants does not expose USB_RECIP_INTERFACE on all SDK levels.
        val REQTYPE_OUT =
            UsbConstants.USB_TYPE_CLASS or UsbConstants.USB_DIR_OUT or 0x01
        const val REQ_SET_LINE_CODING = 0x20
        const val REQ_SET_CONTROL_LINE_STATE = 0x22
    }
}
