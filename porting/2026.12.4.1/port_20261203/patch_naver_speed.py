from pathlib import Path
import re

root=Path(__file__).resolve().parent/"naver-map"
full=root/"full"
patched=root/"native-hooks"

def change(relative, edit):
    source=full/relative
    dest=patched/relative
    old=(dest if dest.is_file() else source).read_text(encoding="utf8")
    text=edit(old)
    if not dest.is_file() or text!=old:
        dest.parent.mkdir(parents=True,exist_ok=True)
        tmp=dest.with_suffix(".smali.new")
        tmp.write_text(text,encoding="utf8")
        tmp.replace(dest)
    print(relative,flush=True)

def replace_one(text,old,new):
    if old not in text and new in text:
        return text
    assert text.count(old)==1
    return text.replace(old,new)

for relative,register in (
    ("classes.dex/com/naver/map/core/common/model/SpeedCameraSpeedLimit.smali","v2"),
    ("classes13.dex/com/naver/maps/navi/setting/config/NaviSpeedWarningSetting.smali","v1"),
):
    change(relative,lambda text:replace_one(text,
      f"const/high16 {register}, 0x43fa0000    # 500.0f",f"const/high16 {register}, 0x44160000    # 600.0f"))

def school_buffer(text):
    [method]=list(re.finditer(r"(?ms)^\.method public final u\(\)I\n.*?^\.end method",text))
    if "->SchoolZone:" not in method[0]:
        assert "NaviSpeedWarningBuffer" in method[0]
        return text
    start=method[0].index("    iget-object v0, p0,")
    new=method[0].split("\n",2)[:2]
    new="\n".join(new)+"\n\n"+method[0][start:]
    return text[:method.start()]+new+text[method.end():]

change("classes5.dex/com/naver/maps/navi/v2/internal/guidance/model/InternalGuidanceSafety.smali",school_buffer)

def labels(text):
    text=replace_one(text,'const-string p0, "500m ahead"','const-string p0, "600m ahead"')
    old="Lcom/naver/map/feature/navigation/R$string;->Io0:I"
    new="Lcom/naver/map/feature/navigation/R$string;->Jo0:I"
    text=replace_one(text,old,new)
    pattern = (r'(?m)^    sget-object v10, [^\n]+->h:Lkotlin/jvm/functions/Function3;'
               r'[\s\S]*?const-string v8, "school_zone_notice"[\s\S]*?'
               r'invoke-static/range \{v7 \.\. v12\}, [^\n]+->y\([^\n]+\)V\n')
    if '"school_zone_notice"' in text:
        matches=list(re.finditer(pattern,text))
        assert len(matches)==1 and len(matches[0][0])<580
        text=text[:matches[0].start()]+text[matches[0].end():]
    return text

change("classes27.dex/com/naver/map/feature/navigation/settings/ComposableSingletons$NaviSettingSpeedCameraFragmentKt.smali",labels)

threshold = "Lcom/naver/map/core/common/model/SpeedLimitSoundThreshold;"
option = f"{threshold}->OVER_10_PERCENT:{threshold}"

def percent_entry(text):
    if "field public static final enum OVER_10_PERCENT:" in text:
        return text
    text=replace_one(text, "# static fields", f"# static fields\n.field public static final enum OVER_10_PERCENT:{threshold}")
    text=replace_one(text,
        f"$values()[{threshold}\n    .locals 3",
        f"$values()[{threshold}\n    .locals 4")
    text=replace_one(text,
        f"    filled-new-array {{v0, v1, v2}}, [{threshold}",
        f"    sget-object v3, {option}\n\n    filled-new-array {{v0, v1, v2, v3}}, [{threshold}")
    invoke=f"    invoke-static {{}}, {threshold}->$values()[{threshold}"
    return replace_one(text, invoke, f"""    new-instance v0, {threshold}
    const/4 v1, 0x3
    const/16 v2, -0xa
    const-string v3, "OVER_10_PERCENT"
    invoke-direct {{v0, v3, v1, v2}}, {threshold}-><init>(Ljava/lang/String;II)V
    sput-object v0, {option}

{invoke}""")

change("classes.dex/com/naver/map/core/common/model/SpeedLimitSoundThreshold.smali", percent_entry)

def percent_label(text):
    if '"제한속도 10% 이상 초과"' in text:
        return text
    [method] = list(re.finditer(r"(?ms)^\.method public static final R\(Lcom/naver/map/core/common/model/SpeedLimitSoundThreshold;.*?^\.end method", text))
    old = method[0]
    start = old.index("    new-instance p0, Lkotlin/NoWhenBranchMatchedException;")
    end = old.index("    throw p0", start) + len("    throw p0")
    label='    const-string p0, "제한속도 10% 이상 초과"\n    goto :goto_67'
    return text[:method.start()] + old[:start] + label + old[end:] + text[method.end():]

change("classes27.dex/com/naver/map/feature/navigation/settings/ComposableSingletons$NaviSettingSpeedCameraFragmentKt.smali", percent_label)

def launch_threshold_label(text):
    # The generated switch maps the three original values to 1–3 and the added entry to 0.
    pattern = (r"(?m)^    :cond_358\n    new-instance v0, Lkotlin/NoWhenBranchMatchedException;\n"
               r"(?:\n    \.line \d+)+\n    invoke-direct \{v0\}, Lkotlin/NoWhenBranchMatchedException;-><init>\(\)V\n"
               r"(?:\n    \.line \d+)+\n    throw v0")
    replacement = '    :cond_358\n    const-string v3, "10percent"\n    goto :goto_363'
    if replacement in text:
        return text
    result,count = re.subn(pattern, replacement, text)
    assert count == 1
    return result

change("classes.dex/com/naver/map/util/AppLaunchLog.smali", launch_threshold_label)

change("classes5.dex/com/naver/maps/navi/v2/internal/audio/AudioControlImpl.smali",
       lambda text:replace_one(text, "    sget-object v0, Lkotlin/Unit;->INSTANCE:Lkotlin/Unit;",
                               "    sget-object v0, Lkotlin/Unit;->a:Lkotlin/Unit;"))
