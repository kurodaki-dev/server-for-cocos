# Server for Cocos

**Build Cocos2d-x C++ games on your phone — no SDK, no NDK, no PC.**

Server for Cocos is a small Android app (Kotlin + Jetpack Compose) that works as the build back-end of the
**Cocos2d-x plugin for Acode**. You write C++ in Acode, press *Build & Run*, and a few minutes later your game is
installed on your phone.

[![Latest release](https://img.shields.io/github/v/release/kurodaki-dev/server-for-cocos?label=download%20APK)](https://github.com/kurodaki-dev/server-for-cocos/releases/latest)

## How it works

```
 Acode + Cocos2d-x plugin ──HTTP 127.0.0.1:8787──►  Server for Cocos (this app)
                                                     │
                     console C++  ◄──────────────────┤──► Wandbox / Compiler Explorer (run in a sandbox)
                                                     │
                     Cocos2d-x game ◄────────────────┘──► your private GitHub repo ──► GitHub Actions
                                                                                     (Cocos2d-x 4.0, NDK r21e)
                                 APK downloaded + one-tap install ◄──────────────────────┘
```

* **Run** – single-file / multi-file console C++ programs are compiled and executed remotely; output and
  compiler errors come back to Acode.
* **Build** – Cocos2d-x projects are committed to a private repo in *your* GitHub account and compiled by
  GitHub Actions (free minutes). The app follows every step live, downloads the APK and installs it.
* **Errors** – clang / linker errors are parsed and returned with file + line, so Acode can jump to them.

## Install

1. Download the latest APK from [Releases](https://github.com/kurodaki-dev/server-for-cocos/releases/latest).
2. Open the app → **Settings** → *Create token on GitHub* (classic token, scopes `repo` and `workflow`) → paste → **Connect**.
3. Allow *Install unknown apps* when asked.
4. Install the **Cocos2d-x** plugin in Acode.

## Project format (what the plugin sends)

```
MyGame/
├── cocos.json        # name, package, orientation, abis, buildType, versionName, versionCode, minSdk
├── Classes/          # your C++ (.cpp/.h) — sub-folders are fine
├── Resources/        # images, sounds, fonts... packaged as assets
├── icon.png          # optional launcher icon
└── CMakeLists.txt    # optional (advanced): replaces the generated one
```

## Local API

See [docs/API.md](docs/API.md). The server only listens on `127.0.0.1`.

## Repository layout

| Path | Content |
|---|---|
| `app/` | Android app (Jetpack Compose UI, NanoHTTPD server, GitHub orchestration) |
| `cloud-build/pipeline/` | `build.sh` + workflow installed in the user's build repo (bundled in the APK) |
| `cloud-build/sample-project/` | sample game used by the pipeline self-test |
| `.github/workflows/release.yml` | builds the APK and publishes a GitHub Release on every push |
| `.github/workflows/cloud-build-selftest.yml` | builds the sample game to check the pipeline |

## Building the app yourself

```bash
base64 -d signing/ci-dev.jks.b64 > signing/ci-dev.jks
gradle :app:assembleRelease     # Gradle 8.9, JDK 17, Android SDK 34
```

Release signing: by default CI signs with a **public development key**. For production, add the repository secrets
`SFC_KEYSTORE_BASE64`, `SFC_KEYSTORE_PASSWORD`, `SFC_KEY_ALIAS`, `SFC_KEY_PASSWORD`.

## License

Apache-2.0. Cocos2d-x is MIT licensed © Cocos2d-x contributors.
