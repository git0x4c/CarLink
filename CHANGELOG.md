# Changelog

All notable changes to **CarPlayLegacy44** are documented in this file.

> **Upstream lineage**: CarPlayLegacy44 is forked from [F-e-n-y-x/CarLink](https://github.com/F-e-n-y-x/CarLink) (built on [shihabal3amri/DiPlay](https://github.com/shihabal3amri/DiPlay) and [shilapi/xcertplay](https://github.com/shilapi/xcertplay)). Full historical commit logs remain intact in Git history.

---

## [Unreleased]

### Changed
- Transformed the repository into a standalone open-source project dedicated to Android 4.3 / 4.4 (API 18/19) CarPlay head units: **CarPlayLegacy44** (`com.carplaylegacy44.app`).
- Promoted `:mobile`, `:common`, `:shared`, and `:jmdns` to repository root and removed API 25+ Jetpack Compose / Android Auto modules.
- Defaulted `:common` to the verified Android 4.3/4.4 `aopus` audio policy and `:shared` to NDK `23.2.8568313` (`APP_PLATFORM=android-18`).
- Added bilingual documentation (`README.md`, `README_EN.md`), full upstream attribution (`THIRD_PARTY_NOTICES.md`, `LICENSES/`), in-app About credits, `scripts/build.sh`, and GitHub Actions CI (`.github/workflows/ci.yml`).

---

## [0.1.7] - 2026-12-07

### Added
- **Car Bluetooth Audio mode** (`Settings → Audio → 声音走车机蓝牙（仅画面与触控）`): sets `disableAudioOutput` so music, navigation, and call audio stay on the head unit's native Bluetooth link while the app handles video and touch only.
- **Native C/JNI fast path (`liblegacy_fast.so`)**: RFC 8439 ChaCha20-Poly1305 AEAD decryption for AirPlay streams (dramatically reducing Dalvik CPU & GC pressure) and POSIX TCP keepalive configuration (`SO_KEEPALIVE`, `TCP_KEEPIDLE`, `TCP_KEEPINTVL`, `TCP_KEEPCNT`) for API 18/19 sockets.

### Fixed
- **Reopening active CarPlay from Home**: tapping "打开 CarPlay" while a session is already connected now cleanly brings `CarPlayHostActivity` back to the foreground (`FLAG_ACTIVITY_REORDER_TO_FRONT`) without requiring a disconnect/reconnect cycle.
- **Wireless disconnect & recovery hardening**: improved half-open TCP detection, tolerant audio-stall and RTSP heartbeat thresholds, and automatic reconnect resilience during driving.
- **Dalvik video & buffer smoothness**: reduced hot-path allocations and tuned video frame handling for 32-bit ARM Android 4.4 head units.
