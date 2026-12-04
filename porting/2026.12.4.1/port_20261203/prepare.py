import hashlib
import json
from pathlib import Path
import shutil
from zipfile import ZipFile

STAGE = Path(__file__).resolve().parent
INPUT = STAGE.parent / "original-xapk"
SOURCES = {"tmap": ("11.9.1.4179", "com.skt.tmap.ku"), "naver-map": ("6.13.1.2", "com.nhn.android.nmap")}

for app, (version, package) in SOURCES.items():
    destination = STAGE / app
    destination.mkdir(exist_ok=True)
    (destination / "splits").mkdir(exist_ok=True)
    source, = INPUT.glob(f"*{version}.xapk")
    with ZipFile(source) as archive:
        manifest = json.loads(archive.read("manifest.json"))
        assert manifest["package_name"] == package and manifest["version_name"] == version
        members = {row["file"] for row in manifest["split_apks"]}
        assert members == {f"{package}.apk", "config.arm64_v8a.apk", f"config.{ 'mdpi' if app == 'tmap' else 'hdpi' }.apk"}
        for name in sorted(members):
            with archive.open(name) as stream, (destination/"splits"/name).open("wb") as output:
                shutil.copyfileobj(stream, output)
        (destination/"source-manifest.json").write_text(json.dumps(manifest, ensure_ascii=False, indent=2), encoding="utf-8")
    print(app, version, hashlib.file_digest(source.open("rb"), "sha256").hexdigest(), flush=True)
