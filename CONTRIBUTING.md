# Contributing to CarPlayLegacy44

Thank you for your interest in contributing to **CarPlayLegacy44**!
This project focuses strictly on keeping wireless CarPlay fast, reliable, and maintainable on **Android 4.3 / 4.4 (API 18/19, Dalvik, 32-bit ARM)** head units.

---

## Core Engineering Rules

1. **Preserve API 18 / 19 (Dalvik) compatibility**:
   - Never add Jetpack Compose or Material 3 dependencies.
   - Any Android framework call newer than API 19 must be guarded with `Build.VERSION.SDK_INT` (and verified via Lint `NewApi` + `scripts/audit-api19.py`).
   - Keep `:shared` native JNI libraries building cleanly against `APP_PLATFORM=android-18` (NDK `23.2.8568313`).
   - Keep the release APK within a single `classes.dex` (`dex 035`, `<= 65,536` method references).
2. **Respect upstream authors & licenses**:
   - Preserve existing copyright headers and upstream attribution in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
3. **Never commit credentials or secrets**:
   - Never commit `*.pk8`, `*.p7b`, `*.jks`, `*.keystore`, `.private/`, or installable `.apk` files.

---

## Local Build & Verification

Run all checks before opening a pull request:

```sh
sh scripts/build.sh test    # Unit tests (:shared + :common)
sh scripts/build.sh api19   # Android 4.4 (API 19) Robolectric smoke test (JDK 17)
sh scripts/build.sh debug   # Source-only debug APK (identity-free)
sh scripts/build.sh audit mobile/build/outputs/apk/debug/mobile-debug.apk
```

Note that JVM tests and Robolectric cannot exercise real head-unit Bluetooth, Wi-Fi hotspots, or Dalvik `dexopt`. In your pull request, clearly state:
- What automated checks passed;
- Whether you tested on a real Android 4.3/4.4 head unit (model, firmware, iPhone/iOS version), or if real-device testing is still pending.

---

## Pull Request Guidelines

- Keep commits small, focused, and passing all checks.
- Write clear commit messages explaining **why** the change is needed.
- Update [CHANGELOG.md](CHANGELOG.md) and relevant docs in `docs/` when changing user-visible behavior.

---

## License

CarPlayLegacy44 is licensed under the [GNU AGPL v3.0](LICENSE). By contributing, you agree that your contributions will be licensed under the same terms (and compatible upstream licenses where modifying GPL-3.0 / Apache-2.0 modules).
