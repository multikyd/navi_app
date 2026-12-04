from pathlib import Path
import re
from struct import unpack_from
import sys
from zipfile import ZipFile

app, pattern = sys.argv[1:]
apk = Path(__file__).resolve().parent / app / "merged-original.apk"
select = re.compile(pattern, re.I)
def uint(data, at):
    return unpack_from("<I", data, at)[0]

with ZipFile(apk) as z:
    for dex in z.namelist():
        if not re.fullmatch(r"classes\d*\.dex", dex):
            continue
        data = z.read(dex)
        strings, types = uint(data, 60), uint(data, 68)
        count, definitions = unpack_from("<II", data, 96)
        def string(index):
            if index == 0xffffffff:
                return ""
            pos = uint(data, strings + index*4)
            while data[pos] & 0x80:
                pos += 1
            return data[pos+1:data.index(0,pos+1)].decode("utf8", errors="replace")
        for i in range(count):
            row = definitions+i*32
            name = string(uint(data, types+uint(data,row)*4))
            source = string(uint(data,row+16))
            if select.search(name) or select.search(source):
                print(dex, name, source, sep="\t")
