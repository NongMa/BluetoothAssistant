# 蓝牙助手（Bluetooth Assistant）

[![CI](https://github.com/NongMa/BluetoothAssistant/actions/workflows/ci.yml/badge.svg)](https://github.com/NongMa/BluetoothAssistant/actions/workflows/ci.yml)
[![Release](https://img.shields.io/github/v/release/NongMa/BluetoothAssistant)](https://github.com/NongMa/BluetoothAssistant/releases/latest)

原生 Android 应用（Kotlin + Jetpack Compose），面向经典蓝牙 SPP 串口调试与 BLE GATT 设备调试。采用 **MiuiX 玻璃拟态（Glass）组件库** 构建 UI，界面风格参考小米 HyperOS 的毛玻璃质感。

## 功能

- **状态与权限**：实时检测蓝牙开关与权限；Android 12+ 使用 `BLUETOOTH_SCAN / CONNECT / ADVERTISE`，Android 11 及以下使用定位权限；一键请求授权与开启蓝牙。
- **经典蓝牙（设备页）**：已配对设备列表、发现附近设备、RSSI 与设备类型显示、发起配对、连接 SPP（RFCOMM）串口、仅看已配对过滤；默认隐藏无名称设备，可在「附近设备」标题处切换显示。
- **SPP 串口终端（终端页）**：文本 / HEX 双向收发、可选自动追加 `\r\n`、HEX 或文本显示、时间戳、自动滚动、一键复制全部、清空记录。
- **BLE 低功耗蓝牙（BLE 页）**：限时扫描（10/15/30/60 秒）、GATT 服务/特征浏览、读特征、写特征（文本/HEX）、订阅通知/指示（CCCD）、读取 RSSI、协商 MTU、实时事件流。
- **日志与设置**：分级事件日志与过滤（全部/信息/成功/异常）；持久化配置（HEX 模式、CRLF、时间戳、自动滚动、配对过滤、断线自动重连、深色主题、BLE 扫描时长）。
- **后台保活**：连接建立后启动前台服务（`connectedDevice` 类型），通知栏显示连接状态并提供一键断开；支持断线自动重连（最多 3 次）。

## UI 特性

- **MiuiX 玻璃组件**：`GlassTopAppBar`、`GlassNavigationBar`、`GlassCard`、`GlassDialog`，玻璃材质随内容滚动产生折射效果。
- **滚动折叠标题**：大标题随内容滚动收起为固定顶栏（`MiuixScrollBehavior` + `nestedScroll` 绑定），标题随底部 Tab 动态切换（设备 / 终端 / BLE / 日志 / 设置）。
- **沉浸式全屏**：内容区全屏铺开，状态栏与手势导航区域透出应用背景色；底部导航栏悬浮于内容之上，不占用布局空间。
- **深色模式**：跟随系统深浅色（可在设置中手动覆盖），状态栏图标自动适配明暗。

## 技术结构

```
app/src/main/java/com/btassistant/app/
├── MainActivity.kt                  # Compose 入口、权限与蓝牙开启请求、底部导航、滚动折叠标题
├── bluetooth/
│   ├── BluetoothRepository.kt       # 状态中心：适配器广播、经典发现/配对、SPP、BLE 扫描与 GATT
│   ├── SppConnection.kt             # RFCOMM socket 读写循环
│   └── BleConnection.kt             # BluetoothGattCallback 封装
├── service/ConnectionForegroundService.kt  # 前台服务与断开广播
├── data/                            # AppSettings / SettingsStore / 领域模型
├── util/                            # 权限判断、HEX/文本格式化
└── ui/                              # ViewModel、主题（MiuixTheme）、组件与 5 个页面
```

## 编译与安装

环境要求：JDK 17、Android SDK Platform 37、Gradle 9.9.4（Wrapper 自动下载）。

```powershell
.\gradlew.bat assembleDebug testDebugUnitTest
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

> 若工程位于含非 ASCII 字符（如中文用户名）的路径下，已在 `gradle.properties` 中启用 `android.overridePathCheck=true` 以兼容 AGP。

## CI 与发布

GitHub Actions 工作流（`.github/workflows/ci.yml`）在推送到 `main`、PR 或推送 `v*` tag 时自动运行：

- 安装 JDK 17 与 Android SDK Platform `android-37.2`（build-tools `37.0.0`）
- 执行 `./gradlew assembleDebug testDebugUnitTest`
- 上传 `app-debug.apk` 作为构建工件（保留 7 天）
- **推送 `v*` tag 时**：自动构建并创建/更新 GitHub Release，上传 APK，附带自动生成的变更日志

发布新版本只需打 tag 并推送：

```powershell
git tag -a v1.2.0 -m "v1.2.0"
git push origin v1.2.0
```

> 含 `-rc` 或 `-beta` 的 tag（如 `v1.2.0-rc1`）会自动标记为预发布（Pre-release）。

## 权限说明

| Android 版本 | 运行时权限 |
| --- | --- |
| 12 及以上 (API 31+) | `BLUETOOTH_SCAN`、`BLUETOOTH_CONNECT`、`BLUETOOTH_ADVERTISE`；通知权限 `POST_NOTIFICATIONS` (API 33+) |
| 6.0–11 (API 23–30) | `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION`，且发现设备时需开启系统定位 |
| 6.0 以下 | 安装时授予 `BLUETOOTH`、`BLUETOOTH_ADMIN` |

## 使用提示

1. SPP 连接使用标准串口 UUID `00001101-0000-1000-8000-00805F9B34FB`；目标设备需支持 SPP 且通常需先配对（如 HC-05、蓝牙串口模块、部分打印机/扫码枪）。
2. BLE 连接后请先展开服务卡片再对特征执行读/写/订阅；订阅通知会自动写入 CCCD (`00002902-0000-1000-8000-00805F9B34FB`)。
3. 若无法搜索到设备，请检查蓝牙是否开启、系统定位（Android 11 及以下）是否开启、目标设备是否处于可被发现/广播状态。
4. **SPP 连接失败排查**：「终端」页仅适用于支持 SPP 串口服务（UUID `00001101-0000-1000-8000-00805F9B34FB`）的设备，如 HC-05/HC-06 串口模块、蓝牙串口打印机/扫码枪等。普通蓝牙耳机、音箱、键鼠仅支持 A2DP/HFP/HID，连接会出现 `read failed, socket might closed or timeout, read ret: -1`，这是设备协议不支持导致的，并非 App 故障；这类设备请改在「BLE」页或系统蓝牙中连接。
