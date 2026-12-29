package org.leafreader;
import java.util.*;import java.util.zip.*;import org.xml.sax.*;import org.xml.sax.helpers.DefaultHandler;
/** Bounded optional worksheet presentation metadata; cached by the workbook, independent of cell values. */
final class SheetLayout {
 static final class Merge {final int r1,c1,r2,c2;Merge(int a,int b,int c,int d){r1=a;c1=b;r2=c;c2=d;}}
 static final class Rule {final ArrayList<Merge> ranges=new ArrayList<>();String op="";int dxf,priority;double operand=Double.NaN;boolean matches(int r,int c,double n){boolean range=false;for(Merge m:ranges)if(r>=m.r1&&r<=m.r2&&c>=m.c1&&c<=m.c2){range=true;break;}if(!range||!Double.isFinite(operand))return false;switch(op){case "greaterThan":return n>operand;case "greaterThanOrEqual":return n>=operand;case "lessThan":return n<operand;case "lessThanOrEqual":return n<=operand;case "equal":return n==operand;case "notEqual":return n!=operand;default:return false;}}}
 final ArrayList<Rule> rules=new ArrayList<>();
 static final class DimensionRun {final int from,to;final float value;DimensionRun(int f,int t,float v){from=f;to=t;value=v;}}
 final ArrayList<DimensionRun> columnRuns=new ArrayList<>(),rowRuns=new ArrayList<>();
 static float dimension(List<DimensionRun> runs,int index,float fallback){int lo=0,hi=runs.size()-1;while(lo<=hi){int m=(lo+hi)/2;DimensionRun r=runs.get(m);if(index<r.from)hi=m-1;else if(index>r.to)lo=m+1;else return r.value;}return fallback;}
 float widthAt(int col){return columnRuns.isEmpty()?widths.getOrDefault(col,defaultWidth):dimension(columnRuns,col,defaultWidth);}
 float heightAt(int row){return rowRuns.isEmpty()?heights.getOrDefault(row,defaultHeight):dimension(rowRuns,row,defaultHeight);}

