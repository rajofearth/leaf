package org.leafreader;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
/** Blood indexes logical records once; Java materializes only the requested row page. */
public final class CsvWorkbook {
    static final int MAX_BYTES=24*1024*1024,MAX_ROWS=250000;
    public static final boolean NATIVE;
    static{boolean ok=false;try{System.loadLibrary("leafcsv_core");System.loadLibrary("leafcsv");ok=true;}catch(UnsatisfiedLinkError ignored){}NATIVE=ok;}
    static native int rowsNative(byte[] data, int delimiter, int[] starts);
    final byte[] data; final int[] starts; final int count;final byte delimiter;
    public CsvWorkbook(File file,boolean tab)throws IOException{
        if(file.length()>MAX_BYTES)throw new IOException("Delimited file exceeds 24 MiB.");
        long size=file.length();
        try(InputStream in=new FileInputStream(file)){
            if(size>=0&&size<=MAX_BYTES){
                byte[] bytes=new byte[(int)size];int pos=0;
                while(pos<bytes.length){int n=in.read(bytes,pos,bytes.length-pos);if(n<0)throw new IOException("Delimited file changed while reading.");pos+=n;}
                if(in.read()!=-1)throw new IOException("Delimited file changed while reading.");data=bytes;
            }else throw new IOException("Delimited file exceeds 24 MiB.");
        }delimiter=(byte)(tab?'\t':',');int[] offsets=new int[MAX_ROWS];
        int n=NATIVE?rowsNative(data,delimiter&255,offsets):rowsJava(data,delimiter,offsets);
        if(n==-4)n=rowsJava(data,delimiter,offsets);
        if(n<0)throw new IOException(n==-3?"Unclosed quoted field.":"Delimited file exceeds row limit.");
        count=n;starts=Arrays.copyOf(offsets,n);
    }
    static int rowsJava(byte[] data,byte delimiter,int[] starts){
        if(starts.length==0)return -1;starts[0]=0;int count=1;boolean quote=false,atStart=true;
        for(int i=0;i<data.length;i++){byte c=data[i];if(quote){if(c=='"'){if(i+1<data.length&&data[i+1]=='"'){i++;continue;}quote=false;}}
        else if(c=='"'&&atStart){quote=true;atStart=false;}else if(c==delimiter){atStart=true;}else if(c=='\r'||c=='\n'){if(c=='\r'&&i+1<data.length&&data[i+1]=='\n')i++;if(i+1<data.length){if(count>=starts.length)return -2;starts[count++]=i+1;}atStart=true;}else atStart=false;}
        return quote?-3:(data.length==0?0:count);
    }
    public DocumentEngine.SheetPage page(int start){return page(start,0);}
    public DocumentEngine.SheetPage page(int start,int firstCol){
        DocumentEngine.SheetPage p=new DocumentEngine.SheetPage(start,firstCol);p.more=(start+DocumentEngine.PAGE_ROWS<=count);
        for(int r=start;r<=count&&r<start+DocumentEngine.PAGE_ROWS;r++){
            int a=starts[r-1],end=r<count?starts[r]:data.length;
            while(end>a&&(data[end-1]=='\n'||data[end-1]=='\r'))end--;
            int col=0;boolean q=false,first=true;ByteArrayOutputStream value=new ByteArrayOutputStream();
            if(r==1&&end-a>=3&&(data[a]&255)==239&&(data[a+1]&255)==187&&(data[a+2]&255)==191)a+=3;
            for(int i=a;i<end;i++){byte c=data[i];if(q){if(c=='"'){if(i+1<end&&data[i+1]=='"'){if(value.size()<4096)value.write(c);i++;}else q=false;}else if(value.size()<4096)value.write(c);}
                else if(c=='"'&&first){q=true;first=false;}else if(c==delimiter){p.set(r,col++,new String(value.toByteArray(),StandardCharsets.UTF_8));value.reset();first=true;}else{if(value.size()<4096)value.write(c);first=false;}}
            p.set(r,col,new String(value.toByteArray(),StandardCharsets.UTF_8));
        }return p;
    }
}
