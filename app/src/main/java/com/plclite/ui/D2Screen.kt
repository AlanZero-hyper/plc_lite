package com.plclite.ui

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.plclite.bench.LoopbackStatsSnapshot
import com.plclite.bench.LoopbackVerdict
import com.plclite.ui.theme.Amber
import com.plclite.ui.theme.Danger
import com.plclite.ui.theme.Ink
import com.plclite.ui.theme.Mint
import com.plclite.ui.theme.Outline
import com.plclite.ui.theme.Panel
import com.plclite.ui.theme.PanelHigh
import com.plclite.ui.theme.TextMuted
import com.plclite.ui.theme.TextPrimary
import java.util.Locale

@Composable
fun D2Screen(viewModel: D2ViewModel, onOpenLab: () -> Unit) {
    val state by viewModel.ui.collectAsState()
    val context = LocalContext.current
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    var menuExpanded by remember { mutableStateOf(false) }
    var logExpanded by remember { mutableStateOf(false) }
    KeepScreenOn(enabled = state.running)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Ink)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item { Header() }
        if (state.message != null) {
            item { MessageBanner(state.message!!, viewModel::clearMessage) }
        }
        item {
            DeviceCard(
                state = state,
                menuExpanded = menuExpanded,
                onMenuExpanded = { menuExpanded = it },
                viewModel = viewModel,
            )
        }
        item { TestConfigCard(state, viewModel) }
        item { StartButton(state, viewModel) }
        item { LabEntryCard(onOpenLab) }
        if (state.stats != null || state.running) {
            item { ResultsCard(state) }
        }
        item { VerdictCard(state) }
        item { SetupCard() }
        item {
            LogCard(
                state = state,
                expanded = logExpanded,
                onToggle = { logExpanded = !logExpanded },
                onCopy = {
                    clipboard.setText(AnnotatedString(state.toReport()))
                    Toast.makeText(context, "报告已复制", Toast.LENGTH_SHORT).show()
                },
            )
        }
        item { Footer() }
    }
}

@Composable
private fun Header() {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "掌上 PLC",
                    style = MaterialTheme.typography.headlineLarge,
                    color = TextPrimary,
                )
                Text(
                    text = "D2 · USB 串口环回自检",
                    style = MaterialTheme.typography.titleMedium,
                    color = Mint,
                )
            }
            Surface(
                color = Mint.copy(alpha = 0.12f),
                shape = RoundedCornerShape(50),
            ) {
                Text(
                    text = "D2",
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    color = Mint,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
        Text(
            text = "先用 10,000 次自发自收，证明手机 USB 串口不是“理论上能跑”。",
            style = MaterialTheme.typography.bodyMedium,
            color = TextMuted,
        )
    }
}

@Composable
private fun MessageBanner(message: String, onDismiss: () -> Unit) {
    Surface(
        color = Amber.copy(alpha = 0.10f),
        border = BorderStroke(1.dp, Amber.copy(alpha = 0.35f)),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, top = 8.dp, end = 4.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("!", color = Amber, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Spacer(Modifier.width(10.dp))
            Text(
                text = message,
                modifier = Modifier.weight(1f),
                color = TextPrimary,
                style = MaterialTheme.typography.bodyMedium,
            )
            TextButton(onClick = onDismiss) {
                Text("×", color = TextMuted, fontSize = 20.sp)
            }
        }
    }
}

