# CarPlayLegacy44

Standalone open-source wireless CarPlay receiver for Android 4.3 / 4.4+ (API 18/19, Dalvik, `armeabi-v7a`) head units.
Forked from [F-e-n-y-x/CarLink](https://github.com/F-e-n-y-x/CarLink) (built on [DiPlay](https://github.com/shihabal3amri/DiPlay) and [xcertplay](https://github.com/shilapi/xcertplay)).

## Modules

- `:mobile` — Launcher APK (`com.carplaylegacy44.app`, `minSdk = 18`).
- `:common` — Native-View UI (`LegacyHomeActivity`, `LegacySettingsActivity`), `CarPlayHostActivity`, session service, auto-connect, diagnostic export.
- `:shared` — CarPlay/AirPlay/iAP2 protocol engine + `ndkBuild` JNI (`APP_PLATFORM=android-18`, NDK `23.2.8568313`).
- `:jmdns` — Vendored JmDNS 3.6.3 with Android 4.3/4.4 multicast socket ordering fixes.

## Build & Verify

```sh
sh scripts/build.sh test     # Unit tests (:shared + :common)
sh scripts/build.sh api19    # API 19 Robolectric 4.12.2 smoke test (JDK 17)
sh scripts/build.sh debug    # Source-only debug APK (no MFi credentials)
sh scripts/build.sh audit mobile/build/outputs/apk/debug/mobile-debug.apk
DIPLAY_AUTH_ASSETS_DIR=/path/to/private sh scripts/build.sh release
```

## Non-Negotiable Rules

- **API 18/19 safety**: No Compose; guard all post-API-19 calls with `Build.VERSION.SDK_INT`; keep release APK single-DEX (`dex 035`, `<= 65,536` method refs) and `armeabi-v7a` linked against `android-18`.
- **Never commit secrets**: `.private/`, `*.pk8`, `*.p7b`, `*.jks`, `*.keystore`, `/dist/` must remain untracked.
- **Preserve attribution**: Retain upstream notices in `THIRD_PARTY_NOTICES.md`, `LICENSE`, and `LICENSES/`.
- **Real-device honesty**: JVM/Robolectric tests do not replace real Android 4.4 head-unit testing (Bluetooth, hotspot, Dalvik `dexopt`, hardware video decode).
