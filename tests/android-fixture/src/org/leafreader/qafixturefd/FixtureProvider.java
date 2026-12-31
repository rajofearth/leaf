package org.leafreader.qafixturefd;
import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.*;
import android.provider.OpenableColumns;
import java.io.*;
public final class FixtureProvider extends ContentProvider{
 static final String ASSET="nasa-se-handbook.pdf";
 private boolean valid(Uri u){return "/seekable.pdf".equals(u.getPath())||"/pipe.pdf".equals(u.getPath());}
 public boolean onCreate(){return true;}
 public String getType(Uri u){return valid(u)?"application/pdf":null;}
 public Cursor query(Uri u,String[] p,String s,String[] a,String sort){
  if(!valid(u))return null;String[] cols=p!=null?p:new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE};
  MatrixCursor c=new MatrixCursor(cols);Object[] row=new Object[cols.length];for(int j=0;j<cols.length;j++){
   if(OpenableColumns.DISPLAY_NAME.equals(cols[j]))row[j]="Leaf-QA-NASA-"+u.getLastPathSegment();
   else if(OpenableColumns.SIZE.equals(cols[j]))row[j]=4210670L;
  }c.addRow(row);return c;
 }
 public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
 public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
 public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
 static void transfer(InputStream in,OutputStream out)throws IOException{byte[] b=new byte[65536];for(int n;(n=in.read(b))!=-1;)out.write(b,0,n);}
 public ParcelFileDescriptor openFile(Uri u,String mode)throws FileNotFoundException{
  if(!valid(u)||!"r".equals(mode))throw new FileNotFoundException();
  try{
   if("/pipe.pdf".equals(u.getPath())){
    ParcelFileDescriptor[] pair=ParcelFileDescriptor.createPipe();
    new Thread(()->{try(InputStream in=getContext().getAssets().open(ASSET);OutputStream out=new ParcelFileDescriptor.AutoCloseOutputStream(pair[1])){transfer(in,out);}catch(IOException ignored){}},"public-fixture-pipe").start();
    return pair[0];
   }
   File f=new File(getContext().getCacheDir(),ASSET);synchronized(this){
    if(!f.exists()||f.length()!=4210670){try(InputStream in=getContext().getAssets().open(ASSET);OutputStream out=new FileOutputStream(f)){transfer(in,out);}}
   }
   return ParcelFileDescriptor.open(f,ParcelFileDescriptor.MODE_READ_ONLY);
  }catch(IOException e){throw new FileNotFoundException(e.toString());}
 }
}
