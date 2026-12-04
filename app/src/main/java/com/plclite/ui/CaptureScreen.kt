package com.plclite.ui

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.plclite.BuildConfig
import com.plclite.capture.CaptureConfig
import com.plclite.capture.CaptureFileInfo
import com.plclite.capture.CaptureFileStore
import com.plclite.capture.CaptureStats
import com.plclite.capture.CapturedFrame
import com.plclite.ui.theme.Amber
import com.plclite.ui.theme.Danger
import com.plclite.ui.theme.Ink
import com.plclite.ui.theme.Mint
import com.plclite.ui.theme.Outline
import com.plclite.ui.theme.Panel
import com.plclite.ui.theme.PanelHigh
import com.plclite.ui.theme.TextMuted
import com.plclite.ui.theme.TextPrimary
import com.plclite.usb.SerialParity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun CaptureScreen(viewModel: CaptureViewModel, onBack: () -> Unit) {
    val state by viewModel.ui.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var confirmExit by remember { mutableStateOf(false) }
    var detailFrame by remember { mutableStateOf<CapturedFrame?>(null) }
    KeepScreenOn(enabled = state.capturing)

    LaunchedEffect(Unit) {
        viewModel.refreshDevices()
        viewModel.refreshHistory()
    }

    BackHandler {
        if (state.capturing) confirmExit = true else onBack()
    }

    if (confirmExit) {
        AlertDialog(
            onDismissRequest = { confirmExit = false },
            title = { Text("抓包还在进行") },
            text = { Text("返回会先停止抓包并保存文件。确定返回吗？") },
            confirmButton = {
                TextButton(onClick = {
                    confirmExit = false
                    viewModel.stopCapture()
                    onBack()
                }) {
                    Text("停止并返回", color = Danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmExit = false }) {
                    Text("继续抓包")
                }
            },
        )
    }

    detailFrame?.let { frame ->
        FrameDetailDialog(frame = frame, onDismiss = { detailFrame = null })
    }

    fun share(info: CaptureFileInfo) {
        scope.launch {
            val intent = withContext(Dispatchers.IO) {
                CaptureFileStore.shareIntent(context, info)
            }
            if (intent == null) {
                Toast.makeText(context, "打包失败", Toast.LENGTH_SHORT).show()
            } else {
                context.startActivity(Intent.createChooser(intent, "分享抓包"))
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Ink)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        CaptureHeader(
            capturing = state.capturing,
            onBack = { if (state.capturing) confirmExit = true else onBack() },
        )

        if (state.capturing) {
            CapturingBody(
                state = state,
                onStop = viewModel::stopCapture,
                onFrameClick = { detailFrame = it },
                onToggleAutoScroll = { viewModel.setAutoScroll(!state.autoScroll) },
            )
        } else {
            CaptureSetupBody(
                state = state,
                viewModel = viewModel,
                onShare = { info -> share(info) },
            )
        }
    }
}

@Composable
private fun CaptureHeader(capturing: Boolean, onBack: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 8.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(onClick = onBack) {
            Text("‹ 返回", color = Mint, style = MaterialTheme.typography.bodyMedium)
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = "抓包台",
                style = MaterialTheme.typography.headlineSmall,
                color = TextPrimary,
            )
            Text(
                text = "原始串口监听 · 只读，不发送",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
            )
        }
        Surface(
            color = if (capturing) Danger.copy(alpha = 0.14f) else Amber.copy(alpha = 0.12f),
            shape = RoundedCornerShape(50),
        ) {
            Text(
                text = if (capturing) "● REC" else "实验性",
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                color = if (capturing) Danger else Amber,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun CaptureSetupBody(
    state: CaptureUiState,
    viewModel: CaptureViewModel,
    onShare: (CaptureFileInfo) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (state.message != null) {
            item { CaptureMessage(state.message!!, viewModel::clearMessage) }
        }
        item { CaptureDeviceCard(state, viewModel) }
        item { CaptureConfigCard(state, viewModel) }
        item {
            Button(
                onClick = viewModel::startCapture,
                enabled = state.canStart,
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Amber,
                    contentColor = Ink,
                    disabledContainerColor = PanelHigh,
                    disabledContentColor = TextMuted,
                ),
            ) {
                Text(
                    text = when {
                        state.connecting -> "正在连接串口…"
                        !state.connected -> "连接串口后开始抓取"
                        else -> "开始抓取（只收不发）"
                    },
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
        if (BuildConfig.DEBUG) {
            item {
                TextButton(
                    onClick = viewModel::startDemoCapture,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "演示：生成假数据（不连接串口）",
                        color = Amber,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }
        state.lastSession?.let { session ->
            item { LastCaptureCard(session, state.stats, onShare) }
        }
        item { CaptureHistoryCard(state.history, onShare = onShare, onRefresh = viewModel::refreshHistory) }
        item { ListenSafetyCard() }
    }
}

@Composable
private fun CaptureMessage(message: String, onDismiss: () -> Unit) {
    Surface(
        color = Amber.copy(alpha = 0.10f),
        border = BorderStroke(1.dp, Amber.copy(alpha = 0.35f)),
        shape = RoundedCornerShape(13.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, top = 6.dp, end = 4.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("!", color = Amber, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(8.dp))
            Text(
                text = message,
                modifier = Modifier.weight(1f),
                color = TextPrimary,
                style = MaterialTheme.typography.bodyMedium,
            )
            TextButton(onClick = onDismiss) {
                Text("×", color = TextMuted, fontSize = 18.sp)
            }
        }
    }
}

@Composable
private fun CaptureDeviceCard(state: CaptureUiState, viewModel: CaptureViewModel) {
    var menuExpanded by remember { mutableStateOf(false) }

    CaptureCard(title = "USB 串口设备", subtitle = "${state.devices.size} 个") {
        if (state.devices.isEmpty()) {
            Text(
                text = "未发现 USB 设备。接好 OTG 和串口模块后点刷新。",
                color = TextMuted,
                style = MaterialTheme.typography.bodyMedium,
            )
            OutlinedButton(
                onClick = viewModel::refreshDevices,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(11.dp),
            ) {
                Text("刷新设备")
            }
            return@CaptureCard
        }

        Box(Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = { menuExpanded = true },
                enabled = !state.connected && !state.connecting,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = state.selectedDevice?.displayName ?: "选择 USB 设备",
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = state.selectedDevice?.subtitle ?: "",
                        color = TextMuted,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text("▾", color = Mint)
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                modifier = Modifier.background(PanelHigh),
            ) {
                state.devices.forEach { device ->
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text(
                                    device.displayName,
                                    color = if (device.supported) TextPrimary else TextMuted,
                                )
                                Text(
                                    device.subtitle,
                                    color = TextMuted,
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            }
                        },
                        onClick = {
                            viewModel.selectDevice(device.deviceId)
                            menuExpanded = false
                        },
                    )
                }
            }
        }

        val selected = state.selectedDevice
        if (selected != null) {
            val dot = if (state.connected) Mint else if (selected.supported) Amber else Danger
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(dot))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = when {
                        state.connecting -> "正在打开串口…"
                        state.connected -> "已连接 · ${state.driverName ?: selected.driverName}"
                        selected.supported -> "可连接"
                        else -> "不支持"
                    },
                    color = TextPrimary,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (!selected.supported) {
                Text(
                    text = selected.supportNote ?: "该设备暂不支持",
                    color = Danger,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = viewModel::refreshDevices,
                enabled = !state.connecting,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(11.dp),
            ) {
                Text("刷新")
            }
            if (state.connected) {
                OutlinedButton(
                    onClick = viewModel::disconnect,
                    enabled = !state.connecting,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(11.dp),
                ) {
                    Text("断开")
                }
            } else {
                Button(
                    onClick = viewModel::connectSelected,
                    enabled = selected?.supported == true && !state.connecting,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(11.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Mint,
                        contentColor = Ink,
                        disabledContainerColor = PanelHigh,
                        disabledContentColor = TextMuted,
                    ),
                ) {
                    Text(if (selected?.hasPermission == false) "授权并连接" else "连接")
                }
            }
        }
    }
}

@Composable
private fun CaptureConfigCard(state: CaptureUiState, viewModel: CaptureViewModel) {
    val locked = state.connected || state.connecting
    CaptureCard(title = "接收参数", subtitle = "8 数据位") {
        Text("波特率", color = TextMuted, style = MaterialTheme.typography.labelSmall)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(CaptureConfig.BAUD_CHOICES) { baud ->
                ConfigChip(
                    label = fmtBaud(baud),
                    selected = state.config.baudRate == baud,
                    enabled = !locked,
                    onClick = { viewModel.setConfig(state.config.copy(baudRate = baud)) },
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                Text("校验", color = TextMuted, style = MaterialTheme.typography.labelSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        SerialParity.NONE to "N",
                        SerialParity.EVEN to "E",
                        SerialParity.ODD to "O",
                    ).forEach { (parity, label) ->
                        ConfigChip(
                            label = label,
                            selected = state.config.parity == parity,
                            enabled = !locked,
                            onClick = { viewModel.setConfig(state.config.copy(parity = parity)) },
                        )
                    }
                }
            }
            Column(Modifier.weight(1f)) {
                Text("停止位", color = TextMuted, style = MaterialTheme.typography.labelSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(1, 2).forEach { stop ->
                        ConfigChip(
                            label = "$stop",
                            selected = state.config.stopBits == stop,
                            enabled = !locked,
                            onClick = { viewModel.setConfig(state.config.copy(stopBits = stop)) },
                        )
                    }
                }
            }
        }
        Text("空闲分帧", color = TextMuted, style = MaterialTheme.typography.labelSmall)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(CaptureConfig.GAP_CHOICES) { gap ->
                ConfigChip(
                    label = "${gap}ms",
                    selected = state.config.frameGapMs == gap,
                    enabled = !locked,
                    onClick = { viewModel.setConfig(state.config.copy(frameGapMs = gap)) },
                )
            }
        }
        Text(
            text = if (locked) {
                "已连接：修改参数前先断开串口。抓包启动后参数锁定。"
            } else {
                "空闲分帧只用于显示/文本日志，不是 Modbus 帧判定；受 USB 50ms 读超时影响，是近似边界。"
            },
            color = TextMuted,
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

@Composable
private fun ConfigChip(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        enabled = enabled,
        label = {
            Text(
                text = label,
                fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.labelMedium,
            )
        },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = Mint.copy(alpha = 0.16f),
            selectedLabelColor = Mint,
            labelColor = TextMuted,
            containerColor = PanelHigh,
        ),
    )
}

@Composable
private fun CapturingBody(
    state: CaptureUiState,
    onStop: () -> Unit,
    onFrameClick: (CapturedFrame) -> Unit,
    onToggleAutoScroll: () -> Unit,
) {
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        Surface(
            color = Panel,
            shape = RoundedCornerShape(13.dp),
            border = BorderStroke(1.dp, Outline),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(Danger))
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "${state.sessionLabel ?: state.connectedLabel ?: "USB 串口"} · ${state.config.label}",
                        color = TextPrimary,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "只读 · 分帧 ${state.config.frameGapMs}ms · 原始流全部写盘",
                        color = TextMuted,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
                Text(
                    text = fmtDuration(state.stats.elapsedMs),
                    color = Amber,
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        CaptureStatsBar(state.stats)
        Spacer(Modifier.height(8.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "实时帧 · ${state.frames.size}（仅显示最近 200）",
                color = TextMuted,
                style = MaterialTheme.typography.labelSmall,
            )
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onToggleAutoScroll) {
                Text(
                    text = if (state.autoScroll) "自动滚动：开" else "自动滚动：关",
                    color = if (state.autoScroll) Mint else TextMuted,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }

        FrameList(
            frames = state.frames,
            autoScroll = state.autoScroll,
            onFrameClick = onFrameClick,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = onStop,
            enabled = !state.stopping,
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Danger,
                contentColor = Ink,
                disabledContainerColor = PanelHigh,
                disabledContentColor = TextMuted,
            ),
        ) {
            Text(
                text = if (state.stopping) "正在停止并保存…" else "停止并保存",
                fontWeight = FontWeight.Bold,
            )
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun CaptureStatsBar(stats: CaptureStats) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MiniStat("接收字节", fmtBytes(stats.totalBytes), Mint, Modifier.weight(1f))
            MiniStat("速率", "${fmtRate(stats.bytesPerSecond)}/s", TextPrimary, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MiniStat("帧数", stats.frames.toString(), TextPrimary, Modifier.weight(1f))
            MiniStat("文件大小", fmtBytes(stats.fileBytes), Amber, Modifier.weight(1f))
        }
        if (stats.uiDroppedFrames > 0) {
            Text(
                text = "界面丢弃 ${stats.uiDroppedFrames} 帧（原始 .bin 不受影响）",
                color = Amber,
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

@Composable
private fun MiniStat(label: String, value: String, accent: Color, modifier: Modifier) {
    Column(
        modifier = modifier
            .background(Panel, RoundedCornerShape(9.dp))
            .padding(horizontal = 7.dp, vertical = 6.dp),
    ) {
        Text(label, color = TextMuted, style = MaterialTheme.typography.labelSmall)
        Text(
            text = value,
            color = accent,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun FrameList(
    frames: List<CapturedFrame>,
    autoScroll: Boolean,
    onFrameClick: (CapturedFrame) -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val newestFirst = remember(frames) { frames.asReversed() }
    LaunchedEffect(frames.size, autoScroll) {
        if (autoScroll && frames.isNotEmpty()) {
            // reverseLayout puts item 0 at the bottom, which is the natural console
            // position for the newest burst.
            listState.scrollToItem(0)
        }
    }

    Surface(
        color = Panel,
        shape = RoundedCornerShape(13.dp),
        border = BorderStroke(1.dp, Outline),
        modifier = modifier.fillMaxWidth(),
    ) {
        if (frames.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "等待数据…\n检查 A/B、波特率、校验和模块供电。",
                    color = TextMuted,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        } else {
            LazyColumn(
                state = listState,
                reverseLayout = true,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(vertical = 4.dp),
            ) {
                items(newestFirst, key = { it.sequence }) { frame ->
                    FrameRow(frame = frame, onClick = { onFrameClick(frame) })
                }
            }
        }
    }
}

@Composable
private fun FrameRow(frame: CapturedFrame, onClick: () -> Unit) {
    val hex = remember(frame.sequence) { frame.previewHex(48) }
    val ascii = remember(frame.sequence) { frame.previewAscii(40) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 5.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "#${frame.sequence}",
                color = Mint,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
            )
            Spacer(Modifier.width(7.dp))
            Text(
                text = FRAME_TIME.format(Instant.ofEpochMilli(frame.startedAtMillis)),
                color = TextMuted,
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = "+${frame.gapMs}ms · ${frame.size}B",
                color = TextMuted,
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
            )
        }
        Text(
            text = hex,
            color = TextPrimary,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
            lineHeight = 14.sp,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = ascii,
            color = TextMuted,
            fontFamily = FontFamily.Monospace,
            fontSize = 9.sp,
            lineHeight = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
    HorizontalDivider(color = Outline.copy(alpha = 0.6f), thickness = 0.5.dp)
}

@Composable
private fun FrameDetailDialog(frame: CapturedFrame, onDismiss: () -> Unit) {
    val context = LocalContext.current
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "#${frame.sequence} · ${frame.size} B · +${frame.gapMs}ms",
                fontFamily = FontFamily.Monospace,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = FRAME_TIME.format(Instant.ofEpochMilli(frame.startedAtMillis)),
                    color = TextMuted,
                    style = MaterialTheme.typography.labelSmall,
                )
                Text("HEX", color = Mint, style = MaterialTheme.typography.labelSmall)
                SelectionContainer {
                    Text(
                        text = frame.hex(),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        lineHeight = 17.sp,
                    )
                }
                Text("ASCII", color = TextMuted, style = MaterialTheme.typography.labelSmall)
                SelectionContainer {
                    Text(
                        text = frame.ascii(),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                clipboard.setText(AnnotatedString(frame.hex()))
                Toast.makeText(context, "HEX 已复制", Toast.LENGTH_SHORT).show()
            }) {
                Text("复制 HEX", color = Mint)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("关闭")
            }
        },
    )
}

@Composable
private fun LastCaptureCard(
    session: CaptureFileInfo,
    stats: CaptureStats,
    onShare: (CaptureFileInfo) -> Unit,
) {
    CaptureCard(title = "本次抓包", subtitle = fmtBytes(stats.totalBytes)) {
        Text(
            text = session.baseName,
            color = TextPrimary,
            fontFamily = FontFamily.Monospace,
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            text = "${stats.frames} 帧 · ${fmtDuration(stats.elapsedMs)} · 文件 ${fmtBytes(stats.fileBytes)}",
            color = TextMuted,
            style = MaterialTheme.typography.labelSmall,
        )
        stats.error?.let {
            Text(text = "错误：$it", color = Danger, style = MaterialTheme.typography.labelSmall)
        }
        OutlinedButton(
            onClick = { onShare(session) },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(11.dp),
        ) {
            Text("打包分享 .bin / .txt / .json", color = Mint)
        }
    }
}

@Composable
private fun CaptureHistoryCard(
    history: List<CaptureFileInfo>,
    onShare: (CaptureFileInfo) -> Unit,
    onRefresh: () -> Unit,
) {
    CaptureCard(title = "历史抓包", subtitle = "${history.size} 个") {
        if (history.isEmpty()) {
            Text(
                text = "还没有抓包文件。",
                color = TextMuted,
                style = MaterialTheme.typography.bodyMedium,
            )
        } else {
            history.take(6).forEach { info ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = info.displayName,
                            color = TextPrimary,
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${fmtBytes(info.sizeBytes)} · ${CaptureFileStore.displayTime(info.modifiedAtMillis)}",
                            color = TextMuted,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                    TextButton(onClick = { onShare(info) }) {
                        Text("分享", color = Mint)
                    }
                }
            }
        }
        TextButton(onClick = onRefresh, modifier = Modifier.fillMaxWidth()) {
            Text("刷新文件列表", color = TextMuted)
        }
    }
}

@Composable
private fun ListenSafetyCard() {
    Surface(
        color = Danger.copy(alpha = 0.06f),
        border = BorderStroke(1.dp, Danger.copy(alpha = 0.28f)),
        shape = RoundedCornerShape(13.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("只读 ≠ 硬件一定不驱动总线", color = Danger, style = MaterialTheme.typography.labelMedium)
            Text(
                text = "App 不会写串口，并把 DTR/RTS 置低；但某些 RTS 控制方向的转换器仍可能在硬件层驱动 DE。" +
                    "真正“只听”应使用 DE 被永久拉低的监听头，或只接 RX/GND。现场先确认，别把监听器接成第二个主站。",
                color = TextMuted,
                style = MaterialTheme.typography.labelSmall,
            )
            Text(
                text = "抓包文件保存在应用私有目录，分享时打包为 zip；不上传网络。",
                color = TextMuted,
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

@Composable
private fun CaptureCard(
    title: String,
    subtitle: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Panel),
        border = BorderStroke(1.dp, Outline),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = TextPrimary, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.weight(1f))
                if (subtitle != null) {
                    Text(subtitle, color = TextMuted, style = MaterialTheme.typography.labelSmall)
                }
            }
            content()
        }
    }
}

private val FRAME_TIME: DateTimeFormatter =
    DateTimeFormatter.ofPattern("HH:mm:ss.SSS").withZone(ZoneId.systemDefault())

private fun fmtBaud(baud: Int): String = when (baud) {
    9_600, 19_200, 38_400, 57_600 -> (baud / 1_000).toString() + "k"
    115_200, 230_400, 460_800, 921_600 -> (baud / 1_000).toString() + "k"
    else -> baud.toString()
}

private fun fmtBytes(bytes: Long): String = when {
    bytes < 1_024 -> "$bytes B"
    bytes < 1_024 * 1_024 -> String.format(Locale.US, "%.1f KB", bytes / 1_024.0)
    bytes < 1_024L * 1_024L * 1_024L -> String.format(Locale.US, "%.1f MB", bytes / (1_024.0 * 1_024.0))
    else -> String.format(Locale.US, "%.2f GB", bytes / (1_024.0 * 1_024.0 * 1_024.0))
}

private fun fmtRate(bytesPerSecond: Double): String = when {
    bytesPerSecond < 1_024 -> String.format(Locale.US, "%.0f B", bytesPerSecond)
    bytesPerSecond < 1_024 * 1_024 -> String.format(Locale.US, "%.1f KB", bytesPerSecond / 1_024.0)
    else -> String.format(Locale.US, "%.1f MB", bytesPerSecond / (1_024.0 * 1_024.0))
}

private fun fmtDuration(ms: Long): String {
    if (ms <= 0) return "0s"
    val seconds = ms / 1_000
    if (seconds < 60) return "${seconds}s"
    val minutes = seconds / 60
    val remain = seconds % 60
    if (minutes < 60) return "${minutes}m ${remain}s"
    return "${minutes / 60}h ${minutes % 60}m"
}
