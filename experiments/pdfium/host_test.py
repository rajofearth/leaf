"""Run a real host PDFium core render/search benchmark; no Android timing claims."""
import ctypes as C
import hashlib, json, resource, sys, time
from pathlib import Path

lib=C.CDLL(sys.argv[1])
P=C.c_void_p; I=C.c_int; U=C.c_uint16
lib.leaf_pdf_init.argtypes=[];lib.leaf_pdf_init.restype=None
lib.leaf_pdf_shutdown.argtypes=[];lib.leaf_pdf_shutdown.restype=None
lib.leaf_pdf_open.argtypes=[C.c_char_p,C.POINTER(C.c_ulong)]; lib.leaf_pdf_open.restype=P
lib.leaf_pdf_close.argtypes=[P];lib.leaf_pdf_close.restype=None
lib.leaf_pdf_pages.argtypes=[P]; lib.leaf_pdf_pages.restype=I
lib.leaf_pdf_size.argtypes=[P,I,C.POINTER(C.c_float),C.POINTER(C.c_float)];lib.leaf_pdf_size.restype=I
lib.leaf_pdf_tile.argtypes=[P,I,I,I,I,I,I,I,I,P];lib.leaf_pdf_tile.restype=I
lib.leaf_pdf_find.argtypes=[P,I,C.POINTER(U),I];lib.leaf_pdf_find.restype=I

def tile(d,page,pw,ph,x,y,w,h):
    b=(C.c_ubyte*(w*h*4))()
    assert lib.leaf_pdf_tile(d,page,pw,ph,x,y,w,h,w*4,b)==1
    return bytes(b)

def query(d,i,s):
    q=s.encode("utf-16-le")+b"\0\0"
    arr=(U*(len(q)//2)).from_buffer_copy(q)
    n=lib.leaf_pdf_find(d,i,arr,10000);assert n>=0
    return n

def main():
    lib.leaf_pdf_init()
    try:
        err=C.c_ulong()
        assert not lib.leaf_pdf_open(b"/nonexistent-leaf-fixture",C.byref(err))
        t=time.perf_counter()
        path=Path(sys.argv[2])
        d=lib.leaf_pdf_open(str(path).encode(),C.byref(err))
        assert d,err.value
        try:
            count=lib.leaf_pdf_pages(d);open_ms=(time.perf_counter()-t)*1000
            assert count>=200
            pages=[0,count//4,count//2,count-2,count-1]
            sizes=[];render_ms=[];differences=[];nonwhite=[];hashes=[]
            for i in pages:
                w=C.c_float();h=C.c_float()
                assert lib.leaf_pdf_size(d,i,C.byref(w),C.byref(h))
                sizes.append([i+1,w.value,h.value])
                t=time.perf_counter(); full=tile(d,i,512,512,0,0,512,512)
                render_ms.append((time.perf_counter()-t)*1000)
                assert len(full)==512*512*4
                assembled=bytearray(len(full))
                for y in (0,256):
                    for x in (0,256):
                        buf=tile(d,i,512,512,x,y,256,256)
                        for row in range(256):
                            o=((y+row)*512+x)*4
                            assembled[o:o+1024]=buf[row*1024:(row+1)*1024]
                diff=sum(full[j:j+4]!=assembled[j:j+4] for j in range(0,len(full),4))
                differences.append(diff)
                nonwhite.append(sum(full[j:j+3]!=b"\xff\xff\xff" for j in range(0,len(full),4)))
                hashes.append(hashlib.sha256(full).hexdigest())
            # Render must contain actual data, tiles consistent with a single render.
            assert min(nonwhite)>0,nonwhite
            assert max(differences)<0.01*512*512,differences
            # A visible tile of a highly zoomed physical page is still just 256 KiB.
            zoomed=tile(d,0,4096,5300,1024,1024,256,256);assert len(zoomed)==256*256*4
            # Case-insensitive text-layer search, no false-positive on a unique absent token.
            t=time.perf_counter(); hits=[query(d,i,"systems engineering") for i in range(count)]
            search_ms=(time.perf_counter()-t)*1000
            assert sum(hits)>0
            t=time.perf_counter(); sparse=[query(d,i,"configuration management") for i in range(count)];sparse_ms=(time.perf_counter()-t)*1000
            assert 0<sum(x>0 for x in sparse)<count
            absent=sum(query(d,i,"ZZZ_leaf_nonexistent_query_739142") for i in range(count))
            assert absent==0
            assert lib.leaf_pdf_tile(d,0,1024,1024,900,900,256,256,1024,C.create_string_buffer(256*256*4))==0
            assert lib.leaf_pdf_tile(d,-1,512,512,0,0,512,512,2048,C.create_string_buffer(512*512*4))==0
            print(json.dumps(dict(pages=count,open_ms=open_ms,sizes=sizes,sample_render_ms=render_ms,
                pixels_different= differences, nonwhite_pixels=nonwhite,render_sha256=hashes,
                positive_hits=sum(hits),positive_pages=sum(x>0 for x in hits),search_ms=search_ms,
                sparse_hits=sum(sparse),sparse_pages=sum(x>0 for x in sparse),sparse_search_ms=sparse_ms,absent_hits=absent,max_rss_kib=resource.getrusage(resource.RUSAGE_SELF).ru_maxrss),indent=2))
        finally: lib.leaf_pdf_close(d)
    finally:lib.leaf_pdf_shutdown()
if __name__=="__main__":main()
