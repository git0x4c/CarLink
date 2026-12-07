# CarPlayLegacy44 Architecture

This document describes the module layout, runtime design, and Android 4.3 / 4.4 (API 18/19, Dalvik) compatibility invariants of **CarPlayLegacy44**.

---

## 1. Module Layout

CarPlayLegacy44 is organized into four Gradle modules at the repository root:

```text
:mobile (com.carplaylegacy44.app)
  ├── :common (com.shilapi.xcertplay.host)
  │     └── :shared (com.shilapi.xcertplay.shared)
  │           └── :jmdns (vendored JmDNS 3.6.3)
  └── :shared
```

| Module | Type | Responsibility |
|---|---|---|
| `:mobile` | Android Application | Launcher packaging (`com.carplaylegacy44.app`), R8 release optimization, `MultiDexApplication` bootstrap, optional local `DIPLAY_AUTH_ASSETS_DIR` injection, and credential-leak guardrails (`rejectBundledCredentials`). |
| `:common` | Android Library | Native-View UI (`LegacyHomeActivity`, `LegacySettingsActivity`), `CarPlayHostActivity` projection surface, foreground `DiPlaySessionService`, `CarPlayBackgroundSession` lifecycle, auto-connect state machine, boot receiver, and USB-friendly diagnostic export (`LegacyDiagnosticExport`). |
| `:shared` | Android Library + NDK | Wireless/USB CarPlay, AirPlay RTSP/event/media transport, iAP2/Bluetooth bootstrap, Wi-Fi Direct & car-hotspot orchestration, audio decoders/renderers (including Concentus software Opus), and native C JNI libraries (`APP_PLATFORM=android-18`). |
| `:jmdns` | Java 8 Library | Vendored JmDNS 3.6.3 with `JmDNSImpl.openMulticastSocket` ordering fixes required for reliable mDNS registration/discovery on Android 4.3/4.4. |

---

## 2. API 18 / 19 (Dalvik) Invariants

Older Android 4.4 head units run the **Dalvik VM** on 32-bit ARM CPUs with limited RAM and older vendor kernels. Every change must preserve these invariants:

1. **No Jetpack Compose / Material 3**: All driver-facing screens (`LegacyHomeActivity`, `LegacySettingsActivity`, `CarPlayHostActivity`) are built with standard Android framework Views and `Theme.Holo`-compatible styles.
2. **DEX 035 & Single-DEX Target**: Release APKs are R8-shrunk to stay well under the 65,536 method-reference ceiling in a single `classes.dex` (`dex 035`), avoiding slow or fragile legacy MultiDex secondary-dex extraction on Dalvik.
3. **API 18 Native Sysroot**: `:shared` compiles native code via `ndkBuild` with `APP_PLATFORM=android-18` using NDK `23.2.8568313` (r23c). Default APKs ship `armeabi-v7a` only.
4. **Zero Unguarded Post-API-19 Calls**: Any platform API newer than API 19 must be strictly gated by `Build.VERSION.SDK_INT` checks (and isolated in compat helpers when needed to avoid Dalvik class-verifier failures).
5. **Automated Verification**:
   - `sh scripts/build.sh test` runs JVM unit tests across `:shared` and `:common`.
   - `sh scripts/build.sh api19` runs `LegacyApi19SmokeTest` on Robolectric 4.12.2 against the actual Android 4.4 (API 19) framework jar.
   - `sh scripts/build.sh audit <apk>` runs `scripts/audit-api19.py` directly on the built APK to verify DEX version, method counts, framework class references, and native ABIs.

---

## 3. Native Fast Paths (`shared/src/main/jni/`)

To keep 720p/1080p CarPlay smooth on quad-core Cortex-A7/A9 Android 4.4 head units:

- **`liblegacy_fast.so`** (`legacy_fast.c`):
  - **RFC 8439 ChaCha20-Poly1305 AEAD** implemented in pure C99 with zero heap allocations on the hot path, invoked via JNI (`LegacyFastNative`) by `AirPlayCrypto` to replace pure-Java BouncyCastle decryption of high-bitrate video and data streams.
  - **TCP Keepalive Socket Configuration**: sets `SO_KEEPALIVE`, `TCP_KEEPIDLE`, `TCP_KEEPINTVL`, and `TCP_KEEPCNT` directly on socket file descriptors on API 18/19 (where Java `Socket` lacks `ExtendedSocketOptions`) so half-open wireless links during driving are detected within seconds instead of stalling for minutes.
- **USB / Accessory JNI helpers** (`usb_bulk.c`, etc.): compiled alongside against `APP_PLATFORM=android-18`.

---

## 4. Audio Architecture & Car Bluetooth Audio Mode

Android 4.4 head units frequently suffer from audio focus conflicts, missing platform Opus codecs, or CPU/Wi-Fi contention when decoding audio alongside video:

- **Software Opus (`aopus` default policy)**: Uses pure-Java `Concentus` (`io.github.jaredmdobson:concentus`) to decode CarPlay Opus navigation prompts on API 18–20, while skipping legacy media-key focus grabs (`skipLegacyKeyFocus = true`) and preserving RemoteControlClient metadata (`skipLegacyRcc = false`).
- **Car Bluetooth Audio Mode (`disableAudioOutput`)**: Configurable in `Settings → Audio → 声音走车机蓝牙（仅画面与触控）`. When enabled, CarPlay negotiates video and touch only (`disableAudioOutput = true`), allowing the iPhone to keep media, navigation, and call audio routed over the car's native Bluetooth profile.

---

## 5. Session Lifecycle & Wireless Recovery

- **Single-Task Projection Reopen**: `CarPlayBackgroundSession` tracks the active session across `CarPlayHostActivity` and `LegacyHomeActivity`. Tapping "打开 CarPlay" on Home while a session is active reorders `CarPlayHostActivity` to the front (`FLAG_ACTIVITY_REORDER_TO_FRONT`) without tearing down the live session.
- **Auto-Connect & Manual Pause**: `AutoConnectPolicy` coordinates Bluetooth readiness, saved hotspot profile vs. Wi-Fi Direct, and optional automatic car-hotspot startup. Manually tapping **Disconnect** pauses automatic reconnection for 10 minutes (`AutoConnectPause`).
- **Stall & Drop Recovery**: Native TCP keepalive, tolerant audio-stall/RTSP-heartbeat thresholds, and bounded exponential reconnect retries help sessions recover automatically when head-unit Wi-Fi hiccups mid-drive.
