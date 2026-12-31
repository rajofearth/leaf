"""Synthetic 4K image validates RGBA channel order and tile bounds.
Generate the fixture in a separate process so measured peak RSS excludes the writer."""
import json, resource, sys, time, subprocess
from pathlib import Path
fixture=sys.argv[2]
if len(sys.argv)>3 and sys.argv[3]=="--generate":
    from PIL import Image
    from reportlab.lib.utils import ImageReader
    from reportlab.pdfgen import canvas
    img=Image.new("RGB",(3840,2160),(255,0,0))
    img.paste((0,255,0),(1280,0,2560,2160))
    img.paste((0,0,255),(2560,0,3840,2160))
    c=canvas.Canvas(fixture,pagesize=(3840,2160),pageCompression=1)
    c.drawImage(ImageReader(img),0,0,width=3840,height=2160)
    c.showPage();c.save()
    sys.exit(0)
subprocess.run([sys.executable,__file__,sys.argv[1],fixture,"--generate"],check=True)
from host_test import lib,C,tile,query
lib.leaf_pdf_init()
try:
    err=C.c_ulong()
    doc=lib.leaf_pdf_open(fixture.encode(),C.byref(err))
    assert doc and lib.leaf_pdf_pages(doc)==1
    try:
        samples=[];times=[]
        for x,expect in ((512,(255,0,0,255)),(1536,(0,255,0,255)),(3072,(0,0,255,255))):
            st=time.perf_counter();rgba=tile(doc,0,3840,2160,x,512,256,256);times.append((time.perf_counter()-st)*1000)
            pixel=tuple(rgba[(128*256+128)*4:(128*256+128)*4+4]);samples.append(pixel)
            assert pixel==expect,(pixel,expect)
        assert query(doc,0,"nonexistent OCR text")==0
        print(json.dumps({"image_pixels":3840*2160,"tile_bytes":len(rgba),"center_rgba_samples":samples,
                         "tile_ms":times,"peak_reader_process_rss_kib":resource.getrusage(resource.RUSAGE_SELF).ru_maxrss},indent=2))
    finally:lib.leaf_pdf_close(doc)
finally:lib.leaf_pdf_shutdown()
