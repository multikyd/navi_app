import os
from pathlib import Path
import shutil
import subprocess
import sys

ROOT = Path(__file__).resolve().parent / sys.argv[1]
JAVA = Path("C:/Program Files/Java/jdk-24/bin/java.exe")
WORK = ROOT.parent.parent / "toolkit"
preview = "--preview" in sys.argv
patch = ROOT / ("preview-native" if preview else "native-hooks")
lossless = "--lossless" in sys.argv
full = ROOT / ("indexed" if lossless else "full")
output = ROOT / ("rebuilt-preview-native" if preview else "rebuilt-native")
output.mkdir(exist_ok=True)

roots = [ROOT/"native-hooks", patch] if preview else [patch]
only = {a.partition("=")[2] for a in sys.argv[2:] if a.startswith("--only=")}
names = set()
index = {}
def descriptor(source):
    with source.open(encoding="utf8") as handle:
        return handle.readline().rstrip().split()[-1]
for current in roots:
    for dex in sorted(current.iterdir()):
        if only and dex.name not in only:
            continue
        names.add(dex.name)
        if lossless and dex.name not in index:
            paths=list((full/dex.name).glob("*.smali"))
            index[dex.name]={descriptor(file):file for file in paths}
            assert len(index[dex.name])==len(paths) and paths, dex.name
        for entry in dex.rglob("*.smali"):
            target = index[dex.name][descriptor(entry)] if lossless else full / dex.name / entry.relative_to(dex)
            assert target.is_file(), entry
            shutil.copyfile(entry, target)
groups={
    "classes5.dex":"com/tmapmobility/adot/core/,org/checkerframework/,com/google/android/gms/",
    "classes7.dex":"com/skt/tmap/advertise/,com/tmapmobility/main_ad_video/,com/tmapmobility/main/smartbanner/",
}
for name in sorted(names):
    args = [JAVA, "-Xmx1600m", "-cp", WORK/"tools/apktool.jar"]
    if preview and name in groups:
        args.append(Path(__file__).with_name("AssembleGroup.java"))
        for spill, file in (("false",name),("true","spill-"+name)):
            subprocess.run(list(map(str,args+[full/name,output/file,spill,groups[name]])),check=True)
    else:
        subprocess.run(list(map(str,args+[WORK/"Assemble.java",full/name,output/name])),check=True)
    print(name, (output/name).stat().st_size, flush=True)