 final HashMap<Integer,Float> widths=new HashMap<>(),heights=new HashMap<>();final ArrayList<Merge> merges=new ArrayList<>();float defaultWidth=64,defaultHeight=20;int freezeRows,freezeCols;boolean showGridLines=true;float initialZoom=1;
 static int[] ref(String s){int i=0,c=0;while(i<s.length()&&s.charAt(i)>='A'&&s.charAt(i)<='Z'){c=c*26+s.charAt(i++)-'A'+1;if(c>16384)return null;}int r=DocumentEngine.integer(s.substring(i),0);return c>0&&r>0&&r<=1048576?new int[]{r,c-1}:null;}
 float columnStart(int col){double v=(double)col*defaultWidth;for(Map.Entry<Integer,Float> e:widths.entrySet())if(e.getKey()<col)v+=e.getValue()-defaultWidth;for(DimensionRun r:columnRuns)if(r.from<col)v+=(Math.min(col-1,r.to)-r.from+1)*(r.value-defaultWidth);else break;return (float)v;}
 float rowStart(int zeroBasedRow){double v=(double)zeroBasedRow*defaultHeight;for(Map.Entry<Integer,Float> e:heights.entrySet())if(e.getKey()<=zeroBasedRow)v+=e.getValue()-defaultHeight;for(DimensionRun r:rowRuns)if(r.from<=zeroBasedRow)v+=(Math.min(zeroBasedRow,r.to)-r.from+1)*(r.value-defaultHeight);else break;return (float)v;}
 static float number(String s,float fallback){try{float f=Float.parseFloat(s);return Float.isFinite(f)?f:fallback;}catch(Exception e){return fallback;}}
 static float width(float n,int mdw){ // serialized width already includes padding (ISO/IEC 29500 col width).
  return Math.max(.01f,Math.min(4096f,(float)Math.floor(((256d*Math.max(0,n)+Math.floor(128d/mdw))/256d)*mdw)));
 }
 static float defaultWidth(int mdw){return Math.max(.01f,Math.min(4096f,Math.round(8.43f*mdw)+5));}
 static float height(float n){return Math.max(.01f,Math.min(546f,n*4f/3f));}
 static SheetLayout read(ZipFile z,String path,SheetStyles styles)throws Exception{SheetLayout m=new SheetLayout();final int mdw=styles==null?7:styles.normalDigitWidth();m.defaultWidth=defaultWidth(mdw);DocumentEngine.xml(z,path,new DefaultHandler(){String areas="";Rule rule;boolean formula;StringBuilder b=new StringBuilder();public void startElement(String u,String l,String q,Attributes a){
  if(l.equals("sheetView")){m.showGridLines=!DocumentEngine.at(a,"showGridLines").equals("0");m.initialZoom=Math.max(.5f,Math.min(2.5f,number(DocumentEngine.at(a,"zoomScale"),100)/100));}if(l.equals("sheetFormatPr")){String dw=DocumentEngine.at(a,"defaultColWidth"),base=DocumentEngine.at(a,"baseColWidth");if(!dw.isEmpty())m.defaultWidth=width(number(dw,8.7109375f),mdw);else if(!base.isEmpty())m.defaultWidth=Math.max(.01f,Math.min(4096f,number(base,8)*mdw+5));m.defaultHeight=height(number(DocumentEngine.at(a,"defaultRowHeight"),15));}
  if(l.equals("col")){int min=Math.max(1,DocumentEngine.integer(DocumentEngine.at(a,"min"),1)),max=Math.min(16384,DocumentEngine.integer(DocumentEngine.at(a,"max"),min));String cw=DocumentEngine.at(a,"width");float w=cw.isEmpty()?m.defaultWidth:width(number(cw,8.7109375f),mdw);if(DocumentEngine.at(a,"hidden").equals("1"))w=.01f;for(int n=min;n<=max;n++)m.widths.put(n-1,w);}
  if(l.equals("row")&&m.heights.size()<20000){int r=DocumentEngine.integer(DocumentEngine.at(a,"r"),0);String ht=DocumentEngine.at(a,"ht");if(r>0&&!ht.isEmpty())m.heights.put(r,height(number(ht,15)));if(r>0&&DocumentEngine.at(a,"hidden").equals("1"))m.heights.put(r,.01f);}
  if(l.equals("mergeCell")&&m.merges.size()<4000){String[] refs=DocumentEngine.at(a,"ref").split(":");if(refs.length==2){int[] x=ref(refs[0]),y=ref(refs[1]);if(x!=null&&y!=null&&x[0]<=y[0]&&x[1]<=y[1])m.merges.add(new Merge(x[0],x[1],y[0],y[1]));}}
  if(l.equals("conditionalFormatting"))areas=DocumentEngine.at(a,"sqref");if(l.equals("cfRule")&&DocumentEngine.at(a,"type").equals("cellIs")&&m.rules.size()<256){rule=new Rule();rule.op=DocumentEngine.at(a,"operator");rule.dxf=DocumentEngine.integer(DocumentEngine.at(a,"dxfId"),-1);rule.priority=DocumentEngine.integer(DocumentEngine.at(a,"priority"),10000);for(String ref:areas.split(" ")){String[] rs=ref.split(":");int[] a1=ref(rs[0]),a2=ref(rs.length>1?rs[1]:rs[0]);if(a1!=null&&a2!=null)rule.ranges.add(new Merge(a1[0],a1[1],a2[0],a2[1]));}}
  if(rule!=null&&l.equals("formula")){formula=true;b.setLength(0);}
  if(l.equals("pane")&&DocumentEngine.at(a,"state").startsWith("frozen")){m.freezeCols=Math.max(0,Math.min(32,(int)number(DocumentEngine.at(a,"xSplit"),0)));m.freezeRows=Math.max(0,Math.min(32,(int)number(DocumentEngine.at(a,"ySplit"),0)));}
 }public void characters(char[] c,int s,int n){if(formula&&b.length()<64)b.append(c,s,Math.min(n,64-b.length()));}public void endElement(String u,String l,String q){if(l.equals("formula")&&formula){formula=false;try{rule.operand=Double.parseDouble(b.toString());}catch(Exception ignored){}}if(l.equals("cfRule")&&rule!=null){m.rules.add(rule);rule=null;}}});m.rules.sort(Comparator.comparingInt(r->r.priority));return m;}
}
