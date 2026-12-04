package com.plclite.ui

import android.app.Application
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import com.plclite.capture.CaptureConfig
import com.plclite.capture.CaptureFileInfo
import com.plclite.capture.CaptureFileStore
import com.plclite.capture.CaptureFileWriter
import com.plclite.capture.CaptureInput
import com.plclite.capture.CaptureSession
import com.plclite.capture.CaptureStats
import com.plclite.capture.CapturedFrame
import com.plclite.capture.DemoCaptureInput
import com.plclite.capture.SerialCaptureEngine
import com.plclite.usb.UsbSerialException
import com.plclite.usb.UsbSerialPort
import com.plclite.usb.UsbSerialPortFactory
import com.plclite.usb.toSummary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

class CaptureViewModel(application: Application) : AndroidViewModel(application) {

    private val usbManager = application.getSystemService(Context.USB_SERVICE) as UsbManager
    private val _ui = MutableStateFlow(CaptureUiState())
    val ui = _ui.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var port: UsbSerialPort? = null
    private var activeDevice: UsbDevice? = null
    private var captureJob: Job? = null
    private var connectJob: Job? = null
    private var permissionRequestDeviceId: Int? = null

    @Volatile
    private var stopRequested = false

    @Volatile
    private var captureError: String? = null

    private var activeSession: CaptureSession? = null
    private var activeConfig: CaptureConfig = CaptureConfig()
    private var activeLabel: String = ""
    private var activeDriver: String = ""
    private var activeDemo: Boolean = false

    private val pendingFrames = ConcurrentLinkedQueue<CapturedFrame>()
    private val pendingCount = AtomicInteger()
    private val uiDroppedFrames = AtomicLong()
    private val latestStats = AtomicReference(CaptureStats())
    private val frameHistory = ArrayDeque<CapturedFrame>()

    init {
        refreshHistory()
        scope.launch {
            while (isActive) {
                delay(UI_TICK_MS)
                drainFrames()
                val state = _ui.value
                if (state.capturing || state.stats.totalBytes > 0) {
                    val next = latestStats.get().copy(uiDroppedFrames = uiDroppedFrames.get())
                    if (next != state.stats) {
                        _ui.update { it.copy(stats = next) }
                    }
                }
            }
        }
    }

    fun refreshDevices() {
        val connectedId = _ui.value.connectedDeviceId
        val list = usbManager.deviceList.values
            .map { it.toSummary(usbManager.hasPermission(it)) }
            .sortedWith(
                compareByDescending<com.plclite.usb.UsbDeviceSummary> { it.supported }
                    .thenBy { it.displayName },
            )
        val current = _ui.value.selectedDeviceId
        val nextSelected = current
            ?.takeIf { id -> list.any { it.deviceId == id } }
            ?: list.firstOrNull { it.supported }?.deviceId
            ?: list.firstOrNull()?.deviceId
        _ui.update { it.copy(devices = list, selectedDeviceId = nextSelected) }
        if (connectedId != null && list.none { it.deviceId == connectedId }) {
            stopAndRelease("USB 设备已断开，抓包已停止")
        }
    }

    fun selectDevice(deviceId: Int) {
        _ui.update { it.copy(selectedDeviceId = deviceId) }
    }

    fun setConfig(config: CaptureConfig) {
        val state = _ui.value
        if (state.capturing || state.connected) return
        _ui.update { it.copy(config = config) }
    }

    fun setAutoScroll(enabled: Boolean) {
        _ui.update { it.copy(autoScroll = enabled) }
    }

    fun connectSelected() {
        val state = _ui.value
        val summary = state.selectedDevice
        if (summary == null) {
            _ui.update { it.copy(message = "没有选中 USB 设备") }
            return
        }
        if (!summary.supported) {
            _ui.update { it.copy(message = summary.supportNote ?: "该设备暂不支持") }
            return
        }
        val device = usbManager.deviceList.values
            .firstOrNull { it.deviceId == summary.deviceId }
        if (device == null) {
            _ui.update { it.copy(message = "设备已不在，请刷新") }
            return
        }
        if (port != null && activeDevice?.deviceId == device.deviceId) {
            _ui.update { it.copy(message = "该设备已经连接") }
            return
        }
        if (!usbManager.hasPermission(device)) {
            requestPermission(device)
            return
        }
        openDevice(device)
    }

