package com.plclite.ui

import android.app.Application
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import com.plclite.bench.LoopbackRunner
import com.plclite.bench.LoopbackTransport
import com.plclite.bench.LoopbackVerdict
import com.plclite.usb.SerialConfig
import com.plclite.usb.UsbSerialException
import com.plclite.usb.UsbSerialPort
import com.plclite.usb.UsbSerialPortFactory
import com.plclite.usb.toSummary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalTime
import java.time.format.DateTimeFormatter

class D2ViewModel(application: Application) : AndroidViewModel(application) {

    private val usbManager =
        application.getSystemService(Context.USB_SERVICE) as UsbManager

    private val _ui = MutableStateFlow(D2UiState())
    val ui = _ui.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var port: UsbSerialPort? = null
    private var activeDevice: UsbDevice? = null
    private var testJob: Job? = null
    private var connectJob: Job? = null
    private var permissionRequestDeviceId: Int? = null

    @Volatile
    private var stopRequested = false

    fun refreshDevices() {
        val connectedId = _ui.value.connectedDeviceId
        val list = usbManager.deviceList.values
            .map { it.toSummary(usbManager.hasPermission(it)) }
            .sortedWith(
                compareByDescending<com.plclite.usb.UsbDeviceSummary> { it.supported }
                    .thenBy { it.displayName },
            )

        if (connectedId != null && list.none { it.deviceId == connectedId }) {
            markDisconnected("设备已断开")
        }

        val current = _ui.value.selectedDeviceId
        val nextSelected = current
            ?.takeIf { id -> list.any { it.deviceId == id } }
            ?: list.firstOrNull { it.supported }?.deviceId
            ?: list.firstOrNull()?.deviceId

        _ui.update { it.copy(devices = list, selectedDeviceId = nextSelected) }
    }

    fun selectDevice(deviceId: Int) {
        _ui.update { it.copy(selectedDeviceId = deviceId) }
    }

