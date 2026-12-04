from pathlib import Path
from subprocess import run
from zipfile import ZipFile
import sys

root = Path(__file__).resolve().parent.relative_to(Path.cwd())
sdk=Path.home()/"AppData/Local/Android/Sdk"
tools=sdk/"build-tools/36.0.0"
android=sdk/"platforms/android-36/android.jar"
jdk=Path("C:/Program Files/Java/jdk-24/bin")
naver = "--naver" in sys.argv
stage=root/("naver-probe-build" if naver else "probe-build")
stage.mkdir(exist_ok=True)
compiled=stage/"classes"
compiled.mkdir(exist_ok=True)
def execute(*args):
    run(list(map(str,args)),check=True)
sources = [root/("NaverPortProbe.java" if naver else "TmapPortProbe.java")]
if naver:
    sources.append(root.parent/"patches/tests/KisaNaverSafetyLayoutRunner.java")
else:
    sources.append(root/"TmapPlaceSearchProbe.java")
execute(jdk/"javac.exe","--release","8","-encoding","utf8","-cp",android,"-d",compiled,*sources)
jar=stage/"probe.jar"
with ZipFile(jar,"w") as z:
    for f in compiled.rglob("*.class"):
        z.write(f,f.relative_to(compiled).as_posix())
execute(jdk/"java.exe","-cp",tools/"lib/d8.jar","com.android.tools.r8.D8","--min-api","28",
        "--lib",android,"--output",stage,jar)
apk=stage/"probe-unsigned.apk"
execute(tools/"aapt2.exe","link","-I",android,"--manifest",
        root/("naver-probe-manifest.xml" if naver else "port-probe-manifest.xml"),"-o",apk)
with ZipFile(apk,"a") as z:
    z.write(stage/"classes.dex","classes.dex")
execute(jdk/"java.exe","-jar",tools/"lib/apksigner.jar","sign","--v4-signing-enabled","false",
        "--ks",Path.home()/".android/debug.keystore","--ks-key-alias","androiddebugkey",
        "--ks-pass","pass:android","--key-pass","pass:android","--out",stage/"port-probe.apk",apk)
