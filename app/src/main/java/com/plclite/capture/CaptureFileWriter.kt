package com.plclite.capture

import java.io.BufferedOutputStream
import java.io.BufferedWriter
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Streams a capture to disk.
 *
 * The .bin file is the exact received byte stream. The .txt file is a human-readable
 * burst log with timestamps and hex; it is intentionally allowed to be larger than the
 * binary because it is what gets inspected on a phone or in a ticket.
 */
class CaptureFileWriter(
    private val binFile: File,
    private val textFile: File,
    headerLines: List<String>,
) {
    private val raw = BufferedOutputStream(FileOutputStream(binFile), 64 * 1024)
    private val text = BufferedWriter(
        OutputStreamWriter(FileOutputStream(textFile), Charsets.UTF_8),
        64 * 1024,
    )
    private val timeFormat = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
    private var closed = false

    var rawBytes: Long = 0L
        private set

    init {
        headerLines.forEach { text.write("# $it\n") }
        text.flush()
    }

    fun writeRaw(data: ByteArray, length: Int) {
        val n = minOf(length, data.size)
        if (n <= 0) return
        raw.write(data, 0, n)
        rawBytes += n
    }

    fun writeText(frame: CapturedFrame) {
        val time = timeFormat.format(Date(frame.startedAtMillis))
        text.write(time)
        text.write(" +")
        text.write(frame.gapMs.toString())
        text.write("ms ")
        text.write(frame.size.toString())
        text.write("B ")
        text.write(frame.hex())
        text.write("  |")
        text.write(frame.ascii())
        text.write("|\n")
    }

    fun flush() {
        if (closed) return
        raw.flush()
        text.flush()
    }

    fun close() {
        if (closed) return
        closed = true
        runCatching { raw.flush() }
        runCatching { raw.close() }
        runCatching { text.flush() }
        runCatching { text.close() }
    }
}
