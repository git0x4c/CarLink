# 在 Android 4.4.2 车机上安装 CarPlayLegacy44

## 基本信息

| 项目 | 值 |
|---|---|
| 应用名 | CarPlayLegacy44 |
| 包名 | `com.carplaylegacy44.app`（Debug 版：`com.carplaylegacy44.app.debug`） |
| 版本 | `0.1.7`（`versionCode = 10`） |
| 系统要求 | Android 4.3 / 4.4 及以上（`minSdk = 18`；Android 4.4.2 为 API 19） |
| CPU 架构 | `armeabi-v7a`（32 位 ARM） |
| 核心能力 | 无线 CarPlay（蓝牙引导 + 车机热点 / 本地直连 Wi-Fi Direct）、车机蓝牙音源直通模式 |
| 构建产物 | `dist/CarPlayLegacy44-0.1.7-ARMv7.apk` + 同名 `.sha256` |

> 说明：如从早期的 `CarLink Legacy`（`com.carlink.legacy.a`）迁移，由于包名已变更为 `com.carplaylegacy44.app`，两者可以共存，建议验证稳定后卸载旧包。

## 1. 校验安装包

```sh
# macOS / Linux
shasum -a 256 CarPlayLegacy44-0.1.7-ARMv7.apk

# Windows
certutil -hashfile CarPlayLegacy44-0.1.7-ARMv7.apk SHA256
```

对比同名 `.sha256` 文件，不一致请重新拷贝，不要安装。

## 2. 拷贝到 U 盘

使用 FAT32 格式 U 盘，将 APK 放在**根目录**（老车机文件管理器对中文路径和深层目录兼容性较差），插入车机 USB 口等待挂载。

## 3. 安装

1. 打开车机的**文件管理器**（如原厂“文件管理”或“ES 文件浏览器”）。
2. 找到 `CarPlayLegacy44-0.1.7-ARMv7.apk`，点击安装。
3. 如提示“禁止安装未知来源应用”，前往车机 `设置 → 安全 → 未知来源` 开启后重试。
4. 安装完成后，应用列表会出现 **CarPlayLegacy44**。

安装过程不需要 Root，不修改系统分区，也不影响原车蓝牙、语音与收音机。

## 4. 首次使用

打开 **CarPlayLegacy44**，按首页三步引导完成配置：

1. 在 iPhone 上打开蓝牙，与**车机原厂蓝牙**配对（不要直接在 iPhone Wi-Fi 里手动连热点）。
2. 点击「选择 iPhone」，选中已配对的那台 iPhone。
3. 点击「打开车机热点」，热点就绪后点击「读取车机热点」保存；或在 `设置 → 连接` 中将热点方式切为「本地直连」（Wi-Fi Direct，不接管手机蜂窝流量）。

完成上述步骤后：

- **手动连接**：点击「连接 CarPlay」；若 CarPlay 已在后台运行，首页按钮会变为「打开 CarPlay」，点击可直接切回 CarPlay 画面。
- **自动连接**：打开首页底部的三个开关（`打开 CarPlayLegacy44 时连接` / `自动开启车机热点` / `车机启动后打开`）。
- **蓝牙声音模式（推荐给老车机）**：如遇软件音频卡顿或蓝牙冲突，可进入 `设置 → 音频`，打开 **「声音走车机蓝牙（仅画面与触控）」**，将车机媒体音源切换至蓝牙，软件仅负责画面与触控交互。

## 5. 升级与降级

- **覆盖安装**：同一签名证书构建的新版本可直接覆盖安装，所有设置与热点配置保留。
- **更换签名**：若切换了不同签名密钥构建的 APK，需先卸载旧包再安装。
- **版本降级**：`versionCode` 不允许直接降级，需先卸载再安装旧版。

## 6. 安装后核对

进入 `设置 → 关于` 核对：

```text
应用：CarPlayLegacy44
版本：0.1.7
包名：com.carplaylegacy44.app
适用系统：Android 4.3 / 4.4 及以上（API 18+）
开源致谢：CarLink · DiPlay · xcertplay · JmDNS
开源协议：GNU AGPL-3.0
```

首页状态卡应显示一行 `自检：…`，内容与当前实际状态一致。

## 7. 常见问题

| 现象 | 原因 | 处理 |
|---|---|---|
| 解析包时出现问题 | 文件损坏、U 盘未完全挂载或空间不足 | 重新拷贝并核对 SHA-256；清理车机存储空间 |
| 应用未安装 | 同包名签名冲突或系统存储不足 | 卸载同包名旧版本后重试 |
| 装完无图标 | 车机桌面缓存未刷新 | 重启车机 |
| 首页自检提示“认证信息不可用” | 使用了不含 MFi 资产的源码 Debug 包 | 按 README 说明提供 `DIPLAY_AUTH_ASSETS_DIR` 构建独立 Release 包 |
| 音频卡顿 / 蓝牙断续 | 老车机 CPU/Wi-Fi 与软件解码音频争抢资源 | 开启 `设置 → 音频 → 声音走车机蓝牙（仅画面与触控）`，或将分辨率调至 80% / 30 fps |
| 连接失败或异常 | 固件差异或蓝牙/热点前置未就绪 | 进入 `设置 → 诊断 → 导出诊断报告`（优先保存到 U 盘），查看 `CarPlayLegacy44-report-*.txt` 并参考 [实车验证清单](CAR-TEST.md) |
