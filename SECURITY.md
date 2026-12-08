# Security Policy

## Supported Versions

Security fixes are applied to the active development branch and the latest tagged release of **CarPlayLegacy44**.

## Reporting a Vulnerability

Please **do not** open a public GitHub issue for security vulnerabilities.
Instead, use GitHub's private vulnerability reporting (**Security → Advisories → Report a vulnerability**) on this repository, or open a minimal issue requesting a private contact channel without sharing exploit details.

Please include:
- CarPlayLegacy44 version and commit hash;
- Head unit model, Android version (e.g., Android 4.4.2 / API 19), and iPhone/iOS version;
- Clear reproduction steps and impact;
- Do **not** include Wi-Fi passphrases, hotspot passwords, private keys, or personal data.

## Known & Intended Behavior

- **No MFi credentials in Git (and binary extractability notice)**: Source builds, source archives, and CI builds contain no CarPlay accessory identity (`scripts/check_public_tree.py` and `rejectBundledCredentials` enforce this). Any standalone APK built with `DIPLAY_AUTH_ASSETS_DIR` embeds those files in `assets/offline-mfi/`, where anyone with the APK can extract them (R8 does not encrypt APK assets). Treat any such material strictly as experimental non-certified identity, never as a personal secret, and verify your right to use/distribute it independently of open-source licenses.
- **Diagnostic reports**: `LegacyDiagnosticExport` redacts SSIDs, passphrases, and hardware/MAC addresses before writing a report, but reports still describe device models, Android build strings, and connection timelines. Review exported `.txt` files before posting them publicly.
