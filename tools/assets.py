"""Copia la web publicada (rama main, en ./web) y el motor Pyodide dentro de los assets del APK."""
import hashlib, json, pathlib, shutil, urllib.request
BASE = "https://cdn.jsdelivr.net/pyodide/v314.0.8/full/"
WWW = pathlib.Path("app/src/main/assets/www")
shutil.copytree("web", WWW, ignore=shutil.ignore_patterns(".git*", ".nojekyll"), dirs_exist_ok=True)
PY = WWW / "pyodide"
PY.mkdir(exist_ok=True)
def get(f):
    b = urllib.request.urlopen(urllib.request.Request(BASE + f, headers={"User-Agent": "build"})).read()
    (PY / f).write_bytes(b)
    return b
for f in ("pyodide.mjs", "pyodide.asm.mjs", "pyodide.asm.wasm", "python_stdlib.zip"):
    get(f)
pk = json.loads(get("pyodide-lock.json"))["packages"]
todo, done = ["numpy", "opencv-python", "sympy", "mpmath"], set()
while todo:
    n = todo.pop()
    if n in done:
        continue
    done.add(n)
    todo += pk[n]["depends"]
    assert hashlib.sha256(get(pk[n]["file_name"])).hexdigest() == pk[n]["sha256"], n
print(sorted(done), sum(f.stat().st_size for f in WWW.rglob("*") if f.is_file()) // 1024, "KB")
