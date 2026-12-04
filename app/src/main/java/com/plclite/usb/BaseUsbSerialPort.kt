package com.plclite.usb

import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface

/**
 * Common endpoint/claim/read/write handling for the bundled USB serial drivers.
 *
 * This is a deliberately small replacement for usb-serial-for-android's port base class:
 * the D2 app needs bulk transfers and a handful of vendor control requests, not the full
 * feature surface of a terminal library.
 */
internal abstract class BaseUsbSerialPort(
    final override val device: UsbDevice,
    private val dataInterface: UsbInterface,
    private val extraInterfaces: List<UsbInterface>,
    final override val config: SerialConfig,
) : UsbSerialPort {

    private var connection: UsbDeviceConnection? = null
    private var readEndpoint: UsbEndpoint? = null
    private var writeEndpoint: UsbEndpoint? = null
    private val claimedInterfaces = mutableListOf<UsbInterface>()

    protected val activeConnection: UsbDeviceConnection
        get() = connection ?: throw UsbSerialException("串口尚未打开")

    protected fun requireReadEndpoint(): UsbEndpoint =
        readEndpoint ?: throw UsbSerialException("串口没有批量输入端点")

    protected fun requireWriteEndpoint(): UsbEndpoint =
        writeEndpoint ?: throw UsbSerialException("串口没有批量输出端点")

    final override fun open(connection: UsbDeviceConnection) {
        if (this.connection != null) throw UsbSerialException("串口已经打开")
        this.connection = connection
        var ok = false
        try {
            val interfaces = listOf(dataInterface) + extraInterfaces
            for (intf in interfaces) {
                if (!connection.claimInterface(intf, true)) {
                    throw UsbSerialException(
                        "无法占用 USB 接口 ${intf.id}；可能有其他串口 App 正在使用该设备",
                    )
                }
                claimedInterfaces += intf
            }

            val endpoints = DriverCatalog.endpointsOf(dataInterface)
            readEndpoint = endpoints.first
                ?: throw UsbSerialException("USB 接口没有批量输入端点")
            writeEndpoint = endpoints.second
                ?: throw UsbSerialException("USB 接口没有批量输出端点")

            configure()
            ok = true
        } finally {
            if (!ok) close()
        }
    }

    protected abstract fun configure()

    final override fun read(buffer: ByteArray, timeoutMs: Int): Int {
        if (buffer.isEmpty()) return 0
        val n = activeConnection.bulkTransfer(
            requireReadEndpoint(),
            buffer,
            buffer.size,
            timeoutMs.coerceAtLeast(1),
        )
        return if (n < 0) 0 else n
    }

    final override fun write(buffer: ByteArray, timeoutMs: Int) {
        val endpoint = requireWriteEndpoint()
        var offset = 0
        while (offset < buffer.size) {
            val length = minOf(buffer.size - offset, 4096)
            val n = activeConnection.bulkTransfer(
                endpoint,
                buffer,
                offset,
                length,
                timeoutMs.coerceAtLeast(1),
            )
            if (n <= 0) {
                throw UsbSerialException(
                    "USB 写失败：offset=$offset length=$length rc=$n",
                )
            }
            offset += n
        }
    }

    final override fun purge() {
        if (connection == null) return
        val scratch = ByteArray(256)
        repeat(32) {
            val n = read(scratch, 10)
            if (n <= 0) return
        }
    }

    final override fun close() {
        val c = connection ?: return
        connection = null
        readEndpoint = null
        writeEndpoint = null
        for (intf in claimedInterfaces.asReversed()) {
            runCatching { c.releaseInterface(intf) }
        }
        claimedInterfaces.clear()
        runCatching { c.close() }
    }

    protected fun controlOut(
        requestType: Int,
        request: Int,
        value: Int,
        index: Int,
        data: ByteArray? = null,
    ): Int = activeConnection.controlTransfer(
        requestType,
        request,
        value,
        index,
        data,
        data?.size ?: 0,
        CONTROL_TIMEOUT_MS,
    )

    protected fun controlIn(
        requestType: Int,
        request: Int,
        value: Int,
        index: Int,
        buffer: ByteArray,
    ): Int = activeConnection.controlTransfer(
        requestType,
        request,
        value,
        index,
        buffer,
        buffer.size,
        CONTROL_TIMEOUT_MS,
    )

    protected fun checkControl(result: Int, what: String) {
        if (result < 0) throw UsbSerialException("$what 失败（rc=$result）")
    }

    private companion object {
        const val CONTROL_TIMEOUT_MS = 5_000
    }
}