@Composable
private fun DeviceCard(
    state: D2UiState,
    menuExpanded: Boolean,
    onMenuExpanded: (Boolean) -> Unit,
    viewModel: D2ViewModel,
) {
    SectionCard(title = "USB 串口设备", subtitle = "${state.devices.size} 个设备") {
        if (state.devices.isEmpty()) {
            Text(
                text = "未发现 USB 设备。请用 OTG 转接头接入 CH340 / CP210x / CDC-ACM 模块，然后点刷新。",
                style = MaterialTheme.typography.bodyMedium,
                color = TextMuted,
            )
            OutlinedButton(
                onClick = viewModel::refreshDevices,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text("刷新设备列表")
            }
            return@SectionCard
        }

        Box(Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = { onMenuExpanded(true) },
                enabled = !state.running && !state.connecting,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = state.selectedDevice?.displayName ?: "选择 USB 设备",
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(
                        text = state.selectedDevice?.subtitle ?: "点击选择",
                        color = TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
                Text("▾", color = Mint, fontSize = 18.sp)
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { onMenuExpanded(false) },
                modifier = Modifier.background(PanelHigh),
            ) {
                state.devices.forEach { device ->
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text(
                                    text = device.displayName,
                                    color = if (device.supported) TextPrimary else TextMuted,
                                )
                                Text(
                                    text = device.subtitle,
                                    color = TextMuted,
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            }
                        },
                        onClick = {
                            viewModel.selectDevice(device.deviceId)
                            onMenuExpanded(false)
                        },
                    )
                }
            }
        }

        val selected = state.selectedDevice
        if (selected != null) {
            DeviceStateRow(
                selected = selected,
                connected = state.connectedDeviceId == selected.deviceId,
                connecting = state.connecting,
                driverName = state.driverName,
            )
            if (!selected.supported) {
                Text(
                    text = selected.supportNote ?: "该设备暂不支持",
                    color = Danger,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = viewModel::refreshDevices,
                enabled = !state.running && !state.connecting,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text("刷新")
            }
            if (state.connected) {
                OutlinedButton(
                    onClick = viewModel::disconnect,
                    enabled = !state.connecting,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("断开")
                }
            } else {
                Button(
                    onClick = viewModel::connectSelected,
                    enabled = selected?.supported == true && !state.connecting && !state.running,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Mint,
                        contentColor = Ink,
                        disabledContainerColor = PanelHigh,
                        disabledContentColor = TextMuted,
                    ),
                ) {
                    Text(if (selected?.hasPermission == false) "授权并连接" else "连接串口")
                }
            }
        }

        Text(
            text = "支持 CH340/CH341、CP210x、CDC-ACM。FTDI/PL2303 本版未内置驱动。",
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
        )
    }
}

@Composable
private fun DeviceStateRow(
    selected: com.plclite.usb.UsbDeviceSummary,
    connected: Boolean,
    connecting: Boolean,
    driverName: String?,
) {
    val dotColor = when {
        connecting -> Amber
        connected -> Mint
        selected.supported -> Amber
        else -> Danger
    }
    val status = when {
        connecting -> "正在打开串口…"
        connected -> "已连接 · ${driverName ?: selected.driverName}"
        selected.supported -> "可连接"
        else -> "不支持"
    }
    Surface(color = PanelHigh, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(dotColor))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(status, color = TextPrimary, style = MaterialTheme.typography.bodyMedium)
                Text(
                    "${selected.vidPid} · ${selected.driverName} · ${selected.devicePath}",
                    color = TextMuted,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (connecting) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = Amber,
                )
            }
        }
    }
}

@Composable
private fun TestConfigCard(state: D2UiState, viewModel: D2ViewModel) {
    SectionCard(title = "测试配置", subtitle = "固定 115200 8N1") {
        Text(
            text = "目标次数",
            style = MaterialTheme.typography.labelMedium,
            color = TextMuted,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            D2UiState.TARGET_CHOICES.forEach { count ->
                FilterChip(
                    selected = state.target == count,
                    onClick = { viewModel.setTarget(count) },
                    enabled = !state.running,
                    label = { Text(fmtCount(count)) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Mint.copy(alpha = 0.16f),
                        selectedLabelColor = Mint,
                        labelColor = TextMuted,
                        containerColor = PanelHigh,
                    ),
                )
            }
        }
        Text(
            text = "115200 8N1 · 32 B/帧 · 单次超时 500 ms",
            fontFamily = FontFamily.Monospace,
            style = MaterialTheme.typography.bodyMedium,
            color = TextPrimary,
        )
        Text(
            text = "D2 的判定口径是 10,000 次样本；改次数只用于快速预检，报告会按实际目标次数判定。",
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
        )
    }
}

@Composable
private fun StartButton(state: D2UiState, viewModel: D2ViewModel) {
    val running = state.running
    val label = when {
        running && state.stopping -> "正在停止…"
        running -> "停止测试"
        state.connecting -> "正在连接串口…"
        !state.connected -> "连接串口后才能开始"
        else -> "开始 ${fmtCount(state.target)} 次环回测试"
    }
    Button(
        onClick = {
            if (running) viewModel.stopTest() else viewModel.startTest(state.target)
        },
        enabled = if (running) !state.stopping else state.connected && !state.connecting,
        modifier = Modifier.fillMaxWidth().height(56.dp),
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (running) Danger else Mint,
            contentColor = Ink,
            disabledContainerColor = PanelHigh,
            disabledContentColor = TextMuted,
        ),
    ) {
        Text(
            text = label,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.titleMedium,
        )
    }
}

