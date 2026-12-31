"""Losslessly recompress an unsigned QA APK, preserving all decompressed entries.

Only normal Deflate entries are optimized. Native libraries remain STORED, and
zipalign and apksigner must be run *after* this tool. This script uses the
stdlib zipfile writer with a local compressor adapter; no ZIP headers/CRC are
hand-generated, and byte-level validation runs on every entry.
"""
import copy, sys, zipfile, zlib
from pathlib import Path
import zopfli.zlib
from importlib.metadata import version

assert version("zopfli") == "0.4.0"
class Compressor:
    def __init__(self): self.buf=bytearray()
    def compress(self, data):
        self.buf.extend(data)
        if len(self.buf)>16*1024*1024: raise ValueError("entry exceeds QA recompression limit")
        return b""
    def flush(self):
        blob=bytes(self.buf)
        raw=zopfli.zlib.compress(blob,numiterations=10)[2:-4]
        assert zlib.decompress(raw,-15)==blob
        return raw

original=zipfile._get_compressor
def compressor(kind,level=None):
    return Compressor() if kind==zipfile.ZIP_DEFLATED else original(kind,level)

src_path,dst_path=map(Path,sys.argv[1:])
assert src_path!=dst_path and not dst_path.exists()
try:
    zipfile._get_compressor=compressor
    with zipfile.ZipFile(src_path) as src, zipfile.ZipFile(dst_path,"x") as dst:
        assert not any(n.startswith("META-INF/") for n in src.namelist()), "unsigned APK expected"
        for info in src.infolist():
            assert info.compress_type in (zipfile.ZIP_DEFLATED,zipfile.ZIP_STORED)
            new=copy.copy(info);new.extra=b""
            dst.writestr(new,src.read(info.filename))
finally: zipfile._get_compressor=original
with zipfile.ZipFile(src_path) as a,zipfile.ZipFile(dst_path) as b:
    assert a.namelist()==b.namelist() and b.testzip() is None
    for x,y in zip(a.infolist(),b.infolist()):
        assert x.compress_type==y.compress_type and a.read(x.filename)==b.read(y.filename)
        if x.filename.startswith("lib/"): assert x.compress_type==zipfile.ZIP_STORED
print("Unaligned bytes:",src_path.stat().st_size,"->",dst_path.stat().st_size,
      "saved",src_path.stat().st_size-dst_path.stat().st_size)
