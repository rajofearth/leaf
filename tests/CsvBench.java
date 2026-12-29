package org.leafreader;
import java.nio.file.*;import java.util.*;
public final class CsvBench{
 public static void main(String[] args)throws Exception{
   if(!CsvWorkbook.NATIVE)throw new AssertionError("JNI failed to load");
   byte[] data=Files.readAllBytes(Path.of(args[0]));int[] a=new int[250000],b=new int[250000];
   int na=CsvWorkbook.rowsJava(data,(byte)',',a),nb=CsvWorkbook.rowsNative(data,',',b);
   if(na!=nb||!Arrays.equals(Arrays.copyOf(a,na),Arrays.copyOf(b,nb)))throw new AssertionError("CSV JNI mismatch "+na+"/"+nb);
   if(CsvWorkbook.rowsNative(new byte[]{34,97},',',b)!=-3)throw new AssertionError("malformed not rejected");
   for(int i=0;i<5;i++){CsvWorkbook.rowsJava(data,(byte)',',a);CsvWorkbook.rowsNative(data,',',b);}
   double[] javaMs=new double[15],nativeMs=new double[15];
   for(int i=0;i<15;i++){long t=System.nanoTime();CsvWorkbook.rowsJava(data,(byte)',',a);javaMs[i]=(System.nanoTime()-t)/1e6;t=System.nanoTime();CsvWorkbook.rowsNative(data,',',b);nativeMs[i]=(System.nanoTime()-t)/1e6;}
   Arrays.sort(javaMs);Arrays.sort(nativeMs);System.out.printf(Locale.ROOT,"CSV direct parity %d rows, %d bytes, median Java %.3f ms, Blood JNI %.3f ms (Linux x86_64)%n",na,data.length,javaMs[7],nativeMs[7]);
 }
}
