import copy
import hashlib
import json
from pathlib import Path
import re
import subprocess
import sys
from zipfile import ZipFile
from dex_classes import definitions

STAGE = Path(__file__).resolve().parent
app = sys.argv[1]
root = STAGE / app
source = root / "merged-original.apk"
unsigned = root / "port-unsigned.apk"
aligned = root / "port-aligned.apk"
old = STAGE.parent / f"{app}-kisa.apk"
manifest = json.loads((root / "source-manifest.json").read_text(encoding="utf-8"))
preview = app=="tmap" and "--preview" in sys.argv
suffix = "batch-check" if "--batch" in sys.argv else ("route-check" if preview else "port-preview")
final = root / f"{app}-{manifest['version_name']}-{suffix}.apk"
candidate = final.with_suffix(".pending.apk")
JAVA = Path("C:/Program Files/Java/jdk-24/bin/java.exe")
SDK = Path.home() / "AppData/Local/Android/Sdk/build-tools/36.0.0"
CERT = "0d774b5cb060ac8a7ccb64a6191803336204c3c986e353f7f941c49fa5282d3b"
SIGNER = [JAVA, "-jar", SDK/"lib/apksigner.jar"]

def run(*args):
    result = subprocess.run(list(map(str,args)),capture_output=True,text=True,encoding="utf-8",errors="replace")
    if result.returncode:
        raise RuntimeError(result.stdout+result.stderr)
    return result.stdout

def signature(name):
    return name=="stamp-cert-sha256" or re.fullmatch(r"META-INF/[^/]+\.(?:MF|SF|RSA|DSA|EC)", name, re.I)

replacements = {dex.name:dex.read_bytes() for dex in (root/"rebuilt-native").glob("*.dex")}
if preview:
    overrides = {dex.name:dex.read_bytes() for dex in (root/"rebuilt-preview-native").glob("*.dex")}
    assert {"classes2.dex","classes7.dex","spill-classes7.dex"} <= overrides.keys()
    spill = [overrides.pop(key) for key in sorted(overrides) if key.startswith("spill-")]
    replacements.update(overrides)
required = {"classes.dex", "classes5.dex", "classes27.dex"} if app=="naver-map" else {"classes4.dex","classes7.dex"}
assert required <= replacements.keys(), (required, replacements.keys())
companion_libraries = ("lib/arm64-v8a/libnavermaphmac.so",) if preview else ()
with ZipFile(source) as originals, ZipFile(old) as previous, ZipFile(unsigned, "w") as out:
    names = set(originals.namelist())
    assert replacements.keys() <= names
    for info in originals.infolist():
        if signature(info.filename):
            continue
        metadata = copy.copy(info)
        metadata.extra = b""
        out.writestr(metadata,replacements.get(info.filename) or originals.read(info))
    for name in companion_libraries:
        if name not in names:
            metadata = copy.copy(previous.getinfo(name))
            metadata.extra = b""
            out.writestr(metadata, previous.read(name))
    number = len([name for name in names if re.fullmatch(r"classes\d*\.dex",name)])
    inherited = [41] if app=="naver-map" else [34,35,36]
    if app=="tmap":
        number += 1
        extra="carried-batch.dex" if "--batch" in sys.argv and preview else "carried-preview-final.dex"
        out.writestr(f"classes{number}.dex",(root/extra).read_bytes())
    for index in inherited:
        number += 1
        target=f"classes{number}.dex"
        assert target not in names
        if app=="naver-map":
            data=(root/"rebuilt-helper/classes.dex").read_bytes()
        elif preview and index==36:
            data=(root/"preview-helper-dex/classes.dex").read_bytes()
        elif preview and index==34:
            data=(root/"common-helper-dex/classes.dex").read_bytes()
        else:
            data=previous.read(f"classes{index}.dex")
        out.writestr(target,data)
    if preview:
        for item in spill:
            number+=1
            out.writestr(f"classes{number}.dex",item)

run(SDK/"zipalign.exe","-f","-P","16","4",unsigned,aligned)
run(*SIGNER,"sign","--v4-signing-enabled","false","--ks",Path.home()/".android/debug.keystore",
    "--ks-key-alias","androiddebugkey","--ks-pass","pass:android","--key-pass","pass:android","--out",candidate,aligned)
assert CERT in run(*SIGNER,"verify","--print-certs",candidate)
run(SDK/"zipalign.exe","-c","-P","16","4",candidate)
badging = run(SDK/"aapt.exe","dump","badging",candidate.relative_to(Path.cwd()))
assert f"name='{manifest['package_name']}'" in badging and f"versionCode='{manifest['version_code']}'" in badging
with ZipFile(candidate) as out, ZipFile(source) as merged:
    assert out.testzip() is None
    assert all(out.getinfo(name).compress_type == 0 for name in companion_libraries)
    untouched = set(merged.namelist()) - replacements.keys()
    assert all(merged.read(n)==out.read(n) for n in untouched if not signature(n))
    missing=definitions(merged)-definitions(out)
    assert not missing, ("Original classes missing",len(missing),sorted(missing)[:12])
candidate.replace(final)
with final.open("rb") as stream:
    digest = hashlib.file_digest(stream,"sha256").hexdigest()
print(final, final.stat().st_size, digest, sep="\n")
