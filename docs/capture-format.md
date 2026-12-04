# 抓包文件格式

每次抓包生成三个同名文件，位于 App 的私有外部目录：

```
/sdcard/Android/data/com.plclite/files/captures/
├── capture-20261204-150032.bin
├── capture-20261204-150032.txt
└── capture-20261204-150032.json
```

分享时会把三个文件打进一个 zip。

## `.bin`：原始字节流

- 按 USB 串口实际返回顺序拼接的原始字节。
- **没有时间戳、没有帧边界、没有协议解析**。
- 适合用 PC 端脚本重新分析；字节时间可由波特率推算，但 USB 批量传输会引入调度抖动。
- 文件大小 = 实际接收字节数。界面丢帧不会影响这个文件。

## `.txt`：人类可读 burst 日志

开头是注释行：

```text
# 掌上PLC Lite · 实验性原始串口抓包
# 设备: CH340 (CH340/CH341)
# 参数: 9600 8N1 · 空闲分帧 20 ms · 最大帧 512 B
# 开始: 12-04 15:00:32
# 说明: .bin 是原始接收字节流；本 txt 按空闲/大小切帧；本工具只接收，不发送。
```

之后每行一个 burst：

```text
15:00:35.078 +123ms 45B 50 4C 43 2D 4C 49 54 45 ...  |PLC-LITE DEMO #16 ...|
```

字段：

| 字段 | 含义 |
|---|---|
| `15:00:35.078` | burst 第一个字节到达时的手机本地时间 |
| `+123ms` | 距上一个 burst 结束的空闲时间 |
| `45B` | 本 burst 字节数 |
| HEX | 全部字节，空格分隔，大写 |
| `\|...\|` | ASCII 可打印字符（0x20–0x7E），其余显示 `.` |

**注意：这里的“帧”只是空闲间隔或 512 B 上限切出来的 burst。**
它不是 Modbus 帧，也不保证包含完整报文。抓包台不做协议解码。

另外，USB 串口读取采用 50 ms 短超时轮询。5 ms/20 ms 的空闲分帧只能作为近似边界，
不能当作微秒级 t3.5 时序证据；要看真实字节间隔，应使用硬件监听头/逻辑分析仪。

## `.json`：元数据

```json
{
  "format": "plclite-capture-v1",
  "started_at_ms": 1790000000000,
  "ended_at_ms": 1790000015000,
  "duration_ms": 15000,
  "device": "CH340",
  "driver": "CH340/CH341",
  "baud": 9600,
  "data_bits": 8,
  "parity": "NONE",
  "stop_bits": 1,
  "frame_gap_ms": 20,
  "max_frame_bytes": 512,
  "total_bytes": 5410,
  "frames": 120,
  "ui_dropped_frames": 0,
  "error": null
}
```

- `started_at_ms` / `ended_at_ms` 是 Unix 毫秒时间戳。
- `ui_dropped_frames` 只表示界面显示队列丢了帧，`.bin` 仍然是完整的接收流。
- `error` 非空表示串口/磁盘在抓包过程中出错，文件可能提前结束。

## 快速检查

Android 上可直接用“分享”把 zip 发到电脑。电脑上：

```bash
unzip capture-*.zip
xxd capture-*.bin | head
```

如果只想看 burst：

```text
用任意文本编辑器打开 .txt；HEX 行就是原始字节。
```

## 不要误读

- 没有数据：先查 A/B 线序、波特率、校验、从站是否在发、模块是否供电。
- 有乱码：优先怀疑波特率/校验不匹配；再用不同空闲分帧看 burst 结构。
- `.txt` 里一行很长：抓包台按 512 B 上限切了；这是显示分帧，不代表总线报文。
- `.bin` 比 `.txt` 小是正常的：`.txt` 是十六进制文本，体积通常更大。
