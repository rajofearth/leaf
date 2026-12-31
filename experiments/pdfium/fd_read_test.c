#define _POSIX_C_SOURCE 200809L
#include "leaf_pdf.h"
#include <errno.h>
#include <assert.h>
#include <string.h>
#include <stdio.h>
#include <unistd.h>
#include <stdint.h>
#include <stdlib.h>
static int mode, calls;
ssize_t __real_pread(int fd,void *buf,size_t count,off_t offset);
ssize_t __wrap_pread(int fd,void *buf,size_t count,off_t offset){
    calls++;
    if(mode==1&&calls==1){errno=EINTR;return -1;}
    if(mode==2){errno=EIO;return -1;}
    return __real_pread(fd,buf,count>3?3:count,offset);
}
int main(void){
    char path[]="/tmp/leaf-fd-test.XXXXXX";int fd=mkstemp(path);assert(fd>=0);unlink(path);
    assert(write(fd,"abcdefghijk",11)==11);unsigned char b[16]={0};
    mode=1;calls=0;assert(leaf_pdf_read_exact(fd,11,1,b,9));assert(!memcmp(b,"bcdefghij",9));assert(calls==4);
    assert(lseek(fd,0,SEEK_CUR)==11);
    calls=0;assert(!leaf_pdf_read_exact(fd,11,9,b,3));assert(!calls);
    assert(!leaf_pdf_read_exact(fd,UINT64_MAX,UINT64_MAX-1,b,1));assert(!calls);
    assert(!leaf_pdf_read_exact(fd,11,0,NULL,1));assert(!calls);
    assert(leaf_pdf_read_exact(fd,11,11,NULL,0));assert(!calls);
    mode=2;assert(!leaf_pdf_read_exact(fd,11,0,b,1));
    mode=0;assert(ftruncate(fd,4)==0);assert(!leaf_pdf_read_exact(fd,11,0,b,8));close(fd);
    puts("Positioned read: EINTR, short reads, shared position, bounds/overflow, null, EOF, EIO and truncation passed");
}
