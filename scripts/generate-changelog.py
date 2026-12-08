#!/usr/bin/env python3
"""Generate categorized release notes and update CHANGELOG.md for CarPlayLegacy44.

Modes:
  1. Generate GitHub Release body (combining CHANGELOG.md section, git commits since the
     previous tag, APK SHA-256 checksum, and API-19 audit summary):
       python3 scripts/generate-changelog.py --release-notes v0.1.7 \
         --apk dist/CarPlayLegacy44-0.1.7-ARMv7.apk \
         --audit dist/audit-api19.txt \
         --signing release \
         --output dist/release-notes.md

  2. Update CHANGELOG.md for a new release version (promotes [Unreleased] and merges any
     uncategorized commits since the previous v* tag):
       python3 scripts/generate-changelog.py --update-changelog 0.1.8
"""
import argparse
import datetime
import hashlib
import os
import re
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
CHANGELOG_PATH = ROOT / "CHANGELOG.md"

COMMIT_GROUPS = [
    ("Added", re.compile(r"^feat(?:\([^)]+\))?!?:\s*(.+)$", re.IGNORECASE)),
    ("Fixed", re.compile(r"^fix(?:\([^)]+\))?!?:\s*(.+)$", re.IGNORECASE)),
    ("Performance & Refactor", re.compile(r"^(?:perf|refactor)(?:\([^)]+\))?!?:\s*(.+)$", re.IGNORECASE)),
    ("Docs & CI", re.compile(r"^(?:docs|ci|build|test|chore)(?:\([^)]+\))?!?:\s*(.+)$", re.IGNORECASE)),
]


def run_git(*args: str) -> str:
    res = subprocess.run(
        ["git", *args],
        cwd=ROOT,
        stdout=subprocess.PIPE,
        stderr=subprocess.DEVNULL,
        text=True,
        check=False,
    )
    return res.stdout.strip()


def previous_tag(current_tag: str) -> str | None:
    tags = [t for t in run_git("tag", "--list", "v*", "--sort=-creatordate").splitlines() if t]
    for tag in tags:
        if tag != current_tag:
            return tag
    return None


def collect_commits(since_tag: str | None, until_ref: str = "HEAD") -> dict[str, list[str]]:
    rev_range = f"{since_tag}..{until_ref}" if since_tag else until_ref
    # Cap history when there is no previous tag so initial release notes stay concise.
    cmd = ["log", "--no-merges", "--pretty=format:%h%x09%s"]
    if not since_tag:
        cmd.extend(["-n", "20"])
    cmd.append(rev_range)
    raw = run_git(*cmd)
    grouped: dict[str, list[str]] = {
        "Added": [],
        "Fixed": [],
        "Performance & Refactor": [],
        "Docs & CI": [],
        "Other": [],
    }
    for line in raw.splitlines():
        if "\t" not in line:
            continue
        short_sha, subject = line.split("\t", 1)
        subject = subject.strip()
        if not subject or subject.lower().startswith("release v"):
            continue
        matched = False
        for group_name, pattern in COMMIT_GROUPS:
            m = pattern.match(subject)
            if m:
                grouped[group_name].append(f"- {m.group(1).strip()} (`{short_sha}`)")
                matched = True
                break
        if not matched:
            grouped["Other"].append(f"- {subject} (`{short_sha}`)")
    return {k: v for k, v in grouped.items() if v}


def extract_changelog_section(version: str) -> str | None:
    if not CHANGELOG_PATH.is_file():
        return None
    text = CHANGELOG_PATH.read_text(encoding="utf-8")
    escaped = re.escape(version)
    pattern = re.compile(
        rf"^## \[{escaped}\][^\n]*\n(.*?)(?=^## \[|\Z)",
        re.MULTILINE | re.DOTALL,
    )
    m = pattern.search(text)
    if not m:
        return None
    body = m.group(1).strip()
    body = re.sub(r"\n?---\s*$", "", body).strip()
    return body or None


def sha256_file(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(65536), b""):
            h.update(chunk)
    return h.hexdigest()


def human_size(size_bytes: int) -> str:
    return f"{size_bytes / (1024 * 1024):.2f} MB ({size_bytes:,} bytes)"


