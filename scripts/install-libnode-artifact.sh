#!/usr/bin/env bash
set -euo pipefail

ARTIFACT_DIR="${1:-build/libnode-artifact}"
DEST_DIR="app/src/main/jniLibs/arm64-v8a"
DEST_FILE="$DEST_DIR/libnode.so"

mkdir -p "$DEST_DIR"

if [[ ! -d "$ARTIFACT_DIR" ]]; then
  echo "Artifact directory not found: $ARTIFACT_DIR" >&2
  exit 1
fi

TMP_DIR="$(mktemp -d)"
trap 'rm -rf "$TMP_DIR"' EXIT

while IFS= read -r nested_zip; do
  unzip -oq "$nested_zip" -d "$TMP_DIR"
done < <(find "$ARTIFACT_DIR" -type f -name '*.zip')

SEARCH_ROOTS=("$ARTIFACT_DIR" "$TMP_DIR")
CANDIDATE=""

for root in "${SEARCH_ROOTS[@]}"; do
  CANDIDATE="$(find "$root" -type f \( -name 'libnode.so' -o -name 'node' -o -name 'node-*' -o -name 'libnode*' \) -print | head -n 1 || true)"
  if [[ -n "$CANDIDATE" ]]; then
    break
  fi
done

if [[ -z "$CANDIDATE" ]]; then
  echo "Could not find libnode in artifact. Contents:" >&2
  find "$ARTIFACT_DIR" -maxdepth 4 -type f -print >&2
  exit 1
fi

cp "$CANDIDATE" "$DEST_FILE"
chmod 755 "$DEST_FILE"

SIZE="$(wc -c < "$DEST_FILE")"
if [[ "$SIZE" -lt 1000000 ]]; then
  echo "libnode.so looks too small: $SIZE bytes" >&2
  exit 1
fi

echo "Installed $DEST_FILE from $CANDIDATE ($SIZE bytes)"
