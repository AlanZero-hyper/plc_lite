package com.plclite.usb

import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbInterface

internal object DriverCatalog {

    enum class Kind { CH34X, CP21XX, CDC_ACM, UNSUPPORTED }

    data class Match(
        val kind: Kind,
        val driverName: String,
        val supported: Boolean,
        val note: String? = null,
    )

    private val CH34X_PRODUCTS = setOf(0x7523, 0x5523)
    private val CP21XX_PRODUCTS = setOf(0xEA60, 0xEA70, 0xEA71)

    fun match(device: UsbDevice): Match {
        val vid = device.vendorId
        val pid = device.productId
        return when {
            vid == 0x1A86 && pid in CH34X_PRODUCTS -> Match(
                Kind.CH34X,
                "CH340/CH341",
                supported = true,
            )

            vid == 0x10C4 && pid in CP21XX_PRODUCTS -> Match(
                Kind.CP21XX,
                "CP210x",
                supported = true,
            )

            findCdcInterfaces(device) != null -> Match(
                Kind.CDC_ACM,
                "CDC-ACM",
                supported = true,
            )

            vid == 0x0403 -> Match(
                Kind.UNSUPPORTED,
                "FTDI",
                supported = false,
                note = "本版暂未内置 FTDI 驱动；请换 CH340/CP210x/CDC-ACM 模块。",
            )

            vid == 0x067B -> Match(
                Kind.UNSUPPORTED,
                "PL2303",
                supported = false,
                note = "本版暂未内置 PL2303 驱动；请换 CH340/CP210x/CDC-ACM 模块。",
            )

            else -> Match(
                Kind.UNSUPPORTED,
                "未知串口芯片",
                supported = false,
                note = "无法识别该 USB 设备的串口协议。D2 只支持 CH340/CH341、CP210x、CDC-ACM。",
            )
        }
    }

    fun create(device: UsbDevice, config: SerialConfig): UsbSerialPort {
        val match = match(device)
        if (!match.supported) {
            throw UsbSerialException(match.note ?: "不支持的 USB 串口设备")
        }
        return when (match.kind) {
            Kind.CH34X -> {
                val intf = findBulkInterface(device)
                    ?: throw UsbSerialException("CH340 设备没有可用的批量收发端点")
                Ch34xSerialPort(device, intf, config)
            }

            Kind.CP21XX -> {
                val intf = findBulkInterface(device)
                    ?: throw UsbSerialException("CP210x 设备没有可用的批量收发端点")
                Cp21xxSerialPort(device, intf, config)
            }

            Kind.CDC_ACM -> {
                val pair = findCdcInterfaces(device)
                    ?: throw UsbSerialException("CDC-ACM 设备缺少通信接口或数据接口")
                CdcAcmSerialPort(device, pair.first, pair.second, config)
            }

            Kind.UNSUPPORTED -> throw UsbSerialException("不支持的 USB 串口设备")
        }
    }

    /**
     * Finds an interface with one bulk IN and one bulk OUT endpoint.
     *
     * CH340/CP210x expose vendor-specific interfaces; CDC data interfaces are class 0x0A.
     */
    internal fun findBulkInterface(device: UsbDevice): UsbInterface? {
        for (i in 0 until device.interfaceCount) {
            val intf = device.getInterface(i)
            val endpoints = endpointsOf(intf)
            if (endpoints.first != null && endpoints.second != null) return intf
        }
        return null
    }

    /** Returns (communication interface, data interface) for a standard CDC-ACM device. */
    internal fun findCdcInterfaces(device: UsbDevice): Pair<UsbInterface, UsbInterface>? {
        var comm: UsbInterface? = null
        var data: UsbInterface? = null
        for (i in 0 until device.interfaceCount) {
            val intf = device.getInterface(i)
            when (intf.interfaceClass) {
                UsbConstants.USB_CLASS_COMM -> if (comm == null) comm = intf
                UsbConstants.USB_CLASS_CDC_DATA -> if (data == null) data = intf
            }
        }
        val c = comm ?: return null
        val d = data ?: return null
        val endpoints = endpointsOf(d)
        return if (endpoints.first != null && endpoints.second != null) c to d else null
    }

    internal fun endpointsOf(intf: UsbInterface): Pair<android.hardware.usb.UsbEndpoint?, android.hardware.usb.UsbEndpoint?> {
        var read: android.hardware.usb.UsbEndpoint? = null
        var write: android.hardware.usb.UsbEndpoint? = null
        for (i in 0 until intf.endpointCount) {
            val ep = intf.getEndpoint(i)
            if (ep.type != UsbConstants.USB_ENDPOINT_XFER_BULK) continue
            if (ep.direction == UsbConstants.USB_DIR_IN) {
                if (read == null) read = ep
            } else {
                if (write == null) write = ep
            }
        }
        return read to write
    }
}
