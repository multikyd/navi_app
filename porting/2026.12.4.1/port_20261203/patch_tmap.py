from pathlib import Path
import re

ROOT = Path(__file__).resolve().parent / "tmap"
NEW, OUT = ROOT/"new-smali", ROOT/"native-hooks"
ROUTE = "Lcom/kisa/naverroute/"
BUMP = "Lcom/kisa/navermerge/NaverBumpBridge;"
NAVI = "Lcom/skt/tmap/engine/navigation/"
UTIL = NAVI + "util/KisaUtilj;"
RG = NAVI + "data/RGData;"
RESULT = NAVI + "route/RouteResult;"
PLAN = NAVI + "route/RoutePlanType;"
METHOD = re.compile(r"(?ms)^\.method [^\n]+\n.*?^\.end method")
changes = {}

def one(text, pattern, replacement):
    result, count = re.subn(pattern,replacement,text)
    assert count==1, (count, pattern)
    return result

def after(body, pattern, call):
    return one(body,pattern,lambda m:m[0]+"\n\n    "+call)

def before(body, pattern, call):
    return one(body,pattern,lambda m:"    "+call+"\n\n"+m[0])

def start(body, calls):
    return before(body,r"(?m)^    \.line \d+",calls) if len(re.findall(r"(?m)^    \.line \d+",body))==1 else re.sub(
        r"(?m)^    \.line \d+",lambda m:"    "+calls+"\n\n"+m[0],body,count=1)

def patch(cls, signature, edit):
    source, root = (next(NEW.glob("**/"+cls+".smali"),None),NEW) if "/" not in cls else (
        next((ROOT/"full").glob("*/"+cls+".smali"),None),ROOT/"full")
    assert source is not None, cls
    dst = OUT/source.relative_to(root)
    text = changes.get(dst) or source.read_text(encoding="utf8")
    choices = [m for m in METHOD.finditer(text) if m[0].splitlines()[0].split()[-1]==signature]
    m, = choices
    changed = edit(m[0])
    assert changed!=m[0], (cls,signature)
    changes[dst] = text[:m.start()] + changed + text[m.end():]
    print(cls, signature, flush=True)

def calls(*instructions):
    return "\n\n    ".join(instructions)

def invoke(owner, method, registers, proto):
    return f"invoke-static {{{registers}}}, {owner}->{method}{proto}"

def route_hook(cls, signature, name, body, argument="Landroid/app/Activity;"):
    patch(cls, signature, lambda m:start(m,
        f"invoke-static/range {{p0 .. p0}}, {ROUTE}{body};->{name}({argument})V"))

patch("TmapApplication","onCreate()V",lambda m:after(m,
    r"(?m)^    invoke-super \{v1\}, Lcom/skt/tmap/Hilt_TmapApplication;->onCreate\(\)V$",
    calls('const-string/jumbo v0, "tmap"',
          invoke("Lcom/kisa/transport/NaviAppState;","init","v1, v0","(Landroid/content/Context;Ljava/lang/String;)V"),
          invoke(BUMP,"init","v1","(Landroid/content/Context;)V"))))

for method,hook in (("onPause()V","pause"),("onResume()V","resume"),("onUserInteraction()V","interaction")):
    route_hook("TmapNewMainActivity",method,hook,"HomeIdleBridge")
patch("TmapNewMainActivity","onWindowFocusChanged(Z)V",lambda m:start(m,
    f"invoke-static/range {{p0 .. p1}}, {ROUTE}HomeIdleBridge;->focus(Landroid/app/Activity;Z)V"))
route_hook("TmapSearchResultKtActivity","onCreate(Landroid/os/Bundle;)V","attach","NaverPlaceSearch")
patch("TmapHybridSearchActivity","onCreate(Landroid/os/Bundle;)V",lambda m:
    before(m,r"(?m)^    return-void$",f"invoke-static/range {{p0 .. p0}}, {ROUTE}NaverPlaceSearch;->openAriaSearch(Landroid/app/Activity;)V"))

def guidance(body, ref, simulation):
    suffix = [
        invoke(ROUTE+"TmapBumpFeed;","capture",ref,"(Ljava/lang/Object;)V"),
        invoke(BUMP,"apply",ref,f"({RG})V"),
        invoke(ROUTE+"NaverRuntime;","onGuidance",ref,"(Ljava/lang/Object;)V"),
        invoke(UTIL,"postOpaKrRgdata",ref,f"({RG})V"),
    ]
    if not simulation:
        suffix.insert(3,invoke(NAVI+"LiveSignalHeartbeat;","record",ref,f"({RG})V"))
        return before(body,r"(?m)^    iput-object v0, p0, [^\n]+->lastRGData:[^\n]+$",calls(*suffix))
    return after(body,r"(?m)^    iget-object p0, p0, [^\n]+->lastRGData:[^\n]+$",calls(*suffix))

patch("TmapNavigation",f"getRouteGuidance(){RG}",lambda m:guidance(m,"v0",False))
patch("TmapNavigation",f"getSimulationRouteGuidance(III){RG}",lambda m:guidance(m,"p0",True))
patch("TmapNavigationEngine",f"getRouteGuidance(){RG}",lambda m:before(m,
    r"(?m)^    return-object v0$",calls(invoke(BUMP,"apply","v0",f"({RG})V"),
         invoke(NAVI+"LiveSignalHeartbeat;","record","v0",f"({RG})V"))))
