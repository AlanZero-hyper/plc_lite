package com.plclite.usb

import android.hardware.usb.UsbDevice

/**
 * Serial parameters used by the D2 loopback test.
 *
 * Only the combinations that the bundled drivers can actually program are exposed.
 */
data class SerialConfig(
    val baudRate: Int = 115_200,
    val dataBits: Int = 8,
    val stopBits: Int = 1,
    val parity: SerialParity = SerialParity.NONE,
) {
    init {
        require(baudRate > 0) { "baudRate must be positive" }
        require(dataBits in 5..8) { "dataBits must be 5..8" }
        require(stopBits == 1 || stopBits == 2) { "stopBits must be 1 or 2" }
    }

    override fun toString(): String = "$baudRate ${dataBits}${parity.letter}$stopBits"
}

enum class SerialParity(val letter: Char) {
    NONE('N'),
    ODD('O'),
    EVEN('E'),
}

/**
 * A serial port opened on top of Android's USB host API.
 *
 * Implementations own the [android.hardware.usb.UsbDeviceConnection] once [open] succeeds.
 * All methods are blocking and must not be called on the main thread.
 */
interface UsbSerialPort : AutoCloseable {
    val device: UsbDevice
    val driverName: String
    val config: SerialConfig

    fun open(connection: android.hardware.usb.UsbDeviceConnection)

    /** Returns bytes read, or 0 on timeout. */
    fun read(buffer: ByteArray, timeoutMs: Int): Int

    /** Writes the whole buffer or throws. */
    fun write(buffer: ByteArray, timeoutMs: Int)

    /** Best-effort discard of bytes already queued by the adapter. */
    fun purge()

    override fun close()
}

class UsbSerialException(message: String, cause: Throwable? = null) : Exception(message, cause)
