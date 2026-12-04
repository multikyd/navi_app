from pathlib import Path
import re
import subprocess
from tempfile import TemporaryDirectory

root = Path(__file__).resolve().parent/"tmap"
out = root/"preview-native"
methods = re.compile(r"(?ms)^\.method [^\n]+\n.*?^\.end method")
bridge = "Lcom/kisa/naverroute/PreviewBridge;"
plan = "Lcom/skt/tmap/engine/navigation/route/RoutePlanType;"
card = "Lcom/skt/tmap/data/RoutePreviewData;"
vm = "Lcom/skt/tmap/mvp/viewmodel/d3;"

classes = (
    "com/skt/tmap/engine/navigation/route/RoutePlanType",
    "com/skt/tmap/mvp/fragment/vc",
    "com/skt/tmap/mvp/viewmodel/d3",
    "com/skt/tmap/activity/TmapRoutePreviewActivity",
)
with TemporaryDirectory(dir=root) as folder:
    pristine = Path(folder)
    plan_file = pristine/"classes.tsv"
    plan_file.write_text("status\n"+"".join(f"X\tX\tX\tX\tX\tL{name};->placeholder()V\n" for name in classes),
                         encoding="utf8")
    java = Path("C:/Program Files/Java/jdk-24/bin/java.exe")
    apktool = root.parent.parent/"toolkit/tools/apktool.jar"
    subprocess.run(list(map(str, [java, "-cp", apktool, Path(__file__).with_name("DumpClasses.java"),
                                 root/"merged-original.apk", pristine, plan_file])), check=True)
    originals = {file.relative_to(pristine).as_posix(): file.read_text(encoding="utf8")
                 for file in pristine.rglob("*.smali")}

def rewrite(rel, transform):
    existing = root/"native-hooks"/rel
    file = out/rel
    text = existing.read_text(encoding="utf8") if existing.is_file() else originals[rel]
    text = transform(text)
    file.parent.mkdir(parents=True,exist_ok=True)
    file.write_text(text,encoding="utf8")
    print(rel,flush=True)

def edit(text, name, transform):
    [m] = [m for m in methods.finditer(text) if m[0].splitlines()[0].split()[-1].startswith(name)]
    return text[:m.start()]+transform(m[0])+text[m.end():]

def first(body, code):
    return re.sub(r"(?m)^    \.line \d+",lambda m:code+"\n\n"+m[0],body,count=1)

def scheme(text):
    text = text.replace("# static fields","# static fields\n.field public static final enum Naver_Recommend:"+plan)
    text = edit(text, "$values()",lambda m:m.replace(".locals 14",".locals 15").replace(
        "    filled-new-array/range {v0 .. v13}",
        f"    sget-object v14, {plan}->Naver_Recommend:{plan}\n\n    filled-new-array/range {{v0 .. v14}}"))
    marker=f"    invoke-static {{}}, {plan}->$values()[{plan}"
    assert text.count(marker)==1
    begin=f"""    new-instance v0, {plan}
    const-string v1, "Naver_Recommend"
    const/16 v2, 0xe
    invoke-direct {{v0, v1, v2}}, {plan}-><init>(Ljava/lang/String;I)V
    sput-object v0, {plan}->Naver_Recommend:{plan}

"""
    return text.replace(marker,begin+marker)

rewrite("classes7.dex/com/skt/tmap/engine/navigation/route/RoutePlanType.smali",scheme)

def fragment(text):
    def attach(body):
        tail = """    move-result-object p0

    .line 474
    invoke-virtual {p0}, Lcom/skt/tmap/mvp/viewmodel/d3;->g3()Z

    .line 475
    .line 476
    .line 477
    move-result p0

    .line 478
    invoke-virtual {p1, p0}, Lcom/skt/skaf/l001mtm091/databinding/n7;->l(Z)V"""
        assert body.count(tail) == 1
        body = body.replace(tail, tail.replace("p0", "p2"))
        key = "    return-void"
        assert body.count(key)==1
        return body.replace(key,f"    invoke-static/range {{p0 .. p0}}, {bridge}->attach(Ljava/lang/Object;)V\n\n"+key)
    def detach(body):
        return first(body,f"    invoke-static/range {{p0 .. p0}}, {bridge}->detach(Ljava/lang/Object;)V")
    return edit(edit(text,"onViewCreated(",attach),"onDestroyView()",detach)

rewrite("classes2.dex/com/skt/tmap/mvp/fragment/vc.smali",fragment)

def view_model(text):
    def custom_selection(body):
        return first(body,f"""    sget-object v0, {plan}->Naver_Recommend:{plan}
    if-ne p1, v0, :kisa_native_plan
    iput-object p1, p0, {vm}->V0:{plan}
    iget-object v0, p0, {vm}->S0:Lkotlinx/coroutines/flow/i3;
    invoke-virtual {{v0, p1}}, Lkotlinx/coroutines/flow/i3;->l(Ljava/lang/Object;)V
    return-void
    :kisa_native_plan""")
    text=edit(text,"E3(",custom_selection)
    for name in ("j3(","k3("):
        text=edit(text,name,lambda body:first(body,
          f"""    invoke-static/range {{p0 .. p2}}, {bridge}->retryWithActivity(Ljava/lang/Object;Ljava/lang/Object;I)Z
    move-result v0
    if-eqz v0, :kisa_native_retry
    return-void
    :kisa_native_retry"""))
    def selected_route(body):
        marker = f"    check-cast v2, {card}\n"
        assert body.count(marker) == 1
        hook = f"    invoke-static {{p0, v2}}, {bridge}->selected(Ljava/lang/Object;Ljava/lang/Object;)V"
        return body.replace(marker, marker+"\n"+hook+"\n")
    return edit(text,"v3(",selected_route)

rewrite("classes2.dex/com/skt/tmap/mvp/viewmodel/d3.smali",view_model)

def interaction(text):
    assert not any(" onUserInteraction(" in m[0].splitlines()[0] for m in methods.finditer(text))
    parent = "Lcom/skt/tmap/activity/Hilt_TmapRoutePreviewActivity;"
    assert ".super "+parent in text
    return text+f"""
.method public onUserInteraction()V
    .locals 0
    invoke-super {{p0}}, {parent}->onUserInteraction()V
    invoke-static {{p0}}, Lcom/kisa/naverroute/RoutineBridge;->previewInteraction(Landroid/app/Activity;)V
    return-void
.end method
"""

rewrite("classes7.dex/com/skt/tmap/activity/TmapRoutePreviewActivity.smali",interaction)
