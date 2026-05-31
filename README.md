# SillyTavern Android

Android/Kotlin wrapper for running upstream SillyTavern locally on Android arm64.

The app starts the bundled Android `libnode.so` from `nativeLibraryDir`, unpacks the upstream SillyTavern runtime from APK assets into app-private storage, and opens `http://127.0.0.1:8000` in an embedded WebView.

## Layout

- `app/`: native Android wrapper written in Kotlin.
- `third_party/SillyTavern/`: upstream SillyTavern pinned as a submodule.
- `scripts/`: CI packaging helpers for `libnode.so` and SillyTavern assets.
- `.github/workflows/build-apk.yml`: downloads the Node-Build artifact, packages ST assets, and builds an APK.

## Node artifact

The build workflow is pinned to GitHub Actions run `26700968330` in `print-yuhuan/Node-Build` and artifact `libnode-android-arm64-node-24.16.0-api-28`.

GitHub requires authentication to download workflow artifacts. For reliable cross-repository downloads, add a repository secret named `NODE_BUILD_TOKEN` with `actions:read` permission on `print-yuhuan/Node-Build`. The workflow falls back to `GITHUB_TOKEN` when possible.

## Local build notes

Local builds need these generated files:

- `app/src/main/jniLibs/arm64-v8a/libnode.so`
- `app/src/main/jniLibs/arm64-v8a/libc++_shared.so`
- `app/src/main/assets/sillytavern-code.zip`
- `app/src/main/assets/sillytavern-modules.zip`

CI creates them automatically. Locally, run equivalent script steps after providing a GitHub token for the Node artifact, installing an Android NDK, and running `npm ci --omit=dev` in the submodule.
