from hashlib import file_digest
import json
from pathlib import Path
import shutil
import subprocess
import sys
from zipfile import ZIP_DEFLATED, ZipFile

from release_version import BUILD, VERSION

stage = Path(__file__).resolve().parent
output = stage / ("release-home-ad-fixes" if "--home-ad-fixes" in sys.argv else "release")
packages = output / "packages"
packages.mkdir(parents=True, exist_ok=True)
manifest = json.loads((stage.parent / "manifest.json").read_text(encoding="utf8"))
manifest["build"] = f"{VERSION}-arm64"
aapt = Path.home() / "AppData/Local/Android/Sdk/build-tools/36.0.0/aapt.exe"
part_size = 80 * 1024**2
git_limit = 100 * 1024**2

def metadata(path):
    with path.open("rb") as stream:
        return {"bytes": path.stat().st_size, "sha256": file_digest(stream, "sha256").hexdigest()}

for app in manifest["apps"]:
    name = app["id"]
    folder = stage / name
    source, = folder.glob("*-batch-check.apk")
    apk = output / app["apk"]["filename"]
    shutil.copyfile(source, apk)
    app["apk"].update(metadata(apk))
    badging = subprocess.run([aapt, "dump", "badging", apk.relative_to(Path.cwd())],
                             check=True, capture_output=True).stdout.decode("utf8")
    app["package"] = next(line for line in badging.splitlines() if line.startswith("package: "))
    app["source_apk_sha256"] = metadata(folder / "merged-original.apk")["sha256"]
    app["modified_version"] = VERSION
    app["update_build"] = BUILD
    app["release_notes"] = (
        "티맵 11.9.1.4179, 네이버지도 6.13.1.2 기반으로 갱신"
    )
    archive_info = app["archive"]
    archive = output / archive_info["filename"]
    with ZipFile(archive, "w", ZIP_DEFLATED, compresslevel=6) as zipped:
        zipped.write(apk, apk.name)
    archive_info.update(metadata(archive))
    if name == "tmap":
        part = packages / archive.name
        shutil.copyfile(archive, part)
        parts = [part]
    else:
        with archive.open("rb") as stream:
            parts = []
            for index, data in enumerate(iter(lambda: stream.read(part_size), b""), 1):
                part = packages / f"{archive.name}.part{index:03d}"
                part.write_bytes(data)
                parts.append(part)
        assert len(parts) == 2
    assert all(part.stat().st_size < git_limit for part in parts)
    archive_info["parts"] = [
        {"path": part.relative_to(output).as_posix(), **metadata(part)} for part in parts
    ]
    rebuilt = archive.with_suffix(".verified.zip")
    with rebuilt.open("wb") as stream:
        for part in parts:
            with part.open("rb") as block:
                shutil.copyfileobj(block, stream)
    assert metadata(rebuilt) == metadata(archive)
    with ZipFile(rebuilt) as zipped, zipped.open(apk.name) as stream:
        assert file_digest(stream, "sha256").hexdigest() == app["apk"]["sha256"]
    rebuilt.unlink()
    print(name, [part.stat().st_size for part in parts], app["apk"]["sha256"], flush=True)

(output / "manifest.json").write_text(
    json.dumps(manifest, indent=2, ensure_ascii=False) + "\n", encoding="utf8"
)
