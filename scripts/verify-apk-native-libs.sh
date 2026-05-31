#!/usr/bin/env bash
set -euo pipefail

if [[ "$#" -lt 1 ]]; then
  echo "Usage: $0 <apk> [<apk> ...]" >&2
  exit 1
fi

for apk in "$@"; do
  if [[ ! -f "$apk" ]]; then
    echo "APK not found: $apk" >&2
    exit 1
  fi

  for library in libnode.so libc++_shared.so; do
    entry="lib/arm64-v8a/$library"
    if ! unzip -l "$apk" "$entry" >/dev/null 2>&1; then
      echo "Missing $entry in $apk" >&2
      exit 1
    fi
  done

  echo "Verified native runtime libraries in $apk"
done
