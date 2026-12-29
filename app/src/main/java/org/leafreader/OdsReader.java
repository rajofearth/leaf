package org.leafreader;
import java.io.*;
import java.util.*;
import java.util.function.BooleanSupplier;
import java.util.zip.*;
import org.xml.sax.*;
import org.xml.sax.helpers.DefaultHandler;

/** ODF spreadsheet source values, cached display and bounded style/geometry metadata.
 * SAX passes never expand repeated blank rows/columns to a whole-workbook grid. */
final class OdsReader {
 static final int MAX_ROWS=1048576,MAX_COLS=16384,MAX_STYLES=4096,MAX_DIMS=20000;
 static final String TABLE="urn:oasis:names:tc:opendocument:xmlns:table:1.0",OFFICE="urn:oasis:names:tc:opendocument:xmlns:office:1.0",TEXT="urn:oasis:names:tc:opendocument:xmlns:text:1.0";
 static String a(Attributes p,String key){return DocumentEngine.at(p,key);}
 static int count(Attributes p,String k,int limit){return Math.max(1,Math.min(limit,DocumentEngine.integer(a(p,k),1)));}
 static float pt(String s,float fallback){return OdtReader.pt(s,fallback);}
 static String val(Map<String,String> p,String k){return p.getOrDefault(k,"");}
 static int rgb(String s,int fallback){return OdtReader.color(s,fallback);}
 static final class Props {final Map<String,String> v=new HashMap<>();String parent="",family="",name="";}
 static final class Column {final int from,to;final String style;Column(int from,int to,String s){this.from=from;this.to=to;style=s;}}
 static final class Meta {final SheetLayout layout=new SheetLayout();final ArrayList<Column> columns=new ArrayList<>();int foundRows,foundCols;boolean partial;}
 final ZipFile zip;final ArrayList<DocumentEngine.Sheet> sheets=new ArrayList<>();final SheetStyles styles=new SheetStyles();final Map<String,Props> definitions=new HashMap<>(),defaults=new HashMap<>();final Map<String,Map<String,String>> resolved=new HashMap<>();final Map<String,Short> cellIds=new HashMap<>();final Map<String,String> tableStyleNames=new HashMap<>();
 final LinkedHashMap<Integer,Meta> metadata=new LinkedHashMap<>(3,.75f,true);
 OdsReader(ZipFile z)throws Exception {zip=z;if(z.getEntry("styles.xml")!=null)definitions("styles.xml");definitions("content.xml");makeStyles();}
 void definitions(String path)throws Exception{
  DocumentEngine.xml(zip,path,new DefaultHandler(){Props active;int depth,styleDepth,spreadsheet=-1,attrs;
   void put(Props p,Attributes at)throws SAXException{for(int i=0;i<at.getLength();i++){String s=at.getValue(i);if(s.length()>8192||(attrs+=s.length())>3_000_000)throw new SAXException("ODS style metadata exceeds safe budget");p.v.put(at.getLocalName(i),s);}}
   public void startElement(String u,String l,String q,Attributes at)throws SAXException{depth++;
    if(u.equals(OFFICE)&&l.equals("spreadsheet"))spreadsheet=depth;
    if(spreadsheet>=0){if(depth==spreadsheet+1&&u.equals(TABLE)&&l.equals("table")&&sheets.size()<256){String name=a(at,"name"),style=a(at,"style-name");boolean hidden=a(at,"display").equals("false")||val(resolve("table",style),"display").equals("false");sheets.add(new DocumentEngine.Sheet(name,"content.xml",hidden));}return;}
    if(l.equals("style")||l.equals("default-style")){if(definitions.size()>=MAX_STYLES)throw new SAXException("ODS style count exceeds limit");active=new Props();styleDepth=depth;active.family=a(at,"family");active.name=a(at,"name");active.parent=a(at,"parent-style-name");put(active,at);}
    else if(active!=null&&l.endsWith("-properties"))put(active,at);
   }
   public void endElement(String u,String l,String q){if(active!=null&&depth==styleDepth){if(l.equals("default-style"))defaults.put(active.family,active);else definitions.put(active.family+":"+active.name,active);active=null;}if(depth==spreadsheet)spreadsheet=-1;depth--;}
  });
 }
 Map<String,String> resolve(String family,String id){String key=family+":"+id;Map<String,String> p=resolved.get(key);if(p!=null)return p;Map<String,String> out=new HashMap<>();Props def=defaults.get(family);if(def!=null)out.putAll(def.v);ArrayList<Props> chain=new ArrayList<>();HashSet<String> seen=new HashSet<>();String n=id;while(!n.isEmpty()&&seen.add(n)&&chain.size()<24){Props x=definitions.get(family+":"+n);if(x==null)break;chain.add(x);n=x.parent;}for(int i=chain.size()-1;i>=0;i--)out.putAll(chain.get(i).v);if(resolved.size()<MAX_STYLES+64)resolved.put(key,out);return out;}
 void makeStyles(){registerCell("");ArrayList<String> names=new ArrayList<>();for(String s:definitions.keySet())if(s.startsWith("table-cell:"))names.add(s.substring(11));Collections.sort(names);for(String n:names)registerCell(n);}
 void registerCell(String id){if(cellIds.containsKey(id)||styles.styles.size()>=MAX_STYLES)return;Map<String,String> p=resolve("table-cell",id);SheetStyles.Style st=new SheetStyles.Style();SheetStyles.Font f=new SheetStyles.Font();f.family=val(p,"font-name");if(f.family.isEmpty())f.family=val(p,"font-family");f.size=Math.max(5,Math.min(72,pt(val(p,"font-size"),11)));f.bold=val(p,"font-weight").equals("bold");f.italic=val(p,"font-style").equals("italic")||val(p,"font-style").equals("oblique");f.hasColor=val(p,"color").startsWith("#");f.color=rgb(val(p,"color"),0xff000000);st.font=styles.fonts.size();styles.fonts.add(f);
  st.fill=styles.fills.size();styles.fills.add(rgb(val(p,"background-color"),-1));st.align=val(p,"text-align");if(st.align.equals("end"))st.align="right";if(st.align.equals("start"))st.align="left";st.vertical=val(p,"vertical-align");if(st.vertical.equals("middle"))st.vertical="center";st.wrap=val(p,"wrap-option").equals("wrap");SheetStyles.Border b=new SheetStyles.Border();String border=val(p,"border");for(int i=0;i<4;i++){String v=val(p,"border-"+new String[]{"left","top","right","bottom"}[i]);if(v.isEmpty())v=border;SheetStyles.Edge e=b.edges[i];if(v.isEmpty()||v.contains("none"))continue;String[] parts=v.split(" ");float width=pt(parts[0],.5f);e.style=width>1.5f?"thick":width>.7f?"medium":"thin";if(v.contains("dashed"))e.style="dashed";else if(v.contains("dotted"))e.style="dotted";else if(v.contains("double"))e.style="double";for(String token:parts)if(token.startsWith("#"))e.color=rgb(token,0xff000000);}
  st.border=styles.borders.size();styles.borders.add(b);cellIds.put(id,(short)styles.styles.size());styles.styles.add(st);
 }
 short cellStyle(String id){return cellIds.getOrDefault(id,(short)0);}
 static float px(String s,float def,float max){return Math.max(.01f,Math.min(max,pt(s,def*.75f)*4f/3f));}
 static void dim(List<SheetLayout.DimensionRun> out,int from,int to,float value){if(from>to||out.size()>=MAX_DIMS)return;if(!out.isEmpty()){SheetLayout.DimensionRun last=out.get(out.size()-1);if(last.to+1==from&&Math.abs(last.value-value)<.0001){out.set(out.size()-1,new SheetLayout.DimensionRun(last.from,to,value));return;}}out.add(new SheetLayout.DimensionRun(from,to,value));}
 String columnDefault(Meta m,int c){for(Column r:m.columns)if(c>=r.from&&c<=r.to)return r.style;return "";}
 Meta meta(int sheet)throws Exception{Meta m=metadata.get(sheet);if(m==null){scan(sheet,null,null,()->false);m=metadata.get(sheet);}return m;}
 DocumentEngine.SheetPage page(int sheet,int start,int firstCol)throws Exception{DocumentEngine.SheetPage out=new DocumentEngine.SheetPage(start,firstCol);out.styles=styles;scan(sheet,out,null,()->false);return out;}
 DocumentEngine.CellResults find(int sheet,String text,BooleanSupplier cancel)throws Exception{DocumentEngine.CellResults hits=new DocumentEngine.CellResults();scan(sheet,null,new Match(text,hits),cancel);return hits;}
 static final class Match {final String needle;final DocumentEngine.CellResults hits;Match(String t,DocumentEngine.CellResults h){needle=t.toLowerCase(Locale.ROOT);hits=h;}
  void add(String raw,String display,int r,int rr,int c,int cc){if(needle.isEmpty()||!raw.toLowerCase(Locale.ROOT).contains(needle)&&!display.toLowerCase(Locale.ROOT).contains(needle))return;long n=(long)rr*cc;hits.count=(int)Math.min(Integer.MAX_VALUE,(long)hits.count+n);int room=10000-hits.hits.size();for(int i=0;i<rr&&room>0;i++)for(int j=0;j<cc&&room>0;j++,room--)hits.hits.add(new DocumentEngine.CellHit(r+i,c+j));if(hits.count>hits.hits.size())hits.limited=true;}
 }
 void scan(int sheet,DocumentEngine.SheetPage out,Match match,BooleanSupplier cancel)throws Exception{
  if(sheet<0||sheet>=sheets.size())throw new IOException("Invalid ODS worksheet");
  Meta existing=metadata.get(sheet);final Meta m=existing==null?new Meta():existing;boolean collect=existing==null;Map<String,String> defaultCol=resolve("table-column",""),defaultRow=resolve("table-row","");
  if(collect){m.layout.defaultWidth=px(val(defaultCol,"column-width"),64,4096);m.layout.defaultHeight=px(val(defaultRow,"row-height"),20,546);}
  if(out!=null)out.layout=m.layout;
  DocumentEngine.xml(zip,"content.xml",new DefaultHandler(){
   int depth,spreadsheet=-1,table=-1,index=-1,row=1,rowRepeat=1,col,columns,cellDepth=-1,rDepth=-1,cellRepeat,paragraph=-1,rs,cs;String rowStyle="",cellStyle="",rawValue="",kind="";boolean covered;StringBuilder b=new StringBuilder();int ps;
   public void startElement(String u,String l,String q,Attributes at)throws SAXException{depth++;
    if(u.equals(OFFICE)&&l.equals("spreadsheet"))spreadsheet=depth;
    if(spreadsheet>=0&&depth==spreadsheet+1&&u.equals(TABLE)&&l.equals("table")){if(++index==sheet){table=depth;if(collect){String s=a(at,"style-name");m.layout.showGridLines=!val(resolve("table",s),"show-grid").equals("false");}}return;}
    if(table<0)return;
    if(cancel.getAsBoolean())throw new SAXException("Canceled");
    if(u.equals(TABLE)&&l.equals("table-column")&&rDepth<0&&cellDepth<0){int rep=count(at,"number-columns-repeated",MAX_COLS-columns);int end=Math.min(MAX_COLS-1,columns+rep-1);if(collect){float width=a(at,"visibility").equals("collapse")?.01f:px(val(resolve("table-column",a(at,"style-name")),"column-width"),m.layout.defaultWidth,4096);dim(m.layout.columnRuns,columns,end,width);if(m.columns.size()<MAX_DIMS)m.columns.add(new Column(columns,end,a(at,"default-cell-style-name")));}columns=end+1;return;}
    if(u.equals(TABLE)&&l.equals("table-row")&&cellDepth<0){rDepth=depth;rowRepeat=count(at,"number-rows-repeated",Math.max(1,MAX_ROWS-row+1));col=0;rowStyle=a(at,"default-cell-style-name");if(collect){float h=a(at,"visibility").equals("collapse")||a(at,"visibility").equals("filter")?.01f:px(val(resolve("table-row",a(at,"style-name")),"row-height"),m.layout.defaultHeight,546);dim(m.layout.rowRuns,row,Math.min(MAX_ROWS,row+rowRepeat-1),h);}return;}
    if(u.equals(TABLE)&&(l.equals("table-cell")||l.equals("covered-table-cell"))&&rDepth>=0&&cellDepth<0){cellDepth=depth;covered=l.equals("covered-table-cell");cellRepeat=count(at,"number-columns-repeated",Math.max(1,MAX_COLS-col));cs=count(at,"number-columns-spanned",Math.max(1,MAX_COLS-col));rs=count(at,"number-rows-spanned",Math.max(1,MAX_ROWS-row+1));cellStyle=a(at,"style-name");kind=a(at,"value-type");rawValue=a(at,"value");if(kind.equals("date"))rawValue=a(at,"date-value");else if(kind.equals("time"))rawValue=a(at,"time-value");else if(kind.equals("boolean"))rawValue=a(at,"boolean-value");else if(kind.equals("string"))rawValue=a(at,"string-value");b.setLength(0);ps=0;return;}
    if(cellDepth>=0&&u.equals(TEXT)){if(l.equals("p")){if(ps++>0&&b.length()<4096)b.append('\n');paragraph=depth;}else if(paragraph>=0&&l.equals("s")){int n=Math.min(4096-b.length(),count(at,"c",4096));while(n-->0)b.append(' ');}else if(paragraph>=0&&(l.equals("tab")||l.equals("line-break"))&&b.length()<4096)b.append(l.equals("tab")?'\t':'\n');}
   }
   public void characters(char[]c,int s,int n){if(paragraph>=0&&cellDepth>=0&&b.length()<4096)b.append(c,s,Math.min(n,4096-b.length()));}
   public void endElement(String u,String l,String q)throws SAXException{
    if(table>=0){
     if(depth==paragraph)paragraph=-1;
     if(depth==cellDepth){String display=b.toString(),raw=rawValue;byte type=(byte)(kind.equals("float")||kind.equals("percentage")||kind.equals("currency")?0:kind.equals("boolean")?2:1);
      if(covered){raw=display="";}else{if(raw.isEmpty()||kind.equals("string"))raw=display.isEmpty()?raw:display;if(ps==0&&display.isEmpty())display=raw;}
      boolean meaningful=!raw.isEmpty()||!display.isEmpty()||!covered&&(rs>1||cs>1);
      int endCol=Math.min(MAX_COLS,col+cellRepeat),endRow=Math.min(MAX_ROWS+1,row+rowRepeat);
      if(collect&&meaningful){m.foundRows=Math.max(m.foundRows,Math.min(MAX_ROWS,Math.max(endRow-1,row+rs-1)));m.foundCols=Math.max(m.foundCols,Math.min(MAX_COLS,Math.max(endCol,col+cs)));if((cs>1||rs>1)&&m.layout.merges.size()<4000){for(int r=row;r<endRow&&m.layout.merges.size()<4000;r++)for(int c=col;c<endCol&&m.layout.merges.size()<4000;c++)m.layout.merges.add(new SheetLayout.Merge(r,c,Math.min(MAX_ROWS,r+rs-1),Math.min(MAX_COLS-1,c+cs-1)));}}
      if(match!=null&&meaningful)match.add(raw,display,row,endRow-row,col,endCol-col);
      if(out!=null&&endRow>out.start&&row<out.start+DocumentEngine.PAGE_ROWS&&endCol>out.firstCol&&col<out.firstCol+DocumentEngine.COLS){for(int r=Math.max(row,out.start);r<Math.min(endRow,out.start+DocumentEngine.PAGE_ROWS);r++)for(int c=Math.max(col,out.firstCol);c<Math.min(endCol,out.firstCol+DocumentEngine.COLS);c++){String st=cellStyle.isEmpty()?rowStyle.isEmpty()?columnDefault(m,c):rowStyle:cellStyle;out.set(r,c,raw);out.setDisplay(r,c,display);out.cellStyles[r-out.start][c-out.firstCol]=cellStyle(st);out.cellTypes[r-out.start][c-out.firstCol]=type;}}
      col=endCol;cellDepth=-1;paragraph=-1;
     }
     if(depth==rDepth){row=Math.min(MAX_ROWS+1,row+rowRepeat);rDepth=-1;}
     if(depth==table)throw new DocumentEngine.Done();
    }
    depth--;
   }
  });
  if(collect){metadata.put(sheet,m);while(metadata.size()>2)metadata.remove(metadata.keySet().iterator().next());}
  if(out!=null){out.rows=Math.min(DocumentEngine.PAGE_ROWS,Math.max(0,m.foundRows-out.start+1));out.cols=Math.min(DocumentEngine.COLS,Math.max(0,m.foundCols-out.firstCol));out.more=m.foundRows>=out.start+DocumentEngine.PAGE_ROWS;out.moreColumns=m.foundCols>out.firstCol+DocumentEngine.COLS;}
 }
}
