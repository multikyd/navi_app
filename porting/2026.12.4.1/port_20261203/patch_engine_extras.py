from pathlib import Path
import re

root=Path(__file__).resolve().parent/"tmap"
out=root/"preview-native"
runtime="Lcom/kisa/naverroute/NaverRuntime;"
nav="Lcom/skt/tmap/engine/navigation/"
plan=f"{nav}route/RoutePlanType;"
rg=f"{nav}data/RGData;"
methods=re.compile(r"(?ms)^\.method [^\n]+\n.*?^\.end method")
changes={}
def edit(rel, sig, transform):
    target=out/rel
    locations=(target,root/"native-hooks"/rel,root/"full"/rel)
    text=changes.get(target) or next(p for p in locations if p.is_file()).read_text(encoding="utf-8")
    [m]=[m for m in methods.finditer(text) if m[0].splitlines()[0].split()[-1].startswith(sig)]
    changes[target]=text[:m.start()]+transform(m[0])+text[m.end():]
def replace(body, pattern, f):
    result,n=re.subn(pattern,f,body)
    assert n==1,(pattern,n)
    return result
def before(pattern, call):
    return lambda body:body if call in body else replace(body,pattern,lambda m:call+"\n\n"+m[0])
def after(pattern, call):
    return lambda body:body if call in body else replace(body,pattern,lambda m:m[0]+"\n\n"+call)
def start(body, call):
    return body if call in body else re.sub(r"(?m)^    \.line \d+",lambda m:call+"\n\n"+m[0],body,count=1)

engine="classes7.dex/com/skt/tmap/engine/navigation/"
def route_plan(body, receiver, result, selected):
    call=f"""    invoke-static {{{result}, {selected}}}, {runtime}->planForResult(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;
    move-result-object {selected}
    check-cast {selected}, {plan}"""
    return before(rf"(?m)^    invoke-virtual \{{{receiver}, {selected}\}}, [^\n]+->setRoutePlanType\(",call)(body)
edit(engine+"NavigationManager.smali","startDriving(Landroid/content/Context;"+nav+"data/DriveMode;Landroid/app/Notification;I"+nav+"route/RouteResult;IZ)",
    lambda m:route_plan(m,"v1","v6","v10"))
edit(engine+"NavigationManager.smali",f"setRouteResult({nav}route/RouteOption;{nav}route/RouteResult;I)V",
     lambda m:route_plan(m,"p0","p2","v1"))

def crossroad_flag(body):
    return body.split("\n",1)[0]+f"""
    .locals 0
    invoke-static {{p0, p1}}, Lcom/kisa/naverroute/JunctionBridge;->show(Ljava/lang/Object;Ljava/lang/Object;)Z
    move-result p0
    return p0
.end method"""
edit(engine+"NavigationManager.smali","needToShowComplexCrossroad(",crossroad_flag)
edit(engine+"livedata/CrossroadData$Companion.smali","of("+rg,
    lambda body:start(body,f"""    invoke-static {{p1}}, Lcom/kisa/naverroute/JunctionBridge;->crossroad(Ljava/lang/Object;)Ljava/lang/Object;
    move-result-object v0
    if-eqz v0, :kisa_native_crossroad
    check-cast v0, {nav}livedata/CrossroadData;
    return-object v0
    :kisa_native_crossroad"""))
edit(engine+"TmapNavigation.smali","setTvasDataWithCurrentEnergy(",
    after(r"(?m)^    invoke-direct/range \{v1 \.\. v12\}, [^\n]+->SetTvasMemory[^\n]+\n(?:\s|\.line \d+)*    move-result p1$",
          f"    invoke-static {{v2, v6, p1}}, {runtime}->onNativeApply([BZI)V"))
edit(engine+"route/RouteRepository$Companion.smali","requestRoute(Landroid/content/Context;"+nav+"route/RouteOption;Z"+nav+"route/RouteEventListener;)",
    lambda body:start(body,f"""    invoke-static/range {{p0 .. p4}}, {runtime}->repositoryRequest(Ljava/lang/Object;Landroid/content/Context;Ljava/lang/Object;ZLjava/lang/Object;)Z
    move-result v0
    if-eqz v0, :kisa_native_request
    const/4 v0, 0x0
    return-object v0
    :kisa_native_request"""))
edit("classes7.dex/com/skt/tmap/engine/p.smali","i(Z)Lcom/skt/tmap/network/ndds/dto/request/SaveRouteHistoryRequestDto;",
    lambda m: m if "->observeHistory(" in m else re.sub(r'(?m)^    return-object (\w+)$',
        lambda x:f"    invoke-static {{{x[1]}}}, {runtime}->observeHistory(Ljava/lang/Object;)V\n\n"+x[0],m))
edit("classes7.dex/com/skt/tmap/fragment/p.smali","onViewCreated(",
    after(r"(?m)^    invoke-virtual \{v7, v6, p1, p2\}, Lcom/skt/tmap/view/TmapWebView;->init\(Landroid/app/Activity;Ljava/lang/String;Z\)V$",
          "    invoke-static {v7, v6}, Lcom/kisa/naverroute/SearchPageCleanup;->attach(Landroid/webkit/WebView;Landroid/app/Activity;)V"))
request="Lcom/kisa/naverroute/RouteRequest;"
edit(engine+"network/RouteRequesterV2.smali",f"getRequestDto({nav}route/RouteOption;)",
    lambda body:body if "->collectGpsTrace(" in body else replace(body,
        r"(?m)^    if-nez v10, (:cond_\w+)(?=\s+(?:\.line \d+\s+)*invoke-static \{\}, [^\n]+->getInstance\(\)Lcom/skt/tmap/engine/navigation/TmapNavigationEngineInterface;)",
        lambda m:m[0]+f"""\n\n    invoke-static {{v1}}, {request}->collectGpsTrace(Ljava/lang/Object;)Z
    move-result v10
    if-eqz v10, {m[1]}"""))
edit(engine+"network/RouteRequesterV2.smali","request(Lretrofit2/g;)",
    after(r"(?m)^    invoke-direct \{p0, v0\}, [^\n]+->getRequestDto[^\n]+\n(?:\s|\.line \d+)*    move-result-object v2$",
          f"    invoke-static {{v0, v2}}, {request}->cleanReferenceRequest(Ljava/lang/Object;Ljava/lang/Object;)V"))
edit(engine+"SDKManager.smali","audioScript([Ljava/lang/String;I)V",
    lambda body:start(body,f"""    invoke-static/range {{p1 .. p1}}, {runtime}->routeSpeech([Ljava/lang/String;)[Ljava/lang/String;
    move-result-object p1
    if-eqz p1, :kisa_native_speech
    array-length v0, p1
    if-nez v0, :kisa_native_speech
    return-void
    :kisa_native_speech"""))
edit("classes7.dex/com/skt/tmap/mvp/presenter/x.smali","m(Z)V",
    lambda body:start(body,"""    invoke-static {}, Lcom/kisa/naverroute/DualNavigation;->recordOnly()Z
    move-result v0
    if-eqz v0, :kisa_popup_native
    const/4 p1, 0x0
    :kisa_popup_native"""))
for path,text in changes.items():
    path.parent.mkdir(parents=True,exist_ok=True)
    temp=path.with_suffix(".tmp")
    temp.write_text(text,encoding="utf-8")
    temp.replace(path)
    print(path.relative_to(out))
