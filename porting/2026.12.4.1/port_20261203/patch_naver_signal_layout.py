from pathlib import Path
import re

root = Path(__file__).resolve().parent/"naver-map"
layout = "Lcom/kisa/naver/NaverSignalLayout;"
modifier = "Landroidx/compose/ui/Modifier;"

def replace(text, before, after):
    if after in text:
        return text
    assert text.count(before) == 1, before
    return text.replace(before, after)

def edit(relative, update):
    target = root/"native-hooks"/relative
    inputs = (root/"signal-compose"/relative, target, root/"full"/relative)
    source = next(path for path in inputs if path.is_file())
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_text(update(source.read_text(encoding="utf8")), encoding="utf8")
    print(relative, flush=True)

def preserve_signal_rows(text):
    pattern = r"(?ms)^\.method public static final p\(ZZLcom/naver/map/core/navigation/model/TrafficSignalInfo;Z\).*?^\.end method"
    [method] = list(re.finditer(pattern, text))
    body = replace(method[0], "    :cond_1c\n", "    :cond_1c\n    move-object v8, p2\n")
    body = replace(body, "    return-object v2",
        f"    invoke-static {{v2, v8}}, {layout}->remember(Ljava/lang/Object;Ljava/lang/Object;)V\n    return-object v2")
    return text[:method.start()]+body+text[method.end():]

edit("classes10.dex/com/naver/map/core/navigation/compose/TrafficSignalKt.smali", preserve_signal_rows)

def connect_signal_position(text):
    marker = "    move-object v6, p3\n\n    .line 52\n    invoke-static/range {v2 .. v8}, Lcom/naver/map/core/navigation/compose/TrafficSignalKt;"
    return replace(text, marker, f"""    move-object v6, p3
    invoke-static {{v2, v4}}, {layout}->track(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;
    move-result-object v4
    check-cast v4, {modifier}

    .line 52
    invoke-static/range {{v2 .. v8}}, Lcom/naver/map/core/navigation/compose/TrafficSignalKt;""")

for mode in ("RouteGuidance", "SafeDriving"):
    edit(f"classes27.dex/com/naver/map/feature/navigation/renewal/rg/compose/Navi{mode}ScreenKt.smali",
         connect_signal_position)

def use_route_safety_slot(text):
    pattern = re.compile(r"(?ms)^\.method public final ([GH])\(\)L[^\n]+\n.*?^\.end method")
    hook = """    invoke-static {v0}, Lcom/kisa/naver/SignalLayoutGap;->shiftSafety(Ljava/lang/Object;)Ljava/lang/Object;

    move-result-object v0

    check-cast v0, Lcom/naver/map/feature/navigation/renewal/component/compose/layout/SlotPlacement;

"""
    def update(m):
        body = m[0].replace(hook, "")
        return body.replace("    return-object v0", hook+"    return-object v0") if m[1]=="H" else body
    result, count = pattern.subn(update, text)
    assert count == 2
    return result

edit("classes27.dex/com/naver/map/feature/navigation/renewal/rg/compose/RouteGuidancePlacements.smali",
     use_route_safety_slot)

def separate_safety_signs(text):
    owner = "Lcom/naver/map/core/navigation/compose/SafetyControlKt;"
    helper = f"""    instance-of v5, v0, Lcom/naver/map/core/navigation/compose/SafeControlUiState$SpeedLimit;
    if-nez v5, :kisa_speed_limit
    invoke-static {{v1}}, {owner}->kisaSignPadding({modifier}){modifier}
    move-result-object v1
    :kisa_speed_limit
    const/4 v5, 0x0
"""
    marker = "    .line 65\n    invoke-static/range {v0 .. v5}, Lcom/naver/map/core/navigation/compose/SafeControlKt;"
    text = replace(text, marker, helper+"\n"+marker)
    if ".method private static kisaSignPadding" in text:
        return text
    return text+f"""
.method private static kisaSignPadding({modifier}){modifier}
    .locals 7
    move-object v0, p0
    const/4 v1, 0x0
    const/high16 v2, 0x41600000    # 14.0f
    const/4 v3, 0x0
    const/4 v4, 0x0
    const/4 v5, 0x0
    const/4 v6, 0x0
    invoke-static/range {{v0 .. v6}}, Landroidx/compose/foundation/layout/PaddingKt;->w({modifier}FFFFILjava/lang/Object;){modifier}
    move-result-object v0
    return-object v0
.end method
"""

edit("classes10.dex/com/naver/map/core/navigation/compose/SafetyControlKt.smali", separate_safety_signs)

measure = "classes10.dex/com/naver/map/core/navigation/compose/SafeControlKt$PrimaryWithSecondary$4$1.smali"
def increase_secondary_spacing(text):
    marker = "    invoke-interface {p1, v1}, Landroidx/compose/ui/unit/Density;->t4(F)I\n\n    .line 54"
    return replace(text, marker, """    const/high16 v4, 0x41400000    # 12.0f
    add-float/2addr v1, v4
"""+marker)
edit(measure, increase_secondary_spacing)
