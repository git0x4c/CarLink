#!/usr/bin/env sh
# Bump version, update CHANGELOG.md, commit, tag v<version>, and optionally push to trigger
# GitHub Actions automated Release publishing.
#
# Usage:
#   sh scripts/release.sh 0.1.8              # Bump version, update CHANGELOG, commit & tag v0.1.8
#   sh scripts/release.sh 0.1.8 --push       # Same, and push branch + tag v0.1.8 to origin
set -eu

ROOT=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
cd "$ROOT"

VERSION="${1:-}"
PUSH_FLAG="${2:-}"

if [ -z "$VERSION" ]; then
    echo "Usage: sh scripts/release.sh <version> [--push]" >&2
    echo "Example: sh scripts/release.sh 0.1.8 --push" >&2
    exit 2
fi

VERSION=$(printf '%s' "$VERSION" | sed 's/^[vV]//')
TAG="v${VERSION}"

if ! printf '%s' "$VERSION" | grep -Eq '^[0-9]+\.[0-9]+\.[0-9]+([-.][0-9A-Za-z.]+)?$'; then
    echo "Invalid semantic version: $VERSION" >&2
    exit 2
fi

if [ -n "$(git status --porcelain)" ]; then
    echo "Working tree is not clean. Commit or stash changes before running scripts/release.sh." >&2
    exit 1
fi

if git rev-parse "$TAG" >/dev/null 2>&1; then
    echo "Git tag $TAG already exists." >&2
    exit 1
fi

python3 scripts/check_public_tree.py

CUR_VERSION=$(awk -F'"' '/versionName =/ {print $2; exit}' mobile/build.gradle.kts)
CUR_CODE=$(awk '/versionCode =/ {print $3; exit}' mobile/build.gradle.kts)

if [ "$CUR_VERSION" != "$VERSION" ]; then
    NEXT_CODE=$((CUR_CODE + 1))
    python3 - "$VERSION" "$NEXT_CODE" <<'PY'
import re, sys
from pathlib import Path

ver, code = sys.argv[1], sys.argv[2]
p = Path("mobile/build.gradle.kts")
s = p.read_text(encoding="utf-8")
s = re.sub(r"versionCode = \d+", f"versionCode = {code}", s, count=1)
s = re.sub(r'versionName = "[^"]+"', f'versionName = "{ver}"', s, count=1)
p.write_text(s, encoding="utf-8")
print(f"Updated mobile/build.gradle.kts: versionName={ver}, versionCode={code}")
PY
else
    echo "mobile/build.gradle.kts is already at versionName=$VERSION (versionCode=$CUR_CODE)."
fi

python3 scripts/generate-changelog.py --update-changelog "$VERSION"

if [ -n "$(git status --porcelain mobile/build.gradle.kts CHANGELOG.md)" ]; then
    git add mobile/build.gradle.kts CHANGELOG.md
    git commit -m "Release ${TAG}"
fi

git tag -a "$TAG" -m "CarPlayLegacy44 ${TAG}"
echo "Created tag ${TAG}."

if [ "$PUSH_FLAG" = "--push" ]; then
    BRANCH=$(git branch --show-current)
    git push origin "$BRANCH"
    git push origin "$TAG"
    echo "Pushed ${BRANCH} and ${TAG}. GitHub Actions Release workflow is now triggered."
else
    BRANCH=$(git branch --show-current)
    echo "Next step to trigger GitHub Actions Release:"
    echo "  git push origin ${BRANCH} && git push origin ${TAG}"
fi
