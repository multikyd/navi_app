from pathlib import Path
import re
import subprocess

root = Path(__file__).resolve().parent / "tmap"
source = root/"carry-smali"
target = root/"carry-preview-final-smali"
work = root.parent.parent/"toolkit"
java = Path("C:/Program Files/Java/jdk-24/bin/java.exe")

for path in source.rglob("*.smali"):
    name = path.stem
    # Keep live heartbeats usable. The previous simulation implementation references a removed SDK class.
    if name.startswith(("SimulationSignalDisplay", "SimulationSignalStop", "SimulationSignalLayout")):
        continue
    text = path.read_text(encoding="utf-8")
    if name == "SimulationSignalBridge":
        text, count = re.subn(r"(?ms)^\.method [^\n]+\n.*?^\.end method",
            lambda m:m[0] if any(k in m[0].splitlines()[0] for k in ("isActive()", "<clinit>()")) else "",text)
        assert count > 0 and "->m()V" not in text
        old = ("    .locals 1\n\n    invoke-static {}, Lcom/skt/tmap/engine/navigation/SimulationSignalStop;->isActive()Z"
               "\n\n    move-result v0\n\n    return v0")
        new = """    .locals 2
    invoke-static {}, Lcom/skt/tmap/engine/navigation/NavigationManager;->getInstance()Lcom/skt/tmap/engine/navigation/NavigationManager;
    move-result-object v0
    invoke-virtual {v0}, Lcom/skt/tmap/engine/navigation/NavigationManager;->getDriveMode()Lcom/skt/tmap/engine/navigation/data/DriveMode;
    move-result-object v0
    sget-object v1, Lcom/skt/tmap/engine/navigation/data/DriveMode;->SIMULATION_DRIVE:Lcom/skt/tmap/engine/navigation/data/DriveMode;
    if-ne v0, v1, :not_sim
    const/4 v0, 0x1
    return v0
    :not_sim
    const/4 v0, 0x0
    return v0"""
        assert text.count(old)==1
        text=text.replace(old,new)
    if name == "KisaUtilj":
        text, count = re.subn(r"(?ms)^\.method public static example\(\)V\n.*?^\.end method\n","",text)
        assert count==1
    output=target/path.relative_to(source)
    output.parent.mkdir(parents=True,exist_ok=True)
    if not output.exists() or output.read_text(encoding="utf-8") != text:
        temporary=output.with_suffix(".tmp")
        temporary.write_text(text,encoding="utf-8")
        temporary.replace(output)
subprocess.run([str(java),"-cp",str(work/"tools/apktool.jar"),str(work/"Assemble.java"),
                str(target),str(root/"carried-preview-final.dex")],check=True)
