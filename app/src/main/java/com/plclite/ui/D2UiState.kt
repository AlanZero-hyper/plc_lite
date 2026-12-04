package com.plclite.ui

import com.plclite.bench.LoopbackStatsSnapshot
import com.plclite.bench.LoopbackVerdict
import com.plclite.usb.UsbDeviceSummary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class D2UiState(
    val devices: List<UsbDeviceSummary> = emptyList(),
    val selectedDeviceId: Int? = null,
    val connectedDeviceId: Int? = null,
    val connectedLabel: String? = null,
    val driverName: String? = null,
    val connecting: Boolean = false,
    val running: Boolean = false,
    val stopping: Boolean = false,
    val target: Int = DEFAULT_TARGET,
    val stats: LoopbackStatsSnapshot? = null,
    val verdict: LoopbackVerdict = LoopbackVerdict.IDLE,
    val abortReason: String? = null,
    val message: String? = null,
    val log: List<String> = emptyList(),
    val startedAtMillis: Long? = null,
    val finishedAtMillis: Long? = null,
) {
    val connected: Boolean get() = connectedDeviceId != null

    val selectedDevice: UsbDeviceSummary?
        get() = devices.firstOrNull { it.deviceId == selectedDeviceId }

    val progress: Float get() = stats?.progress ?: 0f

    val verdictLabel: String
        get() = when (verdict) {
            LoopbackVerdict.IDLE -> "未开始"
            LoopbackVerdict.RUNNING -> "测试中"
            LoopbackVerdict.PASS -> "通过"
            LoopbackVerdict.FAIL -> "未通过"
            LoopbackVerdict.ABORTED -> "已中止"
        }

    companion object {
        const val DEFAULT_TARGET = 10_000
        val TARGET_CHOICES = listOf(1_000, 10_000, 50_000)
    }
}

fun D2UiState.toReport(): String {
    val s = stats
    val timeFmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA)
    val started = startedAtMillis?.let { timeFmt.format(Date(it)) } ?: "—"
    val finished = finishedAtMillis?.let { timeFmt.format(Date(it)) } ?: "—"
    val sb = StringBuilder()
    sb.appendLine("掌上PLC Lite · D2 USB 串口环回自检")
    sb.appendLine("开始时间：$started")
    sb.appendLine("结束时间：$finished")
    sb.appendLine("设备：${connectedLabel ?: "—"}")
    sb.appendLine("驱动：${driverName ?: "—"}")
    sb.appendLine("参数：115200 8N1 · 帧长 32 B · 单次超时 500 ms")
    sb.appendLine()
    sb.appendLine("结果：${verdictLabel}${abortReason?.let { "（$it）" } ?: ""}")
    if (s == null) {
        sb.appendLine("样本：无")
    } else {
        sb.appendLine("尝试：${fmtCount(s.attempts)} / ${fmtCount(s.target)}")
        sb.appendLine("成功：${fmtCount(s.successes)}")
        sb.appendLine("失败：${fmtCount(s.failures)}")
        sb.appendLine("错误率：${fmtPercent(s.errorRate)}（判定阈值 < 0.100%）")
        sb.appendLine(
            "RTT：p50 ${fmtMs(s.p50Ms)} · p95 ${fmtMs(s.p95Ms)} · p99 ${fmtMs(s.p99Ms)} · " +
                "min ${fmtMs(s.minMs)} · max ${fmtMs(s.maxMs)} · avg ${fmtMs(s.avgMs)}",
        )
        sb.appendLine("耗时：${fmtDuration(s.elapsedMs)} · 吞吐 ${String.format(Locale.US, "%.1f", s.throughput)} 次/秒")
        if (s.errorCounts.isNotEmpty()) {
            sb.appendLine("错误分布：")
            s.errorCounts.entries
                .sortedByDescending { it.value }
                .take(8)
                .forEach { (error, count) ->
                    sb.appendLine("  - ${fmtCount(count)} × $error")
                }
        }
        s.firstFailure?.let { sb.appendLine("首次失败：$it") }
    }
    sb.appendLine()
    val criterion = s?.target ?: target
    sb.appendLine("判定口径：完成 ${fmtCount(criterion)} 次收发且错误率 < 0.1% 为 PASS。")
    sb.appendLine("边界：D2 只验证手机 USB 串口链路，不代表 Modbus、PLC 或现场总线已验证。")
    return sb.toString().trimEnd()
}

private fun fmtCount(value: Int): String = String.format(Locale.US, "%,d", value)

private fun fmtPercent(value: Double): String =
    String.format(Locale.US, "%.3f%%", value * 100.0)

private fun fmtMs(value: Double?): String =
    value?.let { String.format(Locale.US, "%.2f ms", it) } ?: "—"

private fun fmtDuration(ms: Long): String {
    if (ms < 1_000) return "$ms ms"
    val seconds = ms / 1_000.0
    if (seconds < 60) return String.format(Locale.US, "%.1f s", seconds)
    val minutes = seconds / 60.0
    return String.format(Locale.US, "%.1f min", minutes)
}
