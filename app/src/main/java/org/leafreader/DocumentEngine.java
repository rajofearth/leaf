package org.leafreader;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import javax.xml.parsers.*;
import org.xml.sax.*;
import org.xml.sax.helpers.DefaultHandler;
import java.nio.charset.StandardCharsets;

/** Read-only, bounded document models. No macro, external link or embedded object execution. */
public final class DocumentEngine {
    public static final long MAX_COPY=256L*1024*1024, MAX_XML=48L*1024*1024;
    public static final int PAGE_ROWS=100,COLS=128,MAX_TEXT=1500000,MAX_PARAS=25000;
    public static final class Run {public final int start,end;public final boolean bold,italic,underline,strike,hasColor,superscript;public final int color,sizeHalfPoints;public final String family;public final Integer highlightColor;Run(int s,int e,boolean b,boolean i,boolean u,boolean st,int col,int size,String f){this(s,e,b,i,u,st,col,col!=-1,size,f);}Run(int s,int e,boolean b,boolean i,boolean u,boolean st,int col,boolean hc,int size,String f){this(s,e,b,i,u,st,col,hc,false,size,f);}Run(int s,int e,boolean b,boolean i,boolean u,boolean st,int col,boolean hc,boolean superScript,int size,String f){this(s,e,b,i,u,st,col,hc,superScript,size,f,null);}Run(int s,int e,boolean b,boolean i,boolean u,boolean st,int col,boolean hc,boolean superScript,int size,String f,Integer highlight){start=s;end=e;bold=b;italic=i;underline=u;strike=st;color=col;hasColor=hc;superscript=superScript;sizeHalfPoints=size;family=f;highlightColor=highlight;}}
    public static final class Block {
        public final String text;public final boolean heading;public final List<Run> runs;public final String alignment,imagePath;public final String[] cells;public final boolean tableHeader;
        Block(String t,boolean h){this(t,h,Collections.emptyList(),"left",null,null,false);}
        Block(String t,boolean h,List<Run> r,String align,String image,String[] cells,boolean head){text=t;heading=h;runs=r;alignment=align;imagePath=image;this.cells=cells;tableHeader=head;}
        static Block image(String path,String alt){return new Block(alt==null?"":alt,false,Collections.emptyList(),"center",path,null,false);}
        static Block table(String[] cells,boolean header){return new Block(String.join("  |  ",cells),false,Collections.emptyList(),"left",null,cells,header);}
    }
    public static final class TextDoc {
        public final ArrayList<Block> blocks=new ArrayList<>(); public boolean limited;WordSpec word;
        private int chars,images;
        void add(String s,boolean heading){if(s==null||s.isEmpty())return;addBlock(new Block(s,heading));}
        void addBlock(Block block){if(block==null)return;if(chars+block.text.length()>MAX_TEXT||blocks.size()>=MAX_PARAS||block.imagePath!=null&&images>=512){limited=true;return;}chars+=block.text.length();if(block.imagePath!=null)images++;blocks.add(block);}
    }
    public static final class Sheet { public final String name,path; public final boolean hidden;Sheet(String n,String p){this(n,p,false);}Sheet(String n,String p,boolean h){name=n;path=p;hidden=h;} }
    public static final class SheetPage {
        public final String[][] cells=new String[PAGE_ROWS][COLS]; final short[][] cellStyles=new short[PAGE_ROWS][COLS];final byte[][] cellTypes=new byte[PAGE_ROWS][COLS];final HashMap<Long,FrozenCell> frozen=new HashMap<>();int frozenChars; SheetLayout layout;SheetStyles styles; public final int start,firstCol; public int rows,cols; public boolean more,limited,moreColumns; private int characters; String[][] displayOverrides; private int displayCharacters;
        SheetPage(int s){this(s,0);} SheetPage(int s,int col){start=s;firstCol=col;}
        void set(int row,int col,String value){if(row<start||row>=start+PAGE_ROWS||col<firstCol)return;if(col>=firstCol+COLS){moreColumns=true;return;}int offset=col-firstCol;rows=Math.max(rows,row-start+1);cols=Math.max(cols,offset+1);int allowance=Math.max(0,280000-characters);if(value.length()>allowance){value=value.substring(0,allowance);limited=true;}characters+=value.length();cells[row-start][offset]=value;}
        void setDisplay(int row,int col,String display){if(row<start||row>=start+PAGE_ROWS||col<firstCol||col>=firstCol+COLS)return;if(display.equals(value(row-start,col-firstCol)))return;if(displayOverrides==null)displayOverrides=new String[PAGE_ROWS][COLS];int n=Math.min(display.length(),Math.max(0,280000-displayCharacters));if(n<display.length())limited=true;displayCharacters+=n;displayOverrides[row-start][col-firstCol]=display.substring(0,n);}
        String absoluteDisplay(int r,int c){int row=r-start,col=c-firstCol;if(displayOverrides!=null&&row>=0&&row<PAGE_ROWS&&col>=0&&col<COLS&&displayOverrides[row][col]!=null)return displayOverrides[row][col];String raw=absoluteValue(r,c);return styles!=null&&absoluteType(r,c)==0?styles.formatted(raw,styles.style(absoluteStyle(r,c))):raw;}
        public String value(int row,int col){String s=cells[row][col];return s==null?"":s;}
        static final class FrozenCell{final String value;final short style;final byte type;FrozenCell(String v,short s,byte t){value=v;style=s;type=t;}}
        static long key(int r,int c){return ((long)r<<14)|c;}
        void putFrozen(int r,int c,String v,short style,byte type){if(frozen.size()<9000&&frozenChars<280000){int n=Math.min(v.length(),280000-frozenChars);frozenChars+=n;frozen.put(key(r,c),new FrozenCell(v.substring(0,n),style,type));}}
        String absoluteValue(int r,int c){int row=r-start,col=c-firstCol;if(row>=0&&row<PAGE_ROWS&&col>=0&&col<COLS)return value(row,col);FrozenCell cell=frozen.get(key(r,c));return cell==null?"":cell.value;}
        int absoluteStyle(int r,int c){int row=r-start,col=c-firstCol;if(row>=0&&row<PAGE_ROWS&&col>=0&&col<COLS)return cellStyles[row][col];FrozenCell cell=frozen.get(key(r,c));return cell==null?0:cell.style;}
        byte absoluteType(int r,int c){int row=r-start,col=c-firstCol;if(row>=0&&row<PAGE_ROWS&&col>=0&&col<COLS)return cellTypes[row][col];FrozenCell cell=frozen.get(key(r,c));return cell==null?0:cell.type;}

    }
    static final class Guard extends FilterInputStream {
        long remain; int match=0; byte[] signature="<!DOCTYPE".getBytes(StandardCharsets.US_ASCII); Guard(InputStream x,long max){super(x);remain=max;}
        void verify(byte b)throws IOException {if(--remain<0)throw new IOException("Document exceeds safe expansion limit."); if(b==0)throw new IOException("Unsupported UTF-16 XML."); if(b==signature[match]) {if(++match==signature.length)throw new IOException("Document contains a forbidden DTD.");} else match=b==signature[0]?1:0;}
        public int read()throws IOException {int v=in.read();if(v>=0)verify((byte)v);return v;}
        public int read(byte[]b,int o,int l)throws IOException{int n=in.read(b,o,l);for(int i=0;i<n;i++)verify(b[o+i]);return n;}
    }
    static final class Done extends SAXException {Done(){super("preview complete");}}
    static void xml(ZipFile z,String path,DefaultHandler handler)throws Exception{
        ZipEntry entry=z.getEntry(path);if(entry==null)throw new IOException("Missing document part.");
        if(entry.isDirectory()||entry.getSize()>MAX_XML)throw new IOException("Document part exceeds safe expansion limit.");
        SAXParserFactory f=SAXParserFactory.newInstance();f.setNamespaceAware(true);
        for(String feature:new String[]{"http://xml.org/sax/features/external-general-entities","http://xml.org/sax/features/external-parameter-entities","http://apache.org/xml/features/nonvalidating/load-external-dtd"})
            try{f.setFeature(feature,false);}catch(Exception ignored){}
        try{f.setFeature("http://apache.org/xml/features/disallow-doctype-decl",true);}catch(Exception ignored){}
        XMLReader r=f.newSAXParser().getXMLReader();
        r.setEntityResolver((publicId,systemId)->{throw new SAXException("External XML resources are not supported.");});
        r.setContentHandler(handler);
        try(InputStream in=new Guard(z.getInputStream(entry),MAX_XML)){try{r.parse(new InputSource(in));}catch(Done ignored){}}
    }
    static ZipFile open(File f)throws IOException{
        if(f.length()>MAX_COPY)throw new IOException("File exceeds 256 MiB limit for office documents.");
        ZipFile z=new ZipFile(f);if(z.size()>16000){z.close();throw new IOException("Too many archive items.");}return z;
    }
    static String at(Attributes a,String name){for(int i=0;i<a.getLength();i++)if(name.equals(a.getLocalName(i))||name.equals(a.getQName(i)))return a.getValue(i);return "";}
    static int integer(String s,int fallback){try{return Integer.parseInt(s);}catch(Exception e){return fallback;}}
    static void appendBounded(StringBuilder b,char[] c,int start,int len){int n=Math.min(len,MAX_TEXT-b.length());if(n>0)b.append(c,start,n);}
    static String ext(String name){int i=name.lastIndexOf('.');return i<0?"":name.substring(i+1).toLowerCase(Locale.ROOT);}
    public static String kind(File f,String name)throws Exception {
        byte[] h=new byte[8];int n;try(InputStream in=new FileInputStream(f)){n=in.read(h);}
        if(n<0){String e=ext(name);if(e.equals("csv")||e.equals("tsv"))return e;throw new IOException("Empty Office document.");}
        if(n>=4 && h[0]=='%'&&h[1]=='P'&&h[2]=='D'&&h[3]=='F')throw new IOException("This Office-only build does not open PDF files.");
        if(n>=8&&(h[0]&255)==0xd0&&(h[1]&255)==0xcf&&h[2]==0x11&&(h[3]&255)==0xe0){try(CompoundFile c=new CompoundFile(f)){if(c.has("WordDocument"))return "doc";if(c.has("Workbook")||c.has("Book"))return "xls";if(c.has("PowerPoint Document"))return "ppt";throw new IOException("Unsupported compound document.");}}
        if(n>=4 && h[0]=='P'&&h[1]=='K'){try(ZipFile z=open(f)){
            if(z.getEntry("word/document.xml")!=null)return "docx";
            if(z.getEntry("xl/workbook.xml")!=null)return "xlsx";
            if(z.getEntry("ppt/presentation.xml")!=null)return "pptx";
            if(z.getEntry("content.xml")!=null){String type=ext(name);ZipEntry me=z.getEntry("mimetype");if(me!=null&&me.getSize()<=256){try(InputStream in=z.getInputStream(me)){byte[] b=new byte[256];int size=in.read(b);String mime=size>0?new String(b,0,size,StandardCharsets.US_ASCII):"";if(mime.contains("spreadsheet"))type="ods";else if(mime.contains("presentation"))type="odp";else if(mime.contains("text"))type="odt";}}return type.equals("ods")||type.equals("odp")?type:"odt";}
        }}
        String e=ext(name);
        if(e.equals("csv")||e.equals("tsv"))return e;
        if(e.equals("pdf"))throw new IOException("This Office-only build does not open PDF files.");
        throw new IOException("This format is not supported yet.");
    }
    public static TextDoc paragraphs(File file,String kind)throws Exception{
        if(kind.equals("doc")){try{return LegacyDocLayout.load(file);}catch(IOException unsupported){return LegacyOffice.doc(file);}}if(kind.equals("ppt"))return LegacyOffice.ppt(file);
        TextDoc doc=new TextDoc();
        try(ZipFile z=open(file)){
            if(kind.equals("docx")){
                RichDocx.read(z,doc);
            }else if(kind.equals("odt")){
                try{OdtReader.read(z,doc);}catch(OdtReader.Limit limit){TextDoc preview=new TextDoc();xml(z,"content.xml",new DefaultHandler(){StringBuilder b=new StringBuilder();int nesting;boolean head;public void startElement(String u,String l,String q,Attributes a){if(l.equals("p")||l.equals("h")){if(nesting++==0){head=l.equals("h");b.setLength(0);}}if(nesting>0&&l.equals("line-break"))b.append('\n');}public void characters(char[]c,int s,int n){if(nesting>0)appendBounded(b,c,s,n);}public void endElement(String u,String l,String q)throws SAXException{if((l.equals("p")||l.equals("h"))&&nesting>0&&--nesting==0){preview.add(b.toString(),head);if(preview.limited)throw new Done();}}});preview.limited=true;return preview;}
            }else if(kind.equals("pptx")){
                ArrayList<String> slides=new ArrayList<>();Enumeration<? extends ZipEntry> en=z.entries();while(en.hasMoreElements()){String x=en.nextElement().getName();if(x.matches("ppt/slides/slide[0-9]+\\.xml"))slides.add(x);}
                slides.sort(Comparator.comparingInt(x->integer(x.substring(16,x.length()-4),0)));
                if(slides.size()>1000)throw new IOException("Presentation exceeds slide limit.");
                for(int i=0;i<slides.size()&&!doc.limited;i++){doc.add("Slide "+(i+1),true);xml(z,slides.get(i),new DefaultHandler(){
                    StringBuilder b=new StringBuilder();boolean t;public void startElement(String u,String l,String q,Attributes a){if(l.equals("t")){t=true;b.setLength(0);}}
                    public void characters(char[]c,int s,int n){if(t)appendBounded(b,c,s,n);}
                    public void endElement(String u,String l,String q)throws SAXException{if(l.equals("t")&&t){doc.add(b.toString(),false);t=false;if(doc.limited)throw new Done();}}
                });}
            }else{
                xml(z,"content.xml",new DefaultHandler(){
                    StringBuilder b=new StringBuilder();int nesting;boolean head;
                    public void startElement(String u,String l,String q,Attributes a){if(l.equals("p")||l.equals("h")){if(nesting++==0){head=l.equals("h");b.setLength(0);}}if(nesting>0&&l.equals("line-break"))b.append('\n');}
                    public void characters(char[]c,int s,int n){if(nesting>0)appendBounded(b,c,s,n);}
                    public void endElement(String u,String l,String q)throws SAXException{if((l.equals("p")||l.equals("h"))&&nesting>0&&--nesting==0){doc.add(b.toString(),head);if(doc.limited)throw new Done();}}
                });
            }
        }return doc;
    }
    public static final class CellHit {final int row,col;CellHit(int r,int c){row=r;col=c;}}
    public static final class CellResults {final ArrayList<CellHit> hits=new ArrayList<>();int count;boolean limited;
        void add(int row,int col){if(count<Integer.MAX_VALUE)count++;if(hits.size()<10000)hits.add(new CellHit(row,col));else limited=true;}
    }
    public static final class Workbook implements Closeable {
        final ZipFile zip; public final List<Sheet> sheets=new ArrayList<>(); final List<String> strings=new ArrayList<>(); final String kind;SheetStyles styles;OdsReader ods;final LinkedHashMap<Integer,SheetLayout> layouts=new LinkedHashMap<>(3,.75f,true);
        public Workbook(File f,String k)throws Exception{
            kind=k;zip=open(f);boolean ok=false;try{
                if(k.equals("xlsx")){
                    final HashMap<String,String> rel=new HashMap<>();
                    xml(zip,"xl/_rels/workbook.xml.rels",new DefaultHandler(){public void startElement(String u,String l,String q,Attributes a){
                        if(l.equals("Relationship")&&!at(a,"TargetMode").equals("External")){String target=at(a,"Target");
                        if(target.startsWith("/xl/"))target=target.substring(1);else if(!target.startsWith("/"))target="xl/"+target;
                        if((target.startsWith("xl/worksheets/")||target.startsWith("xl/chartsheets/"))&&!target.contains("..")&&target.endsWith(".xml"))rel.put(at(a,"Id"),target);}
                    }});
                    xml(zip,"xl/workbook.xml",new DefaultHandler(){public void startElement(String u,String l,String q,Attributes a){if(l.equals("sheet")&&sheets.size()<256){String target=rel.get(at(a,"id"));if(target!=null)sheets.add(new Sheet(at(a,"name"),target,!at(a,"state").isEmpty()&&!at(a,"state").equals("visible")));}}});
                    styles=SheetStyles.read(zip);xml(zip,"xl/workbook.xml",new DefaultHandler(){public void startElement(String u,String l,String q,Attributes a){if(l.equals("workbookPr"))styles.date1904=at(a,"date1904").equals("1");}});if(zip.getEntry("xl/sharedStrings.xml")!=null)xml(zip,"xl/sharedStrings.xml",new DefaultHandler(){
                        StringBuilder b=new StringBuilder();boolean t;int chars,phonetic;
                        public void startElement(String u,String l,String q,Attributes a){if(l.equals("si")){b.setLength(0);phonetic=0;}if(l.equals("rPh"))phonetic++;if(l.equals("t"))t=phonetic==0;}
                        public void characters(char[] c,int s,int n){if(t)appendBounded(b,c,s,n);}
                        public void endElement(String u,String l,String q)throws SAXException{if(l.equals("t"))t=false;if(l.equals("rPh")&&phonetic>0)phonetic--;if(l.equals("si")){chars+=b.length();if(strings.size()>=250000||chars>8_000_000)throw new SAXException("Shared strings exceed memory budget.");strings.add(b.toString());}}
                    });
                }else{
                    ods=new OdsReader(zip);sheets.addAll(ods.sheets);styles=ods.styles;
                }
                if(sheets.isEmpty())throw new IOException("No supported worksheets.");
                ok=true;
            }finally{if(!ok)zip.close();}
        }
        public List<WorkbookCharts.Chart> charts(int sheet)throws Exception{
            if(!kind.equals("xlsx"))return Collections.emptyList();
            List<WorkbookCharts.Chart> out=WorkbookCharts.read(zip,sheets.get(sheet).path);
            populateMissingChartCaches(out);return out;
        }
        static final class ChartNeed{
            final WorkbookCharts.Chart chart;final WorkbookCharts.Series series;final int target,index;
            ChartNeed(WorkbookCharts.Chart c,WorkbookCharts.Series s,int t,int i){chart=c;series=s;target=t;index=i;}
        }
        void populateMissingChartCaches(List<WorkbookCharts.Chart> charts)throws Exception{
            // A single bounded SAX scan per needed worksheet. Never evaluate a
            // chart formula: only simple local 1-D references to stored values.
            Map<Integer,Map<Long,List<ChartNeed>>> plans=new LinkedHashMap<>();
            int budget=4096;
            for(WorkbookCharts.Chart chart:charts)for(WorkbookCharts.Series series:chart.series){
                String[] refs={series.name.isEmpty()?series.nameRef:"",series.cats.isEmpty()?series.catRef:"",series.vals.isEmpty()?series.valRef:"",series.x.isEmpty()?series.xRef:""};
                for(int target=0;target<refs.length;target++){
                    WorkbookCharts.CellRange range=WorkbookCharts.localRange(refs[target]);if(range==null||range.count>budget||(target==0&&range.count!=1))continue;
                    int sheet=-1;for(int k=0;k<sheets.size();k++)if(sheets.get(k).name.equalsIgnoreCase(range.sheet)&&sheets.get(k).path.startsWith("xl/worksheets/")){sheet=k;break;}
                    if(sheet<0||(!plans.containsKey(sheet)&&plans.size()>=8))continue;
                    Map<Long,List<ChartNeed>> cells=plans.computeIfAbsent(sheet,k->new HashMap<>());
                    for(int i=0;i<range.count;i++){
                        int row=range.row+i*range.dr,col=range.col+i*range.dc;
                        cells.computeIfAbsent((long)row*16384+col,k->new ArrayList<>()).add(new ChartNeed(chart,series,target,i));
                    }budget-=range.count;
                }
            }
            for(Map.Entry<Integer,Map<Long,List<ChartNeed>>> plan:plans.entrySet()){
                Map<Long,List<ChartNeed>> cells=plan.getValue();HashSet<Integer> rows=new HashSet<>();int last=0;
                for(long key:cells.keySet()){int row=(int)(key/16384);rows.add(row);last=Math.max(last,row);}
                final int end=last;
                try{xml(zip,sheets.get(plan.getKey()).path,new XlsxCells(){
                    @Override void beginRow(int row)throws SAXException{if(row>end)throw new Done();}
                    @Override boolean interested(int row){return rows.contains(row);}
                    @Override void cell(int row,int col,String raw,short style,byte type){
                        List<ChartNeed> needs=cells.get((long)row*16384+col);if(needs==null||raw.isEmpty()||type==3)return;
                        for(ChartNeed need:needs){
                            if(need.target==0){need.series.name=raw;need.chart.worksheetValues=true;}
                            else if(need.target==1){need.series.cats.putIfAbsent(need.index,type==0?styles.formatted(raw,styles.style(style)):raw);need.chart.worksheetValues=true;}
                            else if(type==0)try{double value=Double.parseDouble(raw);if(Double.isFinite(value)){(need.target==2?need.series.vals:need.series.x).putIfAbsent(need.index,value);need.chart.worksheetValues=true;}}catch(NumberFormatException ignored){}
                        }
                    }
                });}catch(Exception ignored){/* retain existing caches and parsed drawings on unsupported values */}
            }
        }
        public SheetPage page(int sheet,int start)throws Exception{return page(sheet,start,0);}
        public SheetPage page(int sheet,int start,int firstCol)throws Exception{
            if(sheet<0||sheet>=sheets.size()||start<1||firstCol<0||firstCol>16383)throw new IOException("Invalid sheet or row.");
            final SheetPage result=new SheetPage(start,firstCol);
            if(kind.equals("xlsx")){
                result.styles=styles;SheetLayout m=layouts.get(sheet);if(m==null){m=SheetLayout.read(zip,sheets.get(sheet).path,styles);layouts.put(sheet,m);while(layouts.size()>2)layouts.remove(layouts.keySet().iterator().next());}result.layout=m;final SheetLayout layout=m;
                xml(zip,sheets.get(sheet).path,new XlsxCells(){
                    @Override void beginRow(int row)throws SAXException{
                        if(row>=start+PAGE_ROWS){result.more=true;throw new Done();}
                        if(row>=start)result.rows=Math.max(result.rows,row-start+1);
                    }
                    @Override boolean interested(int row){return row>=start||row<=layout.freezeRows;}
                    @Override void cell(int row,int col,String v,short st,byte ty){
                        if(row>=start&&row<start+PAGE_ROWS&&col>=firstCol&&col<firstCol+COLS){result.set(row,col,v);result.cellStyles[row-start][col-firstCol]=st;result.cellTypes[row-start][col-firstCol]=ty;}else if(row>=start&&col>=firstCol+COLS)result.moreColumns=true;
                        if((row<=layout.freezeRows&&(col<layout.freezeCols||col>=firstCol&&col<firstCol+COLS))||(col<layout.freezeCols&&row>=start&&row<start+PAGE_ROWS))result.putFrozen(row,col,v,st,ty);
                    }
                });
            }else return ods.page(sheet,start,firstCol);
            return result;
        }
        public CellResults find(int sheet,String text,java.util.function.BooleanSupplier cancel)throws Exception{
            if(sheet<0||sheet>=sheets.size())throw new IOException("Invalid sheet.");
            if(text==null||text.isEmpty())return new CellResults();
            if(ods!=null)return ods.find(sheet,text,cancel);
            CellResults result=new CellResults();String needle=text.toLowerCase(Locale.ROOT);
            xml(zip,sheets.get(sheet).path,new XlsxCells(){
                @Override void beginRow(int row)throws SAXException{if(cancel.getAsBoolean())throw new SAXException("Canceled");}
                @Override void cell(int row,int col,String raw,short style,byte type)throws SAXException{
                    if((col&255)==0&&cancel.getAsBoolean())throw new SAXException("Canceled");
                    // Raw values remain searchable; also search the exact formatted value shown by the grid.
                    // One hit per cell, even when both raw and formatted representations match.
                    if(raw.isEmpty())return;
                    if(raw.toLowerCase(Locale.ROOT).contains(needle)){result.add(row,col);return;}
                    if(type==0){
                        String display=styles.formatted(raw,styles.style(style));
                        if(!raw.equals(display)&&display.toLowerCase(Locale.ROOT).contains(needle))result.add(row,col);
                    }
                }
            });return result;
        }
        /** A shared streaming decoder keeps the visible and searchable cached cells in sync.
         * rPh denotes phonetic hints, not visible cell text. Formula source is never executed or searched.
         * The 4096-character inline/cached-text bound applies to both operations. */
        private abstract class XlsxCells extends DefaultHandler{
            int row=0,col=-1,style,phonetic;String type="";boolean capture,inCell;int inlineDepth;
            final StringBuilder b=new StringBuilder();
            void beginRow(int row)throws SAXException{}
            boolean interested(int row){return true;}
            abstract void cell(int row,int col,String value,short style,byte type)throws SAXException;
            @Override public void startElement(String u,String l,String q,Attributes a)throws SAXException{
                if(l.equals("row")){row=integer(at(a,"r"),row+1);col=-1;beginRow(row);}
                if(l.equals("c")){
                    String ref=at(a,"r");int c=0,k=0;
                    while(k<ref.length()&&ref.charAt(k)>='A'&&ref.charAt(k)<='Z'){c=c*26+ref.charAt(k++)-'A'+1;if(c>16384)break;}
                    col=k==0?col+1:c-1;type=at(a,"t");style=integer(at(a,"s"),0);
                    inCell=true;capture=false;phonetic=0;inlineDepth=0;b.setLength(0);
                }
                if(!inCell||!interested(row))return;
                if(l.equals("rPh"))phonetic++;
                if(l.equals("is"))inlineDepth++;
                if(l.equals("v")||l.equals("t"))capture=phonetic==0&&(l.equals("v")||inlineDepth>0);
            }
            @Override public void characters(char[]c,int s,int n){if(capture&&b.length()<4096)b.append(c,s,Math.min(n,4096-b.length()));}
            @Override public void endElement(String u,String l,String q)throws SAXException{
                if(l.equals("v")||l.equals("t"))capture=false;
                if(l.equals("rPh")&&phonetic>0)phonetic--;
                if(l.equals("is")&&inlineDepth>0)inlineDepth--;
                if(l.equals("c")&&inCell){
                    inCell=false;capture=false;
                    if(!interested(row)||row<1||row>1048576||col<0||col>=16384)return;
                    String v=b.toString();
                    if(type.equals("s")){int i=integer(v,-1);v=i>=0&&i<strings.size()?strings.get(i):"";}
                    else if(type.equals("b"))v=v.equals("1")?"TRUE":"FALSE";
                    short st=(short)Math.max(0,Math.min(4095,style));
                    byte ty=(byte)(type.equals("b")?2:type.equals("s")||type.equals("str")||type.equals("inlineStr")||type.equals("d")?1:type.equals("e")?3:0);
                    cell(row,col,v,st,ty);
                }
            }
        }
        public void close()throws IOException{zip.close();}
    }
}
