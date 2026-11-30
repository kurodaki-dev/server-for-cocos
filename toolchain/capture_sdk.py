#!/usr/bin/env python3
"""
Captures everything needed to compile & link Cocos2d-x games ON THE PHONE, from a successful
NDK r21 build of the sample project made by cloud-build/pipeline/build.sh (SFC_EXPORT=1).

Output layout (sdk/):
  flags.json             compile + link arguments with placeholders
  engine/...             Cocos2d-x headers (same relative paths as in the engine)
  lib/*.a                every static library the game links against (arm64-v8a)
  glue/main.cpp          JNI glue compiled with every game
  sysroot/...            NDK r21e sysroot subset for aarch64 (headers, crt objects, libc++ static)
  gcc/libgcc.a ...       NDK r21e libgcc / libatomic for aarch64
  template.apk           the sample APK: Java side, manifest, resources (native lib is replaced)

Placeholders: @COCOS@ (sdk dir), @SYSROOT@, @GCC@, @PROJECT@ (project dir), @OBJECTS@
"""
import json, os, re, shlex, shutil, subprocess, sys
from pathlib import Path

work, engine, ndk, out = map(lambda p: Path(p).resolve(), sys.argv[1:5])
cxx = next(p.parent for p in (work / "proj.android/app/.cxx").rglob("compile_commands.json") if "arm64-v8a" in str(p))
print("cmake dir:", cxx)
llvm = ndk / "toolchains/llvm/prebuilt/linux-x86_64"
sysroot = llvm / "sysroot"
gccdir = next((llvm / "lib/gcc/aarch64-linux-android").iterdir())
out.mkdir(parents=True, exist_ok=True)

HEADER_EXT = {".h", ".hpp", ".hh", ".inl", ".ipp", ".tcc", ".hxx", ".def", ".inc"}
problems = []


def mapped(p: str) -> str:
    """Absolute path -> placeholder path."""
    path = Path(p)
    if not path.is_absolute():
        path = (cxx / path)
    path = Path(os.path.normpath(path))
    s = str(path)
    for root, ph in ((sysroot, "@SYSROOT@"), (gccdir, "@GCC@"), (engine, "@COCOS@/engine"),
                     (work / "Classes", "@PROJECT@/Classes"), (work / "proj.android/app/jni", "@COCOS@/glue")):
        r = str(root)
        if s == r or s.startswith(r + "/"):
            return ph + s[len(r):]
    # engine accessed through the cocos2d symlink
    r = str(work / "cocos2d")
    if s == r or s.startswith(r + "/"):
        return "@COCOS@/engine" + s[len(r):]
    r = str(ndk / "sources/android/cpufeatures")
    if s == r or s.startswith(r + "/"):
        return "@COCOS@/cpufeatures" + s[len(r):]
    problems.append(s)
    return s


# ------------------------------------------------------------------ compile flags
cc = json.loads((cxx / "compile_commands.json").read_text())
entry = next(e for e in cc if e["file"].endswith("Classes/AppDelegate.cpp"))
args = shlex.split(entry["command"])[1:]
compile_flags, skip = [], False
for i, a in enumerate(args):
    if skip:
        skip = False
        continue
    if a in ("-o", "-MF", "-MT", "-MQ", "-c"):
        skip = True
        continue
    if a in ("-MD", "-MMD") or a.endswith("AppDelegate.cpp"):
        continue
    if a.startswith("--gcc-toolchain"):
        continue
    if a.startswith("--sysroot"):
        compile_flags.append("--sysroot=@SYSROOT@")
        continue
    if a == "-isystem" or a == "-I":
        compile_flags.append(a)
        continue
    if a.startswith("-I") and len(a) > 2:
        compile_flags.append("-I" + mapped(a[2:]))
        continue
    prev = args[i - 1] if i else ""
    if prev in ("-isystem", "-I", "-include"):
        compile_flags.append(mapped(a))
        continue
    compile_flags.append(a)
# drop debug info and keep optimisation sane for phones
compile_flags = [f for f in compile_flags if f not in ("-g", "-g2", "-g3", "-gdwarf-4")]

# ------------------------------------------------------------------ link line
cmds = subprocess.run([str(next(Path(os.environ["ANDROID_HOME"]).glob("cmake/3.18.1/bin/ninja"))), "-C", str(cxx),
                       "-t", "commands", "MyGame"], capture_output=True, text=True, check=True).stdout.splitlines()
