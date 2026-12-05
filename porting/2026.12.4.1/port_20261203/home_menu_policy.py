"""Keep Tmap's service buttons visible and size the route progress bar."""
import re


def replace_one(text, old, new):
    if text.count(old) != 1:
        raise ValueError(f"Expected a single home layout anchor: {old}")
    return text.replace(old, new, 1)


def restore_home_sheet(text):
    # Undo the earlier broad feed block on already patched APKs.
    entry = re.compile(r"(    \.line 460\n)    goto (:\w+)(\n\n    \.line 461\n)")
    text, _ = entry.subn(r"\1    if-nez v1, \2\3", text)
    hidden = "\n    const/16 v10, 0x8\n\n    invoke-virtual {v1, v10}, Landroid/view/View;->setVisibility(I)V\n"
    sheet = "    iget-object v1, v1, Lcom/skt/skaf/l001mtm091/databinding/z1;->k0:Landroidx/constraintlayout/widget/ConstraintLayout;\n"
    if sheet + hidden in text:
        text = replace_one(text, sheet + hidden, sheet)
    if not re.search(r"    \.line 460\n    if-nez v1, :", text):
        raise ValueError("Native home service fragment branch not found")
    return text


def restore_pick_tab(text):
    visibility = "    invoke-interface {v5, v6}, Landroid/view/MenuItem;->setVisible(Z)Landroid/view/MenuItem;"
    filter_start = "    instance-of v7, v3, Lcom/tmapmobility/main/bottom/navigation/data/model/i;\n"
    existing = re.compile(re.escape(filter_start) + r"\n?    if-eqz v7, (:\w+)\n\s*const/4 v6, 0x[01]\n\s*\1\n")
    text, found = existing.subn("", text)
    if found > 1:
        raise ValueError("Unexpected duplicate Pick visibility patches")
    return replace_one(text, visibility, filter_start + """
    if-eqz v7, :kisa_keep_native_visibility
    const/4 v6, 0x1
    :kisa_keep_native_visibility
""" + visibility)


def keep_service_feed(text):
    native = "Lcom/skt/tmap/main/view/MainBottomSheetFragment$observeHomeFeedItems$1;"
    if "->kisaServiceRow(" in text:
        return text
    anchor = "    new-instance v0, Lcom/skt/nugu/sdk/platform/android/ux/template/presenter/b;"
    hook = f"    invoke-static {{p1}}, {native}->kisaServiceRow(Ljava/util/List;)Ljava/util/List;\n    move-result-object p1\n\n"
    text = replace_one(text, anchor, hook + anchor)
    return text + """
.method private static kisaServiceRow(Ljava/util/List;)Ljava/util/List;
    .locals 3
    invoke-interface {p0}, Ljava/util/List;->iterator()Ljava/util/Iterator;
    move-result-object v0
    sget-object v1, Lcom/skt/tmap/main/homefeed/HomeFeedFixedItemType;->VerticalService:Lcom/skt/tmap/main/homefeed/HomeFeedFixedItemType;
    :next
    invoke-interface {v0}, Ljava/util/Iterator;->hasNext()Z
    move-result v2
    if-eqz v2, :empty
    invoke-interface {v0}, Ljava/util/Iterator;->next()Ljava/lang/Object;
    move-result-object v2
    instance-of p0, v2, Lcom/skt/tmap/main/homefeed/a;
    if-eqz p0, :next
    check-cast v2, Lcom/skt/tmap/main/homefeed/a;
    iget-object p0, v2, Lcom/skt/tmap/main/homefeed/a;->a:Lcom/skt/tmap/main/homefeed/HomeFeedFixedItemType;
    if-ne p0, v1, :next
    invoke-static {v2}, Ljava/util/Collections;->singletonList(Ljava/lang/Object;)Ljava/util/List;
    move-result-object v0
    return-object v0
    :empty
    invoke-static {}, Ljava/util/Collections;->emptyList()Ljava/util/List;
    move-result-object v0
    return-object v0
.end method
"""


