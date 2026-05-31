#!/usr/bin/env bash
set -euo pipefail

ST_DIR="${1:-third_party/SillyTavern}"
ASSETS_DIR="app/src/main/assets"
CODE_ZIP="$ASSETS_DIR/sillytavern-code.zip"
MODULES_ZIP="$ASSETS_DIR/sillytavern-modules.zip"
VERSION_FILE="$ASSETS_DIR/runtime-version.json"
ROOT_DIR="$(pwd)"
ST_ANDROID_PATCH="$ROOT_DIR/patches/sillytavern-android-performance.patch"

if [[ ! -f "$ST_DIR/server.js" ]]; then
  echo "SillyTavern submodule is missing or not initialized: $ST_DIR" >&2
  exit 1
fi

if [[ ! -d "$ST_DIR/node_modules" ]]; then
  echo "node_modules missing. Run npm ci --omit=dev inside $ST_DIR first." >&2
  exit 1
fi

if [[ ! -f "$ST_ANDROID_PATCH" ]]; then
  echo "SillyTavern Android performance patch is missing: $ST_ANDROID_PATCH" >&2
  exit 1
fi

NATIVE_MODULES="$(find "$ST_DIR/node_modules" -type f -name '*.node' -print || true)"
if [[ -n "$NATIVE_MODULES" ]]; then
  echo "Native .node modules found; Android packaging needs explicit handling:" >&2
  echo "$NATIVE_MODULES" >&2
  exit 1
fi

mkdir -p "$ASSETS_DIR"
rm -f "$CODE_ZIP" "$MODULES_ZIP" "$VERSION_FILE"

TMP_DIR="$(mktemp -d)"
trap 'rm -rf "$TMP_DIR"' EXIT

ST_ABS_DIR="$(cd "$ST_DIR" && pwd)"

rsync -a "$ST_DIR/" "$TMP_DIR/code/" \
  --exclude='.git' \
  --exclude='node_modules' \
  --exclude='data' \
  --exclude='backups' \
  --exclude='tests' \
  --exclude='.github' \
  --exclude='.vscode' \
  --exclude='.gemini' \
  --exclude='colab' \
  --exclude='docker'

(
  cd "$TMP_DIR/code"
  git apply --unidiff-zero "$ST_ANDROID_PATCH"
)

ln -s "$ST_ABS_DIR/node_modules" "$TMP_DIR/code/node_modules"
(
  cd "$TMP_DIR/code"
  node --input-type=module <<'NODE'
const { default: getWebpackServeMiddleware } = await import('./src/middleware/webpack-serve.js');
const webpackMiddleware = getWebpackServeMiddleware();
await webpackMiddleware.runWebpackCompiler({ forceDist: true, pruneCache: true });
NODE
)
rm -f "$TMP_DIR/code/node_modules"
find "$TMP_DIR/code/dist/_webpack" -type d -name cache -prune -exec rm -rf {} + 2>/dev/null || true

(
  cd "$TMP_DIR/code"
  zip -qr "$ROOT_DIR/$CODE_ZIP" .
)

(
  cd "$ST_DIR"
  zip -qr "$ROOT_DIR/$MODULES_ZIP" node_modules
)

ST_VERSION="$(node -e "const path=require('path'); console.log(require(path.resolve(process.argv[1], 'package.json')).version)" "$ST_DIR")"
ST_REVISION="$(git -C "$ST_DIR" rev-parse HEAD)"
cat > "$VERSION_FILE" <<JSON
{
  "sillytavernVersion": "$ST_VERSION",
  "sillytavernRevision": "$ST_REVISION",
  "nodeArtifactRunId": "26700968330",
  "nodeArtifactName": "libnode-android-arm64-node-24.16.0-api-28"
}
JSON

ls -lh "$CODE_ZIP" "$MODULES_ZIP" "$VERSION_FILE"