    fun setTarget(count: Int) {
        val state = _ui.value
        if (state.running) return
        if (count !in D2UiState.TARGET_CHOICES) return
        if (count == state.target) return
        // The old result belongs to the old sample count. Do not let the verdict card
        // relabel 10,000 samples as 50,000 after a chip tap.
        _ui.update {
            it.copy(
                target = count,
                stats = null,
                verdict = LoopbackVerdict.IDLE,
                abortReason = null,
                startedAtMillis = null,
                finishedAtMillis = null,
                message = null,
                log = emptyList(),
            )
        }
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
        val intent = Intent(ACTION_USB_PERMISSION).setPackage(getApplication<Application>().packageName)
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
            _ui.update {
                it.copy(message = "USB 权限被拒绝；请重新点击“授权并连接”")
            }
            appendLog("USB 权限被拒绝")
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
        if (state.connecting || state.running) return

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
                        val newPort = UsbSerialPortFactory.create(device, SerialConfig())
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
                        stats = null,
                        verdict = LoopbackVerdict.IDLE,
                        abortReason = null,
                        startedAtMillis = null,
                        finishedAtMillis = null,
                        message = "已连接：${newPort.driverName}",
                    )
                }
                appendLog("连接成功：${summary.displayName} / ${newPort.driverName}")
                refreshDevices()
            }.onFailure { error ->
                _ui.update {
                    it.copy(
                        connecting = false,
                        connectedDeviceId = null,
                        connectedLabel = null,
                        driverName = null,
                        message = "连接失败：${friendly(error)}",
                    )
                }
                appendLog("连接失败：${friendly(error)}")
            }
        }
    }

    fun startTest(iterations: Int) {
        val state = _ui.value
        if (state.running || state.connecting) return
        val activePort = port
        if (activePort == null) {
            _ui.update { it.copy(message = "请先连接 USB 串口") }
            return
        }
        if (iterations !in 100..100_000) {
            _ui.update { it.copy(message = "测试次数需在 100–100,000 之间") }
            return
        }

        stopRequested = false
        _ui.update {
            it.copy(
                running = true,
                stopping = false,
                target = iterations,
                stats = null,
                verdict = LoopbackVerdict.RUNNING,
                abortReason = null,
                message = null,
                startedAtMillis = System.currentTimeMillis(),
                finishedAtMillis = null,
                log = emptyList(),
            )
        }

        val transport = PortTransport(activePort)
        testJob = scope.launch {
            val outcome = withContext(Dispatchers.IO) {
                LoopbackRunner(transport, iterations).run(
                    shouldStop = { stopRequested },
                    onProgress = { snapshot ->
                        _ui.update { current ->
                            current.copy(
                                stats = snapshot,
                                verdict = if (current.running) {
                                    LoopbackVerdict.RUNNING
                                } else {
                                    current.verdict
                                },
                            )
                        }
                    },
                    onLog = { line -> appendLog(line) },
                )
            }

            _ui.update {
                it.copy(
                    running = false,
                    stopping = false,
                    stats = outcome.snapshot,
                    verdict = outcome.verdict,
                    abortReason = outcome.abortReason,
                    finishedAtMillis = System.currentTimeMillis(),
                    message = when (outcome.verdict) {
                        LoopbackVerdict.PASS -> "D2 通过：错误率符合阈值"
                        LoopbackVerdict.FAIL -> "D2 未通过：错误率超标"
                        LoopbackVerdict.ABORTED -> "测试中止：${outcome.abortReason ?: "未完成"}"
                        else -> null
                    },
                )
            }
            appendLog("判定：${_ui.value.verdictLabel}")
        }
    }

    fun stopTest() {
        if (!_ui.value.running) return
        stopRequested = true
        _ui.update { it.copy(stopping = true, message = "正在停止…") }
    }

    fun disconnect() {
        stopRequested = true
        connectJob?.cancel()
        val job = testJob
        scope.launch {
            job?.join()
            withContext(Dispatchers.IO) { closePortBlocking() }
            _ui.update {
                it.copy(
                    connectedDeviceId = null,
                    connectedLabel = null,
                    driverName = null,
                    connecting = false,
                    running = false,
                    stopping = false,
                    stats = null,
                    verdict = LoopbackVerdict.IDLE,
                    abortReason = null,
                    startedAtMillis = null,
                    finishedAtMillis = null,
                    message = "已断开",
                )
            }
            appendLog("已断开串口")
        }
    }

    fun onDeviceDetached(deviceId: Int) {
        if (activeDevice?.deviceId == deviceId || _ui.value.connectedDeviceId == deviceId) {
            markDisconnected("USB 设备已拔出")
        }
        refreshDevices()
    }

    private fun markDisconnected(message: String) {
        stopRequested = true
        testJob?.cancel()
        activeDevice = null
        val toClose = port
        port = null
        scope.launch {
            withContext(Dispatchers.IO) { runCatching { toClose?.close() } }
        }
        _ui.update {
            it.copy(
                connectedDeviceId = null,
                connectedLabel = null,
                driverName = null,
                connecting = false,
                running = false,
                stopping = false,
                verdict = LoopbackVerdict.ABORTED,
                abortReason = message,
                finishedAtMillis = System.currentTimeMillis(),
                message = message,
            )
        }
        appendLog(message)
    }

    fun clearMessage() {
        _ui.update { it.copy(message = null) }
    }

    private fun appendLog(line: String) {
        val stamped = "${LocalTime.now().format(TIME_FORMAT)} $line"
        _ui.update { it.copy(log = (it.log + stamped).takeLast(MAX_LOG_LINES)) }
    }

    private fun closePortBlocking() {
        val current = port
        port = null
        activeDevice = null
        runCatching { current?.close() }
    }

    override fun onCleared() {
        scope.cancel()
        runCatching { port?.close() }
        port = null
        activeDevice = null
        super.onCleared()
    }

    private class PortTransport(private val port: UsbSerialPort) : LoopbackTransport {
        override fun write(bytes: ByteArray, timeoutMs: Int) = port.write(bytes, timeoutMs)

        override fun read(buffer: ByteArray, timeoutMs: Int): Int = port.read(buffer, timeoutMs)

        override fun purge() = port.purge()
    }

    companion object {
        const val ACTION_USB_PERMISSION = "com.plclite.USB_PERMISSION"
        private const val MAX_LOG_LINES = 160
        private val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss.SSS")
    }
}

private fun friendly(error: Throwable): String {
    val message = error.message?.take(220)?.takeIf { it.isNotBlank() }
    return message ?: error.javaClass.simpleName
}
