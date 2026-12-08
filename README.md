# CarPlayLegacy44

[English](README_EN.md) | **简体中文**

专为 **Android 4.3 / 4.4（API 18/19，Dalvik，32 位 ARM）老车机** 打造的稳定开源无线 CarPlay 接收端。

本项目 Fork 自 [F-e-n-y-x/CarLink](https://github.com/F-e-n-y-x/CarLink)（核心协议引擎源自 [shihabal3amri/DiPlay](https://github.com/shihabal3amri/DiPlay) 与 [shilapi/xcertplay](https://github.com/shilapi/xcertplay)），移除了依赖 Android 7.1+（API 25+）与 Jetpack Compose 的主线模块，将原本独立的 Legacy 产线提升为仓库主工程，并针对 **Android 4.4 车机稳定性、蓝牙音源直通、Dalvik 流畅度与断线恢复** 做了持续优化。

---

## 核心特性

- **原生兼容 Android 4.3 / 4.4（API 18/19）**
  - 纯原生 Android View 界面，无 Jetpack Compose 运行时负担；
  - 产出的 Release APK 经过 Dalvik 专项校验：DEX `035` 格式、单 DEX 方法数 `<= 65,536`、纯 32 位 ARM（`armeabi-v7a`）动态库且链接 `APP_PLATFORM=android-18`；
  - 内置 `scripts/audit-api19.py` 与 API 19 Robolectric 冒烟测试，避免误引入高版本 API。
- **稳定无线 CarPlay 与无人值守自动连接**
  - 支持 **车机原厂热点** 与 **本地直连（Wi-Fi Direct，不接管手机蜂窝流量）** 两种热点模式；
  - 支持「打开应用时连接 / 自动开启车机热点 / 车机开机自启」三项自动开关与启动前自检；
  - 支持后台保活与首页一键重新拉起已连接的 CarPlay 画面；
  - 针对行车途中的无线掉线做了强化：JNI 原生 TCP Keepalive（快速探测半开死链）、音频短暂卡顿容错、宽容心跳超时以及自动重连退避。
- **车机蓝牙音源模式（仅画面与触控）**
  - 可在 `设置 → 音频` 开启 **「声音走车机蓝牙（仅画面与触控）」**；
  - 开启后 CarPlay 不再接管音频流，音乐、导航语音与通话直接走 iPhone 与车机原厂蓝牙链路，大幅降低老车机 CPU 与 Wi-Fi 压力，缓解蓝牙/音频卡顿。
- **Dalvik / 低算力车机流畅度优化**
  - **C/JNI 原生 RFC 8439 ChaCha20-Poly1305（`liblegacy_fast.so`）**：替换纯 Java/BouncyCastle 热路径加解密，显著降低 1080p/720p 视频流解密 CPU 占用与 Dalvik GC 抖动；
  - 零拷贝 `ByteBuffer` 复用与 `SurfaceView` 视频解码队列优化；
  - 内置纯 Java Opus 软件解码器（Concentus），修复 Android 4.3/4.4 系统 `MediaCodec` 缺少 Opus 解码导致导航无声的问题。
- **无 ADB 实车诊断**
  - 支持将脱敏诊断报告（不含 Wi-Fi 密码、SSID、设备 MAC 地址）一键导出到车机 U 盘。

---

## 系统要求

| 项目 | 要求 |
|---|---|
| 车机系统 | Android 4.3 / 4.4 及以上（`minSdk = 18`，重点验证目标 Android 4.4.2 / API 19） |
| CPU 架构 | 32 位 ARM（`armeabi-v7a`）；模拟器调试可通过 `-Pcarplaylegacy44.allAbis=true` 包含 `x86` |
| 无线能力 | 车机蓝牙（配对 iPhone） + 车机 Wi-Fi 热点或 Wi-Fi Direct |
| 手机端 | 支持无线 CarPlay 的 iPhone |
| 应用包名 | `com.carplaylegacy44.app`（Debug 版：`com.carplaylegacy44.app.debug`） |

---

## 快速安装与使用

详细的 U 盘安装、首次三步引导、实车验证步骤请查阅：

- [Android 4.4.2 车机安装指南](docs/INSTALL-4.4.2.md)
- [实车验证与排障清单](docs/CAR-TEST.md)
- [项目架构与 API 19 兼容性说明](docs/ARCHITECTURE.md)
- [GitHub Actions 自动发布与 Changelog 生成指南](docs/RELEASING.md)

### 首次使用三步走

1. 在 iPhone 蓝牙中与**车机原厂蓝牙**配对；
2. 打开 **CarPlayLegacy44**，点「选择 iPhone」选中已配对的手机；
3. 点「打开车机热点」后点「读取车机热点」保存热点信息（或在 `设置 → 连接` 中切换为「本地直连」）；
4. 点击「连接 CarPlay」即可；如需上车自动连接，打开首页下方的三个自动开关。

> **关于声音卡顿的建议**：如果你的老车机在使用软件音频播放时出现声音断续或卡顿，建议进入 `设置 → 音频`，开启 **「声音走车机蓝牙（仅画面与触控）」**，保持 iPhone 连接车机蓝牙并将车机音源切至蓝牙媒体。

---

## 从源码构建

### 环境依赖

- **JDK 17+**（运行 API 19 Robolectric 冒烟测试需要可用的 JDK 17 toolchain，Gradle 会自动发现或通过 foojay 下载）
- **Android SDK**：已安装 `platforms;android-37`（编译）、`platforms;android-19`（APK 审计）
- **Android NDK**：`23.2.8568313`（NDK r23c，用于实际链接 `APP_PLATFORM=android-18`；NDK r28 最低仅支持 API 21）
- **Python 3**（用于 `scripts/audit-api19.py`）

### 常用命令

```sh
# 1. 运行 JVM 单元测试（:shared + :common）
sh scripts/build.sh test

# 2. 运行 Android 4.4 (API 19) Robolectric 冒烟测试
sh scripts/build.sh api19

# 3. 构建源码版 Debug APK（不含 MFi 认证文件，用于开发/界面验证）
sh scripts/build.sh debug

# 4. 对 APK 执行 API 19 / Dalvik 兼容性审计
sh scripts/build.sh audit mobile/build/outputs/apk/debug/mobile-debug.apk
```

### 构建独立实车 Release APK（MFi 认证说明）

> **重要**：本开源仓库**不包含**任何 CarPlay / MFi 配件私钥或证书文件（构建任务 `rejectBundledCredentials` 会在打包阶段强制检查，防止密钥误提交）。

如需构建可直接用于实车连接的独立 Release APK，请将自行准备的离线认证目录通过环境变量 `DIPLAY_AUTH_ASSETS_DIR` 传入（该目录需包含 `offline-mfi/identity.pk8` 与 `offline-mfi/certificate.p7b`）：

```sh
DIPLAY_AUTH_ASSETS_DIR=/path/to/your/private-dir sh scripts/build.sh release
```

构建产物将输出到 `dist/CarPlayLegacy44-<version>-ARMv7.apk`（附带 `.sha256` 校验文件），并自动运行 `scripts/audit-api19.py` 审计。

如需使用自定义 Release 签名密钥，可额外配置环境变量：
- `ANDROID_KEYSTORE_PATH`
- `ANDROID_KEYSTORE_PASSWORD`
- `ANDROID_KEY_ALIAS`
- `ANDROID_KEY_PASSWORD`

未配置时将自动回退至本机 Debug 签名（仍启用 `isDebuggable = false` 与 R8 优化），方便本地开发者直接构建和覆盖安装。

---

## 仓库结构

```text
CarPlayLegacy44/
├── mobile/                 # 启动器 APK 模块（com.carplaylegacy44.app，minSdk 18）
├── common/                 # 原生 View 首页/设置/诊断、会话托管、自动连接与媒体调度
├── shared/                 # CarPlay/AirPlay/iAP2 协议引擎 + C/JNI 加速库（liblegacy_fast.so）
├── jmdns/                  # 定制 JmDNS 3.6.3（修复 Android 4.3/4.4 组播 Socket 顺序）
├── scripts/                # build.sh 构建封装 & audit-api19.py Dalvik/API 19 审计脚本
├── docs/                   # 安装指南、实车验证清单、架构文档
├── LICENSES/               # 完整运行时开源协议原文（AGPL-3.0、GPL-3.0、Apache-2.0、BSD-3-Clause、MIT）
├── THIRD_PARTY_NOTICES.md  # 原作者与第三方组件致谢声明
└── LICENSE                 # GNU AGPL-3.0 协议
```

---

## 致谢与原作者（Credits & Upstream Authors）

**CarPlayLegacy44** 是基于 CarLink、DiPlay、xcertplay 等开源项目开发的独立衍生项目，由 **git0x4c** 维护。本项目完整保留了上游 Git 提交历史、原始版权声明与各组件原有许可证，特此郑重致谢：

1. **[CarLink](https://github.com/F-e-n-y-x/CarLink)** — 原作者 **[F-e-n-y-x](https://github.com/F-e-n-y-x)** 及所有贡献者（GNU AGPL-3.0）
   - 本项目的直接 Fork 上游，奠定了 Legacy API 19 架构、原生 View 界面、自动连接策略、连接自检、API 19 冒烟测试与 APK Dalvik 审计体系。
2. **[DiPlay](https://github.com/shihabal3amri/DiPlay)** — 原作者 **[shihabal3amri](https://github.com/shihabal3amri)** 及所有贡献者（GNU GPL-3.0）
   - 提供了核心无线/有线 CarPlay、AirPlay、iAP2、蓝牙引导、热点管理及音视频管线引擎。
3. **DiPlay Geely Android 4.3/4.4 社区适配** — 原作者 **xikai6282** 及贡献者（GNU GPL-3.0）
   - 完成了 Android 4.3 / 4.4（API 18/19）深度兼容回溯、Concentus 软件 Opus 解码集成及 JmDNS 适配。
4. **[xcertplay](https://github.com/shilapi/xcertplay)** — 原作者 **[shilapi](https://github.com/shilapi)**（GNU GPL-3.0）
   - 最初的开源 CarPlay 协议实现与核心代码基石。
5. **[JmDNS](https://github.com/jmdns/jmdns)**（Apache-2.0，含 Android 4.3/4.4 修改声明）、**[Concentus](https://github.com/lostromb/concentus)**（BSD-3-Clause）、**[Bouncy Castle](https://github.com/bcgit/bc-java)**（MIT）、**[SLF4J](https://www.slf4j.org)**（MIT）与 **AndroidX / Kotlin**（Apache-2.0）。

完整的组件版本、版权归属、Apache-2.0 修改清单与许可文本请见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) 与 [LICENSES/](LICENSES/)，或在 App 内 `设置 → 关于 → 开源许可证与法律声明` 直接查阅。

---

## 免责声明与 MFi 授权边界

- 本项目为非官方、未经 Apple 认证的开源实验性软件，与 Apple Inc. 或任何汽车厂商无关联；CarPlay、iPhone 为 Apple Inc. 的注册商标。
- **MFi 认证材料与开源许可分离**：公开源码及对应源码归档不包含任何 MFi 配件私钥或证书（`identity.pk8` / `certificate.p7b`）。需要明确区分「不提交到 Git」与「不随二进制分发」：任何通过 `DIPLAY_AUTH_ASSETS_DIR` 构建的独立 APK 都会在 `assets/offline-mfi/` 中嵌入相关实验性身份材料，任何获取该 APK 的人均可提取（R8 混淆不会加密资源文件），因此绝不应将其视为个人私密凭证。开源许可证仅覆盖源代码本身，不代表 Apple MFi 官方认证，也不授予第三方认证材料的分发权；发布独立包前请自行核实材料来源与授权范围。
- 请务必在**停车安全状态**下安装、配置和调试本软件，行车过程中请严格遵守当地交通法规，安全驾驶责任由驾驶者自行承担。

---

## 开源协议与版权边界

CarPlayLegacy44 是基于多个开源项目开发的独立衍生项目，各组件遵循各自原有的开源许可证与兼容规则整合发布：

- **CarPlayLegacy44 整体及 CarLink 衍生部分**：GNU Affero General Public License v3.0（[LICENSE](LICENSE) / [LICENSES/AGPL-3.0.txt](LICENSES/AGPL-3.0.txt)）
- **DiPlay / DiPlay Geely 4.3/4.4 / xcertplay 核心代码**：GNU General Public License v3.0（[LICENSES/GPL-3.0.txt](LICENSES/GPL-3.0.txt)）——依据 **GNU GPL-3.0 第 13 条**（及 AGPL-3.0 第 13 条）明确允许与 AGPL-3.0 作品组合发布，详见 [GNU 官方 FAQ](https://www.gnu.org/licenses/gpl-faq.html#AGPLGPL)
- **JmDNS（修改版）/ AndroidX / Kotlin**：Apache License 2.0（[LICENSES/Apache-2.0.txt](LICENSES/Apache-2.0.txt)）——依据 Apache-2.0 与 GPLv3 兼容性规则，并保留版权、修改声明与许可原文
- **Concentus**：BSD 3-Clause License（[LICENSES/BSD-3-Clause-Concentus.txt](LICENSES/BSD-3-Clause-Concentus.txt)）——依据宽松许可条款与 GPLv3 兼容性，保留版权与免责声明
- **Bouncy Castle / SLF4J**：MIT License（[LICENSES/MIT-BouncyCastle.txt](LICENSES/MIT-BouncyCastle.txt)、[LICENSES/MIT-SLF4J.txt](LICENSES/MIT-SLF4J.txt)）——依据 MIT 条款与 GPLv3 兼容性，保留原始版权声明
- **测试专用依赖（JUnit 4 / Robolectric）**：仅用于开发与测试，不打包进发布的运行时 APK

各第三方组件保留其原始版权与许可证，不被重新授权为 AGPL-3.0。每个正式发布的 Release APK 均关联固定 Git Tag 及对应源码归档（`CarPlayLegacy44-vX.Y.Z-source.tar.gz`），且 APK 内置全部运行时许可证原文与无担保声明。本软件按“现状”提供，不附带任何明示或暗示的担保。
