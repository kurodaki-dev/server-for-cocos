#!/usr/bin/env python3
"""Mirror of the on-device LocalBuilder: compile + link a Cocos2d-x project with the relocated toolchain.
Tries a few runtime-library variants and records which one works in results.json."""
import json, os, subprocess, sys, time, glob, shutil
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

tc, sdk, project, out = map(lambda p: Path(p).resolve(), sys.argv[1:5])
flags = json.loads((sdk / "flags.json").read_text())
env = dict(os.environ, LD_LIBRARY_PATH=str(tc / "lib"))
cxx = str(tc / "bin" / "clang++")
results = {"compile": None, "link": None, "console": None}

def sub(a, objs=None, output=None):
    r = []
    for x in a:
        if x == "@OBJECTS@":
            r += objs or []
            continue
        x = (x.replace("@COCOS@", str(sdk)).replace("@SYSROOT@", str(sdk / "sysroot"))
              .replace("@GCC@", str(sdk / "gcc")).replace("@PROJECT@", str(project)))
        if output: x = x.replace("@OUTPUT@", output)
        r.append(x)
    return r

def run(cmd, timeout=900):
    t = time.time()
    p = subprocess.run(cmd, env=env, capture_output=True, text=True, timeout=timeout)
    return p.returncode, (p.stdout + p.stderr)[-6000:], time.time() - t

print(run([cxx, "--version"])[1])

# ---- compile
objdir = out / "obj"; objdir.mkdir(parents=True, exist_ok=True)
sources = sorted(glob.glob(str(project / "Classes/**/*.cpp"), recursive=True)) + [str(sdk / "glue/main.cpp")]
cflags = sub(flags["compile"])
def compile_one(src):
    obj = str(objdir / (Path(src).stem + ".o"))
    code, log, dt = run([cxx] + cflags + ["-c", src, "-o", obj])
    return src, obj, code, log, dt
with ThreadPoolExecutor(os.cpu_count() or 2) as ex:
    comp = list(ex.map(compile_one, sources))
for src, obj, code, log, dt in comp:
    print(f"compile {Path(src).name}: rc={code} {dt:.1f}s")
    if code: print(log)
results["compile"] = {"ok": all(c[2] == 0 for c in comp), "times": {Path(c[0]).name: round(c[4], 1) for c in comp}}
if not results["compile"]["ok"]:
    (out / "results.json").write_text(json.dumps(results, indent=2)); sys.exit(1)

# ---- link (try runtime variants)
objs = [c[1] for c in comp]
variants = [
    [],
    ["-rtlib=libgcc", "--unwindlib=libgcc", "-L@GCC@"],
    ["-rtlib=compiler-rt", "--unwindlib=none", "@GCC@/libgcc.a"],
    ["-nostdlib++", "@SYSROOT@/usr/lib/aarch64-linux-android/libc++_static.a",
     "@SYSROOT@/usr/lib/aarch64-linux-android/libc++abi.a", "-rtlib=libgcc", "--unwindlib=libgcc", "-L@GCC@"],
]
so = str(out / "libMyGame.so")
link_ok = None
for i, v in enumerate(variants):
    cmd = [cxx] + sub(flags["link"], objs, so) + sub(v) + ["-Wl,-s"]
    code, log, dt = run(cmd)
    print(f"link variant {i}: rc={code} {dt:.1f}s")
    if code == 0:
        link_ok = {"variant": i, "extra": v, "size": os.path.getsize(so), "time": round(dt, 1)}
        break
    print(log[-3000:])
results["link"] = link_ok
if link_ok:
    with open(so, "rb") as f:
        hdr = f.read(20)
    results["link"]["elf_aarch64"] = hdr[:4] == b"\x7fELF" and int.from_bytes(hdr[18:20], "little") == 183
    code, log, _ = run([str(tc / "bin" / "clang++"), "--version"])  # sanity

# ---- console program (Run button)
hello = out / "hello.cpp"
hello.write_text('#include <iostream>\n#include <vector>\n#include <string>\nint main(){std::string s;std::getline(std::cin,s);'
                 'std::vector<int> v{1,2,3};int t=0;for(int x:v)t+=x;std::cout<<"hi "<<s<<" "<<t<<std::endl;'
                 'try{throw std::runtime_error("x");}catch(const std::exception&e){std::cout<<"caught "<<e.what()<<std::endl;}return 0;}\n')
cvariants = [
    [],
    ["-static-libstdc++", "-rtlib=libgcc", "--unwindlib=libgcc", "-L@GCC@"],
    ["-nostdlib++", "@SYSROOT@/usr/lib/aarch64-linux-android/libc++_static.a",
     "@SYSROOT@/usr/lib/aarch64-linux-android/libc++abi.a", "-rtlib=libgcc", "--unwindlib=libgcc", "-L@GCC@"],
]
base = ["--target=aarch64-none-linux-android24", f"--sysroot={sdk/'sysroot'}", "-std=c++17", "-O2", "-fuse-ld=lld", "-fPIE", "-pie"]
results["console"] = None
for i, v in enumerate(cvariants):
    exe = str(out / "hello")
    code, log, dt = run([cxx] + base + [str(hello), "-o", exe] + sub(v))
    print(f"console variant {i}: rc={code}")
    if code:
        print(log[-2000:]); continue
    p = subprocess.run([exe], input="world\n", capture_output=True, text=True, timeout=20)
    print("run:", p.returncode, p.stdout, p.stderr)
    if p.returncode == 0 and "hi world 6" in p.stdout and "caught x" in p.stdout:
        results["console"] = {"variant": i, "extra": v}
        break
(out / "results.json").write_text(json.dumps(results, indent=2))
print(json.dumps(results, indent=2))
sys.exit(0 if results["link"] and results["console"] else 1)