@Composable
private fun ResultsCard(state: D2UiState) {
    val s = state.stats
    SectionCard(title = "实时统计", subtitle = "目标 ${fmtCount(state.target)} 次") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "${fmtCount(s?.attempts ?: 0)} / ${fmtCount(state.target)}",
                fontFamily = FontFamily.Monospace,
                color = TextPrimary,
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = "${((s?.progress ?: 0f) * 100).toInt()}%",
                fontFamily = FontFamily.Monospace,
                color = Mint,
                style = MaterialTheme.typography.titleMedium,
            )
        }
        LinearProgressIndicator(
            progress = { s?.progress ?: 0f },
            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
            color = Mint,
            trackColor = PanelHigh,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MetricTile(
                label = "成功",
                value = fmtCount(s?.successes ?: 0),
                accent = Mint,
                modifier = Modifier.weight(1f),
            )
            MetricTile(
                label = "失败",
                value = fmtCount(s?.failures ?: 0),
                accent = if ((s?.failures ?: 0) > 0) Danger else TextMuted,
                modifier = Modifier.weight(1f),
            )
        }
        MetricRow(
            listOf(
                "p50" to fmtMs(s?.p50Ms),
                "p95" to fmtMs(s?.p95Ms),
                "p99" to fmtMs(s?.p99Ms),
            ),
        )
        MetricRow(
            listOf(
                "min" to fmtMs(s?.minMs),
                "max" to fmtMs(s?.maxMs),
                "avg" to fmtMs(s?.avgMs),
            ),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            InfoPill(
                label = "错误率",
                value = fmtPercent(s?.errorRate ?: 0.0),
                accent = if ((s?.errorRate ?: 0.0) >= 0.001) Danger else Mint,
                modifier = Modifier.weight(1f),
            )
            InfoPill(
                label = "耗时",
                value = fmtDuration(s?.elapsedMs ?: 0L),
                accent = TextPrimary,
                modifier = Modifier.weight(1f),
            )
            InfoPill(
                label = "吞吐",
                value = String.format(Locale.US, "%.0f/s", s?.throughput ?: 0.0),
                accent = TextPrimary,
                modifier = Modifier.weight(1f),
            )
        }
        s?.lastFailure?.let {
            Text(
                text = "最近失败：$it",
                color = Danger,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun MetricRow(items: List<Pair<String, String>>) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { (label, value) ->
            MetricTile(
                label = label,
                value = value,
                accent = TextPrimary,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .background(PanelHigh, RoundedCornerShape(11.dp))
            .padding(horizontal = 10.dp, vertical = 9.dp),
    ) {
        Text(label, color = TextMuted, style = MaterialTheme.typography.labelSmall)
        Text(
            text = value,
            color = accent,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun InfoPill(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .background(PanelHigh, RoundedCornerShape(11.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Text(label, color = TextMuted, style = MaterialTheme.typography.labelSmall)
        Text(
            text = value,
            color = accent,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun VerdictCard(state: D2UiState) {
    val color = when (state.verdict) {
        LoopbackVerdict.PASS -> Mint
        LoopbackVerdict.FAIL -> Danger
        LoopbackVerdict.ABORTED -> Amber
        LoopbackVerdict.RUNNING -> Amber
        LoopbackVerdict.IDLE -> TextMuted
    }
    val detail = when (state.verdict) {
        LoopbackVerdict.RUNNING ->
            "已发出 ${fmtCount(state.stats?.attempts ?: 0)} 次，保持屏幕常亮，等待样本跑完。"

        LoopbackVerdict.PASS ->
            "在 ${fmtCount(state.target)} 次样本中错误率 " +
                "${fmtPercent(state.stats?.errorRate ?: 0.0)}，低于 0.1% 阈值。"

        LoopbackVerdict.FAIL ->
            "错误率 ${fmtPercent(state.stats?.errorRate ?: 0.0)}，未达到 0.1% 阈值。" +
                "先检查 TX/RX 短接、供电和线材。"

        LoopbackVerdict.ABORTED ->
            "只完成 ${fmtCount(state.stats?.attempts ?: 0)} / ${fmtCount(state.target)} 次；" +
                "本次结果不能作为通过依据。"

        LoopbackVerdict.IDLE ->
            "连接串口后开始测试。D2 通过之前，“能跑通”只是判断。"
    }

    Surface(
        color = color.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.35f)),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(9.dp).clip(CircleShape).background(color))
                Spacer(Modifier.width(9.dp))
                Text(
                    text = "判定 · ${state.verdictLabel}",
                    color = color,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            Text(
                text = detail,
                color = TextPrimary,
                style = MaterialTheme.typography.bodyMedium,
            )
            state.abortReason?.let {
                Text(
                    text = "中止原因：$it",
                    color = Amber,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
    }
}

@Composable
private fun SetupCard() {
    SectionCard(title = "怎么接线", subtitle = "只做环回，不接 PLC") {
        NumberedStep(1, "用 OTG 转接头把 USB 串口模块接到手机。")
        NumberedStep(2, "把模块 UART 侧的 TX 与 RX 短接。注意：不是 RS485 的 A/B。")
        NumberedStep(3, "如果模块需要外部供电，先接好 5V/24V，避免手机 OTG 供电不足。")
        NumberedStep(4, "允许 USB 权限，连接串口，然后开始 10,000 次测试。")
        Surface(
            color = Danger.copy(alpha = 0.08f),
            border = BorderStroke(1.dp, Danger.copy(alpha = 0.30f)),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = "只有 A/B 端子的成品 USB-RS485 模块通常碰不到 TX/RX，做不了 D2。" +
                    "D2 请用能引出 TX/RX 的 USB-TTL 模块；不要把 A/B 接到 PLC 做“环回”。",
                modifier = Modifier.padding(12.dp),
                color = TextPrimary,
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

@Composable
private fun NumberedStep(index: Int, text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Surface(
            color = Mint.copy(alpha = 0.12f),
            shape = CircleShape,
            modifier = Modifier.size(22.dp),
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "$index",
                    color = Mint,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Text(
            text = text,
            modifier = Modifier.weight(1f),
            color = TextPrimary,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun LogCard(
    state: D2UiState,
    expanded: Boolean,
    onToggle: () -> Unit,
    onCopy: () -> Unit,
) {
    SectionCard(title = "串口日志", subtitle = "${state.log.size} 行") {
        val lines = if (expanded) state.log else state.log.takeLast(8)
        Surface(
            color = Ink,
            shape = RoundedCornerShape(11.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = if (lines.isEmpty()) "等待串口事件…" else lines.joinToString("\n"),
                modifier = Modifier.padding(12.dp),
                color = TextMuted,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.5f.sp,
                lineHeight = 16.sp,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (state.log.size > 8) {
                TextButton(onClick = onToggle, modifier = Modifier.weight(1f)) {
                    Text(if (expanded) "收起日志" else "展开全部", color = Mint)
                }
            }
            OutlinedButton(
                onClick = onCopy,
                enabled = state.stats != null,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(11.dp),
            ) {
                Text("复制报告")
            }
        }
    }
}

@Composable
private fun LabEntryCard(onOpenLab: () -> Unit) {
    Surface(
        color = Amber.copy(alpha = 0.06f),
        border = BorderStroke(1.dp, Amber.copy(alpha = 0.30f)),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    color = Amber.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(50),
                ) {
                    Text(
                        text = "实验性",
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        color = Amber,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Spacer(Modifier.weight(1f))
                Text(
                    text = "BETA",
                    color = Amber,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                )
            }
            Text(
                text = "抓数据 · 原始串口监听",
                color = TextPrimary,
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = "没有 PLC 也能用：被动接收原始字节，边收边写盘，导出 zip 分析。只读，不向总线发送。",
                color = TextMuted,
                style = MaterialTheme.typography.bodyMedium,
            )
            OutlinedButton(
                onClick = onOpenLab,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, Amber.copy(alpha = 0.55f)),
            ) {
                Text("进入抓包台 →", color = Amber, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun Footer() {
    Text(
        text = "D2 是分水岭：通过之前，“能跑通”只是判断；通过之后才是事实。",
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        color = TextMuted,
        style = MaterialTheme.typography.labelSmall,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun SectionCard(
    title: String,
    subtitle: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Panel),
        border = BorderStroke(1.dp, Outline),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    color = TextPrimary,
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(Modifier.weight(1f))
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        color = TextMuted,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
            content()
        }
    }
}

private fun fmtCount(value: Int): String = String.format(Locale.US, "%,d", value)

private fun fmtPercent(value: Double): String =
    String.format(Locale.US, "%.3f%%", value * 100.0)

private fun fmtMs(value: Double?): String =
    value?.let { String.format(Locale.US, "%.2f ms", it) } ?: "—"

private fun fmtDuration(ms: Long): String {
    if (ms <= 0) return "—"
    if (ms < 1_000) return "$ms ms"
    val seconds = ms / 1_000.0
    return if (seconds < 60) String.format(Locale.US, "%.1f s", seconds)
    else String.format(Locale.US, "%.1f min", seconds / 60.0)
}
