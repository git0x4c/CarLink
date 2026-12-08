# Third-Party Notices, Upstream Attribution & License Boundaries

**CarPlayLegacy44** is an independent derivative open-source project maintained by **git0x4c**, dedicated to stable wireless CarPlay on Android 4.3 / 4.4 (API 18/19, Dalvik, 32-bit ARM) head units.

This project combines compatible open-source components under **GNU AGPL-3.0 Section 13** and the respective licenses of each component. Original copyright notices, git history, and individual third-party licenses are preserved intact; third-party components are **not** relicensed under AGPL-3.0.

---

## 1. Upstream Codebases (Merged / Derivative Source)

| Project | Authors / Maintainers | Version / Lineage | License | Full Text | Role in CarPlayLegacy44 |
|---|---|---|---|---|---|
| **[CarLink](https://github.com/F-e-n-y-x/CarLink)** | F-e-n-y-x & contributors | Fork base (`spike/legacy-api19`) | GNU AGPL-3.0 | [LICENSE](LICENSE) / [LICENSES/AGPL-3.0.txt](LICENSES/AGPL-3.0.txt) | Direct fork base: Legacy API 19 architecture, native-View home/settings/diagnostics UI, auto-connect self-check & policy, API-19 Robolectric smoke test, `audit-api19.py`. |
| **[DiPlay](https://github.com/shihabal3amri/DiPlay)** | shihabal3amri & contributors | v0.2.10+ lineage | GNU GPL-3.0 | [LICENSES/GPL-3.0.txt](LICENSES/GPL-3.0.txt) | Core CarPlay, AirPlay, iAP2, Bluetooth bootstrap, Wi-Fi Direct / hotspot orchestration, and media pipeline. |
| **DiPlay Geely Android 4.3/4.4 Port** | xikai6282 & community contributors | GL19 / H41 API 18/19 adaptation | GNU GPL-3.0 | [LICENSES/GPL-3.0.txt](LICENSES/GPL-3.0.txt) | Android 4.3 / 4.4 (API 18/19) compatibility backports, Concentus software Opus integration, and vendored JmDNS patches. |
| **[xcertplay](https://github.com/shilapi/xcertplay)** | shilapi | Original baseline | GNU GPL-3.0 | [LICENSES/GPL-3.0.txt](LICENSES/GPL-3.0.txt) | Original open-source CarPlay protocol implementation and `com.shilapi.xcertplay` package lineage. |

---

## 2. Runtime Third-Party Components (Shipped in APK)

All components below are included in the distributed APK and retain their original copyright notices and licenses. Full license texts are shipped both in [LICENSES/](LICENSES/) and inside the APK (`assets/licenses/`, viewable in-app under **设置 → 关于 → 开源许可证与声明**).

### 2.1 JmDNS 3.6.3 (Vendored & Modified in `jmdns/`)
- **Upstream**: https://github.com/jmdns/jmdns (v3.6.3)
- **Copyright**: Copyright 2003-2005 Arthur van Hoff, Rick Blair; JmDNS contributors
- **License**: Apache License 2.0 ([LICENSES/Apache-2.0.txt](LICENSES/Apache-2.0.txt), also preserved in `jmdns/src/main/resources/META-INF/LICENSE`)
- **Upstream NOTICE**: JmDNS 3.6.3 distributes `META-INF/LICENSE` with no separate `NOTICE` file.
- **Modifications (Apache-2.0 §4(b) Notice)**: The following files in `jmdns/src/main/java/javax/jmdns/impl/` carry prominent modification notices for Android 4.3 / 4.4 (API 18/19) compatibility:
  1. `JmDNSImpl.java` — Create `MulticastSocket` unbound, enable `SO_REUSEADDR`, then bind to avoid `EADDRINUSE` alongside Android `mdnsd`.
  2. `DNSRecord.java` — Null-safe equality compatible with API 18 (`java.util.Objects` introduced in API 19).
  3. `SocketListener.java` — Plain loop replacing API 24 `Stream` usage.
  4. `DNSIncoming.java` — Plain iteration replacing API 24 `Map.forEach`.
  5. `DNSCache.java` — Plain iterator removal replacing API 24 `Collection.removeIf`.
  6. `H52MdnsDiagnostics.java` — Added lightweight reflection-based mDNS diagnostic hook.

### 2.2 Concentus (`io.github.jaredmdobson:concentus:1.0.2`)
- **Upstream**: https://github.com/lostromb/concentus
- **Copyright**: Skype Limited, Xiph.Org Foundation, CSIRO, Microsoft Corporation, Jean-Marc Valin, Gregory Maxwell, Mark Borgerding, Timothy B. Terriberry, Logan Stromberg, and respective contributors.
- **License**: BSD 3-Clause License ([LICENSES/BSD-3-Clause-Concentus.txt](LICENSES/BSD-3-Clause-Concentus.txt))
- **Role**: Pure-Java Opus software decoder for CarPlay navigation prompts on Android 4.3 / 4.4 (API 18–20).

### 2.3 The Legion of the Bouncy Castle (`org.bouncycastle:bcprov-jdk18on:1.79`)
- **Upstream**: https://github.com/bcgit/bc-java (https://www.bouncycastle.org)
- **Copyright**: Copyright (c) 2000-2023 The Legion of the Bouncy Castle Inc.
- **License**: MIT License ([LICENSES/MIT-BouncyCastle.txt](LICENSES/MIT-BouncyCastle.txt))
- **Role**: Ed25519, X25519, HKDF, and pairing cryptography on legacy Android runtimes.

### 2.4 SLF4J API (`org.slf4j:slf4j-api:1.7.36`)
- **Upstream**: https://www.slf4j.org
- **Copyright**: Copyright (c) 2004-2023 QOS.ch
- **License**: MIT License ([LICENSES/MIT-SLF4J.txt](LICENSES/MIT-SLF4J.txt))
- **Role**: Logging facade required by JmDNS.

### 2.5 AndroidX & Kotlin Standard Library
- **Components**:
  - `androidx.activity:activity:1.2.0`
  - `androidx.core:core-ktx:1.6.0`
  - `androidx.lifecycle:lifecycle-runtime-ktx:2.6.1`
  - `androidx.multidex:multidex:2.0.1`
  - `androidx.media3:media3-{exoplayer,exoplayer-hls,ui}:1.11.1` (gated to API 23+ at runtime)
  - Kotlin Standard Library (`org.jetbrains.kotlin:kotlin-stdlib`)
- **Copyright**: The Android Open Source Project / JetBrains s.r.o.
- **License**: Apache License 2.0 ([LICENSES/Apache-2.0.txt](LICENSES/Apache-2.0.txt))

---

## 3. Build & Test-Only Dependencies (Not Shipped in APK)

The following libraries are declared under `compileOnly` or `testImplementation` and are **not** packaged into distributed APKs:

| Component | Version | License | Scope |
|---|---|---|---|
| `androidx.annotation:annotation` | 1.9.1 | Apache-2.0 | `compileOnly` |
| `junit:junit` | 4.13.2 | EPL-1.0 | `testImplementation` |
| `org.robolectric:robolectric` | 4.17 / 4.12.2 (API 19 smoke) | MIT | `testImplementation` |

---

## 4. License Compatibility, Corresponding Source & MFi Separation

- **AGPL-3.0 & GPL-3.0 Combination**: Under **GNU AGPL-3.0 Section 13**, AGPL-3.0 code (CarLink derivative parts) may be combined with GPL-3.0 code (DiPlay, xcertplay) and permissive-licensed libraries (Apache-2.0, BSD-3-Clause, MIT) into a single combined application. AGPL-3.0 continues to govern the AGPL-covered parts and CarPlayLegacy44 additions; GPL-3.0 continues to govern the GPL-covered parts; permissive libraries keep their original licenses.
- **Corresponding Source**: Every official GitHub Release APK corresponds to a tagged Git commit (`vX.Y.Z`) containing the complete source code, C/JNI sources, and Gradle/NDK build scripts required to rebuild the application.
- **No Warranty**: This program is distributed in the hope that it will be useful, but **WITHOUT ANY WARRANTY**; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See GNU AGPL-3.0 and GNU GPL-3.0 for details.
- **MFi Authentication Materials**: Public source builds intentionally contain **no** MFi private keys or certificates (`identity.pk8`, `certificate.p7b`). Open-source licenses apply only to the source code and do not grant Apple MFi certification or third-party credential redistribution rights.
