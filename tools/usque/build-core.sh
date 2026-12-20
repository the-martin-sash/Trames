#!/usr/bin/env bash
# Trames: build usque (Cloudflare WARP over MASQUE, MIT, github.com/Diniboy1123/usque)
# from a pinned commit as a static Linux executable per ABI and place it into
# jniLibs as libusque.so, next to the other cores. Dependencies are verified
# against usque's own go.sum.
set -euo pipefail
USQUE_VERSION="v5.0.0"
USQUE_COMMIT="671805cc9fd54748ace416710c886d556fb33bd0"
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
JNI="$ROOT/app/src/full/jniLibs"
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT
git -c advice.detachedHead=false clone -q https://github.com/Diniboy1123/usque.git "$WORK/usque"
cd "$WORK/usque"
git checkout -q "$USQUE_COMMIT"
test "$(git rev-parse HEAD)" = "$USQUE_COMMIT"
export GOTOOLCHAIN=auto GOFLAGS=-mod=readonly
go mod download
go mod verify
build() { # abi goarch [goarm]
  mkdir -p "$JNI/$1"
  CGO_ENABLED=0 GOOS=linux GOARCH="$2" GOARM="${3:-}" \
    go build -trimpath -ldflags "-s -w -buildid= -X github.com/Diniboy1123/usque/cmd.version=$USQUE_VERSION" \
    -o "$JNI/$1/libusque.so" .
  echo "built usque $USQUE_VERSION $1: $(stat -c %s "$JNI/$1/libusque.so") bytes"
}
build arm64-v8a arm64
build armeabi-v7a arm 7
build x86_64 amd64
