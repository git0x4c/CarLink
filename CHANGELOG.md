# Changelog

All notable changes to **CarPlayLegacy44** are documented in this file.

> **Upstream lineage**: CarPlayLegacy44 is forked from [F-e-n-y-x/CarLink](https://github.com/F-e-n-y-x/CarLink) (built on [shihabal3amri/DiPlay](https://github.com/shihabal3amri/DiPlay) and [shilapi/xcertplay](https://github.com/shilapi/xcertplay)). Full historical commit logs remain intact in Git history.

---

## [Unreleased]

---

## [0.1.8.beta] - 2026-12-12

### Performance
- **Async buffered diagnostic logging & single-pass redaction**: 8 KB buffered `SessionLogFile`, `O(1)` atomic `renameTo` rotation, unified async logging, default iAP2 chatter filtering, and skipped UI log formatting while the drawer is hidden.
- **Native ARM + runtime NEON ChaCha20 (`liblegacy_fast.so`)**: enabled `LOCAL_ARM_MODE := arm` for `armeabi-v7a`, added 4-block ARM NEON ChaCha20 with `/proc/self/auxv` `HWCAP_NEON` detection, stack AAD copy, and single-pin in-place AEAD open.
- **Zero-copy pooled video pipeline**: added bounded `VideoFramePool` (6 slots × ≤512 KB), in-place AEAD decryption into pooled buffers, direct `MediaCodec` input copy, and eliminated unused `TextureView` creation on API < 20.
- **Faster wireless cold start**: cached MFi certificate/key, parallelized Bonjour startup with Bluetooth RFCOMM connect, shortened blind settle/poll waits, and moved bootstrap/self-check off the UI thread.
- **Field telemetry & analyzer**: added `WIRELESS_TIMING` milestones, `PERF video.rx/decode`, 10s Dalvik `PERF sys` metrics, and `scripts/perf/analyze.py` (`--compare`).

### Automation
- **Event-driven auto-connect & two-tier retry**: added Bluetooth ACL + screen-on triggers (`AutoConnectTriggerReceiver`), persisted manual-disconnect pause, and fast (`5s/10s/20s`) + Bluetooth-gated watch (`60s`) retry tiers.
- **Zero-config setup & hotspot self-heal**: auto-selects an unambiguous paired iPhone, auto-reads missing car hotspot profiles, and auto-refreshes saved hotspot settings on SSID mismatch.
- **Optional silent background connect & auto night mode**: added opt-in background connect (`DiPlaySessionService` promotes to foreground once active) and `NightModePolicy` (default `18:30–06:30` scheduled dark mode).

### UI / UX
- **Landscape cockpit redesign**: redesigned `LegacyHomeActivity` (two-column landscape layout, status hero + chips, one-tap "一键全开" automation preset, quick controls, diff-guarded refresh) and `LegacySettingsActivity` (grouped cards + live "立即重连" banner) using API 18-safe `StateListDrawable` controls.
- **Polished projection host**: added 4-step connection progress card with collapsible diagnostic log drawer, `180 ms` smooth first-frame fade-out, mid-drive reconnecting banner, API 19 `IMMERSIVE_STICKY` fullscreen, and toggleable edge quick-assist pill (`CarPlayQuickAssistView`).

---

## [0.1.7] - 2026-12-07

### Changed
- Transformed the repository into a standalone open-source project dedicated to Android 4.3 / 4.4 (API 18/19) CarPlay head units: **CarPlayLegacy44** (`com.carplaylegacy44.app`).
- Promoted `:mobile`, `:common`, `:shared`, and `:jmdns` to repository root and removed API 25+ Jetpack Compose / Android Auto modules.
- Defaulted `:common` to the verified Android 4.3/4.4 `aopus` audio policy and `:shared` to NDK `23.2.8568313` (`APP_PLATFORM=android-18`).
- Added bilingual documentation (`README.md`, `README_EN.md`), full upstream attribution (`THIRD_PARTY_NOTICES.md`, `LICENSES/`), in-app About credits, `scripts/build.sh`, and GitHub Actions CI (`.github/workflows/ci.yml`).

### Added
- **Car Bluetooth Audio mode** (`Settings → Audio → 声音走车机蓝牙（仅画面与触控）`): sets `disableAudioOutput` so music, navigation, and call audio stay on the head unit's native Bluetooth link while the app handles video and touch only.
- **Native C/JNI fast path (`liblegacy_fast.so`)**: RFC 8439 ChaCha20-Poly1305 AEAD decryption for AirPlay streams (dramatically reducing Dalvik CPU & GC pressure) and POSIX TCP keepalive configuration (`SO_KEEPALIVE`, `TCP_KEEPIDLE`, `TCP_KEEPINTVL`, `TCP_KEEPCNT`) for API 18/19 sockets.

### Fixed
- **Reopening active CarPlay from Home**: tapping "打开 CarPlay" while a session is already connected now cleanly brings `CarPlayHostActivity` back to the foreground (`FLAG_ACTIVITY_REORDER_TO_FRONT`) without requiring a disconnect/reconnect cycle.
- **Wireless disconnect & recovery hardening**: improved half-open TCP detection, tolerant audio-stall and RTSP heartbeat thresholds, and automatic reconnect resilience during driving.
- **Dalvik video & buffer smoothness**: reduced hot-path allocations and tuned video frame handling for 32-bit ARM Android 4.4 head units.
