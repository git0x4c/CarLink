#!/usr/bin/env python3
"""Verify open-source license compliance for CarPlayLegacy44 (source tree and optional APK).

Checks:
  1. Root LICENSE (GNU AGPL-3.0) and all required files in LICENSES/ exist and are non-empty.
  2. THIRD_PARTY_NOTICES.md names every upstream codebase and runtime dependency.
  3. Every modified Apache-2.0 file in jmdns/ carries a prominent Section 4(b) modification notice.
  4. When --apk is given, verifies the APK embeds all required verbatim license texts and notices
     under assets/licenses/ for offline in-app display and binary redistribution compliance.
"""
import argparse
import re
import sys
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]

GRADLE_BUILD_FILES = [
    "mobile/build.gradle.kts",
    "common/build.gradle.kts",
    "shared/build.gradle",
    "jmdns/build.gradle",
]

RUNTIME_DEP_RE = re.compile(
    r'^\s*(?:implementation|api)\s*\(?\s*["\']([a-zA-Z0-9._-]+:[a-zA-Z0-9._-]+):([^"\']+)["\']',
    re.MULTILINE,
)

REQUIRED_LICENSE_FILES = [
    "AGPL-3.0.txt",
    "GPL-3.0.txt",
    "Apache-2.0.txt",
    "BSD-3-Clause-Concentus.txt",
    "MIT-BouncyCastle.txt",
    "MIT-SLF4J.txt",
]

REQUIRED_NOTICES_KEYWORDS = [
    "CarLink",
    "F-e-n-y-x",
    "DiPlay",
    "shihabal3amri",
    "xikai6282",
    "xcertplay",
    "shilapi",
    "JmDNS",
    "Concentus",
    "Bouncy Castle",
    "SLF4J",
    "AndroidX",
]

MODIFIED_JMDNS_FILES = [
    "jmdns/src/main/java/javax/jmdns/impl/JmDNSImpl.java",
    "jmdns/src/main/java/javax/jmdns/impl/DNSRecord.java",
    "jmdns/src/main/java/javax/jmdns/impl/SocketListener.java",
    "jmdns/src/main/java/javax/jmdns/impl/DNSIncoming.java",
    "jmdns/src/main/java/javax/jmdns/impl/DNSCache.java",
]


def check_source_tree() -> list[str]:
    errors: list[str] = []

    root_license = ROOT / "LICENSE"
    if not root_license.is_file() or "GNU AFFERO GENERAL PUBLIC LICENSE" not in root_license.read_text(encoding="utf-8"):
        errors.append("Root LICENSE missing or does not contain GNU AGPL-3.0 text")

    licenses_dir = ROOT / "LICENSES"
    for name in REQUIRED_LICENSE_FILES:
        path = licenses_dir / name
        if not path.is_file() or path.stat().st_size < 200:
            errors.append(f"Missing or incomplete license text: LICENSES/{name}")

    agpl_copy = licenses_dir / "AGPL-3.0.txt"
    if root_license.is_file() and agpl_copy.is_file():
        if root_license.read_bytes() != agpl_copy.read_bytes():
            errors.append("LICENSES/AGPL-3.0.txt differs from root LICENSE")

    notices = ROOT / "THIRD_PARTY_NOTICES.md"
    if not notices.is_file():
        errors.append("Missing THIRD_PARTY_NOTICES.md")
    else:
        text = notices.read_text(encoding="utf-8")
        for kw in REQUIRED_NOTICES_KEYWORDS:
            if kw not in text:
                errors.append(f"THIRD_PARTY_NOTICES.md missing required attribution keyword: {kw}")
        if "GPL-3.0 Section 13" not in text:
            errors.append("THIRD_PARTY_NOTICES.md must cite GPL-3.0 Section 13 for AGPL/GPL combination")

        # Verify every declared runtime Maven dependency in Gradle build files is documented.
        for rel in GRADLE_BUILD_FILES:
            build_path = ROOT / rel
            if not build_path.is_file():
                continue
            for match in RUNTIME_DEP_RE.finditer(build_path.read_text(encoding="utf-8")):
                coord, version = match.group(1), match.group(2)
                group, artifact = coord.split(":", 1)
                # Allow grouped notation like androidx.media3:media3-{exoplayer,exoplayer-hls,ui}:1.11.1
                grouped_ok = (
                    group == "androidx.media3"
                    and artifact.startswith("media3-")
                    and "androidx.media3:media3-" in text
                    and artifact.removeprefix("media3-") in text
                )
                if f"{coord}:{version}" not in text and not grouped_ok:
                    errors.append(
                        f"Runtime Gradle dependency {coord}:{version} (in {rel}) is not documented in THIRD_PARTY_NOTICES.md"
                    )

    jmdns_meta_license = ROOT / "jmdns/src/main/resources/META-INF/LICENSE"
    if not jmdns_meta_license.is_file():
        errors.append("Missing jmdns/src/main/resources/META-INF/LICENSE (Apache-2.0)")

    for rel in MODIFIED_JMDNS_FILES:
        path = ROOT / rel
        if not path.is_file():
            errors.append(f"Expected modified JmDNS file missing: {rel}")
            continue
        header = "\n".join(path.read_text(encoding="utf-8").splitlines()[:30])
        if "Notice of modifications (Apache-2.0 Section 4(b))" not in header:
            errors.append(f"Missing Apache-2.0 Section 4(b) modification notice in {rel}")

    return errors


def check_apk(apk_path: Path) -> list[str]:
    errors: list[str] = []
    if not apk_path.is_file():
        return [f"APK not found: {apk_path}"]

    required_entries = [f"assets/licenses/{name}" for name in REQUIRED_LICENSE_FILES] + [
        "assets/licenses/THIRD_PARTY_NOTICES.txt",
    ]
    with zipfile.ZipFile(apk_path) as zf:
        names = set(zf.namelist())
        for entry in required_entries:
            if entry not in names:
                errors.append(f"APK missing required bundled license/notice: {entry}")
            elif zf.getinfo(entry).file_size < 200:
                errors.append(f"APK bundled license/notice is unexpectedly small: {entry}")
    return errors


def main() -> int:
    parser = argparse.ArgumentParser(description="Verify open-source license compliance")
    parser.add_argument("--apk", type=Path, help="Optional APK to verify bundled assets/licenses/")
    args = parser.parse_args()

    errors = check_source_tree()
    if args.apk:
        errors.extend(check_apk(args.apk))

    if errors:
        sys.stderr.write("Open-source compliance check FAILED:\n")
        for err in errors:
            sys.stderr.write(f"  - {err}\n")
        return 1

    scope = f"source tree + APK ({args.apk})" if args.apk else "source tree"
    print(f"Open-source compliance check PASSED ({scope}).")
    return 0


if __name__ == "__main__":
    sys.exit(main())