def build_release_notes(
    tag: str,
    apk_path: Path | None,
    source_archive_path: Path | None,
    audit_path: Path | None,
    signing_mode: str,
) -> str:
    version = tag.lstrip("vV")
    prev = previous_tag(tag)
    changelog_body = extract_changelog_section(version)
    unreleased_body = extract_changelog_section("Unreleased") if not changelog_body else None
    commits = collect_commits(prev, "HEAD")

    lines: list[str] = [f"# CarPlayLegacy44 {tag}", ""]

    if changelog_body:
        lines.extend(["## What's Changed", "", changelog_body, ""])
    elif unreleased_body:
        lines.extend(["## What's Changed", "", unreleased_body, ""])

    # Include commit-level summary whenever a previous v* tag defines a clean range, or as a
    # fallback when CHANGELOG.md has no entry for this release.
    if commits and (prev is not None or (not changelog_body and not unreleased_body)):
        heading = f"## Commit Summary (since `{prev}`)" if prev else "## Recent Commits"
        lines.extend([heading, ""])
        for group, items in commits.items():
            lines.append(f"### {group}")
            lines.extend(items)
            lines.append("")

    if apk_path and apk_path.is_file():
        digest = sha256_file(apk_path)
        size_str = human_size(apk_path.stat().st_size)
        signing_desc = (
            "Release keystore (supports in-place upgrades)"
            if signing_mode == "release"
            else "Fallback debug key (uninstall previous different-signed APK before installing)"
        )
        lines.extend([
            "## Release Artifact",
            "",
            "| Field | Value |",
            "|---|---|",
            f"| APK | `{apk_path.name}` |",
            "| Package ID | `com.carplaylegacy44.app` |",
            "| Target Platform | Android 4.3 / 4.4+ (`minSdk 18`, `armeabi-v7a`) |",
            f"| Size | {size_str} |",
            f"| Signing | {signing_desc} |",
            f"| SHA-256 | `{digest}` |",
            "",
        ])

    if audit_path and audit_path.is_file():
        audit_text = audit_path.read_text(encoding="utf-8").strip()
        if audit_text:
            # Keep only concise summary lines (skip noisy individual hidden class dumps if long).
            summary_lines = [
                ln for ln in audit_text.splitlines()
                if not ln.strip().startswith("hidden:")
            ]
            lines.extend([
                "## Android 4.4 (API 19) Dalvik Audit",
                "",
                "```text",
                *summary_lines,
                "```",
                "",
            ])

    commit_sha = run_git("rev-parse", "HEAD") or "unknown"
    repo_url = "https://github.com/git0x4c/CarPlayLegacy44"
    source_lines = [
        "## Source Code & Open-Source Compliance",
        "",
        f"- **Source code**: {repo_url}/tree/{tag}",
        f"- **Exact commit**: `{commit_sha}`",
    ]
    if source_archive_path and source_archive_path.is_file():
        src_sha = sha256_file(source_archive_path)
        source_lines.append(
            f"- **Corresponding Source archive**: `{source_archive_path.name}` (SHA-256: `{src_sha}`)"
        )
    else:
        source_lines.append(
            f"- **Corresponding Source archive**: {repo_url}/archive/refs/tags/{tag}.tar.gz"
        )
    source_lines.extend([
        "- **License**: GNU AGPL-3.0 (combined with GPL-3.0 components under GPL-3.0 Section 13 and Apache-2.0 / BSD-3-Clause / MIT components under their respective licenses)",
        f"- **Third-party licenses**: [THIRD_PARTY_NOTICES.md]({repo_url}/blob/{tag}/THIRD_PARTY_NOTICES.md)",
        "- **In-App Legal Notices**: Complete verbatim license texts (`AGPL-3.0`, `GPL-3.0`, `Apache-2.0`, `BSD-3-Clause`, `MIT`) and `THIRD_PARTY_NOTICES` are bundled inside the APK (`设置 → 关于 → 开源许可证与法律声明`).",
        "- **Experimental MFi Material Notice**: Public source trees and source archives contain **no** MFi credentials. Standalone Release APKs built with `DIPLAY_AUTH_ASSETS_DIR` embed experimental non-certified identity assets (`assets/offline-mfi/`) that are extractable from the APK by design and do **not** represent official Apple MFi certification. Open-source licenses cover only the source code and do not grant third-party credential redistribution rights.",
        "",
        "## Installation & Attribution",
        "",
        "- Install guide (Android 4.4.2): [docs/INSTALL-4.4.2.md](docs/INSTALL-4.4.2.md)",
        "- Car test checklist: [docs/CAR-TEST.md](docs/CAR-TEST.md)",
        "- Built on [CarLink](https://github.com/F-e-n-y-x/CarLink), "
        "[DiPlay](https://github.com/shihabal3amri/DiPlay), "
        "DiPlay Geely Android 4.3/4.4 port (`xikai6282`), "
        "[xcertplay](https://github.com/shilapi/xcertplay), and "
        "[JmDNS](https://github.com/jmdns/jmdns) — see [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).",
        "",
    ])
    lines.extend(source_lines)
    return "\n".join(lines)


