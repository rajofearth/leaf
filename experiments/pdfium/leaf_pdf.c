#define _POSIX_C_SOURCE 200809L
#include "leaf_pdf.h"
#include "fpdfview.h"
#include "fpdf_text.h"
#include <math.h>
#include <stdlib.h>
#include <errno.h>
#include <fcntl.h>
#include <limits.h>
#include <sys/stat.h>
#include <unistd.h>

struct leaf_pdf {
    FPDF_DOCUMENT document;
    FPDF_PAGE current;
    int current_index;
    int pages;
    int owned_fd;
    FPDF_FILEACCESS access;
};
void leaf_pdf_init(void) {
    FPDF_LIBRARY_CONFIG config = {0};
    config.version=2;
    FPDF_InitLibraryWithConfig(&config);
}
void leaf_pdf_shutdown(void) { FPDF_DestroyLibrary(); }
/* Called only by PDFium with the live document-owned access context.
 * Validate before arithmetic, retry EINTR and partial read; EOF is failure.
 * pread never modifies the caller's shared descriptor offset. */
int leaf_pdf_read_exact(int fd, uint64_t length, uint64_t pos,
                        unsigned char *buf, size_t size) {
    if(fd<0 || pos>length || size>length-pos || pos>INT64_MAX ||
       size>(uint64_t)INT64_MAX-pos || (!buf&&size))return 0;
    while(size){
        size_t want=size>(size_t)SSIZE_MAX?(size_t)SSIZE_MAX:size;
        ssize_t got=pread(fd,buf,want,(off_t)pos);
        if(got<0&&errno==EINTR)continue;
        if(got<=0 || (size_t)got>want)return 0;
        pos+=(uint64_t)got;buf+=got;size-=(size_t)got;
    }
    return 1;
}
static int read_block(void *param,unsigned long pos,unsigned char *buf,unsigned long size){
    leaf_pdf *doc=param;
    return leaf_pdf_read_exact(doc->owned_fd,doc->access.m_FileLen,pos,buf,size);
}
static leaf_pdf *finish_open(leaf_pdf *doc,unsigned long *error){
    if(!doc->document){if(error)*error=FPDF_GetLastError();leaf_pdf_close(doc);return NULL;}
    int pages=FPDF_GetPageCount(doc->document);
    if(pages<1||pages>10000){if(error)*error=FPDF_ERR_PAGE;leaf_pdf_close(doc);return NULL;}
    doc->pages=pages;return doc;
}
static leaf_pdf *new_document(unsigned long *error){
    if(error)*error=0;
    leaf_pdf *doc=calloc(1,sizeof *doc);
    if(!doc){if(error)*error=FPDF_ERR_UNKNOWN;return NULL;}
    doc->owned_fd=-1;doc->current_index=-1;return doc;
}
leaf_pdf *leaf_pdf_open(const char *path,unsigned long *error) {
    leaf_pdf *doc=new_document(error);if(!doc)return NULL;
    doc->document=FPDF_LoadDocument(path,NULL);
    return finish_open(doc,error);
}
leaf_pdf *leaf_pdf_open_fd(int fd,unsigned long *error) {
    leaf_pdf *doc=new_document(error);if(!doc)return NULL;
    struct stat st;
    doc->owned_fd=fcntl(fd,F_DUPFD_CLOEXEC,0);
    if(doc->owned_fd<0||fstat(doc->owned_fd,&st)||!S_ISREG(st.st_mode)||
       st.st_size<=0||(uint64_t)st.st_size>ULONG_MAX){
        if(error)*error=FPDF_ERR_FILE;
        leaf_pdf_close(doc);return NULL;
    }
    doc->access.m_FileLen=(unsigned long)st.st_size;
    doc->access.m_GetBlock=read_block;
    doc->access.m_Param=doc;
    doc->document=FPDF_LoadCustomDocument(&doc->access,NULL);
    return finish_open(doc,error);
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
    if(doc->document)FPDF_CloseDocument(doc->document);
    if(doc->owned_fd>=0)close(doc->owned_fd);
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
