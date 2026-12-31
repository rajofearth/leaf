#ifndef LEAF_PDF_H
#define LEAF_PDF_H
#include <stdint.h>
#include <stddef.h>
typedef struct leaf_pdf leaf_pdf;
/* A caller owns this engine and must serialize every call, including init/shutdown,
 * on the same worker. Never invoke it concurrently with rendering/search. */
void leaf_pdf_init(void);
void leaf_pdf_shutdown(void);
leaf_pdf *leaf_pdf_open(const char *path, unsigned long *error);
/* Duplicates an already-authorized, seekable regular-file descriptor; caller
 * retains ownership of the original. PDFium keeps the duplicate through close. */
leaf_pdf *leaf_pdf_open_fd(int fd,unsigned long *error);
/* Bounded positioned read. Returns 0 for out-of-range, EOF or I/O failure. */
int leaf_pdf_read_exact(int fd,uint64_t length,uint64_t pos,unsigned char *buf,size_t size);
void leaf_pdf_close(leaf_pdf *doc);
int leaf_pdf_pages(const leaf_pdf *doc);
int leaf_pdf_size(leaf_pdf *doc,int page,float *w,float *h);
/* Tile is RGBA8888, top-down, opaque white paper. Virtual page pixels are bounded.
 * Only width*height*4 destination bytes are required (with stride). */
int leaf_pdf_tile(leaf_pdf *doc,int page,int page_w,int page_h,int x,int y,
    int w,int h,int stride,void *rgba);
/* Case-insensitive text-layer search, at most cap matches. No OCR/form/JS execution.
 * Returns -1 if the page/text/search could not be loaded. UTF-16LE query, NUL terminated. */
int leaf_pdf_find(leaf_pdf *doc,int page,const uint16_t *query,int cap);
#endif
