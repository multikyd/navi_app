from pathlib import Path
import subprocess
from zipfile import ZipFile
from release_version import updater_source

root = Path(__file__).resolve().parent/"tmap"
jdk = Path("C:/Program Files/Java/jdk-24/bin")
sdk = Path.home()/"AppData/Local/Android/Sdk"
android = sdk/"platforms/android-36/android.jar"
compiled = root/"preview-compiled"
compiled.mkdir(exist_ok=True)
overrides = {p.name:p for p in (root/"preview-java").glob("*.java")}
assert set(overrides)=={"HomeIdleBridge.java","PreviewBridge.java","RoutineBridge.java","TmapRecovery.java","VoicePlaceBridge.java","VoiceRouteBridge.java"}
args=[]
for line in (root.parent.parent/"tmap.javac").read_text(encoding="utf-8-sig").splitlines():
    path=root.parent.parent / line
    if path.name == "NaviUpdater.java":
        path=updater_source(path,root/"common-src"/path.name)
    args.append('"'+overrides.get(path.name,path).as_posix()+'"')
argfile=root/"preview-javac.args"
argfile.write_text("\n".join(args),encoding="utf8")
def run(*args):
    subprocess.run(list(map(str,args)),check=True)
run(jdk/"javac.exe","--release","8","-encoding","UTF-8","-cp",android,"-d",compiled,"@"+str(argfile))
for group, packages in {
    "preview": ("com/kisa/naverroute/","com/kisa/routine/"),
    "common": ("com/kisa/transport/","com/kisa/update/"),
}.items():
    jar=root/f"{group}-helpers.jar"
    with ZipFile(jar,"w") as z:
        for p in compiled.rglob("*.class"):
            name=p.relative_to(compiled).as_posix()
            if name.startswith(packages):
                z.write(p,name)
    output=root/f"{group}-helper-dex"
    output.mkdir(exist_ok=True)
    run(jdk/"java.exe","-cp",sdk/"build-tools/36.0.0/lib/d8.jar","com.android.tools.r8.D8",
        "--min-api","28","--lib",android,"--classpath",compiled,"--output",output,jar)
