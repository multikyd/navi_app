from struct import unpack_from
import re

def classes(data):
    integer=lambda offset:unpack_from("<I",data,offset)[0]
    strings,types=integer(60),integer(68)
    start=integer(100)
    for p in range(start,start+32*integer(96),32):
        text=integer(strings+integer(types+integer(p)*4)*4)
        while data[text]&128:
            text+=1
        yield data[text+1:data.index(0,text+1)]

def definitions(archive):
    seen=set()
    for name in archive.namelist():
        if re.fullmatch(r"classes\d*\.dex",name):
            for descriptor in classes(archive.read(name)):
                assert descriptor not in seen, ("Duplicate class",name,descriptor)
                seen.add(descriptor)
    return seen
