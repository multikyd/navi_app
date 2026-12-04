from pathlib import Path
import re

root = Path(__file__).resolve().parent / "tmap"
original, output = root/"full", root/"native-hooks"

def transform(rel, edit):
    source = original/rel
    target = output/rel
    text = (target if target.exists() else source).read_text(encoding="utf-8")
    updated = edit(text)
    target.parent.mkdir(parents=True,exist_ok=True)
    if not target.exists() or updated != text:
        temporary = target.with_suffix(".tmp")
        temporary.write_text(updated,encoding="utf-8")
        temporary.replace(target)
    print(rel,flush=True)

def empty_ads(text):
    replacement = """.method public final getAds()Ljava/util/List;
    .locals 1
    invoke-static {}, Ljava/util/Collections;->emptyList()Ljava/util/List;
    move-result-object v0
    return-object v0
.end method"""
    result,n = re.subn(r"(?ms)^\.method public final getAds\(\)Ljava/util/List;\n.*?^\.end method",replacement,text)
    assert n==1
    return result

transform("classes7.dex/com/skt/tmap/network/frontman/SplashAdDto.smali", empty_ads)
transform("classes8.dex/com/skt/tmap/network/frontman/TmapAdManagerResponseDto.smali", empty_ads)

def hide_view(text):
    parent = re.search(r"(?m)^\.super (L[^;]+;)$",text)[1]
    assert parent=="Lcom/skt/tmap/adview/l;"
    if ".method public setVisibility(I)V" in text:
        return text
    assert not re.search(r"(?m)^\.method .*onAttachedToWindow\(\)V",text)
    return text + f"""
.method public setVisibility(I)V
    .locals 1
    const/16 v0, 0x8
    invoke-super {{p0, v0}}, {parent}->setVisibility(I)V
    return-void
.end method

.method protected onAttachedToWindow()V
    .locals 1
    invoke-super {{p0}}, {parent}->onAttachedToWindow()V
    const/16 v0, 0x8
    invoke-super {{p0, v0}}, {parent}->setVisibility(I)V
    return-void
.end method
"""

for view in ("DynamicAdView","EnhancedDynamicAdView"):
    transform(f"classes7.dex/com/skt/tmap/adview/{view}.smali", hide_view)

def filter_finished_page(text):
    pattern = r"(?m)^    invoke-super \{(?:p0|v\d+), (?:p1|v\d+), (?:p2|v\d+)\}, Landroid/webkit/WebViewClient;->onPageFinished\(Landroid/webkit/WebView;Ljava/lang/String;\)V$"
    hook = "invoke-static/range {p1 .. p2}, Lcom/skt/tmap/engine/navigation/AdFilter;->inject(Landroid/webkit/WebView;Ljava/lang/String;)V"
    if hook in text:
        return text
    match = re.search(pattern,text)
    assert match, "WebViewClient superclass callback changed"
    # Native WebViewClient callback still runs; filter only the loaded Tmap page.
    return text[:match.end()]+"\n\n    "+hook+text[match.end():]

transform("classes8.dex/com/skt/tmap/view/TmapWebView$WebViewClientClass.smali", filter_finished_page)

def suppress_home_campaign(text):
    pattern = r"(?ms)^\.method public final r0\(Lcom/skt/tmap/network/frontman/CampaignViewData;\)Z\n.*?^\.end method"
    [method] = list(re.finditer(pattern,text))
    if "->toSmartBannerState(" not in method[0]:
        assert "SmartBannerContainer;->a()V" in method[0] and "return v0" in method[0]
        return text
    clean = """.method public final r0(Lcom/skt/tmap/network/frontman/CampaignViewData;)Z
    .locals 1
    invoke-virtual {p0}, Lcom/skt/tmap/mvp/fragment/b2;->f0()Lcom/skt/skaf/l001mtm091/databinding/z1;
    move-result-object v0
    iget-object v0, v0, Lcom/skt/skaf/l001mtm091/databinding/z1;->m0:Lcom/tmapmobility/main/smartbanner/SmartBannerContainer;
    invoke-virtual {v0}, Lcom/tmapmobility/main/smartbanner/SmartBannerContainer;->a()V
    const/4 v0, 0x0
    return v0
.end method"""
    return text[:method.start()]+clean+text[method.end():]

transform("classes2.dex/com/skt/tmap/mvp/fragment/b2.smali", suppress_home_campaign)
