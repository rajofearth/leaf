package org.leafreader;
import android.content.res.AssetManager;import android.graphics.Typeface;import java.util.*;
/** Bundled OFL substitutes for common Word fonts; exact Office fonts are not distributed.
 * Cambria uses the existing Liberation Serif as a consistent serif substitute (not a metric match). */
final class OfficeFonts {
 static AssetManager assets;static final HashMap<String,Typeface> CACHE=new HashMap<>();
 static void init(AssetManager a){assets=a;}
 static synchronized Typeface face(String family,int style){String f=family==null?"":family.toLowerCase(Locale.ROOT);String file=null;
  if(f.contains("calibri")||f.contains("carlito")){file="Carlito_"+((style&Typeface.BOLD)!=0?"700Bold":"400Regular")+((style&Typeface.ITALIC)!=0?"_Italic":"")+".ttf";}
  else if(f.contains("arial")||f.contains("helvetica")||f.contains("nimbus sans")||f.contains("liberation sans")){file="LiberationSans-"+suffix(style)+".ttf";}
  else if(f.contains("cambria")||f.contains("times")||f.contains("liberation serif")){file="LiberationSerif-"+suffix(style)+".ttf";}
  if(file!=null&&assets!=null){Typeface t=CACHE.get(file);if(t!=null)return t;try{t=Typeface.createFromAsset(assets,"fonts/"+file);CACHE.put(file,t);return t;}catch(RuntimeException ignored){}}
  return Typeface.create(f.contains("cambria")||f.contains("georgia")||f.contains("times")?"serif":f.contains("courier")||f.contains("mono")?"monospace":"sans-serif",style);
 }
 static String suffix(int style){switch(style){case Typeface.BOLD:return "Bold";case Typeface.ITALIC:return "Italic";case Typeface.BOLD_ITALIC:return "BoldItalic";default:return "Regular";}}
}