def update_changelog(version: str) -> None:
    if not CHANGELOG_PATH.is_file():
        raise SystemExit(f"{CHANGELOG_PATH} does not exist")

    text = CHANGELOG_PATH.read_text(encoding="utf-8")
    if re.search(rf"^## \[{re.escape(version)}\]", text, re.MULTILINE):
        print(f"CHANGELOG.md already contains section [{version}]; leaving it intact.")
        return

    today = datetime.date.today().isoformat()
    prev = previous_tag(f"v{version}")
    unreleased = extract_changelog_section("Unreleased")
    commits = collect_commits(prev, "HEAD")

    section_lines = [f"## [{version}] - {today}", ""]
    if unreleased:
        section_lines.append(unreleased)
        section_lines.append("")
    elif commits:
        for group, items in commits.items():
            section_lines.append(f"### {group}")
            section_lines.extend(items)
            section_lines.append("")
    else:
        section_lines.extend(["### Changed", f"- Release {version}.", ""])

    new_section = "\n".join(section_lines).rstrip() + "\n\n---\n"
    unreleased_header = "## [Unreleased]"

    if unreleased_header in text:
        pattern = re.compile(
            r"^## \[Unreleased\][^\n]*\n.*?(?=^## \[|\Z)",
            re.MULTILINE | re.DOTALL,
        )
        replacement = f"## [Unreleased]\n\n---\n\n{new_section}\n"
        updated = pattern.sub(replacement, text, count=1)
    else:
        updated = f"# Changelog\n\n## [Unreleased]\n\n---\n\n{new_section}\n{text}"

    CHANGELOG_PATH.write_text(updated, encoding="utf-8")
    print(f"Updated {CHANGELOG_PATH} with section [{version}] - {today}.")


def main() -> int:
    parser = argparse.ArgumentParser(description="Generate release notes or update CHANGELOG.md")
    group = parser.add_mutually_exclusive_group(required=True)
    group.add_argument("--release-notes", metavar="TAG", help="Generate release notes for TAG (e.g. v0.1.7)")
    group.add_argument("--update-changelog", metavar="VERSION", help="Update CHANGELOG.md for VERSION (e.g. 0.1.8)")
    parser.add_argument("--apk", type=Path, help="Path to built release APK")
    parser.add_argument("--source-archive", type=Path, help="Path to Corresponding Source .tar.gz archive")
    parser.add_argument("--audit", type=Path, help="Path to audit-api19.py text output")
    parser.add_argument("--signing", default="release", choices=["release", "debug"], help="APK signing mode")
    parser.add_argument("--output", type=Path, help="Write release notes to file instead of stdout")
    args = parser.parse_args()

    if args.update_changelog:
        update_changelog(args.update_changelog.lstrip("vV"))
        return 0

    notes = build_release_notes(
        args.release_notes,
        args.apk,
        args.source_archive,
        args.audit,
        args.signing,
    )
    if args.output:
        args.output.parent.mkdir(parents=True, exist_ok=True)
        args.output.write_text(notes, encoding="utf-8")
        print(f"Wrote release notes to {args.output}")
    else:
        sys.stdout.write(notes)
    return 0


if __name__ == "__main__":
    sys.exit(main())
