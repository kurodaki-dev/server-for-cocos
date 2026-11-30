#!/usr/bin/env bash
# =============================================================================
#  Server for Cocos - Cloud build pipeline
#  Turns a minimal Cocos2d-x C++ project (cocos.json + Classes/ + Resources/)
#  into an installable Android APK. Runs on GitHub Actions (ubuntu runners).
#
#  Usage: build.sh <project_dir> <out_dir>
#  Env:   BUILD_TYPE (release|debug, default from cocos.json or release)
#         VERSION_CODE (default from cocos.json or 1)
#         KEYSTORE_FILE / KEYSTORE_PASSWORD / KEY_ALIAS / KEY_PASSWORD
# =============================================================================
set -Eeuo pipefail

PIPELINE_VERSION="1.2.0"
COCOS_TAG="cocos2d-x-4.0"
DEPS_VERSION="metal-support-22"
NDK_VERSION="21.4.7075529"
CMAKE_VERSION="3.18.1"

PROJECT_DIR="$(cd "${1:?project dir required}" && pwd)"
OUT_DIR="$(mkdir -p "${2:?out dir required}" && cd "$2" && pwd)"
ENGINE_ROOT="${ENGINE_ROOT:-$HOME/cocos-engine}"
ENGINE_DIR="$ENGINE_ROOT/$COCOS_TAG"
WORK="${WORK_DIR:-$HOME/cocos-work}"
LOG="$OUT_DIR/build.log"

: > "$LOG"
log()  { echo "[sfc] $*" | tee -a "$LOG"; }
fail() { echo "[sfc][ERROR] $*" | tee -a "$LOG"; exit 1; }
trap 'echo "[sfc][ERROR] build failed at line $LINENO" >> "$LOG"' ERR

log "Server for Cocos pipeline v$PIPELINE_VERSION ($COCOS_TAG, NDK $NDK_VERSION)"

# ---------------------------------------------------------------- config ----
CFG="$PROJECT_DIR/cocos.json"
[ -f "$CFG" ] || fail "cocos.json not found at project root"
jq -e . "$CFG" >/dev/null 2>&1 || fail "cocos.json is not valid JSON"
[ -d "$PROJECT_DIR/Classes" ] || fail "Classes/ folder not found (put your .cpp/.h files there)"

j() { jq -r "$1 // empty" "$CFG"; }
APP_NAME="$(j .name)";            APP_NAME="${APP_NAME:-MyGame}"
PACKAGE="$(j .package)";          PACKAGE="${PACKAGE:-com.cocos.mygame}"
ORIENTATION="$(j .orientation)";  ORIENTATION="${ORIENTATION:-landscape}"
VERSION_NAME="$(j .versionName)"; VERSION_NAME="${VERSION_NAME:-1.0}"
VERSION_CODE="${VERSION_CODE:-$(j .versionCode)}"; VERSION_CODE="${VERSION_CODE:-1}"
MIN_SDK="$(j .minSdk)";           MIN_SDK="${MIN_SDK:-19}"
BUILD_TYPE="${BUILD_TYPE:-$(j .buildType)}"; BUILD_TYPE="${BUILD_TYPE:-release}"
ABIS="$(jq -r '(.abis // ["arm64-v8a"]) | join(",")' "$CFG")"
CXX_FLAGS_EXTRA="$(j .cppFlags)"

