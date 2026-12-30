#!/usr/bin/env bash
# Confirm the built APK is signed and print its certificate fingerprint.
set -euo pipefail

apk_path="${1:-}"
if [ -z "$apk_path" ] || [ ! -f "$apk_path" ]; then
  echo "ERROR: Signed release APK not found: ${apk_path:-<missing path>}" >&2
  exit 1
fi

sdk_root="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
apksigner=""
if [ -n "$sdk_root" ]; then
  apksigner="$(find "$sdk_root/build-tools" -type f -name apksigner 2>/dev/null | sort -V | tail -n 1 || true)"
fi

if [ -n "$apksigner" ]; then
  echo "Verifying APK signature with $apksigner"
  "$apksigner" verify --verbose --print-certs "$apk_path"
else
  echo "apksigner not found; falling back to keytool -printcert -jarfile"
  keytool -printcert -jarfile "$apk_path"
fi
