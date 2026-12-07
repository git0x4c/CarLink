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

- **No MFi credentials in Git**: Source builds and CI builds contain no CarPlay accessory identity (`rejectBundledCredentials` enforces this at build time). Offline MFi assets are supplied locally by the builder via `DIPLAY_AUTH_ASSETS_DIR` and are never committed to the repository.
- **Diagnostic reports**: `LegacyDiagnosticExport` redacts SSIDs, passphrases, and hardware/MAC addresses before writing a report, but reports still describe device models, Android build strings, and connection timelines. Review exported `.txt` files before posting them publicly.
