from pathlib import Path

stage = Path(__file__).resolve().parent.parent
source = stage / "patches/tmap-routine/com/kisa/naverroute"
output = Path(__file__).resolve().parent / "tmap/preview-java"
output.mkdir(exist_ok=True)

names = {
    "HomeIdleBridge": {},
    "PreviewBridge": {
        "com.skt.tmap.mvp.fragment.TmapRoutePreviewFragment":"com.skt.tmap.mvp.fragment.vc",
        "X0":"Z", "W0":"Y", "p0":"V", "D":"C0", "T":"S0", "j0":"i1",
        "k0":"j1", "u0":"v1", "C5":"E3", "t5":"v3", "x5":"z3",
    },
    "TmapRecovery": {"T":"S0", "j0":"i1", "C5":"E3", "t5":"v3"},
    "RoutineBridge": {"u0":"v1", "p0":"V"},
    "VoicePlaceBridge": {"T0":"W", "a0":"c0"},
    "VoiceRouteBridge": {},
}
external = stage/"external-src/tmap-route/com/kisa/naverroute"
for name, aliases in names.items():
    folder = external if name == "HomeIdleBridge" else source
    text = (folder/(name+".java")).read_text(encoding="utf-8")
    if name == "HomeIdleBridge":
        before = 'Object vm=RouteRequest.get(a,"c0"),flow=RouteRequest.field(vm.getClass(),"i").get(vm),selected=RouteRequest.get(flow,"getValue");'
        assert text.count(before) == 1
        text = text.replace(before,'Object selected=RouteRequest.get(a,"E");')
    if name == "PreviewBridge":
        text = text.replace("if(session==null||TmapRecovery.owns(session))return;",
                            "if(item==null||session==null||TmapRecovery.owns(session))return;")
        # The rebuilt preview binds its drive button via a different generated class.
        text = text.replace('field(fragment,"j0")','field(fragment,"preview-animation")')
        text = text.replace('field(f,"j0")','field(f,"preview-animation")')
        text = text.replace('getMethod("k",Object.class,Object.class).invoke(flow,null,value)',
                            'getMethod("l",Object.class).invoke(flow,value)')
        text = text.replace('getMethod("i",boolean.class)', 'getMethod("m",boolean.class)')
        text = text.replace('getMethod("g").invoke(animation)','getMethod("cancelAnimation").invoke(animation)')
    if name == "VoiceRouteBridge":
        text = text.replace('field(callback.getClass(),"a")','field(callback.getClass(),"a0")')
    for old, new in aliases.items():
        text = text.replace(f'"{old}"',f'"{new}"')
    text = text.replace('"preview-animation"','"j0"')
    (output/(name+".java")).write_text(text,encoding="utf-8")
