#!/usr/bin/env bash
# Builds the PRoot executables that HeroesGPT ships in app/src/main/jniLibs/<abi>/ from source:
#   libproot.so          PRoot (Termux's fork), statically linked with talloc
#   libproot-loader.so   PRoot's loader, kept as its own file (LinuxSandbox passes PROOT_LOADER)
#
# Sources:
#   PRoot   https://github.com/termux/proot at tag v$PROOT_VERSION (cloned here, commit recorded)
#   talloc  2.5.0: talloc.c, talloc.h and lib/replace/replace.h in third_party/proot/talloc,
#           with talloc-config.h standing in for its waf configure step
#
# The recipe follows native/build.sh of the Buddy project (Apache-2.0,
# https://github.com/ghorbelhamdi/buddy-android), extended to the four Android ABIs and to a
# static talloc. Needs ANDROID_NDK_HOME.
set -euo pipefail
cd "$(dirname "$0")"
HERE=$PWD
ROOT=$HERE/../..
API=${API:-26}                       # the app's minSdk
PROOT_VERSION=${PROOT_VERSION:-5.1.107.105}
WORK=${WORK:-$HERE/.build}
OUT_BASE=$ROOT/app/src/main/jniLibs

[[ -n "${ANDROID_NDK_HOME:-}" ]] || { echo "ANDROID_NDK_HOME is not set" >&2; exit 1; }
BIN=$(echo "$ANDROID_NDK_HOME"/toolchains/llvm/prebuilt/*/bin)
STRIP=$BIN/llvm-strip OBJCOPY=$BIN/llvm-objcopy OBJDUMP=$BIN/llvm-objdump AR=$BIN/llvm-ar
LDPAGE=-Wl,-z,max-page-size=16384

rm -rf "$WORK"
mkdir -p "$WORK"
git clone --quiet --depth 1 --branch "v$PROOT_VERSION" https://github.com/termux/proot "$WORK/proot-src"
PROOT_COMMIT=$(git -C "$WORK/proot-src" rev-parse HEAD)
echo "PRoot v$PROOT_VERSION commit $PROOT_COMMIT"
rm -rf "$WORK/proot-src/.git"
# One source file gets string.h only through Termux's headers, so it is added for the NDK.
sed -i '1i #include <string.h>' "$WORK/proot-src/src/extension/ashmem_memfd/ashmem_memfd.c"

build_abi() { # <android abi> <clang target>
  local abi=$1 target=$2
  local W=$WORK/$abi
  local OUT=$OUT_BASE/$abi
  mkdir -p "$W/lib" "$W/include" "$OUT"
  local CC="$BIN/clang --target=$target$API -ffile-prefix-map=$WORK=. -ffile-prefix-map=$HERE=third_party/proot"

  # talloc: one source file, linked statically into proot.
  cp "$HERE/talloc-config.h" "$W/config.h"
  $CC -fPIC -O2 -fvisibility=hidden -D__STDC_WANT_LIB_EXT1__=1 -D_GNU_SOURCE \
    -I"$W" -I"$HERE/talloc" -I"$HERE/talloc/lib/replace" -c "$HERE/talloc/talloc.c" -o "$W/talloc.o"
  "$AR" rcs "$W/lib/libtalloc.a" "$W/talloc.o"
  cp "$HERE/talloc/talloc.h" "$W/include/"

  cp -r "$WORK/proot-src" "$W/proot"
  CPPFLAGS="-I$W/include -DARG_MAX=131072 -DVERSION=\\\"$PROOT_VERSION\\\"" \
  LDFLAGS="-L$W/lib $LDPAGE" LOADER_LDFLAGS="$LDPAGE" \
    make -s -C "$W/proot/src" proot loader/loader \
    GIT=false CC="$CC" LD="$CC" STRIP="$STRIP" OBJCOPY="$OBJCOPY" OBJDUMP="$OBJDUMP" HAS_LOADER_32BIT= \
    PROOT_UNBUNDLE_LOADER=/nonexistent

  $STRIP --strip-unneeded "$W/proot/src/proot"
  $STRIP "$W/proot/src/loader/loader"
  cp "$W/proot/src/proot" "$OUT/libproot.so"
  cp "$W/proot/src/loader/loader" "$OUT/libproot-loader.so"
  # The previous prebuilt set also shipped a 32-bit loader; it does not belong to this build.
  rm -f "$OUT/libproot-loader32.so"
  echo "Built $abi: $(stat -c %s "$OUT/libproot.so") + $(stat -c %s "$OUT/libproot-loader.so") bytes"
}

build_abi arm64-v8a   aarch64-linux-android
build_abi armeabi-v7a armv7a-linux-androideabi
build_abi x86_64      x86_64-linux-android
build_abi x86         i686-linux-android

{
  echo "proot_version=$PROOT_VERSION"
  echo "proot_commit=$PROOT_COMMIT"
  echo "talloc_version=2.5.0"
  echo "android_api=$API"
  echo "ndk=$(basename "$ANDROID_NDK_HOME")"
  (cd "$OUT_BASE" && sha256sum */libproot.so */libproot-loader.so)
} > "$HERE/BUILD-INFO.txt"
cat "$HERE/BUILD-INFO.txt"
rm -rf "$WORK"
