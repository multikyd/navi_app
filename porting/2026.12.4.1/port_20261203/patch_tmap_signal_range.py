from pathlib import Path

root = Path(__file__).resolve().parent/"tmap"
relative = Path("classes10.dex/com/tmapmobility/tmap/sdk/cits/f.smali")
text = (root/"full"/relative).read_text(encoding="utf8")

selector = "e(Ljava/util/List;Ljava/util/HashMap;I)Lkotlin/Pair;"
range_selector = "kisaSelectSignal(Ljava/util/List;Ljava/util/HashMap;II)Lkotlin/Pair;"
header = ".method public static "+selector
wrapper = """.method public static """+selector+"""
    .locals 1
    const/16 v0, 0x12c
    invoke-static {p0, p1, p2, v0}, Lcom/tmapmobility/tmap/sdk/cits/f;->"""+range_selector+"""
    move-result-object v0
    return-object v0
.end method

.method private static """+range_selector
text = text.replace(header, wrapper, 1)

for before, after in (
    ("const/16 v14, 0xc8\n\n    .line 61", "move/from16 v14, p3\n\n    .line 61"),
    ("invoke-static {p1, p0, v0}, Lcom/tmapmobility/tmap/sdk/cits/f;->"+selector,
     "const/16 v1, 0x190\n    invoke-static {p1, p0, v0, v1}, Lcom/tmapmobility/tmap/sdk/cits/f;->"+range_selector),
    ("const/16 v0, 0xc8\n\n    .line 54\n    .line 55\n    const-string v1, \"m\"",
     "const/16 v0, 0x190\n\n    .line 54\n    .line 55\n    const-string v1, \"m\""),
    ("const/16 v10, 0xc8\n\n    .line 42", "const/16 v10, 0x12c\n\n    .line 42"),
):
    assert text.count(before)==1, before
    text=text.replace(before,after)

validation = (
    ".method public static m(Lcom/tmapmobility/tmap/sdk/cits/m;"
    "Lcom/tmapmobility/tmap/sdk/cits/CITSTrafficSignalResponse;)Z\n    .locals 11\n"
)
assert text.count(validation) == 1
text = text.replace(validation, validation + """
    iget-object v0, p0, Lcom/tmapmobility/tmap/sdk/cits/m;->e:Ljava/lang/Double;
    iget-object v1, p0, Lcom/tmapmobility/tmap/sdk/cits/m;->f:Ljava/lang/Double;
    invoke-static {p1, v0, v1}, Lcom/kisa/transport/SignalDiagnostics;->observeServer(Ljava/lang/Object;Ljava/lang/Double;Ljava/lang/Double;)V
""", 1)

target = root/"preview-native"/relative
target.parent.mkdir(parents=True, exist_ok=True)
target.write_text(text, encoding="utf8")
print(relative)