[[ "$PACKAGE" =~ ^[a-zA-Z][a-zA-Z0-9_]*(\.[a-zA-Z][a-zA-Z0-9_]*)+$ ]] || fail "invalid package name '$PACKAGE' (example: com.studio.game)"
[[ "$BUILD_TYPE" =~ ^(release|debug)$ ]] || fail "buildType must be release or debug"
[[ "$ORIENTATION" =~ ^(landscape|portrait|sensorLandscape|sensorPortrait|fullSensor|sensor)$ ]] || fail "invalid orientation '$ORIENTATION'"
for a in ${ABIS//,/ }; do [[ "$a" =~ ^(armeabi-v7a|arm64-v8a|x86)$ ]] || fail "unsupported ABI '$a' (use armeabi-v7a, arm64-v8a or x86)"; done
log "App: $APP_NAME | $PACKAGE | $ORIENTATION | $BUILD_TYPE | ABIs: $ABIS | v$VERSION_NAME ($VERSION_CODE)"

# ---------------------------------------------------------------- engine ----
if [ ! -f "$ENGINE_DIR/.sfc-ready" ]; then
  log "Downloading Cocos2d-x engine ($COCOS_TAG)..."
  rm -rf "$ENGINE_DIR"; mkdir -p "$ENGINE_ROOT"
  git clone -q --depth 1 --branch "$COCOS_TAG" https://github.com/cocos2d/cocos2d-x.git "$ENGINE_DIR"
  rm -rf "$ENGINE_DIR/.git" "$ENGINE_DIR/tests" "$ENGINE_DIR/docs" "$ENGINE_DIR/web"
  log "Downloading engine third-party libraries ($DEPS_VERSION)..."
  curl -fsSL --retry 3 -o /tmp/deps.zip "https://github.com/cocos2d/cocos2d-x-3rd-party-libs-bin/archive/$DEPS_VERSION.zip"
  rm -rf /tmp/deps && mkdir -p /tmp/deps && unzip -q /tmp/deps.zip -d /tmp/deps
  cp -a /tmp/deps/*/. "$ENGINE_DIR/external/"
  rm -rf /tmp/deps /tmp/deps.zip
  # keep only Android prebuilt libs to save cache space
  find "$ENGINE_DIR/external" -type d \( -name ios -o -name mac -o -name win32 -o -name win64 -o -name linux \) -path "*/prebuilt/*" -prune -exec rm -rf {} + || true
  touch "$ENGINE_DIR/.sfc-ready"
else
  log "Using cached Cocos2d-x engine"
fi

# ----------------------------------------------------------- workspace ----
log "Preparing workspace..."
rm -rf "$WORK"; mkdir -p "$WORK"
ln -s "$ENGINE_DIR" "$WORK/cocos2d"
cp -a "$PROJECT_DIR/Classes" "$WORK/Classes"
mkdir -p "$WORK/Resources"
[ -d "$PROJECT_DIR/Resources" ] && cp -a "$PROJECT_DIR/Resources/." "$WORK/Resources/"
find "$WORK/Resources" -name ".gitkeep" -delete

TPL="$ENGINE_DIR/templates/cpp-template-default/proj.android"
AND="$WORK/proj.android"
mkdir -p "$AND/app/src" "$AND/app/jni/hellocpp"
cp -a "$TPL/app/res" "$AND/app/res"
cp -a "$TPL/app/src/." "$AND/app/src/"
cp "$TPL/app/jni/hellocpp/main.cpp" "$AND/app/jni/hellocpp/main.cpp"
cp "$TPL/app/proguard-rules.pro" "$AND/app/proguard-rules.pro"

# custom launcher icon
if [ -f "$PROJECT_DIR/icon.png" ]; then
  for d in "$AND"/app/res/mipmap-*; do cp "$PROJECT_DIR/icon.png" "$d/ic_launcher.png"; done
  log "Custom icon.png applied"
fi

xml_escape() { sed -e 's/&/\&amp;/g' -e 's/</\&lt;/g' -e 's/>/\&gt;/g' -e "s/'/\\\\'/g" -e 's/"/\\"/g'; }
APP_NAME_XML="$(printf '%s' "$APP_NAME" | xml_escape)"
cat > "$AND/app/res/values/strings.xml" <<EOF
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <string name="app_name">$APP_NAME_XML</string>
</resources>
EOF

# --------------------------------------------------------------- cmake ----
if [ -f "$PROJECT_DIR/CMakeLists.txt" ]; then
  log "Using project CMakeLists.txt (advanced mode)"
  cp "$PROJECT_DIR/CMakeLists.txt" "$WORK/CMakeLists.txt"
else
cat > "$WORK/CMakeLists.txt" <<'EOF'
cmake_minimum_required(VERSION 3.6)
set(APP_NAME MyGame)
project(${APP_NAME})

set(COCOS2DX_ROOT_PATH ${CMAKE_CURRENT_SOURCE_DIR}/cocos2d)
set(CMAKE_MODULE_PATH ${COCOS2DX_ROOT_PATH}/cmake/Modules/)
include(CocosBuildSet)
add_subdirectory(${COCOS2DX_ROOT_PATH}/cocos ${ENGINE_BINARY_PATH}/cocos/core)

file(GLOB_RECURSE GAME_SOURCE CONFIGURE_DEPENDS
     ${CMAKE_CURRENT_SOURCE_DIR}/Classes/*.cpp
     ${CMAKE_CURRENT_SOURCE_DIR}/Classes/*.cc
     ${CMAKE_CURRENT_SOURCE_DIR}/Classes/*.c)
file(GLOB_RECURSE GAME_HEADER CONFIGURE_DEPENDS
     ${CMAKE_CURRENT_SOURCE_DIR}/Classes/*.h
     ${CMAKE_CURRENT_SOURCE_DIR}/Classes/*.hpp)
list(APPEND GAME_SOURCE ${CMAKE_CURRENT_SOURCE_DIR}/proj.android/app/jni/hellocpp/main.cpp)

# every folder under Classes/ is an include dir
set(GAME_INCLUDE_DIRS ${CMAKE_CURRENT_SOURCE_DIR}/Classes)
file(GLOB_RECURSE _all LIST_DIRECTORIES true ${CMAKE_CURRENT_SOURCE_DIR}/Classes/*)
foreach(_d ${_all})
  if(IS_DIRECTORY ${_d})
    list(APPEND GAME_INCLUDE_DIRS ${_d})
  endif()
endforeach()

add_library(${APP_NAME} SHARED ${GAME_SOURCE} ${GAME_HEADER})
add_subdirectory(${COCOS2DX_ROOT_PATH}/cocos/platform/android ${ENGINE_BINARY_PATH}/cocos/platform)
target_link_libraries(${APP_NAME} -Wl,--whole-archive cpp_android_spec -Wl,--no-whole-archive)
target_link_libraries(${APP_NAME} cocos2d)
target_include_directories(${APP_NAME}
    PRIVATE ${GAME_INCLUDE_DIRS}
    PRIVATE ${COCOS2DX_ROOT_PATH}/cocos/audio/include/)
setup_cocos_app_config(${APP_NAME})
EOF
fi

# ------------------------------------------------------------- gradle ----
cat > "$AND/settings.gradle" <<EOF
rootProject.name = 'SfcGame'
include ':libcocos2dx'
project(':libcocos2dx').projectDir = new File(settingsDir, '../cocos2d/cocos/platform/android/libcocos2dx')
include ':app'
EOF

cat > "$AND/build.gradle" <<'EOF'
buildscript {
    repositories { google(); mavenCentral() }
    dependencies { classpath 'com.android.tools.build:gradle:7.4.2' }
}
allprojects { repositories { google(); mavenCentral() } }
EOF

cat > "$AND/gradle.properties" <<EOF
org.gradle.jvmargs=-Xmx4g -Dfile.encoding=UTF-8
android.useAndroidX=false
android.injected.testOnly=false
PROP_COMPILE_SDK_VERSION=33
PROP_MIN_SDK_VERSION=$MIN_SDK
PROP_TARGET_SDK_VERSION=33
EOF

ABI_GROOVY="$(printf "'%s'," ${ABIS//,/ } | sed 's/,$//')"
EXTRA_CPP=""
[ -n "$CXX_FLAGS_EXTRA" ] && EXTRA_CPP=" $CXX_FLAGS_EXTRA"
LAUNCHER=""
[ -n "${SFC_EXPORT:-}" ] && LAUNCHER=', "-DCMAKE_EXPORT_COMPILE_COMMANDS=ON"'
command -v ccache >/dev/null && [ -z "${SFC_EXPORT:-}" ] && LAUNCHER=', "-DCMAKE_C_COMPILER_LAUNCHER=ccache", "-DCMAKE_CXX_COMPILER_LAUNCHER=ccache"'

cat > "$AND/app/build.gradle" <<EOF
apply plugin: 'com.android.application'

android {
    compileSdkVersion 33
    ndkVersion "$NDK_VERSION"

    defaultConfig {
        applicationId "$PACKAGE"
        minSdkVersion $MIN_SDK
        targetSdkVersion 33
        versionCode $VERSION_CODE
        versionName "$VERSION_NAME"
        externalNativeBuild {
            cmake {
                targets 'MyGame'
                arguments "-DCMAKE_FIND_ROOT_PATH=", "-DANDROID_STL=c++_static", "-DANDROID_TOOLCHAIN=clang", "-DANDROID_ARM_NEON=TRUE"$LAUNCHER
                cppFlags "-frtti -fexceptions -fsigned-char$EXTRA_CPP"
            }
        }
        ndk { abiFilters $ABI_GROOVY }
    }

    sourceSets.main {
        java.srcDir "src"
        res.srcDir "res"
        manifest.srcFile "AndroidManifest.xml"
        assets.srcDir "../../Resources"
    }

    externalNativeBuild {
        cmake {
            path "../../CMakeLists.txt"
            version "$CMAKE_VERSION"
        }
    }

    signingConfigs {
        sfc {
            storeFile file(System.getenv("KEYSTORE_FILE"))
            storePassword System.getenv("KEYSTORE_PASSWORD")
            keyAlias System.getenv("KEY_ALIAS")
            keyPassword System.getenv("KEY_PASSWORD")
        }
    }

    buildTypes {
        release {
            minifyEnabled false
            debuggable false
            jniDebuggable false
            signingConfig signingConfigs.sfc
        }
        debug {
            debuggable true
            jniDebuggable true
            signingConfig signingConfigs.sfc
        }
    }

    lintOptions { checkReleaseBuilds false; abortOnError false }
    packagingOptions { jniLibs { useLegacyPackaging true } }
}

dependencies {
    implementation project(':libcocos2dx')
}
EOF

cat > "$AND/app/AndroidManifest.xml" <<EOF
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    package="org.cocos2dx.cpp"
    android:installLocation="auto">
    <uses-permission android:name="android.permission.INTERNET"/>
    <uses-feature android:glEsVersion="0x00020000" />
    <application
        android:label="@string/app_name"
        android:allowBackup="true"
        android:icon="@mipmap/ic_launcher">
        <uses-library android:name="org.apache.http.legacy" android:required="false"/>
        <meta-data android:name="android.app.lib_name" android:value="MyGame" />
        <activity
            android:name="org.cocos2dx.cpp.AppActivity"
            android:exported="true"
            android:screenOrientation="$ORIENTATION"
            android:configChanges="orientation|keyboardHidden|screenSize|screenLayout|smallestScreenSize"
            android:label="@string/app_name"
            android:theme="@android:style/Theme.NoTitleBar.Fullscreen"
            android:launchMode="singleTask"
            android:taskAffinity="">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>
    </application>
</manifest>
EOF

# ------------------------------------------------------------- signing ----
if [ -z "${KEYSTORE_FILE:-}" ] || [ ! -f "${KEYSTORE_FILE:-/nonexistent}" ]; then
  KEYSTORE_FILE="$WORK/temp.jks"; KEYSTORE_PASSWORD="android"; KEY_ALIAS="sfc"; KEY_PASSWORD="android"
  keytool -genkeypair -keystore "$KEYSTORE_FILE" -alias sfc -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass android -keypass android -dname "CN=Server for Cocos" >/dev/null 2>&1
  log "WARNING: no persistent keystore, using a temporary signing key"
fi
export KEYSTORE_FILE KEYSTORE_PASSWORD KEY_ALIAS KEY_PASSWORD

# --------------------------------------------------------------- build ----
TASK="assemble$(tr '[:lower:]' '[:upper:]' <<< "${BUILD_TYPE:0:1}")${BUILD_TYPE:1}"
log "Compiling C++ and packaging APK (gradle $TASK)..."
cd "$AND"
set +e
gradle "$TASK" --no-daemon --console=plain --stacktrace 2>&1 | tee -a "$LOG"
STATUS=${PIPESTATUS[0]}
set -e

if [ "$STATUS" -ne 0 ]; then
  # compact error report for the plugin's Problems panel
  grep -E "(error|fatal error):|undefined reference|FAILURE:|What went wrong" "$LOG" | grep -v "^\[sfc\]" | head -n 80 > "$OUT_DIR/errors.txt" || true
  fail "build failed (see errors.txt)"
fi

APK="$(find "$AND/app/build/outputs/apk/$BUILD_TYPE" -name '*.apk' | head -n1)"
[ -n "$APK" ] || fail "APK not produced"
SAFE_NAME="$(printf '%s' "$APP_NAME" | tr -c 'A-Za-z0-9_-' '_')"
cp "$APK" "$OUT_DIR/${SAFE_NAME}-${VERSION_NAME}-${BUILD_TYPE}.apk"
jq -n --arg name "$APP_NAME" --arg pkg "$PACKAGE" --arg ver "$VERSION_NAME" --arg type "$BUILD_TYPE" \
      --arg abis "$ABIS" --arg pipeline "$PIPELINE_VERSION" --arg size "$(stat -c%s "$APK")" \
      '{name:$name, package:$pkg, versionName:$ver, buildType:$type, abis:$abis, pipeline:$pipeline, apkSize:($size|tonumber)}' \
      > "$OUT_DIR/build-info.json"
log "SUCCESS: $(basename "$OUT_DIR"/*.apk) ($(du -h "$APK" | cut -f1))"
