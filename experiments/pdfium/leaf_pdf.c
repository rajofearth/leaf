#include "leaf_pdf.h"
#include "fpdfview.h"
#include "fpdf_text.h"
#include <math.h>
#include <stdlib.h>

struct leaf_pdf {
    FPDF_DOCUMENT document;
    FPDF_PAGE current;
    int current_index;
    int pages;
};
void leaf_pdf_init(void) {
    FPDF_LIBRARY_CONFIG config = {0};
    config.version=2;
    FPDF_InitLibraryWithConfig(&config);
}
void leaf_pdf_shutdown(void) { FPDF_DestroyLibrary(); }
leaf_pdf *leaf_pdf_open(const char *path,unsigned long *error) {
    if(error)*error=0;
    FPDF_DOCUMENT document=FPDF_LoadDocument(path,NULL);
    if(!document){if(error)*error=FPDF_GetLastError();return NULL;}
    int pages=FPDF_GetPageCount(document);
    if(pages<1 || pages>10000){if(error)*error=FPDF_ERR_PAGE;FPDF_CloseDocument(document);return NULL;}
    leaf_pdf *doc=calloc(1,sizeof *doc);
    if(!doc){if(error)*error=FPDF_ERR_UNKNOWN;FPDF_CloseDocument(document);return NULL;}
    doc->document=document;doc->pages=pages;doc->current_index=-1;return doc;
}
static FPDF_PAGE open_page(leaf_pdf *doc,int page) {
    if(!doc || page<0 || page>=doc->pages)return NULL;
    if(doc->current && doc->current_index==page)return doc->current;
    if(doc->current)FPDF_ClosePage(doc->current);
    doc->current=FPDF_LoadPage(doc->document,page);
    doc->current_index=doc->current?page:-1;
    return doc->current;
}
void leaf_pdf_close(leaf_pdf *doc) {
    if(!doc)return;
    if(doc->current)FPDF_ClosePage(doc->current);
    FPDF_CloseDocument(doc->document);
    free(doc);
}
int leaf_pdf_pages(const leaf_pdf *doc){return doc?doc->pages:0;}
int leaf_pdf_size(leaf_pdf *doc,int page,float *w,float *h){
    if(!doc||page<0||page>=doc->pages||!w||!h)return 0;
    FS_SIZEF size;
    if(!FPDF_GetPageSizeByIndexF(doc->document,page,&size))return 0;
    if(!isfinite(size.width)||!isfinite(size.height)||size.width<=0||size.height<=0)return 0;
    *w=size.width;*h=size.height;return 1;
}
int leaf_pdf_tile(leaf_pdf *doc,int page,int page_w,int page_h,int x,int y,
                  int w,int h,int stride,void *rgba){
    if(!rgba||page_w<1||page_h<1||page_w>32768||page_h>32768||
       w<1||h<1||w>512||h>512||x<0||y<0||x>page_w-w||y>page_h-h||
       stride<w*4||stride>16384)return 0;
    FPDF_PAGE p=open_page(doc,page);
    if(!p)return 0;
    FPDF_BITMAP bitmap=FPDFBitmap_CreateEx(w,h,FPDFBitmap_BGRA,rgba,stride);
    if(!bitmap)return 0;
    if(!FPDFBitmap_FillRect(bitmap,0,0,w,h,0xffffffffu)){FPDFBitmap_Destroy(bitmap);return 0;}
    FPDF_RenderPageBitmap(bitmap,p,-x,-y,page_w,page_h,0,
                          FPDF_ANNOT|FPDF_REVERSE_BYTE_ORDER|FPDF_RENDER_LIMITEDIMAGECACHE);
    FPDFBitmap_Destroy(bitmap);
    return 1;
}
int leaf_pdf_find(leaf_pdf *doc,int page,const uint16_t *query,int cap) {
    if(!query||!query[0]||cap<1||cap>10000)return -1;
    FPDF_PAGE p=open_page(doc,page);
    if(!p)return -1;
    FPDF_TEXTPAGE text=FPDFText_LoadPage(p);
    if(!text)return -1;
    FPDF_SCHHANDLE search=FPDFText_FindStart(text,query,0,0);
    if(!search){FPDFText_ClosePage(text);return -1;}
    int count=0;
    while(count<cap&&FPDFText_FindNext(search))count++;
    FPDFText_FindClose(search);
    FPDFText_ClosePage(text);
    return count;
}
