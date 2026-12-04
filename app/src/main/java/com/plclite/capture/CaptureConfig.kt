package com.plclite.capture

import com.plclite.usb.SerialConfig
import com.plclite.usb.SerialParity

/**
 * Serial settings for a passive capture.
 *
 * The capture engine never writes to the port; these settings only configure the
 * receiver. Frame gap is a display boundary, not a protocol assertion.
 */
data class CaptureConfig(
    val baudRate: Int = 9_600,
    val parity: SerialParity = SerialParity.NONE,
    val stopBits: Int = 1,
    val frameGapMs: Int = 20,
    val maxFrameBytes: Int = 512,
) {
    init {
        require(baudRate > 0)
        require(stopBits == 1 || stopBits == 2)
        require(frameGapMs in 1..2_000)
        require(maxFrameBytes in 64..8_192)
    }

    val label: String get() = "$baudRate 8${parity.letter}$stopBits"

    fun toSerialConfig(): SerialConfig = SerialConfig(
        baudRate = baudRate,
        dataBits = 8,
        stopBits = stopBits,
        parity = parity,
    )

    companion object {
        val BAUD_CHOICES = listOf(
            9_600,
            19_200,
            38_400,
            57_600,
            115_200,
            230_400,
            460_800,
            921_600,
        )
        val GAP_CHOICES = listOf(5, 20, 50, 100)
    }
}
