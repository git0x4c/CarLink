# Third-Party Notices & Upstream Attribution

**CarPlayLegacy44** stands on the shoulders of the open-source CarPlay and Android head-unit community.
This project is a focused fork that keeps and hardens the Android 4.3 / 4.4 (API 18/19) CarPlay engine and native-View UI while preserving full upstream git history, copyright notices, and open-source licenses.

---

## Primary Upstream Projects

### 1. CarLink
- **Author**: [F-e-n-y-x](https://github.com/F-e-n-y-x) and contributors
- **Repository**: https://github.com/F-e-n-y-x/CarLink
- **License**: GNU Affero General Public License v3.0 ([LICENSE](LICENSE))
- **Role**: Direct fork base. Provided the Legacy API 19 architecture, native-View home/settings/diagnostics UI, auto-connect self-check and policy, API-19 Robolectric smoke test, and APK Dalvik-compatibility audit script (`scripts/audit-api19.py`).

### 2. DiPlay
- **Author**: [shihabal3amri](https://github.com/shihabal3amri) and contributors
- **Repository**: https://github.com/shihabal3amri/DiPlay
- **License**: GNU General Public License v3.0 ([LICENSES/GPL-3.0.txt](LICENSES/GPL-3.0.txt))
- **Role**: Core wireless/USB CarPlay, AirPlay, iAP2, Bluetooth bootstrap, Wi-Fi Direct / hotspot orchestration, audio/video pipeline, and API 18/19 (GL19) compatibility work.

### 3. xcertplay
- **Author**: [shilapi](https://github.com/shilapi)
- **Repository**: https://github.com/shilapi/xcertplay
- **License**: GNU General Public License v3.0 ([LICENSES/GPL-3.0.txt](LICENSES/GPL-3.0.txt))
- **Role**: Original open-source CarPlay protocol implementation and package lineage (`com.shilapi.xcertplay`).

---

## Bundled & Dependency Open-Source Libraries

### 4. JmDNS (vendored in `jmdns/`)
- **Upstream**: [jmdns/jmdns](https://github.com/jmdns/jmdns) (v3.6.3)
- **License**: Apache License 2.0 ([LICENSES/Apache-2.0.txt](LICENSES/Apache-2.0.txt), also in `jmdns/src/main/resources/META-INF/LICENSE`)
- **Modifications**: Vendored with minimal, reviewable socket-creation ordering fixes in `JmDNSImpl.openMulticastSocket` for Android 4.3 / 4.4 (API 18/19) multicast compatibility.

### 5. Concentus
- **Upstream**: [lostromb/concentus](https://github.com/lostromb/concentus) (`io.github.jaredmdobson:concentus`)
- **License**: BSD-3-Clause
- **Role**: Pure-Java Opus software decoder used on Android 4.3 / 4.4 (API 18–20) where platform `MediaCodec` lacks Opus decoding for CarPlay navigation prompts.

### 6. Bouncy Castle (`bcprov-jdk18on`)
- **Upstream**: [bcgit/bc-java](https://github.com/bcgit/bc-java) (`org.bouncycastle:bcprov-jdk18on`)
- **License**: MIT License
- **Role**: Ed25519, X25519, HKDF, and pairing cryptography on legacy Android runtimes.

### 7. AndroidX / SLF4J / JUnit / Robolectric
- **AndroidX** (`androidx.core`, `androidx.activity`, `androidx.lifecycle`, `androidx.multidex`, `androidx.media3`): Apache License 2.0
- **SLF4J** (`org.slf4j:slf4j-api`): MIT License
- **JUnit 4**: Eclipse Public License 1.0 (test only)
- **Robolectric**: MIT License (test only)

---

## License Compatibility

This repository is distributed under the **GNU Affero General Public License v3.0 (AGPL-3.0)**, matching upstream CarLink.
Under Section 13 of AGPL-3.0, code licensed under GPL-3.0 (DiPlay, xcertplay) and Apache-2.0 / BSD-3-Clause / MIT libraries may be linked and distributed together in the combined work while retaining each component's respective license text in [LICENSE](LICENSE) and [LICENSES/](LICENSES/).
