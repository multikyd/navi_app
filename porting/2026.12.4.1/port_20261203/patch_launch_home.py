from pathlib import Path
import re

stage = Path(__file__).resolve().parent
method = re.compile(r"(?ms)^\.method ([^\n]+)\n.*?^\.end method")

def edit(app, relative, transform, preview=False):
    root = stage / app
    target = root / ("preview-native" if preview else "native-hooks") / relative
    sources = (target, root/"native-hooks"/relative, root/"ad-ui-stock"/relative, root/"full"/relative)
    source = next(path for path in sources if path.is_file())
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_text(transform(source.read_text(encoding="utf8")), encoding="utf8")
    print(relative, flush=True)

def replace(text, before, after):
    if after in text:
        return text
    assert text.count(before) == 1, before
    return text.replace(before, after)

def change_method(text, signature, transform):
    [found] = [m for m in method.finditer(text) if m[1].split()[-1].startswith(signature)]
    return text[:found.start()] + transform(found.group()) + text[found.end():]

def body(text, signature, locals_count, instructions):
    return change_method(text, signature, lambda m: m.splitlines()[0] +
                         f"\n    .locals {locals_count}\n\n{instructions}\n.end method")

def hide_view(text):
    parent = re.search(r"(?m)^\.super (L[^;]+;)$", text)[1]
    if ".method public setVisibility(I)V" in text:
        return text
    return text + f"""
.method public setVisibility(I)V
    .locals 1
    const/16 v0, 0x8
    invoke-super {{p0, v0}}, {parent}->setVisibility(I)V
    return-void
.end method

.method protected onAttachedToWindow()V
    .locals 1
    const/16 v0, 0x8
    invoke-super {{p0, v0}}, {parent}->setVisibility(I)V
    invoke-super {{p0}}, {parent}->onAttachedToWindow()V
    return-void
.end method
"""

t7 = "classes7.dex/com/skt/tmap/"
edit("tmap", t7+"activity/TmapIntroActivity.smali",
     lambda text: body(text, "C()V", 1, """    invoke-virtual {p0}, Landroid/app/Activity;->isFinishing()Z
    move-result v0
    if-nez v0, :done
    iget-object v0, p0, Lcom/skt/tmap/activity/TmapIntroActivity;->f0:Lcom/skt/tmap/advertise/e;
    if-eqz v0, :done
    invoke-virtual {v0}, Lcom/skt/tmap/advertise/e;->X2()V
    :done
    return-void"""), preview=True)

def stop_home_ads(text):
    signatures = ["setState("]
    if "setVideoAdState(" in text:
        signatures.append("setVideoAdState(")
    for signature in signatures:
        text = body(text, signature, 1, """    const/16 v0, 0x8
    invoke-virtual {p0, v0}, Landroid/view/View;->setVisibility(I)V
    return-void""")
    return hide_view(text)

for name in ("MainTopAdView", "MainBottomAdView"):
    edit("tmap", t7+f"main/view/{name}.smali", stop_home_ads, preview=True)

for component in ("banner/HomeShortFormBannerComposeView", "carousel/ShortFormCarouselComposeView",
                  "chipgrid/ShortFormChipGridComposeView"):
    edit("tmap", f"classes32.dex/com/tmapmobility/tmap/feature/shortform/home/{component}.smali", hide_view, preview=True)

edit("tmap", "classes7.dex/com/tmapmobility/main/bottom/navigation/ui/view/ExtendedBottomNavigation.smali",
     lambda text: change_method(text, "setItems(", lambda m: replace(m,
        "    invoke-interface {v5, v6}, Landroid/view/MenuItem;->setVisible(Z)Landroid/view/MenuItem;",
        """    instance-of v7, v3, Lcom/tmapmobility/main/bottom/navigation/data/model/i;
    if-eqz v7, :kisa_keep_item
    const/4 v6, 0x0
    :kisa_keep_item
    invoke-interface {v5, v6}, Landroid/view/MenuItem;->setVisible(Z)Landroid/view/MenuItem;""")), preview=True)

