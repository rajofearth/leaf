package org.leafreader;
import java.io.*;
final class BoundedInputCopy {
    private BoundedInputCopy(){}
    static long copy(InputStream in,OutputStream out,long max)throws IOException{
        if(max<0)throw new IllegalArgumentException("Negative copy limit");
        byte[] buf=new byte[65536];long total=0;
        while(true){
            int n=in.read(buf);
            if(n<0)return total;
            if(n==0){int one=in.read();if(one<0)return total;buf[0]=(byte)one;n=1;}
            if(n>max-total)throw new IOException("Non-seekable file exceeds temporary copy limit.");
            out.write(buf,0,n);total+=n;
        }
    }
}
