# 掌上 PLC Lite · D2 + 抓包台

> **状态：D2 USB 串口自检 + 实验性原始串口抓包台，可安装 APK；23 个纯 JVM 单元测试通过。**
>
> 已在真实安卓设备（Xiaomi 2407FRK8EC / Android 15）上完成安装、启动、抓包演示、落盘和 zip 分享验证。
>
> **还没接上真实 USB 串口模块，也还没有 PLC。** 所以 USB 驱动、真实 A/B 总线和 Modbus 都还没有硬件实测证据。

这个包做两件事：

1. **D2 环回自检**：手机 OTG 接 USB-TTL，短接 TX/RX，跑 10,000 次自发自收，回答“手机 USB 串口到底稳不稳”。
2. **实验性抓包台**：被动接收串口原始字节，边收边写盘，实时 hex/ASCII 查看，导出 `.bin/.txt/.json` 并打包分享。**只接收，不发送。**

![D2 界面](docs/screenshot-d2-empty.png)

## 抓包台

![抓包台配置](docs/screenshot-capture-setup.png)

![抓包台实时帧（演示数据）](docs/screenshot-capture-live-demo.png)

### 能做什么

- 被动监听 USB 串口，**不调用任何 write**
- 波特率：9,600 / 19,200 / 38,400 / 57,600 / 115,200 / 230,400 / 460,800 / 921,600
- 8 数据位；校验 N/E/O；停止位 1/2
- 空闲分帧：5 / 20 / 50 / 100 ms（仅用于显示和文本日志；受 USB 50 ms 读超时影响，是近似边界，不是 t3.5 证据）
- 单帧最大 512 B；超过自动切分
- 实时显示最近 200 帧；点击任意帧查看完整 HEX/ASCII，可复制
- 统计接收字节、速率、帧数、文件大小、时长
- 每 100 ms 刷新界面；界面忙时最多挂起 2,000 帧，超出只丢**界面**帧，`.bin` 原始流不受影响
- 流式写盘：`capture-时间戳.bin` + `.txt` + `.json`
- 历史抓包列表；一键打包 `.bin/.txt/.json` 为 zip 分享
- 测试期间保持屏幕常亮（与 D2 共用）
- 演示模式：debug 包内置“生成假数据”，用于没有串口设备时验证界面、落盘和分享；文件头会写明“禁止作为实测证据”

### 文件格式

| 文件 | 内容 |
|---|---|
| `.bin` | 原始接收字节流，按到达顺序原样写入；没有时间戳 |
| `.txt` | 按空闲/大小切帧的人类可读日志：时间、间隔、长度、HEX、ASCII |
| `.json` | 设备、驱动、串口参数、分帧参数、总字节、帧数、时长、错误 |

`.txt` 里的“帧”只是**空闲间隔或 512 B 上限切出来的 burst**，不是 Modbus 帧判定。没有协议解码前，不要把它当成“完整报文”。

详细格式见 [`docs/capture-format.md`](docs/capture-format.md)。

### 使用

1. 从主界面点“实验性 · 抓数据”，进入抓包台。
2. OTG 接 USB 串口模块，选设备，允许 USB 权限。
3. 连接前选好波特率/校验/停止位；连接后参数锁定。
4. 点“开始抓取（只收不发）”。
5. 抓完点“停止并保存”，再“打包分享 .bin / .txt / .json”。
6. 没有设备时，可以点“演示：生成假数据”查看完整流程；演示文件是假数据。

### 硬件“只读”的边界

App 不会写串口，并把 DTR/RTS 置低；但这**不等于硬件一定不会驱动总线**：

- 某些 USB-RS485 转换器用 RTS 控制 DE，且可能是低有效。
- 要做真正的旁路监听，应该用 **DE 被永久拉低**的监听头，或只接 RX/GND。
- 不要把一个“只读”监听器接成总线上的第二个主站。
- 本工具不替代隔离、防雷、终端电阻和共地这些现场工程措施。

### 抓包台明确不做

- 不自动识别波特率（后续可做 CRC/字节分布打分）
- 不解析 Modbus RTU/ASCII/TCP
- 不主动发请求、不扫描从站
- 不做后台前台服务；App 进程被系统杀死时抓包会停，已 flush 的文件保留
- 不保证长于手机续航/存储的连续记录；开始前会检查至少 20 MB 可用空间
- 不支持 FTDI / PL2303

## D2 环回自检

