#!/usr/bin/env bash
# Trames: download the official Xray-core and Hysteria 2 client binaries from
# the projects' own GitHub releases, check them against the SHA-256 sums pinned
# below, and put them into jniLibs as libxray.so / libhysteria.so.
#
# To update a core: change the version, take the new sums from the release
# (Xray: <asset>.zip.dgst, line SHA2-256; Hysteria: hashes.txt), commit.
set -euo pipefail

XRAY_VERSION="v26.12.22"
HYSTERIA_VERSION="app/v2.13.0"

# abi | Xray asset | sha256 of the zip
XRAY_ASSETS=(
  "arm64-v8a|Xray-android-arm64-v8a.zip|ba5dd0993cb79f43f061cdc786d1b01bd7476782696d787b4e43388daf129373"
  "armeabi-v7a|Xray-linux-arm32-v7a.zip|e3cc6a228c80c19083cb5a4499d84c060bfa27f8273af22ef88a74ca0aa3cfe6"
  "x86_64|Xray-android-amd64.zip|f64de50be70dbb916ffc1f780e1e69f633026be41939856c6e06039c8bc1d9c3"
)
# abi | Hysteria asset | sha256 of the binary
HYSTERIA_ASSETS=(
  "arm64-v8a|hysteria-android-arm64|13d5b85cd45e11cf02847dc2b6229d6f9a20b3cb87a00b9356cf244e3bd8db84"
  "armeabi-v7a|hysteria-android-armv7|41a4c3f1f03fac5da47af33902f34dce66a3b491a59c0879a057b5899037e604"
  "x86_64|hysteria-android-amd64|093c3f7b2d8cb255bd62148e2662d9054e1bc6fb69ae57ece4665016dfcd1a03"
)

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
JNI="$ROOT/app/src/full/jniLibs"
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT

fetch() { # url out
  curl -fsSL --retry 3 --retry-delay 5 -o "$2" "$1"
}

check() { # file sha256 label
  local got
  got="$(sha256sum "$1" | cut -d' ' -f1)"
  if [ "$got" != "$2" ]; then
    echo "::error::SHA-256 mismatch for $3: expected $2, got $got"
    exit 1
  fi
  echo "OK  $3  $got"
}

for entry in "${XRAY_ASSETS[@]}"; do
  IFS='|' read -r abi asset sum <<<"$entry"
  url="https://github.com/XTLS/Xray-core/releases/download/${XRAY_VERSION}/${asset}"
  fetch "$url" "$WORK/$asset" || { echo "::error::Cannot download $url"; exit 1; }
  check "$WORK/$asset" "$sum" "Xray $XRAY_VERSION $asset"
  mkdir -p "$WORK/x-$abi" "$JNI/$abi"
  unzip -q -o "$WORK/$asset" xray -d "$WORK/x-$abi"
  install -m 755 "$WORK/x-$abi/xray" "$JNI/$abi/libxray.so"
done

for entry in "${HYSTERIA_ASSETS[@]}"; do
  IFS='|' read -r abi asset sum <<<"$entry"
  url="https://github.com/apernet/hysteria/releases/download/${HYSTERIA_VERSION//\//%2F}/${asset}"
  fetch "$url" "$WORK/$asset" || { echo "::error::Cannot download $url"; exit 1; }
  check "$WORK/$asset" "$sum" "Hysteria $HYSTERIA_VERSION $asset"
  mkdir -p "$JNI/$abi"
  install -m 755 "$WORK/$asset" "$JNI/$abi/libhysteria.so"
done

ls -l "$JNI"/*/libxray.so "$JNI"/*/libhysteria.so
