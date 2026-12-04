package com.plclite.usb

import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbInterface

/**
 * CH340/CH341 vendor protocol.
 *
 * Control request sequence adapted from usb-serial-for-android's Ch34xSerialDriver
 * (Apache-2.0, Copyright 2014 Andreas Butti), trimmed to configuration + bulk I/O.
 */
internal class Ch34xSerialPort(
    device: UsbDevice,
    dataInterface: UsbInterface,
    config: SerialConfig,
) : BaseUsbSerialPort(device, dataInterface, emptyList(), config) {

    override val driverName: String = "CH340/CH341"

    override fun configure() {
        initialize()
        setParameters(config)
        // Keep DTR/RTS deasserted. A capture session is listen-only and must not
        // accidentally hold an RS485 transceiver in transmit mode.
        setDtrRts(dtr = false, rts = false)
    }

    private fun initialize() {
        checkState("init #1", REQ_READ_VERSION, 0, intArrayOf(-1, 0x00))
        checkControl(controlOut(REQTYPE_OUT, REQ_SERIAL_INIT, 0, 0), "CH340 init #2")
        setBaudRate(9_600)
        checkState("init #4", REQ_READ_REG, REG_LINE_CTRL, intArrayOf(-1, 0x00))
        checkControl(
            controlOut(REQTYPE_OUT, REQ_WRITE_REG, REG_LINE_CTRL, LCR_ENABLE_RX or LCR_ENABLE_TX or LCR_CS8),
            "CH340 init #5",
        )
        checkState("init #6", REQ_READ_REG, REG_MODEM, intArrayOf(-1, -1))
        checkControl(controlOut(REQTYPE_OUT, REQ_SERIAL_INIT, 0x501F, 0xD90A), "CH340 init #7")
        setBaudRate(9_600)
        setDtrRts(dtr = false, rts = false)
        checkState("init #10", REQ_READ_REG, REG_MODEM, intArrayOf(-1, -1))
    }

    private fun setParameters(config: SerialConfig) {
        setBaudRate(config.baudRate)

        var lcr = LCR_ENABLE_RX or LCR_ENABLE_TX
        lcr = lcr or when (config.dataBits) {
            5 -> LCR_CS5
            6 -> LCR_CS6
            7 -> LCR_CS7
            8 -> LCR_CS8
            else -> throw UsbSerialException("CH340 不支持 ${config.dataBits} 数据位")
        }
        lcr = lcr or when (config.parity) {
            SerialParity.NONE -> 0
            SerialParity.ODD -> LCR_ENABLE_PAR
            SerialParity.EVEN -> LCR_ENABLE_PAR or LCR_PAR_EVEN
        }
        if (config.stopBits == 2) lcr = lcr or LCR_STOP_BITS_2

        checkControl(
            controlOut(REQTYPE_OUT, REQ_WRITE_REG, REG_LINE_CTRL, lcr),
            "CH340 设置数据格式",
        )
    }

    private fun setBaudRate(baudRate: Int) {
        val factor: Long
        val divisor: Long

        if (baudRate == 921_600) {
            divisor = 7
            factor = 0xF300
        } else if (baudRate == 307_200) {
            divisor = 7
            factor = 0xD900
        } else {
            var f = BAUDBASE_FACTOR / baudRate
            var d = BAUDBASE_DIVMAX.toLong()
            while (f > 0xFFF0 && d > 0) {
                f = f shr 3
                d--
            }
            if (f > 0xFFF0) throw UsbSerialException("CH340 不支持波特率 $baudRate")
            factor = 0x10000 - f
            divisor = d
        }

        val div = divisor or 0x0080L // CH341A otherwise waits for a full buffer
        val val1 = ((factor and 0xFF00L) or div).toInt()
        val val2 = (factor and 0xFFL).toInt()

        checkControl(
            controlOut(REQTYPE_OUT, REQ_WRITE_REG, REG_BAUD_HIGH, val1),
            "CH340 设置波特率高字节",
        )
        checkControl(
            controlOut(REQTYPE_OUT, REQ_WRITE_REG, REG_BAUD_LOW, val2),
            "CH340 设置波特率低字节",
        )
    }

    private fun setDtrRts(dtr: Boolean, rts: Boolean) {
        val bits = (if (dtr) SCL_DTR else 0) or (if (rts) SCL_RTS else 0)
        checkControl(
            controlOut(REQTYPE_OUT, REQ_MODEM_CTRL, bits.inv() and 0xFFFF, 0),
            "CH340 设置 DTR/RTS",
        )
    }

    private fun checkState(name: String, request: Int, value: Int, expected: IntArray) {
        val buffer = ByteArray(expected.size)
        val ret = controlIn(REQTYPE_IN, request, value, 0, buffer)
        if (ret < 0) throw UsbSerialException("CH340 $name 失败（rc=$ret）")
        if (ret != expected.size) {
            throw UsbSerialException("CH340 $name 返回 $ret 字节，期望 ${expected.size}")
        }
        for (i in expected.indices) {
            if (expected[i] == -1) continue
            val actual = buffer[i].toInt() and 0xFF
            if (actual != expected[i]) {
                throw UsbSerialException(
                    "CH340 $name 校验失败：byte[$i]=0x${actual.toString(16)}，期望 0x${expected[i].toString(16)}",
                )
            }
        }
    }

    private companion object {
        val REQTYPE_OUT = UsbConstants.USB_TYPE_VENDOR or UsbConstants.USB_DIR_OUT
        val REQTYPE_IN = UsbConstants.USB_TYPE_VENDOR or UsbConstants.USB_DIR_IN

        const val REQ_READ_VERSION = 0x5F
        const val REQ_WRITE_REG = 0x9A
        const val REQ_READ_REG = 0x95
        const val REQ_SERIAL_INIT = 0xA1
        const val REQ_MODEM_CTRL = 0xA4

        const val REG_BAUD_HIGH = 0x1312
        const val REG_BAUD_LOW = 0x0F2C
        const val REG_LINE_CTRL = 0x2518
        const val REG_MODEM = 0x0706

        const val LCR_ENABLE_RX = 0x80
        const val LCR_ENABLE_TX = 0x40
        const val LCR_PAR_EVEN = 0x10
        const val LCR_ENABLE_PAR = 0x08
        const val LCR_STOP_BITS_2 = 0x04
        const val LCR_CS8 = 0x03
        const val LCR_CS7 = 0x02
        const val LCR_CS6 = 0x01
        const val LCR_CS5 = 0x00

        const val SCL_DTR = 0x20
        const val SCL_RTS = 0x40

        const val BAUDBASE_FACTOR = 1_532_620_800L
        const val BAUDBASE_DIVMAX = 3
    }
}
