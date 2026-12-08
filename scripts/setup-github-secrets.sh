#!/usr/bin/env sh
# Prepare local release keystore (inside gitignored .private/) and upload all required
# secrets to GitHub Actions for automated Release APK publishing.
#
# Usage:
#   sh scripts/setup-github-secrets.sh --init-keystore   # Generate .private/carplaylegacy44-release.jks if absent
#   sh scripts/setup-github-secrets.sh --upload          # Upload all 6 secrets via `gh secret set`
#   sh scripts/setup-github-secrets.sh --copy            # Interactively copy each secret to macOS clipboard (pbcopy)
set -eu

ROOT=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
PRIVATE_DIR="$ROOT/.private"
MFI_DIR="$PRIVATE_DIR/mfi/offline-mfi"
PK8_FILE="$MFI_DIR/identity.pk8"
P7B_FILE="$MFI_DIR/certificate.p7b"
SIGNING_DIR="$PRIVATE_DIR/signing"
KEYSTORE_FILE="$SIGNING_DIR/carplaylegacy44-release.jks"
SIGNING_ENV="$SIGNING_DIR/release-signing.env"

ensure_keystore() {
    mkdir -p "$PRIVATE_DIR" "$SIGNING_DIR"
    chmod 700 "$PRIVATE_DIR" "$SIGNING_DIR"
    if [ -f "$KEYSTORE_FILE" ] && [ -f "$SIGNING_ENV" ]; then
        echo "Release keystore already exists at .private/signing/carplaylegacy44-release.jks (keeping existing)."
        return 0
    fi
    if ! command -v keytool >/dev/null 2>&1; then
        echo "keytool not found in PATH; install a JDK first." >&2
        exit 1
    fi
    pass=$(openssl rand -base64 24 | tr -dc 'A-Za-z0-9' | head -c 24)
    alias="carplaylegacy44"
    keytool -genkeypair -v \
        -keystore "$KEYSTORE_FILE" \
        -storetype PKCS12 \
        -keyalg RSA \
        -keysize 2048 \
        -validity 10000 \
        -alias "$alias" \
        -storepass "$pass" \
        -keypass "$pass" \
        -dname "CN=CarPlayLegacy44, OU=OpenSource, O=CarPlayLegacy44, L=NA, ST=NA, C=US" \
        >/dev/null 2>&1
    chmod 600 "$KEYSTORE_FILE"
    cat > "$SIGNING_ENV" <<EOF
ANDROID_KEYSTORE_PATH=$KEYSTORE_FILE
ANDROID_KEYSTORE_PASSWORD=$pass
ANDROID_KEY_ALIAS=$alias
ANDROID_KEY_PASSWORD=$pass
EOF
    chmod 600 "$SIGNING_ENV"
    echo "Generated release keystore: .private/signing/carplaylegacy44-release.jks"
    echo "Saved signing credentials:  .private/signing/release-signing.env (chmod 600, gitignored)"
    echo "IMPORTANT: Back up .private/signing/ safely!"
    echo "SHA-256 certificate fingerprint:"
    keytool -list -v -keystore "$KEYSTORE_FILE" -storepass "$pass" -alias "$alias" 2>/dev/null | grep -E "SHA256:" || true
}

require_inputs() {
    if [ ! -s "$PK8_FILE" ] || [ ! -s "$P7B_FILE" ]; then
        echo "Missing MFi files in .private/mfi/offline-mfi/{identity.pk8,certificate.p7b}" >&2
        exit 1
    fi
    ensure_keystore
    # shellcheck disable=SC1090
    . "$SIGNING_ENV"
}

b64_single_line() {
    base64 < "$1" | tr -d '\r\n'
}

upload_with_gh() {
    require_inputs
    if ! command -v gh >/dev/null 2>&1; then
        echo "GitHub CLI (gh) is not installed." >&2
        echo "Install it via: brew install gh && gh auth login" >&2
        echo "Or run: sh scripts/setup-github-secrets.sh --copy" >&2
        exit 1
    fi
    if ! gh auth status >/dev/null 2>&1; then
        echo "GitHub CLI is not authenticated. Run: gh auth login" >&2
        exit 1
    fi
    echo "Uploading 6 GitHub Actions secrets to repository..."
    b64_single_line "$PK8_FILE" | gh secret set MFI_IDENTITY_PK8_BASE64
    b64_single_line "$P7B_FILE" | gh secret set MFI_CERTIFICATE_P7B_BASE64
    b64_single_line "$KEYSTORE_FILE" | gh secret set ANDROID_KEYSTORE_BASE64
    printf '%s' "$ANDROID_KEYSTORE_PASSWORD" | gh secret set ANDROID_KEYSTORE_PASSWORD
    printf '%s' "$ANDROID_KEY_ALIAS" | gh secret set ANDROID_KEY_ALIAS
    printf '%s' "$ANDROID_KEY_PASSWORD" | gh secret set ANDROID_KEY_PASSWORD
    echo "All 6 secrets uploaded successfully."
    gh secret list
}

copy_interactive() {
    require_inputs
    if ! command -v pbcopy >/dev/null 2>&1; then
        echo "pbcopy not found (macOS only). Use --upload with gh CLI instead." >&2
        exit 1
    fi
    echo "Open GitHub -> Repository Settings -> Secrets and variables -> Actions -> New repository secret"
    echo ""
    for name in \
        MFI_IDENTITY_PK8_BASE64 \
        MFI_CERTIFICATE_P7B_BASE64 \
        ANDROID_KEYSTORE_BASE64 \
        ANDROID_KEYSTORE_PASSWORD \
        ANDROID_KEY_ALIAS \
        ANDROID_KEY_PASSWORD
    do
        case "$name" in
            MFI_IDENTITY_PK8_BASE64) b64_single_line "$PK8_FILE" | pbcopy ;;
            MFI_CERTIFICATE_P7B_BASE64) b64_single_line "$P7B_FILE" | pbcopy ;;
            ANDROID_KEYSTORE_BASE64) b64_single_line "$KEYSTORE_FILE" | pbcopy ;;
            ANDROID_KEYSTORE_PASSWORD) printf '%s' "$ANDROID_KEYSTORE_PASSWORD" | pbcopy ;;
            ANDROID_KEY_ALIAS) printf '%s' "$ANDROID_KEY_ALIAS" | pbcopy ;;
            ANDROID_KEY_PASSWORD) printf '%s' "$ANDROID_KEY_PASSWORD" | pbcopy ;;
        esac
        printf 'Copied secret [%s] to clipboard. Paste it into GitHub, then press Enter...' "$name"
        read -r _
    done
    printf '' | pbcopy
    echo "Done! Clipboard cleared."
}

case "${1:-}" in
    --init-keystore)
        ensure_keystore
        ;;
    --upload)
        upload_with_gh
        ;;
    --copy)
        copy_interactive
        ;;
    *)
        echo "Usage: sh scripts/setup-github-secrets.sh {--init-keystore|--upload|--copy}" >&2
        exit 2
        ;;
esac