def keep_service_buttons(text):
    if "->kisaServiceButtons(" in text:
        return text
    anchor = "    check-cast v7, Ljava/util/List;\n\n    .line 73"
    hook = """
    invoke-static {v7}, Lcom/skt/tmap/main/view/MainVerticalView;->kisaServiceButtons(Ljava/util/List;)Ljava/util/List;
    move-result-object v7
"""
    text = replace_one(text, anchor, anchor.replace("\n\n", "\n" + hook + "\n", 1))
    # Keep the vendor's item objects so that each button still uses its native click handler.
    names = (
        "내비", "내비게이션", "대중교통", "티맵랭킹", "tmap랭킹", "대리운전",
        "요즘핫플", "보험료조회", "자동차보험료조회", "축제행사", "축제·행사",
    )
    checks = "\n".join(f"""    const-string v4, "{name}"
    invoke-virtual {{v4, v3}}, Ljava/lang/String;->equalsIgnoreCase(Ljava/lang/String;)Z
    move-result v4
    if-nez v4, :keep""" for name in names)
    return text + r"""
.method private static kisaServiceButtons(Ljava/util/List;)Ljava/util/List;
    .locals 5
    new-instance v0, Ljava/util/ArrayList;
    invoke-direct {v0}, Ljava/util/ArrayList;-><init>()V
    invoke-interface {p0}, Ljava/util/List;->iterator()Ljava/util/Iterator;
    move-result-object v1
    :next
    invoke-interface {v1}, Ljava/util/Iterator;->hasNext()Z
    move-result v2
    if-eqz v2, :done
    invoke-interface {v1}, Ljava/util/Iterator;->next()Ljava/lang/Object;
    move-result-object v2
    instance-of v3, v2, Lcom/skt/tmap/data/VerticalServiceItemViewData;
    if-eqz v3, :next
    check-cast v2, Lcom/skt/tmap/data/VerticalServiceItemViewData;
    invoke-virtual {v2}, Lcom/skt/tmap/data/VerticalServiceItemViewData;->getServiceId()Ljava/lang/String;
    move-result-object v3
    const-string v4, "video_ad"
    invoke-virtual {v4, v3}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z
    move-result v4
    if-nez v4, :next
    invoke-virtual {v2}, Lcom/skt/tmap/data/VerticalServiceItemViewData;->getServiceName()Ljava/lang/String;
    move-result-object v3
    if-eqz v3, :next
    const-string v4, "\\s+"
    const-string p0, ""
    invoke-virtual {v3, v4, p0}, Ljava/lang/String;->replaceAll(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;
    move-result-object v3
""" + checks + """
    goto :next
    :keep
    invoke-virtual {v0, v2}, Ljava/util/ArrayList;->add(Ljava/lang/Object;)Z
    goto :next
    :done
    return-object v0
.end method
"""


def expand_route_progress(text):
    # The route layout already reserves 160dp for its lower controls.
    # Remove just the 324dp ceiling inside the Progress measurement.
    limit = re.compile(
        r"(?m)^    const/high16 p1, 0x43a20000(?:[^\n]*)\n"
        r"(?:\s*\.line \d+\n|\n)*    invoke-interface \{v4, p1\}, "
        r"Landroidx/compose/ui/unit/Density;->roundToPx-0680j_4\(F\)I\n"
        r"(?:\s*\.line \d+\n|\n)*    move-result p1\n"
        r"(?:\s*\.line \d+\n|\n)*    invoke-static \{v3, p1\}, Ljava/lang/Math;->min\(II\)I\n"
        r"(?:\s*\.line \d+\n|\n)*    move-result p1\n"
    )
    method = re.compile(r"(?ms)^\.method public final d\(ILcom/tmapmobility/tmap/feature/navigation/q;\).*?^\.end method")
    match = method.search(text)
    if not match or "NavigationComponent;->Progress:" not in match[0]:
        raise ValueError("Native route progress measurement not found")
    if "0x43200000" not in match[0]:
        raise ValueError("Native lower-control reservation not found")
    body, count = limit.subn("    move p1, v3\n", match[0])
    if count == 0 and "    move p1, v3" in body and "0x43a20000" not in body:
        return text
    if count != 1:
        raise ValueError("Expected one native progress height ceiling")
    return text[:match.start()] + body + text[match.end():]


TMAP_LAYOUT_PATCHES = {
    "classes2.dex/com/skt/tmap/mvp/fragment/b2.smali": restore_home_sheet,
    "classes7.dex/com/skt/tmap/main/view/MainBottomSheetFragment$observeHomeFeedItems$1.smali": keep_service_feed,
    "classes7.dex/com/skt/tmap/main/view/MainVerticalView.smali": keep_service_buttons,
    "classes7.dex/com/tmapmobility/main/bottom/navigation/ui/view/ExtendedBottomNavigation.smali": restore_pick_tab,
    "classes30.dex/com/tmapmobility/tmap/feature/navigation/i.smali": expand_route_progress,
}

if __name__ == "__main__":
    import sys
    from pathlib import Path

    base, output = map(Path, sys.argv[1:])
    for relative, transform in TMAP_LAYOUT_PATCHES.items():
        target = output / relative
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_text(transform((base / relative).read_text(encoding="utf8")), encoding="utf8")