### 为什么先做 D2

交接文档把 D2 定为分水岭：

> D2 通过之前，“能跑通”只是判断；通过之后才是事实。

在没有真实 PLC 之前，先把手机 USB 串口、权限、热插拔、收发时序和错误统计跑清楚。D2 不过，后面的 Modbus 轮询、点位表、趋势和诊断都没有意义。

### 接线：D2 测的是 UART，不是 RS485

```
手机 ──OTG──> USB-TTL 模块（CH340 / CP210x / CDC-ACM）
                    TX ─────┐
                    RX ─────┘   ← 只短接这两个 UART 引脚
                    GND ────── 手机/模块共地（按模块要求）
```

**关键：短接的是模块 UART 侧的 TX/RX，不是 RS485 的 A/B。**

- 只有 A/B 端子的成品隔离型 USB-RS485 模块，通常碰不到收发器的 TX/RX，做不了 D2。D2 请用能引出 TX/RX 的 USB-TTL 模块，或在模块上找到 UART 测试点。
- **不要把 A/B 接到 PLC 做“环回”**。本包不会发 Modbus，接 PLC 没有意义，还可能因为接线/电平问题损坏设备。
- 如果模块需要外部 5V/24V，先接好模块电源，再插手机。OTG 供电能力是后面 M0 的验证项，不是本包能替你回答的。

### 判定口径

| 结果 | 条件 |
|---|---|
| **PASS** | 完成目标次数，且错误率 **< 0.1%** |
| **FAIL** | 完成目标次数，但错误率 **≥ 0.1%** |
| **ABORTED** | 用户停止、连续失败 20 次、设备拔出或串口异常，样本不足 |

- 错误率 = 失败次数 / 尝试次数。
- p50/p95/p99 只统计**成功事务**的往返时间；超时不会被伪装成“很快”。
- 默认 10,000 次是 D2 的正式口径；1,000/50,000 用于预检或加严，不要用 1,000 次的结果对外宣称 D2 通过。
- 10 次失败 / 10,000 次 = 0.100%，按“< 0.1%”判定为 **FAIL**。

### D2 使用

1. 按上面的图短接 TX/RX，把模块通过 OTG 接到手机。
2. 打开 App，允许 USB 权限，选择设备，点“连接串口”。
3. 保持目标 10,000 次，点“开始 10,000 次环回测试”。
4. 跑完后点“复制报告”，把结果贴进 [`docs/D2-测试记录模板.md`](docs/D2-测试记录模板.md)。

## 当前实现

| 能力 | 状态 |
|---|---|
| USB Host 枚举、VID/PID/接口显示 | 已实现 |
| USB 权限申请与记住授权 | 已实现 |
| 热插拔：插入刷新、拔出中止并断开 | 已实现 |
| CH340/CH341 原生驱动 | 已实现，**未接真实模块验证** |
| CP210x 原生驱动 | 已实现，**未接真实模块验证** |
| CDC-ACM 原生驱动 | 已实现，**未接真实模块验证** |
| 115200 8N1 环回测试 | 已实现，未接真实模块跑 10,000 次 |
| 成功/失败、错误率、p50/p95/p99、min/max/avg、吞吐 | 已实现 |
| 连续失败 20 次自动中止 | 已实现 |
| 原始字节抓包、实时 HEX/ASCII、流式落盘 | 已实现，真机演示数据已验证 |
| 抓包历史、zip 打包分享 | 已实现，真机已验证 |
| FTDI / PL2303 | **未实现**，界面会明确提示 |
| PLC / Modbus RTU | **本包没有**，下一步 D3 |

底层没有引入 `usb-serial-for-android` 依赖，而是直接使用 Android `UsbManager` + `UsbDeviceConnection`，内置了 CH340、CP210x、CDC-ACM 三个最小驱动。

## 构建与测试

环境：Android Studio 自带 JDK、Android SDK 37、Gradle 9.5。

```powershell
$env:JAVA_HOME='C:\Program Files\Android\Android Studio\jbr'
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest --offline --console=plain
```

- `--offline` 只适用于本机依赖已缓存的情况；换机器时去掉。
- APK：`dist/plclite-0.2.0-lab-debug.apk`
- SHA-256：见 `dist/SHA256SUMS.txt`
- 单测报告：`app/build/reports/tests/testDebugUnitTest/index.html`

本次构建结果（2026-12-04）：

