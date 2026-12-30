#!/usr/bin/env bash
# Decode the persistent release keystore from GitHub Actions secrets.
# Fails loudly if any required secret is missing so CI never publishes a
# differently signed APK.
set -euo pipefail

missing=()
for name in KEYSTORE_BASE64 KEYSTORE_PASSWORD KEY_ALIAS KEY_PASSWORD; do
  if [ -z "${!name:-}" ]; then
    missing+=("$name")
  fi
done

if [ "${#missing[@]}" -ne 0 ]; then
  echo "ERROR: Missing GitHub Actions repository secrets required to sign the release APK:" >&2
  printf '  - %s\n' "${missing[@]}" >&2
  echo "Add KEYSTORE_BASE64, KEYSTORE_PASSWORD, KEY_ALIAS, and KEY_PASSWORD in the repository settings." >&2
  echo "Refusing to build or publish an APK signed with a different key." >&2
  exit 1
fi

keystore_path="${RUNNER_TEMP:-${TMPDIR:-/tmp}}/lemesh-horizon-release.jks"
umask 077
printf '%s' "$KEYSTORE_BASE64" | base64 -d > "$keystore_path"
chmod 600 "$keystore_path"

if [ ! -s "$keystore_path" ]; then
  echo "ERROR: KEYSTORE_BASE64 did not decode to a keystore file." >&2
  exit 1
fi

if ! keytool -list -keystore "$keystore_path" -storepass "$KEYSTORE_PASSWORD" -alias "$KEY_ALIAS" >/dev/null; then
  echo "ERROR: The decoded keystore could not be opened with KEYSTORE_PASSWORD / KEY_ALIAS." >&2
  echo "Check that the repository secrets match the persistent release keystore." >&2
  exit 1
fi

version_code=$((1000 + ${GITHUB_RUN_NUMBER:-0}))

{
  echo "KEYSTORE_PATH=${keystore_path}"
  echo "STORE_PASSWORD=${KEYSTORE_PASSWORD}"
  echo "KEY_ALIAS=${KEY_ALIAS}"
  echo "KEY_PASSWORD=${KEY_PASSWORD}"
  echo "REQUIRE_RELEASE_SIGNING=true"
  echo "VERSION_CODE=${version_code}"
} >> "${GITHUB_ENV}"

echo "Release signing is configured with the persistent keystore."
echo "VERSION_CODE=${version_code}"
