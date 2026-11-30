# Cocos2d-x Studio

[![Open Source](https://img.shields.io/badge/Open%20Source-yes-brightgreen?logo=opensourceinitiative&logoColor=white)](https://github.com/kurodaki-dev/server-for-cocos/tree/main/acode-plugin)
[![License: Apache-2.0](https://img.shields.io/badge/license-Apache--2.0-blue)](https://github.com/kurodaki-dev/server-for-cocos/blob/main/LICENSE)
[![Free](https://img.shields.io/badge/price-free-brightgreen)](https://github.com/kurodaki-dev/server-for-cocos)
[![Release](https://img.shields.io/github/v/release/kurodaki-dev/server-for-cocos?label=release)](https://github.com/kurodaki-dev/server-for-cocos/releases/latest)

**Write, run and build Cocos2d-x C++ games on your phone. No SDK, no NDK, no PC, no Termux, no account.**

Cocos2d-x Studio turns Acode into a complete Cocos2d-x 4.0 IDE. Press **Build & install APK** and your game is
compiled, packaged into an APK, signed and installed directly on the phone, offline.

## Features

- **Build & install APK** in one tap (`Ctrl+Alt+B`), release or debug, incremental compilation
- **Run console C++** files with an output panel and stdin (`Ctrl+Alt+R`, `Ctrl+Alt+I`)
- **Problems panel** with error/warning filter and markers in the editor; tap an error to jump to the line
- **New project wizard** with 4 templates: Hello World, Tap Game, Physics Playground, Empty
- **Class generator**: Scene, Layer, Node, Sprite
- **Add image or sound**: copies a file into `Resources/` and inserts the code that loads it
- **Cocos2d-x autocomplete** (classes, methods, macros) and 15 snippets
- **Project settings** for `cocos.json`, one-tap version increase
- **Documentation inside the plugin**, searchable, with a Cocos2d-x crash course
- Sidebar dashboard: server status, current project, build progress, recent builds with install / launch

## Requirements

Install the free companion app **Server for Cocos**. It contains the compiler (clang), the Cocos2d-x 4.0 engine and
the APK packager.

**[Download Server for Cocos (APK)](https://github.com/kurodaki-dev/server-for-cocos/releases/latest/download/ServerForCocos.apk)**
(about 97 MB) · [all releases](https://github.com/kurodaki-dev/server-for-cocos/releases)

Supported devices: 64-bit ARM (arm64-v8a), Android 7 or newer.

## Quick start

1. Install and open **Server for Cocos** once (it prepares its compiler).
2. In Acode: command palette, **Cocos2d-x: New project**.
3. **Cocos2d-x: Build & install APK**.

Open **Cocos2d-x: Documentation** (`Ctrl+Alt+H`) for everything else.

## Open source

The plugin and the server app are open source (Apache-2.0):
https://github.com/kurodaki-dev/server-for-cocos. Issues and pull requests are welcome.

Icons: Material Symbols by Google (Apache-2.0).
