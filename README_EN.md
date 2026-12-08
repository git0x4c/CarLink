# CarPlayLegacy44

**English** | [简体中文](README.md)

A focused, open-source wireless CarPlay receiver engineered for **Android 4.3 / 4.4 (API 18/19, Dalvik, 32-bit ARM) legacy car head units**.

Forked from [F-e-n-y-x/CarLink](https://github.com/F-e-n-y-x/CarLink) (built on top of [shihabal3amri/DiPlay](https://github.com/shihabal3amri/DiPlay) and [shilapi/xcertplay](https://github.com/shilapi/xcertplay)), this repository removes the Android 7.1+ (API 25+) Jetpack Compose product line, promotes the native-View Legacy engine to a clean standalone project, and focuses on **Android 4.4 stability, Bluetooth audio passthrough, Dalvik performance, and wireless recovery**.

---

## Key Features

- **True Android 4.3 / 4.4 (API 18/19) Compatibility**
  - Pure native Android Views (no Jetpack Compose runtime overhead).
  - Verified Dalvik-safe release APKs: DEX `035`, single-DEX method count `<= 65,536`, 32-bit ARM (`armeabi-v7a`) native libraries linked against `APP_PLATFORM=android-18`.
  - Automated `scripts/audit-api19.py` bytecode/ABI verification and API 19 Robolectric smoke testing.
- **Stable Wireless CarPlay & Unattended Auto-Connect**
  - Supports both **Car Hotspot** and **Wi-Fi Direct (local P2P)** modes (keeps iPhone mobile data active when supported by firmware).
  - Unattended switches for connect-on-open, auto-start car hotspot, and start-on-boot, backed by a live pre-flight self-check.
  - Reliable foreground reopen of active CarPlay sessions from Home.
  - Hardened wireless resilience: native JNI TCP keepalive (fast half-open link detection), tolerant audio stalls/heartbeat timeouts, and automatic reconnect backoff.
- **Car Bluetooth Audio Mode (Video & Touch Only)**
  - Toggle **Settings → Audio → Route audio via car Bluetooth** (`disableAudioOutput`).
  - Lets the iPhone route music, navigation prompts, and calls directly through the head unit's native Bluetooth link while CarPlayLegacy44 handles only video and touch — substantially lowering CPU/Wi-Fi load and reducing audio stutter on older hardware.
- **Dalvik & Low-End Head-Unit Performance**
  - **Native C/JNI RFC 8439 ChaCha20-Poly1305 (`liblegacy_fast.so`)**: replaces hot-path Java/BouncyCastle decryption for AirPlay video/data streams, cutting CPU usage and Dalvik GC pauses.
  - Reusable `ByteBuffer` zero-copy paths and `SurfaceView` video decoding queue improvements.
  - Pure-Java Concentus Opus software decoder for Android 4.3/4.4 units lacking platform Opus `MediaCodec`.
- **ADB-Free Car Diagnostics**
  - One-tap redacted diagnostic report export directly to a USB flash drive (strips SSIDs, passphrases, and MAC addresses).

---

## Requirements

| Item | Requirement |
|---|---|
| Head Unit OS | Android 4.3 / 4.4+ (`minSdk = 18`; primary target Android 4.4.2 / API 19) |
| CPU ABI | 32-bit ARM (`armeabi-v7a`); pass `-Pcarplaylegacy44.allAbis=true` for x86 emulator builds |
| Wireless | Head-unit Bluetooth (paired with iPhone) + Car Wi-Fi hotspot or Wi-Fi Direct |
| Phone | iPhone supporting Wireless CarPlay |
| Application ID | `com.carplaylegacy44.app` (Debug: `com.carplaylegacy44.app.debug`) |

---

## Documentation

- [Architecture & API 19 Invariants](docs/ARCHITECTURE.md)
- [Automated GitHub Actions Releasing & Changelog Guide (ZH)](docs/RELEASING.md)
- [Android 4.4.2 Installation Guide (ZH)](docs/INSTALL-4.4.2.md)
- [In-Car Verification Checklist (ZH)](docs/CAR-TEST.md)
- [Third-Party Notices & Upstream Attribution](THIRD_PARTY_NOTICES.md)

---

## Building from Source

### Prerequisites

- **JDK 17+** (JDK 17 toolchain is used by the API 19 Robolectric smoke test; Gradle auto-discovers or resolves it via foojay)
- **Android SDK** with `platforms;android-37` (compile) and `platforms;android-19` (API-19 APK audit)
- **Android NDK `23.2.8568313`** (NDK r23c, required to link against `APP_PLATFORM=android-18`; NDK r28 enforces an API 21 floor)
- **Python 3** (for `scripts/audit-api19.py`)

### Build & Verification Commands

```sh
# 1. Run JVM unit tests (:shared + :common)
sh scripts/build.sh test

# 2. Run Android 4.4 (API 19) Robolectric smoke test
sh scripts/build.sh api19

# 3. Build a source-only debug APK (identity-free, no MFi credentials)
sh scripts/build.sh debug

# 4. Audit an APK for Dalvik / API 19 compatibility
sh scripts/build.sh audit mobile/build/outputs/apk/debug/mobile-debug.apk
```

### Building a Standalone Release APK (MFi Assets Not in Git)

This repository intentionally contains **no CarPlay / MFi private keys or certificates** (enforced by the `rejectBundledCredentials` Gradle check).

To build a standalone release APK for your own head unit, point `DIPLAY_AUTH_ASSETS_DIR` to a local directory containing `offline-mfi/identity.pk8` and `offline-mfi/certificate.p7b`:

```sh
DIPLAY_AUTH_ASSETS_DIR=/path/to/your/private-dir sh scripts/build.sh release
```

The output APK and `.sha256` file are written to `dist/CarPlayLegacy44-<version>-ARMv7.apk` and automatically audited with `scripts/audit-api19.py`.

Optional release signing environment variables: `ANDROID_KEYSTORE_PATH`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`. If omitted, Gradle falls back to the local debug keystore while keeping `isDebuggable = false` and R8 optimization enabled.

---

## Repository Layout

```text
CarPlayLegacy44/
├── mobile/                 # Launcher APK module (com.carplaylegacy44.app, minSdk 18)
├── common/                 # Native-View UI, session host, auto-connect, audio/video glue
├── shared/                 # CarPlay/AirPlay/iAP2 engine + API-18 C/JNI fast paths
├── jmdns/                  # Vendored JmDNS 3.6.3 with Android 4.3/4.4 multicast fixes
├── scripts/                # build.sh wrapper & audit-api19.py Dalvik/API-19 auditor
├── docs/                   # Architecture, installation, and car-test checklists
├── LICENSES/               # Complete runtime license texts (AGPL-3.0, GPL-3.0, Apache-2.0, BSD-3-Clause, MIT)
├── THIRD_PARTY_NOTICES.md  # Full upstream credits & third-party licenses
└── LICENSE                 # GNU AGPL-3.0 license
```

---

## Credits & Upstream Authors

**CarPlayLegacy44** is an independent derivative open-source project maintained by **git0x4c**, built on the pioneering work of the following projects and authors with full git history, copyright notices, and licenses preserved:

1. **[CarLink](https://github.com/F-e-n-y-x/CarLink)** by **[F-e-n-y-x](https://github.com/F-e-n-y-x)** and contributors (GNU AGPL-3.0) — Direct upstream fork base, Legacy API 19 UI/orchestration architecture, self-check diagnostics, API 19 smoke tests, and Dalvik audit tooling.
2. **[DiPlay](https://github.com/shihabal3amri/DiPlay)** by **[shihabal3amri](https://github.com/shihabal3amri)** and contributors (GNU GPL-3.0) — Core CarPlay, AirPlay, iAP2, Bluetooth bootstrap, hotspot orchestration, and media engine.
3. **DiPlay Geely Android 4.3/4.4 Port** by **xikai6282** and contributors (GNU GPL-3.0) — Android 4.3 / 4.4 (API 18/19) compatibility backports, Concentus software Opus integration, and vendored JmDNS patches.
4. **[xcertplay](https://github.com/shilapi/xcertplay)** by **[shilapi](https://github.com/shilapi)** (GNU GPL-3.0) — Original open-source CarPlay protocol implementation.
5. **[JmDNS](https://github.com/jmdns/jmdns)** (Apache-2.0, with Apache-2.0 §4(b) modification notices), **[Concentus](https://github.com/lostromb/concentus)** (BSD-3-Clause), **[Bouncy Castle](https://github.com/bcgit/bc-java)** (MIT), **[SLF4J](https://www.slf4j.org)** (MIT), and **AndroidX / Kotlin** (Apache-2.0).

See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) and [LICENSES/](LICENSES/) for complete notices, or view them directly in-app under **Settings → 关于 → 开源许可证与法律声明**.

---

## Disclaimer & MFi Separation

- This is an unofficial, uncertified open-source experimental project and is not affiliated with Apple Inc. or any vehicle manufacturer. CarPlay and iPhone are registered trademarks of Apple Inc.
- **MFi Authentication Separation**: Public source trees and source archives intentionally contain no MFi private keys or certificates (`identity.pk8` / `certificate.p7b`). Note the distinction between "not in Git" and "not in binary": any standalone APK built with `DIPLAY_AUTH_ASSETS_DIR` embeds those experimental assets in `assets/offline-mfi/`, where anyone with the APK can extract them (R8 does not encrypt APK assets). They do **not** represent official Apple MFi certification and must not be treated as personal secrets. Open-source licenses govern only the source code and do not grant rights to redistribute third-party credentials.
- Always install, configure, and test while parked, and obey all local driving laws.

---

## License & Boundaries

CarPlayLegacy44 incorporates and modifies multiple open-source components under their respective licenses:

- **CarPlayLegacy44 & CarLink derivative parts**: GNU AGPL-3.0 ([LICENSE](LICENSE) / [LICENSES/AGPL-3.0.txt](LICENSES/AGPL-3.0.txt))
- **DiPlay / DiPlay Geely Android 4.3/4.4 / xcertplay core**: GNU GPL-3.0 ([LICENSES/GPL-3.0.txt](LICENSES/GPL-3.0.txt)) — explicitly combinable with AGPL-3.0 under **GNU GPL-3.0 Section 13** (and AGPL-3.0 Section 13); see the [GNU License FAQ](https://www.gnu.org/licenses/gpl-faq.html#AGPLGPL)
- **JmDNS (modified) / AndroidX / Kotlin**: Apache-2.0 ([LICENSES/Apache-2.0.txt](LICENSES/Apache-2.0.txt)) — GPLv3-compatible with retained copyright, license, and modification notices
- **Concentus**: BSD-3-Clause ([LICENSES/BSD-3-Clause-Concentus.txt](LICENSES/BSD-3-Clause-Concentus.txt)) — permissive, GPLv3-compatible with retained copyright and disclaimer
- **Bouncy Castle / SLF4J**: MIT ([LICENSES/MIT-BouncyCastle.txt](LICENSES/MIT-BouncyCastle.txt), [LICENSES/MIT-SLF4J.txt](LICENSES/MIT-SLF4J.txt)) — permissive, GPLv3-compatible with retained copyright notices
- **Test-only dependencies (JUnit 4 / Robolectric)**: Used only during development/testing and not bundled in the runtime APK

Third-party components retain their original copyrights and licenses and are not relicensed under AGPL-3.0. Every official Release APK maps to an exact Git tag and Corresponding Source archive (`CarPlayLegacy44-vX.Y.Z-source.tar.gz`) and embeds verbatim runtime license texts and warranty disclaimers inside the APK. Distributed **WITHOUT ANY WARRANTY**.
