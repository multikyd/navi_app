from pathlib import Path
import subprocess
from tempfile import TemporaryDirectory
from zipfile import ZipFile
from release_version import updater_source

root = Path(__file__).resolve().parent / "naver-map"
stage = root.parent.parent
jdk = Path("C:/Program Files/Java/jdk-24/bin")
sdk = Path.home() / "AppData/Local/Android/Sdk"
android = sdk/"platforms/android-36/android.jar"
source = root/"helpers-src"
override = {
    "BridgeMath.java": [("speed * 10.0 > limit * 11.0", "speed * 10.0 >= limit * 11.0")],
    "NaverBridge.java": [('  public static void onSession(Object value) {',
                          '  static Object currentSession() {return session;}\n  public static void onSession(Object value) {')],
    "CompanionMode.java": [
        ('Class<?> navi=app.getClassLoader().loadClass("com.naver.maps.navi.NaverNavi");\n  Object control=TmapBumpMerge.call(navi.getField("a").get(null),"j"),session=TmapBumpMerge.call(control,"getCurrentSession");',
         'Object session=NaverBridge.currentSession();'),
        ('Class<?> navi=app.getClassLoader().loadClass("com.naver.maps.navi.NaverNavi");\n   Object control=TmapBumpMerge.call(navi.getField("a").get(null),"j"),session=TmapBumpMerge.call(control,"getCurrentSession");\n   if(session==null)return;\n   Object audio=TmapBumpMerge.call(session,"b");\n   if(audio!=null)TmapBumpMerge.call(audio,"f",muted);',
         'Object session=NaverBridge.currentSession();if(session==null)return;Object context=TmapBumpMerge.call(session,"getSessionContext");if(context==null)return;Object audio=TmapBumpMerge.call(context,"b");if(audio!=null)TmapBumpMerge.call(audio,"j",muted);'),
    ],
    "TmapBumpMerge.java": [('call(context,"n")','call(context,"c")'),('call(context,"x")','call(context,"B")')],
}
args=[]
for row in (stage/"naver-map.javac").read_text(encoding="utf-8-sig").splitlines():
    path = stage / row
    if path.name in override:
        code = path.read_text(encoding="utf-8")
        for old,new in override[path.name]:
            assert old in code,(path.name,old)
            code=code.replace(old,new)
        path = source/path.name
        path.parent.mkdir(exist_ok=True)
        path.write_text(code,encoding="utf-8")
    elif path.name == "NaviUpdater.java":
        path = updater_source(path,source/path.name)
    args.append('"'+path.as_posix()+'"')
layout = stage/"patches/naver-watchdog/com/kisa/naver/NaverSignalLayout.java"
args.append('"'+layout.as_posix()+'"')
argfile = root/"javac.args"
argfile.write_text("\n".join(args),encoding="utf-8")
def run(*args):
    subprocess.run(list(map(str,args)),check=True)
jar=root/"helpers.jar"
with TemporaryDirectory(dir=root) as directory:
    classes = Path(directory)
    run(jdk/"javac.exe", "--release", "8", "-encoding", "UTF-8", "-cp", android, "-d", classes, "@"+str(argfile))
    with ZipFile(jar,"w") as z:
        for path in sorted(classes.rglob("*.class")):
            z.write(path,path.relative_to(classes).as_posix())
dest=root/"rebuilt-helper"
dest.mkdir(exist_ok=True)
run(jdk/"java.exe","-cp",sdk/"build-tools/36.0.0/lib/d8.jar","com.android.tools.r8.D8",
    "--min-api","28","--lib",android,"--output",dest,jar)
print(dest/"classes.dex")
