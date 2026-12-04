from collections import Counter
from pathlib import Path
import re
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parent

for app in ("tmap", "naver-map"):
    root = ROOT / app
    with ZipFile(root / "merged-original.apk") as merged:
        expected_dex = set()
        expected_libs = set()
        names = set(merged.namelist())
        assert len(names) == len(merged.infolist()), "Duplicate APK member"
        for split in sorted((root / "splits").glob("*.apk")):
            with ZipFile(split) as source:
                for member in source.namelist():
                    if re.fullmatch(r"classes\d*\.dex", member):
                        expected_dex.add(member)
                    elif member.startswith("lib/") and member.endswith(".so"):
                        expected_libs.add(member)
                    else:
                        continue
                    assert member in names and source.read(member) == merged.read(member), (app, split.name, member)
        assert expected_dex == {name for name in names if re.fullmatch(r"classes\d*\.dex", name)}
        assert expected_libs == {name for name in names if name.startswith("lib/") and name.endswith(".so")}
        assert {name.split("/")[1] for name in expected_libs} == {"arm64-v8a"}
        assert merged.testzip() is None
        print(f"{app}: original DEX={len(expected_dex)}, original ARM64 libraries={len(expected_libs)}, CRC OK")
