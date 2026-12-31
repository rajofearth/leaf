"""Real PDF, duplicate ownership, positioning and cancellation (host core)."""
import ctypes as C, os, sys, tempfile, hashlib, json
from pathlib import Path

lib=C.CDLL(sys.argv[1]); P=C.c_void_p; I=C.c_int; U=C.c_uint16
lib.leaf_pdf_init.argtypes=[];lib.leaf_pdf_shutdown.argtypes=[]
lib.leaf_pdf_open.argtypes=[C.c_char_p,C.POINTER(C.c_ulong)];lib.leaf_pdf_open.restype=P
lib.leaf_pdf_open_fd.argtypes=[I,C.POINTER(C.c_ulong)];lib.leaf_pdf_open_fd.restype=P
lib.leaf_pdf_close.argtypes=[P];lib.leaf_pdf_close.restype=None
lib.leaf_pdf_pages.argtypes=[P];lib.leaf_pdf_pages.restype=I
lib.leaf_pdf_tile.argtypes=[P,I,I,I,I,I,I,I,I,P];lib.leaf_pdf_tile.restype=I
lib.leaf_pdf_find.argtypes=[P,I,C.POINTER(U),I];lib.leaf_pdf_find.restype=I
lib.leaf_pdf_read_exact.argtypes=[I,C.c_uint64,C.c_uint64,P,C.c_size_t];lib.leaf_pdf_read_exact.restype=I
path=Path(sys.argv[2]); expected='f464a17e43d0078668be7550dff1045d02b2dbfd962a85b31323137e0a489fb1'
assert hashlib.sha256(path.read_bytes()).hexdigest()==expected
err=C.c_ulong()
def countfds():return len(os.listdir('/proc/self/fd'))
def tile(doc,i):
    b=C.create_string_buffer(256*256*4)
    assert lib.leaf_pdf_tile(doc,i,512,512,0,0,256,256,1024,b)==1
    return hashlib.sha256(b).hexdigest()
def find(doc,i,s):
    b=s.encode('utf-16-le')+b'\0\0';q=(U*(len(b)//2)).from_buffer_copy(b)
    return lib.leaf_pdf_find(doc,i,q,10000)
lib.leaf_pdf_init()
try:
    baseline=lib.leaf_pdf_open(os.fsencode(path),C.byref(err));assert baseline
    r=os.open(path,os.O_RDONLY);os.lseek(r,215,os.SEEK_SET)
    fd=lib.leaf_pdf_open_fd(r,C.byref(err));assert fd and os.lseek(r,0,os.SEEK_CUR)==215
    os.close(r) # native duplicate survives closure of granted source
    assert lib.leaf_pdf_pages(fd)==lib.leaf_pdf_pages(baseline)==356
    assert [tile(fd,i) for i in (0,89,178,354,355)]==[tile(baseline,i) for i in (0,89,178,354,355)]
    q='configuration management'
    hits=[find(fd,i,q) for i in range(356)]
    assert hits==[find(baseline,i,q) for i in range(356)]
    assert sum(hits)==69 and sum(n>0 for n in hits)==45
    assert sum(find(fd,i,'ZZZ_leaf_nonexistent_query_739142') for i in range(356))==0
    lib.leaf_pdf_close(fd);lib.leaf_pdf_close(baseline)
    # The kernel descriptor remains accessible even after the fixture pathname vanishes.
    with tempfile.NamedTemporaryFile(delete=False) as tmp:
        tmp.write(path.read_bytes()); name=tmp.name
    r=os.open(name,os.O_RDONLY);os.unlink(name)
    fd=lib.leaf_pdf_open_fd(r,C.byref(err));assert fd;os.close(r)
    assert lib.leaf_pdf_pages(fd)==356 and tile(fd,0)
    lib.leaf_pdf_close(fd)
    before=countfds()
    # Equivalent of closing a document after a canceled partial search, then reopening.
    for _ in range(32):
        r=os.open(path,os.O_RDONLY);d=lib.leaf_pdf_open_fd(r,C.byref(err));os.close(r);assert d
        assert find(d,3,q)>=0;lib.leaf_pdf_close(d)
    assert countfds()==before,(before,countfds())
    r,w=os.pipe()
    try:assert not lib.leaf_pdf_open_fd(r,C.byref(err)) and err.value==2
    finally:os.close(r);os.close(w)
    assert not lib.leaf_pdf_open_fd(-1,C.byref(err))
    with tempfile.TemporaryFile() as f:
        f.write(b'%PDF-broken');f.flush()
        assert not lib.leaf_pdf_open_fd(f.fileno(),C.byref(err))
    assert countfds()==before
    print(json.dumps(dict(pages=356,positive_hits=69,positive_pages=45,absent_hits=0,
        identical_tiles=5,identical_search_pages=356,descriptor_offset_unchanged=True,
        closed_original_descriptor=True,unlinked_source=True,close_reopen_cycles=32,
        pipe_rejected=True,invalid_fd_rejected=True,corrupt_rejected=True,descriptor_leak=0)))
finally:lib.leaf_pdf_shutdown()
