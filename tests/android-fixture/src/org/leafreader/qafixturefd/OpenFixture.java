package org.leafreader.qafixturefd;
import android.app.Activity;
import android.os.Bundle;
import android.content.*;
import android.net.Uri;
public final class OpenFixture extends Activity{
 public void onCreate(Bundle b){super.onCreate(b);forward(getIntent());}
 @Override protected void onNewIntent(Intent i){super.onNewIntent(i);setIntent(i);forward(i);}
 private void forward(Intent incoming){
  String name=incoming.getBooleanExtra("pipe",false)?"pipe.pdf":"seekable.pdf";
  Uri uri=Uri.parse("content://org.leafreader.qafixturefd.publicfixture/"+name);
  String target=incoming.getStringExtra("target");if(target==null)target="org.leafreader.pdfcandidatefd";
  if(!"org.leafreader.pdfcandidatefd".equals(target)&&!"org.leafreader.office".equals(target)){finish();return;}
  Intent i=new Intent(Intent.ACTION_VIEW).setDataAndType(uri,"application/pdf").setClassName(target,"org.leafreader.MainActivity");
  i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_ACTIVITY_NEW_TASK);i.setClipData(ClipData.newRawUri("Public NASA QA fixture",uri));startActivity(i);finish();
 }
}
