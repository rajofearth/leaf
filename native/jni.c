#include <jni.h>
#include "leafcsv.h"
#include <stdint.h>
JNIEXPORT jint JNICALL Java_org_leafreader_CsvWorkbook_rowsNative(JNIEnv *env,jclass clazz,jbyteArray data,jint delimiter,jintArray starts){
  (void)clazz;
  if(!data||!starts)return -4;
  jsize n=(*env)->GetArrayLength(env,data),cap=(*env)->GetArrayLength(env,starts);
  if(n==0)return 0;
  if(n<0||cap<=0||n>24*1024*1024||cap>250000)return -4;
  jbyte *bytes=(*env)->GetByteArrayElements(env,data,NULL);
  if(!bytes)return -4;
  jint *out=(*env)->GetIntArrayElements(env,starts,NULL);
  if(!out){(*env)->ReleaseByteArrayElements(env,data,bytes,JNI_ABORT);return -4;}
  (void)blood_thread_enter();
  int32_t v=leaf_csv_rows((const uint8_t*)bytes,(size_t)n,(uint8_t)delimiter,(uint32_t*)out,(size_t)cap);
  if(blood_last_trap_code()!=0)v=-4;
  blood_thread_leave();
  (*env)->ReleaseIntArrayElements(env,starts,out,v>=0?0:JNI_ABORT);
  (*env)->ReleaseByteArrayElements(env,data,bytes,JNI_ABORT);
  return v;
}
