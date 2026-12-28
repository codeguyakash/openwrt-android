#!/usr/bin/env bash
set -euo pipefail

if [ $# -lt 1 ]; then
  echo "Usage: $0 <version> [summary]"
  echo "Example: $0 2.2.0 \"Add guest Wi-Fi support\""
  exit 1
fi

VERSION="${1#v}"
SUMMARY="${2:-}"
TAG="v${VERSION}"
TODAY="$(date +%Y-%m-%d)"

if ! [[ "$VERSION" =~ ^[0-9]+\.[0-9]+(\.[0-9]+)?$ ]]; then
  echo "Error: Version must be X.Y or X.Y.Z (got: $VERSION)"
  exit 1
fi

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR"

if [ -n "$(git status --porcelain)" ]; then
  echo "Error: Working tree is not clean. Commit or stash your changes first."
  exit 1
fi

if git rev-parse "$TAG" >/dev/null 2>&1; then
  echo "Error: Tag $TAG already exists."
  exit 1
fi

GRADLE_FILE="app/build.gradle.kts"
CURRENT_CODE="$(sed -n 's/.*versionCode = \([0-9]*\).*/\1/p' "$GRADLE_FILE" | head -n 1)"
if [ -z "$CURRENT_CODE" ]; then
  echo "Error: Could not read versionCode from $GRADLE_FILE"
  exit 1
fi
NEW_CODE=$((CURRENT_CODE + 1))

# Update versionCode and versionName in app/build.gradle.kts
sed -i.bak -E "s/versionCode = [0-9]+/versionCode = ${NEW_CODE}/" "$GRADLE_FILE"
sed -i.bak -E "s/versionName = \"[^\"]*\"/versionName = \"${VERSION}\"/" "$GRADLE_FILE"
rm -f "${GRADLE_FILE}.bak"

# Build changelog entry from commits since last tag (or summary)
LAST_TAG="$(git describe --tags --abbrev=0 2>/dev/null || true)"
if [ -n "$SUMMARY" ]; then
  CHANGES="- ${SUMMARY}"
elif [ -n "$LAST_TAG" ]; then
  CHANGES="$(git log "${LAST_TAG}..HEAD" --pretty=format:"- %s" || true)"
else
  CHANGES="$(git log -n 15 --pretty=format:"- %s" || true)"
fi
[ -z "$CHANGES" ] && CHANGES="- Maintenance release"

TMP_CHANGELOG="$(mktemp)"
awk -v ver="$VERSION" -v dt="$TODAY" -v chg="$CHANGES" '
  /^## \[Unreleased\]/ {
    print
    print ""
    print "## [" ver "] - " dt
    print ""
    print "### Changed"
    print chg
    inserted=1
    next
  }
  { print }
  END {
    if (!inserted) {
      print ""
      print "## [" ver "] - " dt
      print chg
    }
  }
' CHANGELOG.md > "$TMP_CHANGELOG"
mv "$TMP_CHANGELOG" CHANGELOG.md

echo "Running unit tests..."
./gradlew testDebugUnitTest --no-daemon

git add "$GRADLE_FILE" CHANGELOG.md
git commit -m "chore(release): ${TAG}"
git tag -a "$TAG" -m "Release ${TAG}"

echo "Pushing commit and tag ${TAG}..."
git push origin HEAD
git push origin "$TAG"

echo "Done! GitHub Actions will build and publish Release ${TAG}."
