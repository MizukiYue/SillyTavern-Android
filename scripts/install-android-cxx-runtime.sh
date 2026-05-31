#!/usr/bin/env bash
set -euo pipefail

ABI="${1:-arm64-v8a}"
DEST_DIR="${2:-app/src/main/jniLibs/$ABI}"
DEST_FILE="$DEST_DIR/libc++_shared.so"

case "$ABI" in
  arm64-v8a) TRIPLE="aarch64-linux-android" ;;
  armeabi-v7a) TRIPLE="arm-linux-androideabi" ;;
  x86) TRIPLE="i686-linux-android" ;;
  x86_64) TRIPLE="x86_64-linux-android" ;;
  *)
    echo "Unsupported Android ABI: $ABI" >&2
    exit 1
    ;;
esac

size_of() {
  wc -c < "$1" | tr -d '[:space:]'
}

if [[ -f "$DEST_FILE" ]]; then
  SIZE="$(size_of "$DEST_FILE")"
  if [[ "$SIZE" -ge 100000 ]]; then
    echo "Using existing $DEST_FILE ($SIZE bytes)"
    exit 0
  fi
  echo "Existing $DEST_FILE looks too small: $SIZE bytes; replacing it."
fi

declare -a SEARCH_ROOTS=()

add_root() {
  local root="$1"
  if [[ -n "$root" && -d "$root" ]]; then
    SEARCH_ROOTS+=("$root")
  fi
}

add_root "${ANDROID_NDK_HOME:-}"
add_root "${ANDROID_NDK_ROOT:-}"
add_root "${NDK_HOME:-}"

if [[ -n "${ANDROID_HOME:-}" && -d "${ANDROID_HOME}/ndk" ]]; then
  while IFS= read -r ndk_dir; do
    add_root "$ndk_dir"
  done < <(find "${ANDROID_HOME}/ndk" -mindepth 1 -maxdepth 1 -type d | sort -Vr)
fi

if [[ -n "${ANDROID_SDK_ROOT:-}" && -d "${ANDROID_SDK_ROOT}/ndk" ]]; then
  while IFS= read -r ndk_dir; do
    add_root "$ndk_dir"
  done < <(find "${ANDROID_SDK_ROOT}/ndk" -mindepth 1 -maxdepth 1 -type d | sort -Vr)
fi

if [[ "${#SEARCH_ROOTS[@]}" -eq 0 ]]; then
  echo "Could not find an Android NDK. Install one and set ANDROID_NDK_HOME, ANDROID_NDK_ROOT, ANDROID_HOME, or ANDROID_SDK_ROOT." >&2
  exit 1
fi

FOUND=""
for root in "${SEARCH_ROOTS[@]}"; do
  for candidate in \
    "$root/sources/cxx-stl/llvm-libc++/libs/$ABI/libc++_shared.so" \
    "$root/toolchains/llvm/prebuilt/linux-x86_64/sysroot/usr/lib/$TRIPLE/libc++_shared.so" \
    "$root/toolchains/llvm/prebuilt/darwin-x86_64/sysroot/usr/lib/$TRIPLE/libc++_shared.so" \
    "$root/toolchains/llvm/prebuilt/darwin-arm64/sysroot/usr/lib/$TRIPLE/libc++_shared.so" \
    "$root/toolchains/llvm/prebuilt/windows-x86_64/sysroot/usr/lib/$TRIPLE/libc++_shared.so"
  do
    if [[ -f "$candidate" ]]; then
      FOUND="$candidate"
      break 2
    fi
  done

  FOUND="$(find "$root" -type f -name 'libc++_shared.so' \
    \( -path "*/$ABI/libc++_shared.so" -o -path "*/$TRIPLE/libc++_shared.so" -o -path "*/$TRIPLE/*/libc++_shared.so" \) \
    -print -quit)"
  if [[ -n "$FOUND" ]]; then
    break
  fi
done

if [[ -z "$FOUND" ]]; then
  echo "Could not find libc++_shared.so for $ABI in the Android NDK." >&2
  exit 1
fi

mkdir -p "$DEST_DIR"
cp "$FOUND" "$DEST_FILE"
chmod 755 "$DEST_FILE"

SIZE="$(size_of "$DEST_FILE")"
if [[ "$SIZE" -lt 100000 ]]; then
  echo "libc++_shared.so looks too small: $SIZE bytes" >&2
  exit 1
fi

echo "Installed $DEST_FILE from $FOUND ($SIZE bytes)"
