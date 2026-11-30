# Server for Cocos + Cocos2d-x Studio for Acode

**Write, run and build Cocos2d-x C++ games on your phone — offline, with no SDK, no NDK, no PC, no Termux, no account.**

[![Latest release](https://img.shields.io/github/v/release/kurodaki-dev/server-for-cocos?label=download)](https://github.com/kurodaki-dev/server-for-cocos/releases/latest)

| | |
|---|---|
| **Server for Cocos** (`app/`) | Android app (Kotlin + Jetpack Compose). Contains a complete toolchain: clang/lld for ARM64, Cocos2d-x 4.0 prebuilt for arm64-v8a, the NDK r21e sysroot, an APK packager and signer. Exposes a local API on `127.0.0.1:8787`. |
| **Cocos2d-x Studio** (`acode-plugin/`) | Free Acode plugin: Build & Install APK, Run C++, problems panel, project templates, class generator, autocomplete, snippets and full documentation inside the plugin. |

Every release contains both files: `ServerForCocos-vX.apk` and `Cocos2dxStudio-Acode-vX.zip`.

## How it works

```
Acode + Cocos2d-x Studio ──HTTP 127.0.0.1:8787──► Server for Cocos
                                                   ├─ clang++  (Classes/*.cpp → .o, incremental, parallel)
                                                   ├─ ld.lld   (→ libMyGame.so, linked with prebuilt Cocos2d-x)
                                                   ├─ packager (template APK + .so + Resources/ + patched manifest)
                                                   ├─ apksig   (v1 + v2 signature, key created on the phone)
                                                   └─ Android installer
```

## Install

1. Install `ServerForCocos-vX.apk` from the [latest release](https://github.com/kurodaki-dev/server-for-cocos/releases/latest)
   and open it once: it unpacks its compiler (~1 minute, ~500 MB).
2. In Acode: *Settings → Plugins → ⋮ → Install from file* → `Cocos2dxStudio-Acode-vX.zip`.
3. Command palette → **Cocos2d-x: New project** → **Cocos2d-x: Build & install APK**.

Requirements: 64-bit ARM phone (arm64-v8a), Android 7+.

## Project format

```
MyGame/
├── cocos.json        # name, package, orientation, versionName, versionCode, buildType, cppFlags
├── Classes/          # C++ sources (.cpp/.h), sub-folders allowed, all compiled automatically
├── Resources/        # images, sounds, fonts... packaged as APK assets
└── icon.png          # optional launcher icon
```

## Repository layout

| Path | Content |
|---|---|
| `app/` | Server for Cocos (Compose UI, NanoHTTPD, on-device builder in `local/`) |
| `acode-plugin/` | Cocos2d-x Studio plugin sources, build script and tests |
| `toolchain/` | Produces the on-device build kit and tests it in an Android ARM64 userland + emulator |
| `cloud-build/` | NDK pipeline used by CI to prebuild Cocos2d-x and capture the exact compile/link flags |
| `.github/workflows/` | `release.yml` (auto-release), `toolchain.yml` (build kit), `ci.yml`, `cloud-build-selftest.yml` |

## Build kit

`toolchain.yml` builds the sample game with the official NDK r21e, captures the Cocos2d-x static libraries, headers,
flags and a template APK (`cocos-sdk.tar.xz`), packages a relocatable clang/lld for Android from the Termux repository
(`toolchain-aarch64.tar.xz`), then **re-compiles and links the sample inside a real Android ARM64 userland** with the
relocated toolchain, packages and signs the APK with the app's own code, verifies it with `apksigner`/`aapt2` and runs
it on an emulator. The kit is published as the `toolchain-dev` pre-release and bundled into the app by `release.yml`.

## Building the app yourself

```bash
mkdir -p app/src/main/assets/buildkit   # put the 3 files of the toolchain-dev release + kit-version.txt here
base64 -d signing/ci-dev.jks.b64 > signing/ci-dev.jks
gradle :app:assembleRelease             # Gradle 8.9, JDK 17, Android SDK 34
```

Release signing uses a public development key unless the secrets `SFC_KEYSTORE_BASE64`, `SFC_KEYSTORE_PASSWORD`,
`SFC_KEY_ALIAS`, `SFC_KEY_PASSWORD` are set.

## License

Apache-2.0. Cocos2d-x is MIT licensed © Cocos2d-x contributors. clang/LLVM: Apache-2.0 with LLVM exception.
