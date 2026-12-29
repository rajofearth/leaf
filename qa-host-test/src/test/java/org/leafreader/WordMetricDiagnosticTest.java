package org.leafreader;
import android.content.res.AssetManager;
import android.graphics.*;import android.text.*;
import java.io.*;import java.lang.reflect.*;import java.util.*;
import org.junit.Test;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=30,manifest=Config.NONE) @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class WordMetricDiagnosticTest {
 @Test public void actualDocumentMetrics()throws Exception {
  AssetManager a=RuntimeEnvironment.getApplication().getAssets();Method m=AssetManager.class.getDeclaredMethod("addAssetPath",String.class);m.setAccessible(true);m.invoke(a,new File("../build/Leaf-v17-QA-ARM64.apk").getCanonicalPath());OfficeFonts.init(a);
  for(String file:new String[]{"procurement-annual-2025-26.docx","planning-apr2021.docx"}){
   DocumentEngine.TextDoc doc=DocumentEngine.paragraphs(new File("../tests/real-fixtures/"+file),"docx");
   System.out.println("SOURCE "+file);
   for(int i=0;i<doc.blocks.size();i++){
    DocumentEngine.Block b=doc.blocks.get(i);WordSpec.Format f=doc.word.formats.get(b);if(f==null)continue;
    if(!(b.text.contains("The majority of WPS")||b.text.contains("Chart 11:")||b.text.contains("Cases are rejected")||b.text.contains("In the reporting year ended")||b.text.contains("The top 4 reported")||b.text.contains("The Planning Inspectorate makes decision")||b.text.contains("The data in this release")||b.text.contains("Introduction")))continue;
    TextPaint p=new TextPaint();p.setTextSize(f.size()*WordPageLayout.TEXT_SCALE);p.setTypeface(OfficeFonts.face(f.family,Typeface.NORMAL));Paint.FontMetrics fm=p.getFontMetrics();StaticLayout l=WordPageLayout.shaped(b,f,doc.word.sectionFor(i).contentWidth());
    System.out.printf(Locale.ROOT,"BLOCK=%d font=%s size=%.2f line=%s rule=%s before=%s after=%s natural=%.3f ascent=%.3f descent=%.3f leading=%.3f full=%.3f androidLine=%.3f count=%d text=%s%n",i,f.family,f.size(),f.line,f.rule,f.before,f.after,p.getFontSpacing()/WordPageLayout.TEXT_SCALE,fm.ascent/WordPageLayout.TEXT_SCALE,fm.descent/WordPageLayout.TEXT_SCALE,fm.leading/WordPageLayout.TEXT_SCALE,(fm.bottom-fm.top)/WordPageLayout.TEXT_SCALE,WordPageLayout.lineTop(l,1),l.getLineCount(),b.text.substring(0,Math.min(80,b.text.length())));
   }
  }
 }
}