- `assembleDebug`：成功
- 单元测试：**23 / 23 通过**
  - `LoopbackFrameTest`：5
  - `LoopbackRunnerTest`：4
  - `LoopbackStatsTest`：6
  - `FrameAssemblerTest`：4
  - `CapturedFrameTest`：2
  - `SerialCaptureEngineTest`：2
- 真机：Xiaomi 2407FRK8EC / Android 15 / API 35
  - 安装、启动、横竖屏切换正常
  - 空设备状态正常
  - 演示抓包 120 帧、5,410 B，`.bin/.txt/.json` 落盘成功
  - 帧详情、复制 HEX、历史列表、zip 分享 chooser 正常
  - **未接真实 USB 串口模块，未验证 CH340/CP210x/CDC-ACM 的打开与收发**
- 模拟器：Android API 37 x86_64，D2 空状态和横竖屏正常
- 没有真实 PLC；**不把“编译通过/演示通过”写成“D2 通过”**。

## 工程结构

```
app/src/main/java/com/plclite/
├── MainActivity.kt              USB 权限/热插拔广播、Compose 入口
├── usb/
│   ├── UsbSerial.kt             串口配置与端口接口
│   ├── DriverCatalog.kt         VID/PID 识别与驱动选择
│   ├── BaseUsbSerialPort.kt     接口占用、端点发现、bulk 收发
│   ├── Ch34xSerialPort.kt       CH340/CH341 厂商控制请求
│   ├── Cp21xxSerialPort.kt      CP210x 厂商控制请求
│   ├── CdcAcmSerialPort.kt      CDC-ACM 标准类请求
│   ├── UsbSerialPortFactory.kt  统一创建入口
│   └── UsbDeviceSummary.kt      UI 快照，避免持有 UsbDevice
├── bench/
│   ├── LoopbackFrame.kt         确定性测试帧
│   ├── LoopbackStats.kt         统计与判定（纯 JVM）
│   └── LoopbackRunner.kt        环回事务循环（纯 JVM，可注入 transport）
├── capture/
│   ├── CaptureConfig.kt         接收参数
│   ├── CapturedFrame.kt         原始 burst + HEX/ASCII
│   ├── FrameAssembler.kt        空闲/大小切帧（纯 JVM）
│   ├── SerialCaptureEngine.kt   只读接收循环（纯 JVM，可注入 input）
│   ├── CaptureFileWriter.kt     .bin/.txt 流式写盘
│   ├── CaptureFileStore.kt      文件命名、历史、zip、FileProvider
│   └── DemoCaptureInput.kt      debug 演示数据源
└── ui/
    ├── D2Screen.kt              D2 自检界面
    ├── D2UiState.kt             状态与报告文本
    ├── D2ViewModel.kt           权限、连接、测试编排
    ├── CaptureScreen.kt         抓包台界面
    ├── CaptureUiState.kt        抓包状态
    ├── CaptureViewModel.kt      权限、连接、抓包编排
    ├── PlcLiteApp.kt            D2 / 抓包台二级界面切换
    └── theme/                   工业深色主题
```

`bench/` 和 `capture/` 的纯逻辑不依赖 Android，因此切帧、统计和判定可以在 PC 上单测。

## 明确不做

- 不做 Root、刷机、改内核、MFi。
- 不假设 RS485 口 = Modbus 口。
- 不假设能读到 PLC 的 I/O 映像。
- 不做 PLC 程序上传/下载。
- 本包不写任何 PLC 寄存器；写操作安全闸是后续版本的事。
- 不声称“支持所有 PLC/所有 USB 串口芯片”。

## 下一步

1. **接真实 USB-TTL 模块**：先验证抓包台能看到数据，再用 TX/RX 短接跑 D2 10,000 次。
2. **D2 通过后再做 D3**：手机 ↔ PC Modbus RTU 从站模拟器，真机对连，读点位。
3. **抓包台下一步**：波特率自动探测（Modbus CRC 命中率 + 字节分布）、Modbus RTU 帧扫描、PC 端解析脚本。
4. D3 通过后再接真实 PLC；第一台 PLC 必须手册明确写“支持 Modbus RTU 从站”。

## 第三方说明

CH340/CP210x 的控制请求序列参考了 [usb-serial-for-android](https://github.com/mik3y/usb-serial-for-android)（Apache-2.0）。本项目保留其版权声明，详见 `THIRD_PARTY_NOTICES.md` 与 `LICENSE`。