edit("tmap", "classes2.dex/com/skt/tmap/mvp/fragment/HomeMainFragment$observeAdNoticeLabel$1.smali",
     lambda text: replace(text,
        "    :goto_20\n    invoke-virtual {p0, p1}, Landroid/view/View;->setVisibility(I)V",
        "    :goto_20\n    const/16 p1, 0x8\n    invoke-virtual {p0, p1}, Landroid/view/View;->setVisibility(I)V"))

def remove_home_feed(text):
    text = replace(text, "    if-nez v1, :cond_1e2", "    goto :cond_1e2")
    sheet = "    iget-object v1, v1, Lcom/skt/skaf/l001mtm091/databinding/z1;->k0:Landroidx/constraintlayout/widget/ConstraintLayout;"
    behavior = "    invoke-static {v1}, Lcom/skt/tmap/view/TmapBottomSheetBehavior;->z(Landroid/view/View;)Lcom/skt/tmap/view/TmapBottomSheetBehavior;"
    anchor = sheet+"\n\n    .line 488\n    .line 489\n"+behavior
    return replace(text, anchor, sheet+"""

    const/16 v10, 0x8
    invoke-virtual {v1, v10}, Landroid/view/View;->setVisibility(I)V

    .line 488
    .line 489
"""+behavior)

edit("tmap", "classes2.dex/com/skt/tmap/mvp/fragment/b2.smali", remove_home_feed)

n1 = "classes.dex/com/naver/map/feature/app/"
edit("naver-map", n1+"util/SplashManager.smali", lambda text: replace(text,
     "    if-eqz p2, :cond_e3", "    goto :cond_e3"))
edit("naver-map", n1+"remindad/RemindAdRepository.smali",
     lambda text: body(text, "k(Landroid/content/Context;", 1, """    invoke-virtual {p0}, Lcom/naver/map/feature/app/remindad/RemindAdRepository;->m()V
    sget-object v0, Lkotlin/Unit;->a:Lkotlin/Unit;
    return-object v0"""))

def filter_events(text):
    marker = "    move-object v3, v2"
    response = "Lcom/naver/map/core/app/notice/NoticeApi$Response$"
    checks = "\n".join(f"    instance-of v3, v2, {response}{kind};\n    if-nez v3, :cond_f\n"
                       for kind in ("EventNormal", "EventPage", "EventModal"))
    return change_method(text, "j(Ljava/util/List;", lambda m: replace(m, marker, checks+"\n"+marker))

notice = "classes20.dex/com/naver/map/feature/app/notice/NoticePopupUtils.smali"
edit("naver-map", notice, lambda _: filter_events((stage/"naver-map/ad-ui-stock"/notice).read_text(encoding="utf8")))

def anchor_signal(text):
    stock = """    sget v7, Lcom/naver/map/core/navigation/compose/TrafficSignalUiState;->f:I

    .line 46
    .line 47
    const/4 v8, 0x4

    .line 48
    const/4 v4, 0x0

    .line 49
    const/4 v5, 0x0"""
    tagged = """    sget v7, Lcom/naver/map/core/navigation/compose/TrafficSignalUiState;->f:I
    const/4 v8, 0x0
    sget-object v4, Landroidx/compose/ui/Modifier;->g3:Landroidx/compose/ui/Modifier$Companion;
    const-string v5, "kisa_native_traffic_signal"
    invoke-static {v4, v5}, Landroidx/compose/ui/platform/TestTagKt;->a(Landroidx/compose/ui/Modifier;Ljava/lang/String;)Landroidx/compose/ui/Modifier;
    move-result-object v4
    const/4 v5, 0x0"""
    return replace(text, stock, tagged)

for name in ("NaviRouteGuidanceScreenKt", "NaviSafeDrivingScreenKt"):
    edit("naver-map", f"classes27.dex/com/naver/map/feature/navigation/renewal/rg/compose/{name}.smali", anchor_signal)
