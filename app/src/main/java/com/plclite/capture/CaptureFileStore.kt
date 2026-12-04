package com.plclite.capture

import android.content.Context
import android.content.Intent
import android.os.StatFs
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class CaptureSession(
    val baseName: String,
    val binFile: File,
    val textFile: File,
    val metaFile: File,
    val startedAtMillis: Long,
)

data class CaptureFileInfo(
    val baseName: String,
    val binFile: File,
    val textFile: File,
    val metaFile: File,
    val sizeBytes: Long,
    val modifiedAtMillis: Long,
    val displayName: String,
)

object CaptureFileStore {

    private val fileTime = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US)
    private val displayTime = SimpleDateFormat("MM-dd HH:mm:ss", Locale.CHINA)

    fun newSession(
        context: Context,
        startedAtMillis: Long,
        deviceLabel: String,
        driverName: String,
        config: CaptureConfig,
    ): CaptureSession {
        val dir = capturesDir(context)
        val base = "capture-${fileTime.format(Date(startedAtMillis))}"
        var name = base
        var suffix = 1
        while (File(dir, "$name.bin").exists()) {
            name = "$base-${suffix++}"
        }
        return CaptureSession(
            baseName = name,
            binFile = File(dir, "$name.bin"),
            textFile = File(dir, "$name.txt"),
            metaFile = File(dir, "$name.json"),
            startedAtMillis = startedAtMillis,
        ).also {
            // Touch the files now so an empty capture is still visible in history.
            dir.mkdirs()
            runCatching { it.binFile.createNewFile() }
            runCatching { it.textFile.createNewFile() }
        }
    }

    fun writeMetadata(
        session: CaptureSession,
        stats: CaptureStats,
        deviceLabel: String,
        driverName: String,
        config: CaptureConfig,
        endedAtMillis: Long,
    ) {
        val json = JSONObject()
            .put("format", "plclite-capture-v1")
            .put("started_at_ms", session.startedAtMillis)
            .put("ended_at_ms", endedAtMillis)
            .put("duration_ms", stats.elapsedMs)
            .put("device", deviceLabel)
            .put("driver", driverName)
            .put("baud", config.baudRate)
            .put("data_bits", 8)
            .put("parity", config.parity.name)
            .put("stop_bits", config.stopBits)
            .put("frame_gap_ms", config.frameGapMs)
            .put("max_frame_bytes", config.maxFrameBytes)
            .put("total_bytes", stats.totalBytes)
            .put("frames", stats.frames)
            .put("ui_dropped_frames", stats.uiDroppedFrames)
            .put("error", stats.error ?: JSONObject.NULL)
        runCatching {
            session.metaFile.writeText(json.toString(2), Charsets.UTF_8)
        }
    }

    fun list(context: Context): List<CaptureFileInfo> {
        val dir = capturesDir(context)
        val bins = dir.listFiles { file -> file.isFile && file.name.endsWith(".bin") }
            ?: return emptyList()
        return bins.sortedByDescending { it.lastModified() }.map { bin ->
            val base = bin.name.removeSuffix(".bin")
            val meta = File(dir, "$base.json")
            val text = File(dir, "$base.txt")
            val modified = listOf(bin, meta, text).maxOfOrNull { it.lastModified() } ?: bin.lastModified()
            CaptureFileInfo(
                baseName = base,
                binFile = bin,
                textFile = text,
                metaFile = meta,
                sizeBytes = bin.length(),
                modifiedAtMillis = modified,
                displayName = base.removePrefix("capture-"),
            )
        }
    }

    fun displayTime(epochMs: Long): String = displayTime.format(Date(epochMs))

    fun availableBytes(context: Context): Long = runCatching {
        StatFs(capturesDir(context).absolutePath).availableBytes
    }.getOrDefault(0L)

    fun shareIntent(context: Context, info: CaptureFileInfo): Intent? {
        val zip = buildZip(context, info) ?: return null
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            zip,
        )
        return Intent(Intent.ACTION_SEND).apply {
            type = "application/zip"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "掌上PLC Lite 抓包 ${info.displayName}")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = android.content.ClipData.newRawUri(info.displayName, uri)
        }
    }

    fun delete(info: CaptureFileInfo): Boolean {
        var ok = true
        ok = runCatching { info.binFile.delete() }.getOrDefault(false) && ok
        runCatching { info.textFile.delete() }
        runCatching { info.metaFile.delete() }
        return ok
    }

    private fun buildZip(context: Context, info: CaptureFileInfo): File? {
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        val zip = File(dir, "${info.baseName}.zip")
        return try {
            if (zip.exists()) zip.delete()
            ZipOutputStream(BufferedOutputStream(FileOutputStream(zip))).use { out ->
                listOf(info.binFile, info.textFile, info.metaFile)
                    .filter { it.isFile }
                    .forEach { file ->
                        out.putNextEntry(ZipEntry(file.name))
                        file.inputStream().use { it.copyTo(out) }
                        out.closeEntry()
                    }
            }
            zip
        } catch (t: Throwable) {
            null
        }
    }

    private fun capturesDir(context: Context): File {
        val external = context.getExternalFilesDir("captures")
        val dir = external ?: File(context.filesDir, "captures")
        dir.mkdirs()
        return dir
    }
}
