#!/usr/bin/env sh
# Build, test, and audit CarPlayLegacy44 (Android 4.3 / 4.4+ wireless CarPlay).
#
# Usage:
#   sh scripts/build.sh test      # JVM unit tests (:shared + :common)
#   sh scripts/build.sh api19     # Android 4.4 (API 19) Robolectric smoke test (JDK 17)
#   sh scripts/build.sh debug     # Source-only debug APK (no MFi credentials)
#   sh scripts/build.sh release   # Standalone release APK (requires DIPLAY_AUTH_ASSETS_DIR)
#   sh scripts/build.sh audit [apk] # Verify dex 035, method count, and 32-bit ARM native libs
set -eu

ROOT=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
cd "$ROOT"

version_name() {
    awk -F'"' '/versionName =/ {print $2; exit}' mobile/build.gradle.kts
}

resolve_sdk() {
    if [ -n "${ANDROID_HOME:-}" ] && [ -d "$ANDROID_HOME" ]; then
        echo "$ANDROID_HOME"
    elif [ -n "${ANDROID_SDK_ROOT:-}" ] && [ -d "$ANDROID_SDK_ROOT" ]; then
        echo "$ANDROID_SDK_ROOT"
    elif [ -f local.properties ]; then
        awk -F= '/^sdk\.dir=/ {print $2; exit}' local.properties
    elif [ -d "$HOME/Library/Android/sdk" ]; then
        echo "$HOME/Library/Android/sdk"
    elif [ -d "$HOME/Android/Sdk" ]; then
        echo "$HOME/Android/Sdk"
    else
        echo "Android SDK not found; set ANDROID_HOME or ANDROID_SDK_ROOT." >&2
        exit 1
    fi
}

run_audit() {
    apk=$1
    sdk=$(resolve_sdk)
    jar19="$sdk/platforms/android-19/android.jar"
    jar37=$(ls "$sdk"/platforms/android-37*/android.jar 2>/dev/null | head -n 1 || true)
    if [ ! -f "$jar19" ] || [ -z "$jar37" ] || [ ! -f "$jar37" ]; then
        echo "API-19 audit requires android-19 and android-37 platforms in $sdk" >&2
        exit 1
    fi
    python3 scripts/audit-api19.py "$apk" "$jar19" "$jar37"
}

case "${1:-}" in
    test)
        exec ./gradlew :shared:testDebugUnitTest :common:testDebugUnitTest
        ;;
    api19)
        exec ./gradlew :common:testDebugUnitTest -Pdiplay.api19Smoke=true
        ;;
    debug)
        ./gradlew :mobile:assembleDebug
        echo "Built: mobile/build/outputs/apk/debug/mobile-debug.apk"
        ;;
    release)
        if [ -z "${DIPLAY_AUTH_ASSETS_DIR:-}" ]; then
            echo "Set DIPLAY_AUTH_ASSETS_DIR to the directory containing offline-mfi/{identity.pk8,certificate.p7b}" >&2
            exit 2
        fi
        ./gradlew :mobile:assembleStandaloneRelease
        apk="mobile/build/outputs/apk/release/mobile-release.apk"
        ver=$(version_name)
        mkdir -p dist
        out="dist/CarPlayLegacy44-${ver}-ARMv7.apk"
        cp "$apk" "$out"
        if command -v shasum >/dev/null 2>&1; then
            shasum -a 256 "$out" > "${out}.sha256"
        elif command -v sha256sum >/dev/null 2>&1; then
            sha256sum "$out" > "${out}.sha256"
        fi
        run_audit "$out"
        echo "Built: $out"
        ;;
    audit)
        apk="${2:-mobile/build/outputs/apk/debug/mobile-debug.apk}"
        run_audit "$apk"
        ;;
    *)
        echo "Usage: sh scripts/build.sh {test|api19|debug|release|audit [apk]}" >&2
        exit 2
        ;;
esac