link = next(c for c in reversed(cmds) if "libMyGame.so" in c and " -shared" in c)
seg = next(x for x in link.split("&&") if "libMyGame.so" in x)
largs = shlex.split(seg.strip())[1:]
print("raw link:", seg.strip())
libdir = out / "lib"
libdir.mkdir(exist_ok=True)
link_flags, skip, objects_added, copied = [], False, False, {}
for i, a in enumerate(largs):
    if skip:
        skip = False
        continue
    if a == "-o":
        skip = True
        link_flags += ["-o", "@OUTPUT@"]
        continue
    if a.startswith("--gcc-toolchain"):
        continue
    if a.startswith("--sysroot"):
        link_flags.append("--sysroot=@SYSROOT@")
        continue
    if a.startswith("-Wl,-soname"):
        link_flags.append(a)
        continue
    if a.startswith("-L"):
        link_flags.append("-L" + mapped(a[2:]))
        continue
    if a.startswith("-"):
        link_flags.append(a)
        continue
    if a.endswith(".o"):
        if not objects_added:
            link_flags.append("@OBJECTS@")
            objects_added = True
        continue
    if a.endswith(".a"):
        src = Path(os.path.normpath(a if os.path.isabs(a) else cxx / a))
        if str(src).startswith(str(sysroot)):
            link_flags.append(mapped(str(src)))
            continue
        name = src.name
        if name in copied and copied[name] != src:
            name = f"{src.parent.name}_{name}"
        copied[name] = src
        shutil.copy2(src, libdir / name)
        link_flags.append(f"@COCOS@/lib/{name}")
        continue
    if a.startswith("-L"):
        link_flags.append("-L" + mapped(a[2:]))
        continue
    link_flags.append(a)

# ------------------------------------------------------------------ headers
eng_out = out / "engine"
count = 0
for root, dirs, files in os.walk(engine):
    rel = Path(root).relative_to(engine)
    parts = rel.parts
    if parts and parts[0] in ("tests", "templates", "tools", "docs", "web", "licenses", ".git"):
        dirs[:] = []
        continue
    # skip prebuilt binaries for other platforms
    if "prebuilt" in parts and any(p in parts for p in ("ios", "mac", "win32", "win64", "linux")):
        dirs[:] = []
        continue
    for f in files:
        if Path(f).suffix.lower() in HEADER_EXT:
            d = eng_out / rel
            d.mkdir(parents=True, exist_ok=True)
            shutil.copy2(Path(root) / f, d / f)
            count += 1
print("headers copied:", count)

# ------------------------------------------------------------------ glue, sysroot, gcc, template
(out / "glue").mkdir(exist_ok=True)
shutil.copy2(work / "proj.android/app/jni/hellocpp/main.cpp", out / "glue/main.cpp")

sr = out / "sysroot"
shutil.copytree(sysroot / "usr/include", sr / "usr/include", symlinks=True,
                ignore=shutil.ignore_patterns("arm-linux-androideabi", "i686-linux-android", "x86_64-linux-android"))
alib = sysroot / "usr/lib/aarch64-linux-android"
(sr / "usr/lib/aarch64-linux-android").mkdir(parents=True)
for f in alib.iterdir():
    if f.is_file():
        shutil.copy2(f, sr / "usr/lib/aarch64-linux-android" / f.name)
for api in ("21", "24"):
    shutil.copytree(alib / api, sr / "usr/lib/aarch64-linux-android" / api, symlinks=True)
shutil.copytree(gccdir, out / "gcc")
# libatomic lives elsewhere in r21
for cand in sorted(llvm.rglob("libatomic.a")):
    if "aarch64" in str(cand):
        shutil.copy2(cand, out / "gcc/libatomic.a")
        print("libatomic:", cand)
        break
shutil.copytree(ndk / "sources/android/cpufeatures", out / "cpufeatures")

apk = next((work / "proj.android/app/build/outputs/apk").rglob("*.apk"))
shutil.copy2(apk, out / "template.apk")

flags = {
    "version": 1,
    "engine": "cocos2d-x-4.0",
    "ndk": "r21e",
    "target": "aarch64-none-linux-android21",
    "compile": compile_flags,
    "link": link_flags,
    "unmapped": sorted(set(problems)),
}
(out / "flags.json").write_text(json.dumps(flags, indent=2))
print(json.dumps(flags, indent=2))
if problems:
    print("WARNING unmapped paths:", *sorted(set(problems)), sep="\n  ")
