import re

VERSION = "2026.12.11.2"
BUILD = 2026121102

def updater_source(path, output):
    source = path.read_text(encoding="utf8")
    source, build_count = re.subn(r"(?<=long BUILD=)\d+(?=L;)", str(BUILD), source)
    source, version_count = re.subn(r'(?<=String VERSION=")[^"]+', VERSION, source)
    assert build_count == version_count == 1
    output.parent.mkdir(parents=True, exist_ok=True)
    output.write_text(source, encoding="utf8")
    return output
