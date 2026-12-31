package org.leafreader;

import android.graphics.Bitmap;
import android.system.Os;
import android.system.ErrnoException;
import android.system.OsConstants;
import android.system.StructStat;
import java.io.*;

/** QA-only PDF backend. Global lock serializes PDFium's public API even across
 * multiple Activity instances. Document operations run on the existing worker. */
final class Pdfium {
    private Pdfium(){}
    private static boolean initialized;
    private static native void nInit();
    private static native long nOpen(String path) throws IOException;
    private static native long nOpenFd(int fd) throws IOException;
    private static native void nClose(long doc);
    private static native float[] nSizes(long doc) throws IOException;
    private static native boolean nRender(long doc,int page,int pw,int ph,int x,int y,Bitmap tile);
    private static native int nFind(long doc,int page,String query);
    static boolean isPdf(File file)throws IOException{
        byte[] b=new byte[1024];int n=0;
        try(InputStream in=new FileInputStream(file)){
            while(n<b.length){int k=in.read(b,n,b.length-n);if(k<0)break;if(k==0)break;n+=k;}
        }
        return hasHeader(b,n);
    }
    static boolean isPdf(FileDescriptor fd)throws ErrnoException,IOException{
        StructStat stat=Os.fstat(fd);
        if(!OsConstants.S_ISREG(stat.st_mode)||stat.st_size<=0)return false;
        byte[] b=new byte[1024];int n=0;
        while(n<b.length){
            int k=Os.pread(fd,b,n,b.length-n,n);if(k<=0)break;n+=k;
        }
        return hasHeader(b,n);
    }
    private static boolean hasHeader(byte[] b,int n){
        for(int i=0;i+5<=n;i++)if(b[i]=='%'&&b[i+1]=='P'&&b[i+2]=='D'&&b[i+3]=='F'&&b[i+4]=='-')return true;
        return false;
    }
    static final class Document implements Closeable {
        private long handle;
        final float[] ratios;
        Document(File file)throws IOException{this(file,-1);}
        Document(int fd)throws IOException{this(null,fd);}
        private Document(File file,int fd)throws IOException{
            synchronized(Pdfium.class){
                try{
                    if(!initialized){System.loadLibrary("leafpdf");nInit();initialized=true;}
                }catch(LinkageError e){throw new IOException("PDF engine could not be loaded.",e);}
                handle=file!=null?nOpen(file.getAbsolutePath()):nOpenFd(fd);if(handle==0)throw new IOException("Cannot open PDF.");
                try{
                    float[] sizes=nSizes(handle);
                    if(sizes==null||sizes.length<2||(sizes.length&1)!=0)throw new IOException("PDF has no readable pages.");
                    ratios=new float[sizes.length/2];
                    for(int i=0;i<ratios.length;i++){
                        float ratio=sizes[2*i+1]/sizes[2*i];
                        if(!Float.isFinite(ratio)||ratio<.001f||ratio>1000f)throw new IOException("PDF page dimensions are outside preview limits.");
                        ratios[i]=ratio;
                    }
                }catch(IOException|RuntimeException|OutOfMemoryError e){nClose(handle);handle=0;throw e;}
            }
        }
        Bitmap render(int page,int pw,int ph,int x,int y,int w,int h){
            synchronized(Pdfium.class){
                if(handle==0)return null;
                Bitmap tile=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
                if(!nRender(handle,page,pw,ph,x,y,tile)){tile.recycle();return null;}
                tile.setHasAlpha(false);return tile;
            }
        }
        int find(int page,String query){
            synchronized(Pdfium.class){return handle!=0?nFind(handle,page,query):-1;}
        }
        public void close(){
            synchronized(Pdfium.class){if(handle!=0){nClose(handle);handle=0;}}
        }
    }
}
