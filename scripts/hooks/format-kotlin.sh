#!/usr/bin/env bash
# Claude Code PostToolUse hook: format Kotlin files after Claude edits them.
# Reads the tool-call JSON on stdin; does nothing for other files.
input="$(cat)"
file="$(printf '%s' "$input" | sed -n 's/.*"file_path"[[:space:]]*:[[:space:]]*"\([^"]*\)".*/\1/p' | head -1)"
case "$file" in
  *.kt | *.kts) ;;
  *) exit 0 ;;
esac

cd "$(dirname "$0")/../../android" || exit 0
if ! output="$(./gradlew spotlessApply -q 2>&1)"; then
  printf '%s\n' "$output" >&2
  exit 2 # shown to Claude: violations that ktlint cannot fix by itself
fi
