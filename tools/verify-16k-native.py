"""Verify uncompressed ARM64 shared libraries satisfy static 16 KiB alignment."""
import struct, sys, zipfile
path=sys.argv[1]
with zipfile.ZipFile(path) as z,open(path,'rb') as f:
    native=[i for i in z.infolist() if i.filename.startswith("lib/") and i.filename.endswith(".so")]
    assert native,"No native libraries"
    for i in native:
        assert i.compress_type==zipfile.ZIP_STORED,i.filename
        f.seek(i.header_offset);h=f.read(30)
        sig,*_=struct.unpack('<I26x',h)
        assert sig==0x04034b50
        name,extra=struct.unpack_from('<HH',h,26)
        offset=i.header_offset+30+name+extra
        assert offset%16384==0,(i.filename,offset)
        b=z.read(i.filename)
        assert b[:6]==b'\x7fELF\x02\x01',i.filename
        assert struct.unpack_from('<H',b,18)[0]==183,i.filename
        phoff=struct.unpack_from('<Q',b,32)[0];ent,count=struct.unpack_from('<HH',b,54)
        assert ent>=56 and phoff+ent*count<=len(b),i.filename
        loads=0
        for n in range(count):
            kind,flags,pos,virt,phys,filesz,memsz,align=struct.unpack_from('<IIQQQQQQ',b,phoff+n*ent)
            if kind==1:
                assert align>=16384 and (pos-virt)%16384==0,(i.filename,align,pos,virt)
                loads+=1
        assert loads,i.filename
        print(f"{i.filename}: {loads} LOAD segments, 16 KiB ZIP + ELF alignment")
