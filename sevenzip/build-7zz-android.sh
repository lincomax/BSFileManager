#!/usr/bin/env bash
# Builds the official 7-Zip console program (7zz) for Android and puts it in
# app/src/main/jniLibs/<abi>/lib7zz.so, so Android installs it as an executable.
# Usage: ANDROID_NDK_HOME=... sevenzip/build-7zz-android.sh [abi ...]
set -euo pipefail

SEVENZIP_TAG=26.06
SEVENZIP_COMMIT=d3296e39e1f1f92c7b41c0c3848e65640428d42d
API=24

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
OUT="${OUT:-$ROOT/app/src/main/jniLibs}"
WORK="${WORK:-$ROOT/build/7zz}"
ABIS=("$@")
[ ${#ABIS[@]} -eq 0 ] && ABIS=(arm64-v8a armeabi-v7a x86_64)

: "${ANDROID_NDK_HOME:?Set ANDROID_NDK_HOME}"
TC="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin"

SRC="$WORK/src-$SEVENZIP_TAG"
if [ ! -d "$SRC/.git" ]; then
  rm -rf "$SRC"
  git clone -q --depth 1 --branch "$SEVENZIP_TAG" https://github.com/ip7z/7zip "$SRC"
fi
actual="$(git -C "$SRC" rev-parse HEAD)"
if [ "$actual" != "$SEVENZIP_COMMIT" ]; then
  echo "7-Zip $SEVENZIP_TAG is $actual, expected $SEVENZIP_COMMIT" >&2
  exit 1
fi

for abi in "${ABIS[@]}"; do
  case "$abi" in
    arm64-v8a)   triple=aarch64-linux-android ;;
    armeabi-v7a) triple=armv7a-linux-androideabi ;;
    x86_64)      triple=x86_64-linux-android ;;
    x86)         triple=i686-linux-android ;;
    *) echo "Unknown ABI $abi" >&2; exit 1 ;;
  esac
  obj="b/android_$abi"
  make -C "$SRC/CPP/7zip/Bundles/Alone2" -f ../../cmpl_clang.mak -j"$(nproc)" \
    CROSS_COMPILE="$TC/${triple}${API}-" \
    O="$obj" \
    CFLAGS_WARN_WALL="-Wall" \
    CFLAGS_WARN="" \
    LDFLAGS_STATIC_3="-static-libstdc++" \
    LIB2="-ldl"
  mkdir -p "$OUT/$abi"
  "$TC/llvm-strip" -o "$OUT/$abi/lib7zz.so" "$SRC/CPP/7zip/Bundles/Alone2/$obj/7zz"
  echo "Built $OUT/$abi/lib7zz.so"
done
