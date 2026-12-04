from pathlib import Path
import subprocess
import sys

base=Path(__file__).resolve().parent
root=base/sys.argv[1]
java=Path("C:/Program Files/Java/jdk-24/bin/java.exe")
work=base.parent/"toolkit"
roots=[root/"native-hooks"]
if (root/"preview-native").is_dir():
    roots.append(root/"preview-native")
dexes=sorted({path.name for folder in roots for path in folder.iterdir() if path.is_dir()})
only={flag.partition("=")[2] for flag in sys.argv[2:] if flag.startswith("--only=")}
if only:
    assert only <= set(dexes), only
    dexes=sorted(only)
plan=root/"indexed-dex.tsv"
plan.write_text("status\n"+"".join(f"X\tX\t{name}\tX\tX\tLjava/lang/Object;->placeholder()V\n" for name in dexes),encoding="utf8")
subprocess.run(list(map(str,[java,"-Xmx1500m","-cp",work/"tools/apktool.jar",base/"DumpClasses.java",
                             root/"merged-original.apk",root/"indexed",plan,"indexed"])),check=True)
print(sys.argv[1],", ".join(dexes),flush=True)
