#!/usr/bin/env bash
set -Eeuo pipefail

APK_PATH="${1:-android/runtime-compat-poc/app/build/outputs/apk/debug/app-debug.apk}"
BUILD_TOOLS_VERSION="${ANDROID_BUILD_TOOLS_VERSION:-35.0.0}"
SDK_ROOT="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"

fail() {
  printf 'LiteRT-LM APK verification failed: %s\n' "$1" >&2
  exit 1
}

[[ -f "$APK_PATH" ]] || fail "APK not found: $APK_PATH"
[[ -n "$SDK_ROOT" ]] || fail "ANDROID_SDK_ROOT or ANDROID_HOME is not set"

AAPT="$SDK_ROOT/build-tools/$BUILD_TOOLS_VERSION/aapt"
[[ -x "$AAPT" ]] || fail "aapt not found or not executable: $AAPT"
command -v unzip >/dev/null 2>&1 || fail "unzip is required"

BADGING="$("$AAPT" dump badging "$APK_PATH")"
grep -Fq "package: name='com.vyronai.runtimepoc'" <<<"$BADGING" ||
  fail "unexpected application ID"
grep -Fq "sdkVersion:'26'" <<<"$BADGING" ||
  fail "merged APK minimum SDK is not 26"
grep -Fq "targetSdkVersion:'35'" <<<"$BADGING" ||
  fail "merged APK target SDK is not 35"

PERMISSIONS="$("$AAPT" dump permissions "$APK_PATH")"
if grep -Fq "android.permission.INTERNET" <<<"$PERMISSIONS"; then
  fail "merged APK unexpectedly requests INTERNET permission"
fi

mapfile -t APK_ENTRIES < <(unzip -Z1 "$APK_PATH")
mapfile -t NATIVE_LIBRARIES < <(
  printf '%s\n' "${APK_ENTRIES[@]}" |
    awk '/^lib\/[^/]+\/[^/]+\.so$/ { print }' |
    sort
)

(("${#NATIVE_LIBRARIES[@]}" > 0)) ||
  fail "LiteRT-LM APK contains no native shared libraries"

for library in "${NATIVE_LIBRARIES[@]}"; do
  [[ "$library" == lib/arm64-v8a/* ]] ||
    fail "unexpected non-ARM64 native library: $library"
done

if printf '%s\n' "${APK_ENTRIES[@]}" |
  grep -Eiq '(^|/)[^/]+\.(litertlm|gguf|tflite)$'; then
  fail "compatibility APK unexpectedly bundles a model file"
fi

printf 'LiteRT-LM compatibility APK verification: PASS\n'
printf 'APK: %s\n' "$APK_PATH"
printf 'Application ID: com.vyronai.runtimepoc\n'
printf 'Minimum SDK: 26\nTarget SDK: 35\n'
printf 'INTERNET permission: absent\n'
printf 'Native libraries (%d):\n' "${#NATIVE_LIBRARIES[@]}"
printf '  %s\n' "${NATIVE_LIBRARIES[@]}"
printf 'Bundled model files: none\n'
