#include "leaf_pdf.h"
#include "fpdfview.h"
#include <jni.h>
#include <android/bitmap.h>
#include <stdint.h>
#include <stdlib.h>

static leaf_pdf *docptr(jlong p){return (leaf_pdf *)(intptr_t)p;}
static void ioerror(JNIEnv *e,const char *message){
    jclass c=(*e)->FindClass(e,"java/io/IOException");
    if(c)(*e)->ThrowNew(e,c,message);
}
JNIEXPORT void JNICALL Java_org_leafreader_Pdfium_nInit(JNIEnv *e,jclass c){
    (void)e;(void)c;leaf_pdf_init();
}
static jlong open_result(JNIEnv *e,leaf_pdf *doc,unsigned long error){
    if(!doc){
        if(error==FPDF_ERR_PASSWORD)ioerror(e,"Password-protected PDF. This preview does not support unlocking.");
        else if(error==FPDF_ERR_PAGE)ioerror(e,"PDF page count or format is outside preview limits.");
        else ioerror(e,"PDF is damaged, unsupported, or unreadable.");
        return 0;
    }
    return (jlong)(intptr_t)doc;
}
JNIEXPORT jlong JNICALL Java_org_leafreader_Pdfium_nOpen(JNIEnv *e,jclass c,jstring path){
    (void)c;if(!path)return 0;
    const char *p=(*e)->GetStringUTFChars(e,path,NULL);if(!p)return 0;
    unsigned long error=0;leaf_pdf *doc=leaf_pdf_open(p,&error);
    (*e)->ReleaseStringUTFChars(e,path,p);
    return open_result(e,doc,error);
}
JNIEXPORT jlong JNICALL Java_org_leafreader_Pdfium_nOpenFd(JNIEnv *e,jclass c,jint fd){
    (void)c;unsigned long error=0;leaf_pdf *doc=leaf_pdf_open_fd(fd,&error);
    return open_result(e,doc,error);
}
JNIEXPORT void JNICALL Java_org_leafreader_Pdfium_nClose(JNIEnv *e,jclass c,jlong d){
    (void)e;(void)c;leaf_pdf_close(docptr(d));
}
JNIEXPORT jfloatArray JNICALL Java_org_leafreader_Pdfium_nSizes(JNIEnv *e,jclass c,jlong d){
    (void)c;leaf_pdf *doc=docptr(d);int n=leaf_pdf_pages(doc);
    if(n<1||n>10000){ioerror(e,"PDF page count is outside preview limits.");return NULL;}
    float *sizes=malloc((size_t)n*2*sizeof(float));
    if(!sizes){ioerror(e,"Unable to allocate the PDF page index.");return NULL;}
    for(int i=0;i<n;i++)if(!leaf_pdf_size(doc,i,&sizes[2*i],&sizes[2*i+1])){
        free(sizes);ioerror(e,"A PDF page has invalid dimensions.");return NULL;
    }
    jfloatArray result=(*e)->NewFloatArray(e,n*2);
    if(result)(*e)->SetFloatArrayRegion(e,result,0,n*2,sizes);
    free(sizes);return result;
}
JNIEXPORT jboolean JNICALL Java_org_leafreader_Pdfium_nRender(JNIEnv *e,jclass c,jlong d,jint page,jint pw,jint ph,jint x,jint y,jobject tile){
    (void)c;AndroidBitmapInfo info;
    if(!tile||AndroidBitmap_getInfo(e,tile,&info)!=ANDROID_BITMAP_RESULT_SUCCESS||
       info.format!=ANDROID_BITMAP_FORMAT_RGBA_8888||info.width>512||info.height>512||
       info.width<1||info.height<1||info.stride>16384)return JNI_FALSE;
    void *pixels=NULL;
    if(AndroidBitmap_lockPixels(e,tile,&pixels)!=ANDROID_BITMAP_RESULT_SUCCESS)return JNI_FALSE;
    int ok=leaf_pdf_tile(docptr(d),page,pw,ph,x,y,info.width,info.height,info.stride,pixels);
    AndroidBitmap_unlockPixels(e,tile);return ok?JNI_TRUE:JNI_FALSE;
}
JNIEXPORT jint JNICALL Java_org_leafreader_Pdfium_nFind(JNIEnv *e,jclass c,jlong d,jint page,jstring query){
    (void)c;if(!query)return -1;
    jsize length=(*e)->GetStringLength(e,query);
    if(length<1||length>1024)return -1;
    uint16_t text[1025];
    (*e)->GetStringRegion(e,query,0,length,(jchar*)text);
    if((*e)->ExceptionCheck(e))return -1;
    for(jsize i=0;i<length;i++)if(!text[i])return -1;
    text[length]=0;
    return leaf_pdf_find(docptr(d),page,text,10000);
}