patch("TmapNavigationEngine",f"getSimulationRouteGuidance(III){RG}",lambda m:before(m,
    r"(?m)^    return-object v0$",calls(invoke(BUMP,"apply","v0",f"({RG})V"),invoke(UTIL,"postOpaKrRgdata","v0",f"({RG})V"))))

manager="NavigationManager"
patch(manager,"stopDriving(Z)V",lambda m:start(m,invoke(ROUTE+"NaverRuntime;","onStopped","","()V")))
def drive(body):
    body=after(body,r"(?m)^    move-object/from16 v6, p5$",calls(
       invoke(ROUTE+"DualNavigation;","forDriving","v6","(Ljava/lang/Object;)Ljava/lang/Object;"),
       "move-result-object v6", "check-cast v6, "+RESULT))
    body,count=re.subn(r"(?m)^    return-void$",f"    invoke-static/range {{p0 .. p0}}, {ROUTE}NaverRuntime;->onStarted(Ljava/lang/Object;)V\n\n    return-void",body)
    assert count==2
    return body
patch(manager,f"startDriving(Landroid/content/Context;{NAVI}data/DriveMode;Landroid/app/Notification;I{RESULT}IZ)V",drive)
patch(manager,f"getRouteSummaryInfo(){NAVI}data/RouteSummaryInfo;",lambda m:re.sub(
    r"(?m)^    return-object (p0|v2)$",
    lambda x:"    "+invoke(UTIL,"postOpaKrRoute",x[1],"(Ljava/lang/Object;)V")+"\n\n"+x[0],m))

def route_vertices(body):
    marker = r"(?m)^    invoke-interface \{p0, p2, (?:p1|v0)\}, [^\n]+->selectRoute\(IZ\)Z$"
    assert len(re.findall(marker,body))==2
    return re.sub(marker,lambda match:match[0]+"\n\n    "+calls(
        f"invoke-interface {{p0}}, {NAVI}TmapNavigationEngineInterface;->getVertexArray()[{NAVI}coordination/TmapNaviPoint;",
        "move-result-object v0",invoke(UTIL,"postOpaKrvrtx","v0","(Ljava/lang/Object;)V")),body)
patch(manager,f"notifyOnRouteChanged({NAVI}data/DriveMode;I)V",route_vertices)

def supplement(body):
    return after(body,r"(?m)^    iget-object p0, p0, [^\n]+->emptySdiData:[^\n]+$",calls(
        invoke(BUMP,"mapSupplement","p1, p0",f"({RG}Ljava/lang/Object;)Ljava/lang/Object;"),
        "move-result-object p0",f"check-cast p0, {NAVI}livedata/ObservableSDIDataOnMap;"))
patch(manager,f"getSdiData({RG}){NAVI}livedata/ObservableSDIDataOnMap;",supplement)

def apply_result(body):
    return after(body,r"(?m)^    invoke-virtual/range \{v1 \.\. v11\}, [^\n]+->setTvasDataWithCurrentEnergy[^\n]+$",
      calls("move-result v0",invoke(ROUTE+"NaverRuntime;","onApplyResult","p1, v0","(Ljava/lang/Object;I)V")))
patch("TmapNavigation",f"applyRouteResult({RESULT}I)V",apply_result)

def reroute(body):
    return start(body,calls(
        f"invoke-static/range {{p0 .. p3}}, {ROUTE}NaverRuntime;->deferReroute(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Z",
        "move-result v0","if-eqz v0, :kisa_reroute","return-void",":kisa_reroute",
        f"invoke-static/range {{p0 .. p3}}, {ROUTE}NaverRuntime;->adaptReroute(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;",
        "move-result-object v0",f"check-cast v0, {NAVI}NavigationManager$RerouteType;","move-object/from16 p3, v0"))
patch(manager,f"requestRoute({NAVI}route/RouteOption;{NAVI}route/RouteEventListener;{NAVI}NavigationManager$RerouteType;)V",reroute)

def signal(body):
    # Native signal state remains the source. C4 and the map see the same packet.
    return start(body, calls(
      f"invoke-static/range {{p1 .. p1}}, {NAVI}LiveSignalHeartbeat;->onSignal({NAVI}data/TrafficSignalStateInfo;)V",
      f"invoke-static/range {{p1 .. p1}}, {UTIL}->postOpaKrSSinf({NAVI}data/TrafficSignalStateInfo;)V"))
patch("com/skt/tmap/trafficlight/b",f"onSignalInfoChanged({NAVI}data/TrafficSignalStateInfo;)V",signal)
patch("com/skt/tmap/trafficlight/b",f"c({NAVI}data/TrafficSignalStateInfo;Ljava/lang/String;)V",
    lambda body:start(body,calls(
        "invoke-static/range {p0 .. p0}, Lcom/kisa/transport/SignalPanel;->observeNative(Ljava/lang/Object;)V")))

for dst, body in changes.items():
    dst.parent.mkdir(parents=True,exist_ok=True)
    if not dst.exists() or dst.read_text(encoding="utf8")!=body:
        temp = dst.with_suffix(".smali.new")
        temp.write_text(body,encoding="utf8")
        temp.replace(dst)
