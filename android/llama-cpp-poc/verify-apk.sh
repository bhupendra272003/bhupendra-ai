#!/usr/bin/env bash
set -euo pipefail

: "${ANDROID_SDK_ROOT:?ANDROID_SDK_ROOT must be set by setup-android}"
APK="android/llama-cpp-poc/probe-app/app/build/outputs/apk/debug/app-debug.apk"
AAPT="${ANDROID_SDK_ROOT}/build-tools/35.0.0/aapt"

test -s "$APK"
test -x "$AAPT"

BADGING=$("$AAPT" dump badging "$APK")
grep -q "^package: name='com.vyronai.llamacpp.probe'" <<< "$BADGING"
grep -q "^sdkVersion:'28'" <<< "$BADGING"
grep -q "^targetSdkVersion:'35'" <<< "$BADGING"

PERMISSIONS=$("$AAPT" dump permissions "$APK")
if grep -q "android.permission.INTERNET" <<< "$PERMISSIONS"; then
  echo "Merged diagnostic APK unexpectedly requests INTERNET permission" >&2
  exit 1
fi

mapfile -t APK_LIBS < <(unzip -Z1 "$APK" | grep -E '^lib/arm64-v8a/[^/]+[.]so$' | sort)
test "${#APK_LIBS[@]}" -eq 5
APK_ABIS=$(unzip -Z1 "$APK" | awk -F/ '$1 == "lib" && NF >= 3 { print $2 }' | sort -u)
test "$APK_ABIS" = "arm64-v8a"

for expected in libggml-base.so libggml-cpu.so libggml.so libllama.so libvyron_llama_jni.so; do
  grep -Fxq "lib/arm64-v8a/$expected" <(printf '%s\n' "${APK_LIBS[@]}")
done

printf "Verified APK: %s\n" "$APK"
printf "Native ABI: %s\n" "$APK_ABIS"
printf "Packaged libraries:\n%s\n" "${APK_LIBS[*]}"
