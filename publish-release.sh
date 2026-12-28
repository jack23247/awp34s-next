#!/bin/sh
# Build the signed release APK and publish it as a GitHub release.
#
# Usage: ./publish-release.sh [tag]
#   tag defaults to the versionName in app/build.gradle (e.g. 1.0.0-rc1).
#   The tag is created on HEAD when it does not exist yet.
#
# Requirements: signing material as for ./build-signed, the gh CLI
# authenticated (gh auth login), network access.
set -eu
cd "$(dirname "$0")"

TAG=${1:-$(sed -n 's/.*versionName "\([^"]*\)".*/\1/p' app/build.gradle)}
if [ -z "$TAG" ]; then
    echo "error: no versionName in app/build.gradle; pass a tag explicitly" >&2
    exit 1
fi

if [ -n "$(git status --porcelain)" ]; then
    echo "error: working tree not clean — commit first so the release" >&2
    echo "       matches the tagged commit" >&2
    exit 1
fi

./build-signed --console=plain

if ! git rev-parse -q --verify "refs/tags/$TAG" >/dev/null; then
    git tag "$TAG"
fi

PREV=$(git describe --tags --abbrev=0 "$TAG^" 2>/dev/null || true)
NOTES=$(mktemp)
trap 'rm -f "$NOTES"' EXIT
./release-notes.sh "$PREV" "$TAG" > "$NOTES"

APK=app/build/outputs/apk/release/app-release.apk
# Push the tag first: gh release create would otherwise create a missing
# tag from the default branch tip instead of our tagged commit
git push origin "$TAG"
gh release create "$TAG" "$APK#awp34s-$TAG.apk" \
    --title "$TAG" --notes-file "$NOTES" --latest

echo "Published: https://github.com/jack23247/awp34s/releases/tag/$TAG"