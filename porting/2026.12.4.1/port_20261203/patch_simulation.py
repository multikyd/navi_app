from pathlib import Path
import re
import subprocess

root=Path(__file__).resolve().parent/"tmap"
work=root.parent.parent/"toolkit"
java=Path("C:/Program Files/Java/jdk-24/bin/java.exe")
stage=root/"simulation-smali"
methods=re.compile(r"(?ms)^\.method [^\n]+\n.*?^\.end method")

def method(text,name):
    result=[m for m in methods.finditer(text) if m[0].splitlines()[0].split()[-1].startswith(name)]
    assert len(result)==1,(name,len(result))
    return result[0]

for relative, sig, anchor in [
    ("classes7.dex/com/skt/tmap/engine/navigation/TmapNavigation.smali","getSimulationRouteGuidance(III)",
     "->getRouteGuidance(Ljava/lang/Object;III)Z"),
    ("classes4.dex/com/tmapmobility/tmap/tmapnavigationengine/TmapNavigationEngine.smali","getSimulationRouteGuidance(III)",
     "->nativeGetSimulationRouteGuidance(IIILcom/skt/tmap/engine/navigation/data/RGData;)Z"),
]:
    path=root/"preview-native"/relative
    source=path if path.is_file() else root/"native-hooks"/relative
    prior, = (root/"old-smali").glob("**/"+Path(relative).name)
    previous=method(prior.read_text(encoding="utf-8"),sig)[0]
    text=source.read_text(encoding="utf-8")
    current=method(text,sig)
    assert anchor in current[0] and anchor in previous and "->heldFrame(II)" in previous
    path.parent.mkdir(parents=True,exist_ok=True)
    temp=path.with_suffix(".smali.new")
    temp.write_text(text[:current.start()]+previous+text[current.end():],encoding="utf-8")
    temp.replace(path)

relative="classes7.dex/com/skt/tmap/trafficlight/b.smali"
current=root/"native-hooks"/relative
text=current.read_text(encoding="utf-8")
detail="Lcom/skt/tmap/engine/navigation/data/TrafficSignalStateInfo;"
navi="Lcom/skt/tmap/engine/navigation/"
post=f"    invoke-static/range {{p1 .. p1}}, {navi}util/KisaUtilj;->postOpaKrSSinf({detail})V"
assert text.count(post)==1
text=text.replace(post,f"""    invoke-static/range {{p1 .. p1}}, {navi}SimulationSignalStop;->onSignal({detail})V

{post}

    invoke-static {{}}, {navi}SimulationSignalBridge;->isActive()Z
    move-result p0
    if-eqz p0, :kisa_live_signal
    invoke-static {{}}, {navi}SimulationSignalBridge;->refreshSignal()V
    return-void

    :kisa_live_signal
    const/4 p0, 0x0""")
summary="Lcom/skt/tmap/engine/navigation/util/TrafficSignalInfo;"
store=f"    sput-object v9, Lcom/skt/tmap/trafficlight/b;->j:{summary}"
assert text.count(store)==1
text=text.replace(store,store+f"\n\n    invoke-static {{v9}}, {navi}util/KisaUtilj;->postOpaKrSinf({summary})V")
output=root/"preview-native"/relative
output.parent.mkdir(parents=True,exist_ok=True)
tmp=output.with_suffix(".smali.new")
tmp.write_text(text,encoding="utf-8")
tmp.replace(output)

for src in (root/"carry-smali").rglob("*.smali"):
    text=src.read_text(encoding="utf-8")
    text=text.replace("Lkotlin/jvm/functions/Function0", "Lkotlin/jvm/functions/a")
    # The new Tmap obfuscates Kotlin Intrinsics. These calls map to standard Java semantics.
    text=text.replace("Lkotlin/jvm/internal/Intrinsics;->areEqual(Ljava/lang/Object;Ljava/lang/Object;)Z",
                      "Ljava/util/Objects;->equals(Ljava/lang/Object;Ljava/lang/Object;)Z")
    for name in ("checkNotNullExpressionValue", "checkNotNullParameter"):
        text=text.replace(f"Lkotlin/jvm/internal/Intrinsics;->{name}(Ljava/lang/Object;Ljava/lang/String;)V",
                          "Ljava/util/Objects;->requireNonNull(Ljava/lang/Object;Ljava/lang/String;)Ljava/lang/Object;")
    if src.stem=="SimulationSignalBridge":
        text=text.replace("Lcom/tmapmobility/tmap/sdk/cits/CITSRepository;->m()V",
                          "Lcom/tmapmobility/tmap/sdk/cits/f;->p()V")
        text=text.replace("Lcom/tmapmobility/tmap/sdk/cits/CITSRepository;->q(Ljava/util/ArrayList;)V",
                          "Lcom/tmapmobility/tmap/sdk/cits/f;->s(Ljava/util/ArrayList;)V")
        text=text.replace("Lcom/tmapmobility/tmap/sdk/cits/a;","Lcom/tmapmobility/tmap/sdk/cits/b;")
    elif src.stem=="SimulationSignalDisplay":
        text=text.replace("Lcom/skt/tmap/trafficlight/b;","Lcom/tmapmobility/tmap/feature/navigation/core/i;")
        text=text.replace("Lcom/skt/tmap/trafficlight/TrafficSignalInfoRepository;","Lcom/skt/tmap/trafficlight/b;")
    elif src.stem=="KisaUtilj":
        text,count=re.subn(r"(?ms)^\.method public static example\(\)V\n.*?^\.end method\n","",text)
        assert count==1
    target=stage/src.relative_to(root/"carry-smali")
    target.parent.mkdir(parents=True,exist_ok=True)
    tmp=target.with_suffix(".smali.new")
    tmp.write_text(text,encoding="utf-8")
    tmp.replace(target)

subprocess.run(list(map(str,[java,"-cp",work/"tools/apktool.jar",work/"Assemble.java",
                             stage,root/"carried-batch.dex"])),check=True)
