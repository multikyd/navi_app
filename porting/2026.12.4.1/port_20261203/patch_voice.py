from pathlib import Path
import re

root=Path(__file__).resolve().parent/"tmap"
source=root/"full"
out=root/"preview-native"
bridge="Lcom/kisa/naverroute/VoicePlaceBridge;"
voice="Lcom/kisa/naverroute/VoiceRouteBridge;"
method_re=re.compile(r"(?ms)^\.method [^\n]+\n.*?^\.end method")

def patch(rel, name, transform):
    dst=out/rel
    text=(dst if dst.is_file() else source/rel).read_text(encoding="utf-8")
    [method]=[m for m in method_re.finditer(text) if m[0].splitlines()[0].split()[-1].startswith(name)]
    changed=transform(method[0])
    dst.parent.mkdir(parents=True,exist_ok=True)
    temporary=dst.with_suffix(".tmp")
    temporary.write_text(text[:method.start()]+changed+text[method.end():],encoding="utf-8")
    temporary.replace(dst)

def begin(body,instructions):
    if instructions in body:
        return body
    return re.sub(r"(?m)^    \.line \d+",lambda m:instructions+"\n\n"+m[0],body,count=1)

base="classes10.dex/com/tmapmobility/adot/ui/view/fragment/"
def attach(body):
    marker=r"(?m)^    invoke-super \{p0, p1, p2\}, [^\n]+->onViewCreated\(Landroid/view/View;Landroid/os/Bundle;\)V$"
    hook=f"    invoke-static/range {{p0 .. p1}}, {bridge}->attach(Ljava/lang/Object;Landroid/view/View;)V"
    if hook in body: return body
    changed,n=re.subn(marker,lambda m:m[0]+"\n\n"+hook,body)
    assert n==1
    return changed
patch(base+"c4.smali","onViewCreated(",attach)

def update(body):
    hook=f"    invoke-static {{p1, v0}}, {bridge}->update(Ljava/lang/Object;Ljava/lang/Object;)V"
    if hook in body: return body
    anchor="    invoke-virtual {p1}, Lcom/tmapmobility/adot/ui/view/fragment/c4;->W()Lcom/skt/skaf/l001mtm091/databinding/d;"
    assert body.count(anchor)==1 and "check-cast v0" in body
    return body.replace(anchor,hook+"\n\n"+anchor)
patch(base+"AdotSelectPlaceFragment$observeState$1.smali","invokeSuspend(",update)
patch("classes5.dex/com/tmapmobility/adot/core/core/sdk/state/b.smali","onCompleteResult(",
      lambda m:begin(m,f"    invoke-static/range {{p1 .. p1}}, {bridge}->heard(Ljava/lang/String;)V"))
callback="classes2.dex/com/tmapmobility/adot/data/navigation/b.smali"
patch(callback,"onCancelAction()",lambda m:begin(m,f"    invoke-static/range {{p0 .. p0}}, {voice}->cancelCallback(Ljava/lang/Object;)V"))
patch(callback,"onComplete(Lcom/skt/tmap/engine/navigation/route/RouteResult;)",
      lambda m:begin(m,f"""    invoke-static/range {{p0 .. p1}}, {voice}->intercept(Ljava/lang/Object;Ljava/lang/Object;)Z
    move-result v0
    if-eqz v0, :kisa_voice_native
    return-void
    :kisa_voice_native"""))

preview="Lcom/kisa/naverroute/PreviewBridge;"
def card_click(body):
    if "->cardClick(Ljava/lang/Object;ILjava/lang/Object;)Z" in body:
        return body
    anchor="    iget-object p0, p0, Lcom/skt/tmap/mvp/fragment/mc;->a0:Lcom/skt/tmap/mvp/fragment/vc;"
    assert body.count(anchor)==1
    return body.replace(anchor,f"""    invoke-static {{p0, v5, v6}}, {preview}->cardClick(Ljava/lang/Object;ILjava/lang/Object;)Z
    move-result v7
    if-eqz v7, :kisa_native_click
    return-void
    :kisa_native_click
{anchor}""")
patch("classes7.dex/com/skt/tmap/mvp/fragment/mc.smali","run()",card_click)

def bind_card(body):
    if "->bindCard(Ljava/lang/Object;Ljava/lang/Object;)V" in body:
        return body
    marker="    invoke-virtual {v1}, Lcom/skt/tmap/data/RoutePreviewData;->isNeedToRetry()Z"
    at=body.rfind(marker)
    assert at!=-1
    return body[:at]+f"    invoke-static {{p1, v1}}, {preview}->bindCard(Ljava/lang/Object;Ljava/lang/Object;)V\n\n"+body[at:]
patch("classes2.dex/com/skt/tmap/mvp/view/c0.smali","onBindViewHolder(",bind_card)

# Audio buffers may arrive after the route speech script was accepted.
def foreground_audio(body):
    result = "    return-void" if body.splitlines()[0].endswith(")V") else "    const/4 v0, 0x0\n    return v0"
    instructions = ("    invoke-static {}, Lcom/kisa/transport/NaviAppState;->isForeground()Z\n"
                    "    move-result v0\n"
                    "    if-nez v0, :kisa_audio_foreground\n" + result +
                    "\n    :kisa_audio_foreground")
    changed = begin(body, instructions)
    assert instructions in changed
    return changed

audio = "classes7.dex/com/skt/tmap/route/RGAudioHelper.smali"
for selector in (
    "writeAudioBuffer(Landroid/content/Context;ILjava/util/ArrayList;)Z",
    "writeAudioBuffer(Landroid/content/Context;ILjava/util/ArrayList;IIIIIIII)Z",
    "writeAudioScript(IIIIIIZ[Ljava/lang/String;)Z",
    "resumeAudioTrack(I)Z",
    "playEffectSound(Landroid/content/Context;)V",
):
    patch(audio, selector, foreground_audio)