    private fun requestPermission(device: UsbDevice) {
        permissionRequestDeviceId = device.deviceId
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        val intent = Intent(D2ViewModel.ACTION_USB_PERMISSION)
            .setPackage(getApplication<Application>().packageName)
        val pending = PendingIntent.getBroadcast(
            getApplication(),
            device.deviceId,
            intent,
            flags,
        )
        _ui.update { it.copy(message = "请在系统弹窗中允许 USB 访问") }
        usbManager.requestPermission(device, pending)
    }

    fun onPermissionResult(deviceId: Int, granted: Boolean) {
        if (permissionRequestDeviceId != deviceId) return
        permissionRequestDeviceId = null
        if (!granted) {
            _ui.update { it.copy(message = "USB 权限被拒绝；请重新点击连接") }
            refreshDevices()
            return
        }
        val device = usbManager.deviceList.values.firstOrNull { it.deviceId == deviceId }
        if (device == null) {
            _ui.update { it.copy(message = "授权后设备已不在") }
            refreshDevices()
            return
        }
        refreshDevices()
        openDevice(device)
    }

    private fun openDevice(device: UsbDevice) {
        val state = _ui.value
        if (state.connecting || state.capturing) return
        val config = state.config
        _ui.update {
            it.copy(
                connecting = true,
                message = null,
                connectedDeviceId = null,
                connectedLabel = null,
                driverName = null,
            )
        }
        connectJob = scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    closePortBlocking()
                    val connection = usbManager.openDevice(device)
                        ?: throw UsbSerialException(
                            "无法打开 USB 设备；可能被其他 App 占用，或系统未授予权限",
                        )
                    try {
                        val newPort = UsbSerialPortFactory.create(device, config.toSerialConfig())
                        try {
                            newPort.open(connection)
                        } catch (t: Throwable) {
                            runCatching { newPort.close() }
                            throw t
                        }
                        newPort
                    } catch (t: Throwable) {
                        runCatching { connection.close() }
                        throw t
                    }
                }
            }
            result.onSuccess { newPort ->
                port = newPort
                activeDevice = device
                val summary = device.toSummary(true)
                _ui.update {
                    it.copy(
                        connecting = false,
                        connectedDeviceId = device.deviceId,
                        connectedLabel = summary.displayName,
                        driverName = newPort.driverName,
                        message = "已连接：${newPort.driverName} · 只读接收",
                    )
                }
                refreshDevices()
            }.onFailure { error ->
                _ui.update {
                    it.copy(
                        connecting = false,
                        connectedDeviceId = null,
                        connectedLabel = null,
                        driverName = null,
                        message = "连接失败：${captureFriendly(error)}",
                    )
                }
            }
        }
    }

    fun startCapture() {
        val state = _ui.value
        if (state.capturing || state.connecting) return
        val activePort = port
        if (activePort == null) {
            _ui.update { it.copy(message = "请先连接 USB 串口") }
            return
        }
        startCaptureInternal(
            input = CaptureInput { buffer, timeoutMs -> activePort.read(buffer, timeoutMs) },
            label = state.connectedLabel ?: "USB 串口",
            driver = state.driverName ?: "unknown",
            isDemo = false,
        )
    }

    fun startDemoCapture() {
        val state = _ui.value
        if (state.capturing || state.connecting) return
        startCaptureInternal(
            input = DemoCaptureInput(),
            label = "演示数据（非串口）",
            driver = "DEMO",
            isDemo = true,
        )
    }

    private fun startCaptureInternal(
        input: CaptureInput,
        label: String,
        driver: String,
        isDemo: Boolean,
    ) {
        if (CaptureFileStore.availableBytes(getApplication()) < MIN_FREE_BYTES) {
            _ui.update { it.copy(message = "存储空间不足 20 MB，无法开始抓包") }
            return
        }
        val config = _ui.value.config
        val startedAt = System.currentTimeMillis()
        val session = runCatching {
            CaptureFileStore.newSession(
                getApplication(),
                startedAt,
                label,
                driver,
                config,
            )
        }.getOrElse { error ->
            _ui.update { it.copy(message = "无法创建抓包文件：${captureFriendly(error)}") }
            return
        }

        val header = mutableListOf(
            "掌上PLC Lite · 实验性原始串口抓包",
            "设备: $label ($driver)",
            "参数: ${config.label} · 空闲分帧 ${config.frameGapMs} ms · 最大帧 ${config.maxFrameBytes} B",
            "开始: ${CaptureFileStore.displayTime(startedAt)}",
            "说明: .bin 是原始接收字节流；本 txt 按空闲/大小切帧；本工具只接收，不发送。",
        )
        if (isDemo) {
            header.add(1, "警告: 这是 App 合成的演示数据，不是真实串口数据，禁止作为实测证据。")
        }
        val writer = runCatching {
            CaptureFileWriter(
                binFile = session.binFile,
                textFile = session.textFile,
                headerLines = header,
            )
        }.getOrElse { error ->
            _ui.update { it.copy(message = "无法打开抓包文件：${captureFriendly(error)}") }
            return
        }

        activeSession = session
        activeConfig = config
        activeLabel = label
        activeDriver = driver
        activeDemo = isDemo
        captureError = null
        stopRequested = false
        pendingFrames.clear()
        pendingCount.set(0)
        uiDroppedFrames.set(0)
        frameHistory.clear()
        latestStats.set(CaptureStats(startedAtMillis = startedAt))

        _ui.update {
            it.copy(
                capturing = true,
                stopping = false,
                frames = emptyList(),
                stats = CaptureStats(startedAtMillis = startedAt),
                sessionLabel = label,
                sessionDriver = driver,
                lastSession = null,
                message = if (isDemo) {
                    "演示抓取中（假数据）…"
                } else {
                    "正在抓取… 只接收，不发送"
                },
            )
        }

        val engine = SerialCaptureEngine(
            input = input,
            writer = writer,
            config = config,
            startedAtMillis = startedAt,
            onFrame = { enqueueFrame(it) },
            onStats = { latestStats.set(it) },
            onError = { captureError = it },
            shouldStop = { stopRequested },
        )
        captureJob = scope.launch {
            val failure = withContext(Dispatchers.IO) {
                runCatching { engine.run() }.exceptionOrNull()
            }
            if (failure != null) captureError = captureFriendly(failure)
            finishCapture()
        }
        if (isDemo) {
            scope.launch {
                delay(15_000)
                if (_ui.value.capturing && activeSession?.baseName == session.baseName) {
                    stopCapture()
                }
            }
        }
    }

    fun stopCapture() {
        if (!_ui.value.capturing) return
        stopRequested = true
        _ui.update { it.copy(stopping = true, message = "正在停止并保存…") }
    }

    fun disconnect() {
        stopRequested = true
        connectJob?.cancel()
        if (_ui.value.capturing) {
            _ui.update { it.copy(stopping = true, message = "正在停止并保存…") }
        }
        val job = captureJob
        scope.launch {
            job?.join()
            withContext(Dispatchers.IO) { closePortBlocking() }
            _ui.update {
                it.copy(
                    connectedDeviceId = null,
                    connectedLabel = null,
                    driverName = null,
                    connecting = false,
                    capturing = false,
                    stopping = false,
                    message = "已断开",
                )
            }
        }
    }

    fun onDeviceDetached(deviceId: Int) {
        if (activeDevice?.deviceId == deviceId || _ui.value.connectedDeviceId == deviceId) {
            stopAndRelease("USB 设备已断开，抓包已停止")
        }
        refreshDevices()
    }

    fun refreshHistory() {
        _ui.update { it.copy(history = CaptureFileStore.list(getApplication())) }
    }

    fun deleteSession(info: CaptureFileInfo) {
        if (_ui.value.capturing) return
        CaptureFileStore.delete(info)
        if (_ui.value.lastSession?.baseName == info.baseName) {
            _ui.update { it.copy(lastSession = null) }
        }
        refreshHistory()
    }

    fun clearMessage() {
        _ui.update { it.copy(message = null) }
    }

    private fun finishCapture() {
        drainFrames()
        val endedAt = System.currentTimeMillis()
        val session = activeSession
        val wasDemo = activeDemo
        val error = captureError ?: latestStats.get().error
        val finalStats = latestStats.get().copy(
            uiDroppedFrames = uiDroppedFrames.get(),
            error = error,
        )
        if (session != null) {
            CaptureFileStore.writeMetadata(
                session = session,
                stats = finalStats,
                deviceLabel = activeLabel,
                driverName = activeDriver,
                config = activeConfig,
                endedAtMillis = endedAt,
            )
        }
        val info = session?.let { s ->
            CaptureFileStore.list(getApplication()).firstOrNull { it.baseName == s.baseName }
        }
        activeSession = null
        activeDemo = false
        _ui.update {
            it.copy(
                capturing = false,
                stopping = false,
                stats = finalStats,
                lastSession = info,
                history = CaptureFileStore.list(getApplication()),
                message = when {
                    wasDemo -> "演示结束：${finalStats.totalBytes} B / ${finalStats.frames} 帧（假数据）"
                    error != null -> "抓包结束：$error"
                    finalStats.totalBytes == 0L -> "抓包结束：没有收到数据（检查 A/B、波特率和校验）"
                    else -> "抓包完成：${finalStats.totalBytes} B / ${finalStats.frames} 帧"
                },
            )
        }
    }

    private fun stopAndRelease(message: String) {
        stopRequested = true
        val job = captureJob
        val wasCapturing = _ui.value.capturing
        _ui.update {
            it.copy(
                // Keep the capture screen in its live state until the engine has
                // actually stopped, otherwise a new session could race the old one.
                capturing = wasCapturing,
                stopping = wasCapturing,
                connectedDeviceId = null,
                connectedLabel = null,
                driverName = null,
                connecting = false,
                message = message,
            )
        }
        scope.launch {
            job?.join()
            withContext(Dispatchers.IO) { closePortBlocking() }
            _ui.update {
                it.copy(
                    capturing = false,
                    stopping = false,
                    history = CaptureFileStore.list(getApplication()),
                )
            }
        }
    }

    private fun enqueueFrame(frame: CapturedFrame) {
        val count = pendingCount.incrementAndGet()
        if (count > MAX_PENDING_FRAMES) {
            pendingCount.decrementAndGet()
            uiDroppedFrames.incrementAndGet()
            return
        }
        pendingFrames.add(frame)
    }

    private fun drainFrames() {
        var changed = false
        while (true) {
            val frame = pendingFrames.poll() ?: break
            pendingCount.decrementAndGet()
            frameHistory.addLast(frame)
            while (frameHistory.size > MAX_UI_FRAMES) frameHistory.removeFirst()
            changed = true
        }
        if (changed) {
            _ui.update { it.copy(frames = frameHistory.toList()) }
        }
    }

    private fun closePortBlocking() {
        val current = port
        port = null
        activeDevice = null
        runCatching { current?.close() }
    }

    override fun onCleared() {
        stopRequested = true
        scope.cancel()
        runCatching { port?.close() }
        port = null
        activeDevice = null
        super.onCleared()
    }

    private companion object {
        const val UI_TICK_MS = 100L
        const val MAX_PENDING_FRAMES = 2_000
        const val MAX_UI_FRAMES = 200
        const val MIN_FREE_BYTES = 20L * 1024 * 1024
    }
}

private fun captureFriendly(error: Throwable): String {
    val message = error.message?.take(220)?.takeIf { it.isNotBlank() }
    return message ?: error.javaClass.simpleName
}
