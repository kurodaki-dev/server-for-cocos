#!/data/data/com.termux/files/usr/bin/bash
# Runs INSIDE termux/termux-docker:aarch64 (real Android bionic userland on an ARM64 runner).
#  1. installs clang + lld from the Termux repository
#  2. packages a relocatable toolchain (bin + lib) into ~/out/toolchain-aarch64.tar.xz
#  3. hides the Termux copy and compiles + links the sample game with the RELOCATED toolchain,
#     using the NDK r21 sysroot and Cocos2d-x SDK captured by capture_sdk.py (exactly what the app does).
set -euo pipefail
export PREFIX=/data/data/com.termux/files/usr HOME=/data/data/com.termux/files/home
export PATH=$PREFIX/bin:$PATH TMPDIR=$PREFIX/tmp
export DEBIAN_FRONTEND=noninteractive
CI=$HOME/ci
OUT=$HOME/out
mkdir -p "$OUT"
exec > >(tee "$OUT/termux-job.log") 2>&1

echo "== install"
apt-get update -q
apt-get install -y -q -o Dpkg::Options::=--force-confnew clang lld python xz-utils >/dev/null
clang --version | head -1

echo "== package toolchain"
TC=$HOME/tc
rm -rf "$TC"; mkdir -p "$TC/bin" "$TC/lib"
EXCLUDE='^(ndk-sysroot|ndk-multilib|make|termux-.*|libllvm-static|binutils.*|python.*)$'
PKGS=$(apt-cache depends --recurse --no-recommends --no-suggests --no-conflicts --no-breaks --no-replaces --no-enhances clang lld \
        | grep -v '^ ' | grep -v '^<' | sort -u | grep -Ev "$EXCLUDE")
echo "packages: $(echo $PKGS)"
for p in $PKGS; do
  dpkg -L "$p" 2>/dev/null || true
done | sort -u > "$OUT/files.txt"
while read -r f; do
  [ -e "$f" ] || [ -L "$f" ] || continue
  [ -d "$f" ] && [ ! -L "$f" ] && continue
  rel="${f#$PREFIX/}"
  case "$rel" in
    bin/clang*|bin/ld.lld|bin/lld|bin/ld64.lld|bin/llvm-strip|bin/llvm-objcopy|bin/llvm-ar) ;;
    lib/clang/*) ;;
    lib/*.so|lib/*.so.*) ;;
    *) continue ;;
  esac
  mkdir -p "$TC/$(dirname "$rel")"
  cp -a "$f" "$TC/$rel"
done < "$OUT/files.txt"
# libc++_shared is needed by clang itself
cp -a "$PREFIX"/lib/libc++_shared.so "$TC/lib/" 2>/dev/null || true
rm -rf "$TC"/lib/clang/*/lib/*/*.a.syms 2>/dev/null || true
du -sh "$TC"; ls -la "$TC/bin"
CLANG_BIN=$(readlink -f "$TC/bin/clang" | xargs basename)
echo "clang binary: $CLANG_BIN"

echo "== relocation test (Termux copy hidden)"
SDK=$HOME/sdk
mkdir -p "$SDK" && tar -xJf "$CI/cocos-sdk.tar.xz" -C "$SDK"
mv "$PREFIX/lib/clang" "$PREFIX/lib/clang.hidden"
mv "$PREFIX/include" "$PREFIX/include.hidden"
set +e
python "$CI/device_build_test.py" "$TC" "$SDK" "$CI/sample-project" "$OUT"
STATUS=$?
set -e
mv "$PREFIX/lib/clang.hidden" "$PREFIX/lib/clang"
mv "$PREFIX/include.hidden" "$PREFIX/include"

echo "== archive"
tar -cJf "$OUT/toolchain-aarch64.tar.xz" -C "$TC" .
ls -la "$OUT"
exit $STATUS
