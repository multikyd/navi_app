from pathlib import Path
import re

ROOT = Path(__file__).resolve().parent / "naver-map"
NEW, OLD = ROOT/"new-smali", ROOT/"old-smali"
OUT = ROOT/"native-hooks"
HELPER = "Lcom/kisa/naver/"
METHOD = re.compile(r"(?ms)^\.method [^\n]+\n.*?^\.end method")
changes = {}

def once(body, old, new):
    assert body.count(old) == 1, old
    return body.replace(old, new)

def before_return(body, call):
    assert "    return-void" in body
    return body.replace("    return-void", f"    {call}\n\n    return-void")

def at_start(body, fragment):
    # Skip parameter annotations so they stay attached to the original method.
    start = re.search(r"(?m)^    (?:\.line |(?:[a-z][a-z-]+[ /]))", body)
    assert start
    return body[:start.start()] + fragment + "\n\n" + body[start.start():]

def early(body, instructions):
    return at_start(body, f"    invoke-static {{}}, {HELPER}CompanionMode;->background()Z\n\n"
                          "    move-result v0\n\n    if-eqz v0, :kisa_original\n\n"
                          + instructions + "\n\n    :kisa_original")

def patch(name, selector, edit):
    src, = NEW.glob(f"**/{name}.smali")
    out = OUT/src.relative_to(NEW)
    body = changes.get(out) or src.read_text(encoding="utf-8")
    methods = [m for m in METHOD.finditer(body) if selector(m[0])]
    assert len(methods) == 1, (name, [m[0].splitlines()[0] for m in methods])
    m, = methods
    result = edit(m[0])
    if name == "AudioControlImpl":
        result = result.replace(HELPER+"CompanionMode;->background()Z",
                                HELPER+"CompanionMode;->shouldMuteAudio()Z")
    changes[out] = body[:m.start()] + result + body[m.end():]
    print(name, result.splitlines()[0][:140])

def signature(prefix):
    return lambda m: any(word.startswith(prefix) for word in m.splitlines()[0].split()[1:])

def bridge(name, param, argument="Ljava/lang/Object;"):
    return f"invoke-static/range {{{param} .. {param}}}, {HELPER}NaverBridge;->{name}({argument})V"

patch("NaverMapApp", signature("onCreate()"), lambda m: before_return(m,bridge("init","p0","Landroid/content/Context;")))
patch("GuidanceInfo", signature("<init>(Lcom/naver/maps/navi/v2/api/GuidanceSession;Ljava/util/List;)"),
      lambda m: before_return(m,bridge("onSession","p1")))
for name in ("RouteGuidanceSession", "SafeGuidanceSession"):
    patch(name, signature("a()V"), lambda m: before_return(m,bridge("onStop","p0")))
    patch(name, lambda m: "$onGuidePointChange" in m and "GuidePoint;)V" in m.splitlines()[0],
          lambda m: before_return(m,bridge("onPoint","p0")))

patch("AudioControlImpl", lambda m: "->onRequestGuide(" in m, lambda m: early(m,
      "    invoke-virtual {p1}, Lcom/naver/maps/navi/v2/internal/audio/InternalAudioGuide;->complete()V\n\n"
      "    sget-object v0, Lkotlin/Unit;->a:Lkotlin/Unit;\n\n    return-object v0"))
patch("AudioControlImpl", signature("o(Lcom/naver/maps/navi/v2/internal/audio/InternalAudioGuide;)Z"),
      lambda m: early(m,"    return v0"))

def merge(body):
    existing = re.search(r"    invoke-static \{v0\}, Lkotlin/collections/CollectionsKt;->b\(Ljava/util/List;\)Ljava/util/List;[\s\S]*?    move-result-object p1", body)[0]
    return once(body, existing, existing.replace("move-result-object p1", "move-result-object v0")
      + f"\n\n    invoke-static {{p1, v0}}, {HELPER}TmapBumpMerge;->merge(Ljava/lang/Object;Ljava/util/List;)Ljava/util/List;\n\n"
      "    move-result-object p1")

patch("SafetyGuidanceManager", signature("c(Lcom/naver/maps/navi/v2/internal/guidance/session/InternalGuidanceSession;)V"), merge)

def warning(name, src):
    old, = OLD.glob("**/InternalGuidanceSafety.smali")
    previous, = [m for m in METHOD.findall(old.read_text(encoding="utf-8")) if signature(name)(m)]
    # Native getters used by this branch still exist with the same signatures.
    getter = re.findall(r"->(?:getSpeedLimit-ujHrAxs|getCurrentSpeed-CfrO8c4|getSectionSpeedCamera|getAverageSpeed-CfrO8c4|u|unbox-impl)\([^\n]+", previous)
    assert len(getter) >= 4 and all(part in src for part in getter), (name,getter)
    return previous

for method in ("v()Z", "w()Z"):
    patch("InternalGuidanceSafety", signature(method), lambda m: warning(method,m))

patch("FloatingWidgetManager", signature("a(Landroid/view/View;Landroid/view/WindowManager$LayoutParams;)V"),
      lambda m: early(m,
          "    invoke-virtual {p0, p1}, Lcom/naver/map/feature/navigation/minitbt/FloatingWidgetManager;->e(Landroid/view/View;)V\n\n    return-void"))

def quiet_overlay(body):
    target = re.search(r"(?m)^    if-eqz v0, (:\w+)", body)[1]
    assert body.count(target) >= 2 and "->j()V" in body.split("    "+target+"\n")[1]
    return at_start(body, f"    invoke-static {{}}, {HELPER}CompanionMode;->background()Z\n\n"
                          f"    move-result v0\n\n    if-nez v0, {target}")

patch("MiniTbtManager", signature("q()V"), quiet_overlay)

def attach_map(body):
    old = '    const-string v4, "getMap(...)"'
    assert re.search(r"move-result-object v3(?:\s|\.line \d+)+const-string v4, \"getMap\(\.\.\.\)\"", body)
    return once(body, old, f"    invoke-static {{v3}}, {HELPER}MergedBumpMarkers;->attachNaverMap(Ljava/lang/Object;)V\n\n"+old)

for name in ("NaviRouteGuidanceFragment","NaviSafeDrivingFragment"):
    patch(name, lambda m: '"getMap(...)"' in m and m.splitlines()[0].endswith("Lkotlin/Unit;"), attach_map)

def placement(body):
    old = "    return-object v0"
    return once(body, old,
      f"    invoke-static {{v0}}, {HELPER}SignalLayoutGap;->shiftSafety(Ljava/lang/Object;)Ljava/lang/Object;\n\n"
      "    move-result-object v0\n\n"
      "    check-cast v0, Lcom/naver/map/feature/navigation/renewal/component/compose/layout/SlotPlacement;\n\n"+old)

for cls, method in (("RouteGuidancePlacements","H()"),("SafeDrivingPlacements","p()")):
    patch(cls, signature(method), placement)

for out, text in changes.items():
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text(text, encoding="utf-8")
