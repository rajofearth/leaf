package org.leafreader;
import java.io.*;import java.lang.reflect.*;import android.content.res.AssetManager;import org.junit.Test;import org.junit.runner.RunWith;import org.robolectric.RuntimeEnvironment;import org.robolectric.RobolectricTestRunner;import org.robolectric.annotation.Config;import org.robolectric.annotation.GraphicsMode;
@RunWith(RobolectricTestRunner.class) @Config(sdk=30,manifest=Config.NONE) @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class WordNativeLayoutTest {
 @Test public void pageGeometry() throws Exception {
  AssetManager a=RuntimeEnvironment.getApplication().getAssets();Method m=AssetManager.class.getDeclaredMethod("addAssetPath",String.class);m.setAccessible(true);m.invoke(a,new File(System.getProperty("leaf.font.apk","../build/Leaf-v9-QA-ARM64.apk")).getCanonicalPath());OfficeFonts.init(a);
  File f=new File("oracle/source/Writer-Fidelity.docx");DocumentEngine.TextDoc doc=DocumentEngine.paragraphs(f,"docx");WordPageLayout.Result r=WordPageLayout.build(doc);
  System.out.println("Actual native Android layout: "+r.pages.size()+" pages; partial="+r.partial);
  for(int i=0;i<r.pages.size();i++){WordPageLayout.Page p=r.pages.get(i);System.out.printf("page %d %.2fx%.2f commands=%d%n",i+1,p.section.width,p.section.height,p.commands.size());}
  if(r.pages.isEmpty())throw new AssertionError("Empty");
  System.out.println("Loaded matching font cache "+OfficeFonts.CACHE.keySet());
  MainActivity activity=org.robolectric.Robolectric.buildActivity(MainActivity.class).create().get();OfficeFonts.init(a);
  WordPagedView view=new WordPagedView(activity,r,f);try(java.util.zip.ZipFile z=new java.util.zip.ZipFile(f)){for(DocumentEngine.Block b:doc.blocks)if(b.imagePath!=null){try(InputStream in=z.getInputStream(z.getEntry(b.imagePath))){android.graphics.Bitmap bm=android.graphics.BitmapFactory.decodeStream(in);if(bm!=null)view.images.put(b.imagePath,bm);}}}
  for(int i=0;i<r.pages.size();i++){WordPageLayout.Page page=r.pages.get(i);android.graphics.Bitmap bitmap=android.graphics.Bitmap.createBitmap((int)page.section.width,(int)page.section.height,android.graphics.Bitmap.Config.ARGB_8888);android.graphics.Canvas canvas=new android.graphics.Canvas(bitmap);canvas.drawColor(android.graphics.Color.WHITE);for(WordPageLayout.Command command:page.commands)command.draw(canvas,view);try(OutputStream out=new FileOutputStream("leaf-writer-"+(i+1)+".png")){bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out);}bitmap.recycle();}
  view.dispose();activity.finish();System.out.println("LO expects 3 pages; Leaf actual "+r.pages.size());
 }
}
