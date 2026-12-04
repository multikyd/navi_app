from hashlib import file_digest
from pathlib import Path
from tempfile import TemporaryDirectory
import sys
from zipfile import ZIP_DEFLATED, ZipFile

stage = Path(__file__).resolve().parent
limit = 100 * 1024**2
chunk = 80 * 1024**2
for app in ("tmap", "naver-map"):
    suffix="batch-check" if "--batch" in sys.argv else "port-preview"
    apk, = (stage/app).glob(f"*-{suffix}.apk")
    with TemporaryDirectory(dir=stage,prefix="git-parts-") as td:
        folder = Path(td)
        archive = folder/(app+".zip")
        with ZipFile(archive,"w", ZIP_DEFLATED, compresslevel=6) as zipped:
            zipped.write(apk, apk.name)
        with archive.open("rb") as f:
            expected = file_digest(f,"sha256").hexdigest()
        parts=[]
        if archive.stat().st_size < limit:
            parts.append(archive)
        else:
            with archive.open("rb") as f:
                for index, data in enumerate(iter(lambda:f.read(chunk),b""),1):
                    part = folder/f"{archive.name}.part{index:03d}"
                    part.write_bytes(data)
                    parts.append(part)
            combined = folder/"combined.zip"
            with combined.open("wb") as output:
                for part in parts:
                    with part.open("rb") as src:
                        while data := src.read(1024**2):
                            output.write(data)
            with combined.open("rb") as f:
                assert expected==file_digest(f,"sha256").hexdigest()
            archive=combined
        with ZipFile(archive) as z, z.open(apk.name) as packed, apk.open("rb") as original:
            assert file_digest(packed,"sha256").hexdigest()==file_digest(original,"sha256").hexdigest()
        sizes=[p.stat().st_size for p in parts]
        assert all(s<limit for s in sizes)
        print(app, sizes, "ZIP split and APK round trip OK",flush=True)
