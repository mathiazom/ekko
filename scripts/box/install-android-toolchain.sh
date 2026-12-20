#!/usr/bin/env bash
# Installs the Android SDK and Gradle settings in the Foldyard box. Idempotent.
# Runs as root in the box, once per fresh box (see [[box.tools]] in foldyard.toml).
set -euo pipefail

repo="$(git -C "$(dirname "$0")" rev-parse --show-toplevel)"
sdk=/opt/android-sdk
cmdline_tools_zip=commandlinetools-linux-14742923_latest.zip

# Google ships build-tools (aapt2, d8, ...) for x86_64 Linux only; the box is arm64.
# The box already runs x86_64 binaries through qemu, but needs the amd64 libc to do it.
# See docs/architecture.md#the-android-sdk-runs-under-x86_64-emulation-in-the-sandbox
dpkg --add-architecture amd64
apt-get update -qq
apt-get install -y -qq libc6:amd64 libstdc++6:amd64 zlib1g:amd64

if [ ! -x "$sdk/cmdline-tools/latest/bin/sdkmanager" ]; then
  tmp="$(mktemp -d)"
  curl -fsS -o "$tmp/clt.zip" "https://dl.google.com/android/repository/$cmdline_tools_zip"
  mkdir -p "$sdk/cmdline-tools"
  unzip -q "$tmp/clt.zip" -d "$tmp"
  rm -rf "$sdk/cmdline-tools/latest"
  mv "$tmp/cmdline-tools" "$sdk/cmdline-tools/latest"
  rm -rf "$tmp"
fi
yes | "$sdk/cmdline-tools/latest/bin/sdkmanager" --licenses >/dev/null || true
"$sdk/cmdline-tools/latest/bin/sdkmanager" "platforms;android-37.2" "build-tools;37.0.0"

# Gradle is a JVM program and ignores https_proxy, so hand it the box's proxy.
# Directories inside the repo are moved under android/.sandbox/ so Android Studio on the host
# never shares them with the box. The user home is not mounted, so it is already separate.
proxy="${https_proxy:-}"
mkdir -p /root/.gradle
{
  if [ -n "$proxy" ]; then
    host="${proxy#*://}"; host="${host%%:*}"
    port="${proxy##*:}"; port="${port%/}"
    for scheme in http https; do
      echo "systemProp.$scheme.proxyHost=$host"
      echo "systemProp.$scheme.proxyPort=$port"
      echo "systemProp.$scheme.nonProxyHosts=localhost|127.0.0.1"
    done
  fi
  echo "org.gradle.projectcachedir=$repo/android/.sandbox/gradle"
  echo "kotlin.project.persistent.dir=$repo/android/.sandbox/kotlin"
} > /root/.gradle/gradle.properties
