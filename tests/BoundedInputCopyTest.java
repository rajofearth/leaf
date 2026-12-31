package org.leafreader;
import java.io.*;
import java.util.Arrays;
public final class BoundedInputCopyTest{
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        byte[] input=new byte[150000];for(int i=0;i<input.length;i++)input[i]=(byte)i;
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        check(BoundedInputCopy.copy(new ByteArrayInputStream(input),out,input.length)==input.length);
        check(Arrays.equals(input,out.toByteArray()));
        out.reset();
        try{BoundedInputCopy.copy(new ByteArrayInputStream(input),out,65536);throw new AssertionError();}
        catch(IOException expected){check(out.size()<=65536);}
        out.reset();
        InputStream odd=new ByteArrayInputStream(input){boolean zero=true;public int read(byte[] b,int off,int len){if(zero){zero=false;return 0;}return super.read(b,off,Math.min(5,len));}};
        check(BoundedInputCopy.copy(odd,out,input.length)==input.length);
        check(Arrays.equals(input,out.toByteArray()));
        out.reset();check(BoundedInputCopy.copy(new ByteArrayInputStream(new byte[0]),out,0)==0);
        try{BoundedInputCopy.copy(new ByteArrayInputStream(input),out,0);throw new AssertionError();}
        catch(IOException expected){check(out.size()==0);}
        System.out.println("Bounded input copy: 7/7 checks passed");
    }
}
