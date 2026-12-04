# 构建与验证记录

## 2026-12-04 · 0.2.0-lab（D2 + 抓包台）

### 命令

```powershell
$env:JAVA_HOME='C:\Program Files\Android\Android Studio\jbr'
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest --offline --console=plain
```

### 结果

- `:app:assembleDebug`：**BUILD SUCCESSFUL**
- APK：`dist/plclite-0.2.0-lab-debug.apk`
- 包名：`com.plclite`
- versionCode 3 / versionName `0.2.0-lab`
- minSdk 26 / targetSdk 37
- 单元测试：**23 / 23 通过**

| 测试类 | 用例数 | 失败 |
|---|---:|---:|
| `LoopbackFrameTest` | 5 | 0 |
| `LoopbackRunnerTest` | 4 | 0 |
| `LoopbackStatsTest` | 6 | 0 |
| `FrameAssemblerTest` | 4 | 0 |
| `CapturedFrameTest` | 2 | 0 |
| `SerialCaptureEngineTest` | 2 | 0 |

### 已验证的内容

**纯逻辑**

- 环回测试帧的序列号、确定性和字节差异定位；
- 最近秩百分位（p50/p95/p99）和 min/max/avg；
- 错误率阈值：10/10,000 = 0.100%，按 `< 0.1%` 判定为 FAIL；
- 超时不进入成功 RTT 样本；
- 连续 20 次失败自动中止；
- 用户停止时只完成当前事务；
- 抓包空闲 gap / 最大 512 B 切帧；
- HEX/ASCII 格式化与预览截断；
- 原始字节 `.bin` 与 `.txt` 同步写入，不向串口写回。

**真机**：Xiaomi 2407FRK8EC / Android 15 / API 35

- 安装、启动、横竖屏切换正常；
- 主界面 → “实验性 · 抓数据” → 抓包台二级界面正常；
- 无 USB 设备时显示空状态，不崩溃；
- debug 演示抓包：120 帧 / 5,410 B，落盘 `.bin/.txt/.json`；
- 帧详情对话框、复制 HEX、历史抓包列表正常；
- zip 分享 chooser 正常，zip 内含 `.bin/.txt/.json`；
- 抓包台实时统计、自动滚动、停止并保存正常。

**模拟器**：Android API 37 x86_64

- D2 空设备状态、横竖屏切换正常；
- 未做 USB 串口透传。

### 未验证的内容

- 真实 CH340/CP210x/CDC-ACM 模块的打开、配置和收发；
- 真实 USB 权限弹窗与“始终允许”；
- 真实 D2 的 10,000 次错误率与 p99；
- 真实 RS485 A/B 总线、波特率匹配和干扰；
- 抓包台在没有 PLC 的真实总线上的数据；
- 8 小时/长时间后台抓包；
- 任何 PLC 或 Modbus 报文。

**结论：可构建、可安装、抓包数据通路已用演示源跑通，但真实 USB 串口/PLC 仍未验证。** 真机 D2 结果请填 [`D2-测试记录模板.md`](D2-测试记录模板.md)。
