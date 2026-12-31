#!/usr/bin/env bash
# Runs on the developer's computer: tags main with the next version and pushes the tag, which
# makes .github/workflows/release.yml build and publish the APK.
#
#   scripts/release.sh          # v0.2.0 -> v0.2.1
#   scripts/release.sh minor    # v0.2.0 -> v0.3.0
#   scripts/release.sh major    # v0.2.0 -> v1.0.0
set -euo pipefail

cd "$(dirname "$0")/.."
part="${1:-patch}"

die() {
  echo "$1" >&2
  exit 1
}

[ "$(git branch --show-current)" = main ] || die "Not on main."
[ -z "$(git status --porcelain)" ] || die "There are uncommitted changes."
git fetch --quiet --tags origin main
[ "$(git rev-parse HEAD)" = "$(git rev-parse origin/main)" ] || die "main and origin/main differ."

last="$(git tag --list 'v*' --sort=-v:refname | head -n 1)"
IFS=. read -r major minor patch <<<"${last#v}"
major=${major:-0} minor=${minor:-0} patch=${patch:-0}

case "$part" in
  major) next="v$((major + 1)).0.0" ;;
  minor) next="v$major.$((minor + 1)).0" ;;
  patch) next="v$major.$minor.$((patch + 1))" ;;
  *) die "Usage: scripts/release.sh [patch|minor|major]" ;;
esac

read -rp "Release $next (after ${last:-nothing})? [y/N] " answer
[ "$answer" = y ] || die "Nothing released."

git tag "$next"
git push origin "$next"
