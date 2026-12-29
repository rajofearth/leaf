package org.leafreader;

import java.io.*;
import java.util.*;
import java.util.zip.*;
import org.xml.sax.*;
import org.xml.sax.helpers.DefaultHandler;

/** Clean-room OOXML presentation model in physical points. Only internal parts are read. */
final class SlideDeck {
    static final float EMU=12700f;
    static final class Node {
        final String tag; final Map<String,String> attrs=new HashMap<>(); final List<Node> kids=new ArrayList<>(); String text="";
        Node(String tag){this.tag=tag;}
        String a(String key){return attrs.getOrDefault(key,"");}
        Node n(String tag){for(Node c:kids)if(c.tag.equals(tag))return c;return null;}
        Node find(String tag){if(this.tag.equals(tag))return this;for(Node c:kids){Node n=c.find(tag);if(n!=null)return n;}return null;}
        List<Node> all(String tag){ArrayList<Node> out=new ArrayList<>();for(Node c:kids)if(c.tag.equals(tag))out.add(c);return out;}
    }
    static Node n(Node x,String key){return x==null?null:x.n(key);}
    static String a(Node x,String key){return x==null?"":x.a(key);}
    static Node first(Node... nodes){for(Node x:nodes)if(x!=null)return x;return null;}
    static float value(String v,float def){try{float n=Float.parseFloat(v);return Float.isFinite(n)?n:def;}catch(Exception e){return def;}}
    static float pt(Node x,String key,float def){return value(a(x,key),def*EMU)/EMU;}
    static boolean yes(String v){return v.equals("1")||v.equals("true")||v.equals("on");}
    static Node read(ZipFile zip,String path)throws Exception{
        Node[] root={null};ArrayDeque<Node> stack=new ArrayDeque<>();int[] nodes={0},chars={0};
        DocumentEngine.xml(zip,path,new DefaultHandler(){
            public void startElement(String u,String l,String q,Attributes at)throws SAXException{
                if(++nodes[0]>60000||stack.size()>96)throw new SAXException("Slide XML complexity limit");
                Node x=new Node(l);for(int i=0;i<at.getLength();i++){x.attrs.put(at.getLocalName(i),at.getValue(i));if(at.getURI(i).contains("officeDocument")&&at.getLocalName(i).equals("id"))x.attrs.put("relId",at.getValue(i));}
                if(stack.isEmpty())root[0]=x;else stack.peek().kids.add(x);stack.push(x);
            }
            public void characters(char[] c,int s,int len)throws SAXException{if(stack.isEmpty())return;if((chars[0]+=len)>2_000_000)throw new SAXException("Slide text limit");Node x=stack.peek();if(x.tag.equals("t")||x.tag.equals("tableStyleId"))x.text+=new String(c,s,len);}
            public void endElement(String u,String l,String q){stack.pop();}
        });return root[0];
    }
    static final class Part {
        final Node tree; final Map<String,String> rels=new HashMap<>(),types=new HashMap<>();
        Part(ZipFile z,String path)throws Exception{
            tree=read(z,path);String base=path.substring(0,path.lastIndexOf('/')+1),rel=base+"_rels/"+path.substring(base.length())+".rels";
            if(z.getEntry(rel)==null)return;
            DocumentEngine.xml(z,rel,new DefaultHandler(){public void startElement(String u,String l,String q,Attributes at){
                if(!l.equals("Relationship")||DocumentEngine.at(at,"TargetMode").equals("External"))return;
                String target=DocumentEngine.at(at,"Target"),id=DocumentEngine.at(at,"Id");try{
                    String p=OfficePaths.safePath(target.startsWith("/")?"":base,target.startsWith("/")?target.substring(1):target);
                    if(p.startsWith("ppt/")&&z.getEntry(p)!=null){rels.put(id,p);String type=DocumentEngine.at(at,"Type");types.put(id,type.substring(type.lastIndexOf('/')+1));}
                }catch(Exception ignored){}
            }});
        }
        String type(String t){for(Map.Entry<String,String> e:types.entrySet())if(e.getValue().equals(t))return rels.get(e.getKey());return null;}
    }
    static final class Theme {
        final Map<String,Integer> colors=new HashMap<>();final Map<String,String> map=new HashMap<>();String major="Arial",minor="Arial";
        Theme(){map.put("tx1","dk1");map.put("tx2","dk2");map.put("bg1","lt1");map.put("bg2","lt2");colors.put("dk1",0xff000000);colors.put("lt1",0xffffffff);colors.put("dk2",0xff444444);colors.put("lt2",0xffeeeeee);}
        Theme copy(){Theme t=new Theme();t.colors.putAll(colors);t.map.putAll(map);t.major=major;t.minor=minor;return t;}
        void colorMap(Node x){if(x==null)return;for(Map.Entry<String,String> e:x.attrs.entrySet())map.put(e.getKey(),e.getValue());}
        static Theme from(Node root){Theme t=new Theme();if(root==null)return t;Node cs=root.find("clrScheme");if(cs!=null)for(Node n:cs.kids){Integer color=t.color(n);if(color!=null)t.colors.put(n.tag,color);}Node fs=root.find("fontScheme");if(fs!=null){String v=a(n(fs.n("majorFont"),"latin"),"typeface");if(!v.isEmpty())t.major=v;v=a(n(fs.n("minorFont"),"latin"),"typeface");if(!v.isEmpty())t.minor=v;}return t;}
        String font(String family){return family.startsWith("+mj")?major:family.startsWith("+mn")?minor:family;}
        Integer color(Node box){if(box==null)return null;Node c=box;if(!Arrays.asList("srgbClr","schemeClr","sysClr","prstClr").contains(c.tag)){c=null;for(Node k:box.kids)if(Arrays.asList("srgbClr","schemeClr","sysClr","prstClr").contains(k.tag)){c=k;break;}}if(c==null)return null;Integer base=null;String v=c.a("val");try{if(c.tag.equals("srgbClr"))base=0xff000000|(int)Long.parseLong(v,16);else if(c.tag.equals("sysClr"))base=0xff000000|(int)Long.parseLong(c.a("lastClr"),16);else if(c.tag.equals("schemeClr"))base=colors.get(map.getOrDefault(v,v));else if(c.tag.equals("prstClr"))base=v.equals("white")?0xffffffff:v.equals("black")?0xff000000:null;}catch(Exception ignored){}if(base==null)return null;int alpha=255;float mult=1,offset=0;for(Node k:c.kids){float f=value(k.a("val"),100000)/100000f;if(k.tag.equals("alpha"))alpha=Math.max(0,Math.min(255,Math.round(255*f)));else if(k.tag.equals("tint")){mult*=f;offset=255*(1-f)+offset*f;}else if(k.tag.equals("shade")||k.tag.equals("lumMod")){mult*=f;offset*=f;}else if(k.tag.equals("lumOff"))offset+=255*f;}int result=alpha<<24;for(int sh:new int[]{0,8,16})result|=Math.max(0,Math.min(255,Math.round(((base>>sh)&255)*mult+offset)))<<sh;return result;}
        Integer fill(Node prop){return prop==null||prop.n("noFill")!=null?null:color(prop.n("solidFill"));}
    }
    static final class TextStyle {
        String family="Arial";float size=18;int color=0xff000000;boolean bold,italic,underline,strike;Integer shadowColor;float baseline;
        TextStyle copy(){TextStyle r=new TextStyle();r.family=family;r.size=size;r.color=color;r.bold=bold;r.italic=italic;r.underline=underline;r.strike=strike;r.shadowColor=shadowColor;r.baseline=baseline;return r;}
        void apply(Node p,Theme theme){if(p==null)return;String v=p.a("sz");if(!v.isEmpty())size=Math.max(1,Math.min(300,value(v,size*100)/100));v=p.a("b");if(!v.isEmpty())bold=yes(v);v=p.a("i");if(!v.isEmpty())italic=yes(v);v=p.a("u");if(!v.isEmpty())underline=!v.equals("none");v=p.a("strike");if(!v.isEmpty())strike=!v.equals("noStrike");v=p.a("baseline");if(!v.isEmpty())baseline=value(v,0)/100000;v=a(p.n("latin"),"typeface");if(!v.isEmpty())family=theme.font(v);Integer color=theme.fill(p);if(color!=null)this.color=color;}
    }
    static final class Run{final String text;final TextStyle style;Run(String text,TextStyle s){this.text=text;style=s;}}
    static final class Para {
        List<Run> runs=new ArrayList<>();String align="l",bullet="";float before,after,linePct=1,linePt=0,margin,indent;float legacyBeforePct,legacyAfterPct;boolean legacyPpt;TextStyle style=new TextStyle();
        String text(){StringBuilder b=new StringBuilder(bullet.isEmpty()?"":bullet+" ");for(Run r:runs)b.append(r.text);return b.toString();}
        void apply(Node p,Theme theme){if(p==null)return;String v=p.a("algn");if(!v.isEmpty())align=v;if(!p.a("marL").isEmpty())margin=pt(p,"marL",0);if(!p.a("indent").isEmpty())indent=pt(p,"indent",0);
            Node ln=p.n("lnSpc"),bef=p.n("spcBef"),aft=p.n("spcAft");if(n(ln,"spcPct")!=null){linePct=value(a(ln.n("spcPct"),"val"),100000)/100000;linePt=0;}if(n(ln,"spcPts")!=null)linePt=value(a(ln.n("spcPts"),"val"),0)/100;before=value(a(n(bef,"spcPts"),"val"),before*100)/100;after=value(a(n(aft,"spcPts"),"val"),after*100)/100;
            if(p.n("buNone")!=null)bullet="";else if(p.n("buChar")!=null)bullet=p.n("buChar").a("char");else if(p.n("buAutoNum")!=null)bullet="#";
            style.apply(p.n("defRPr"),theme);
        }
    }
    static final class Shape {
        String geometry="rect",image,anchor="t";byte[] imageBytes;boolean signedCrop;float adj=.5f,adj1=.5f,adj2=.5f;float x,y,w,h,rot,chX,chY,chW,chH,left=7.2f,right=7.2f,top=3.6f,bottom=3.6f,cropL,cropR,cropT,cropB,strokeWidth=.75f,textScale=1;
        boolean flipH,flipV,group,table,wrap=true,headArrow,tailArrow,autoFit;float lineReduction;Integer fill,stroke;float[][] customPath;List<Shape> vectors;String vectorSource;Integer[] edges;float[] edgeWidths,tableRows;int tableRow,tableRowSpan=1;boolean tableResolved;final List<Shape> kids=new ArrayList<>();final List<Para> paras=new ArrayList<>();
    }
    static final class Slide{final List<Shape> shapes=new ArrayList<>(),backgroundShapes=new ArrayList<>();int background=0xffffffff;String path;boolean partial;String text(){StringBuilder b=new StringBuilder();for(Shape s:shapes)append(s,b);return b.toString();}static void append(Shape s,StringBuilder b){for(Para p:s.paras)if(!p.text().trim().isEmpty())b.append(p.text()).append('\n');for(Shape k:s.kids)append(k,b);}}
    float width=720,height=405;final List<Slide> slides=new ArrayList<>();int unsupported;
    static final class Reader {
        final ZipFile zip;final Map<String,Part> cache=new HashMap<>();final SlideDeck deck=new SlideDeck();int shapeCount;Node tableStyles;
        Reader(ZipFile z){zip=z;}
        Part part(String path)throws Exception{if(path==null)return null;Part p=cache.get(path);if(p==null){p=new Part(zip,path);cache.put(path,p);}return p;}
        SlideDeck go()throws Exception{
            Part root=part("ppt/presentation.xml");String tablePath=root.type("tableStyles");if(tablePath!=null)tableStyles=read(zip,tablePath);Node size=root.tree.n("sldSz");deck.width=pt(size,"cx",720);deck.height=pt(size,"cy",405);
            if(deck.width<36||deck.height<36||deck.width>3000||deck.height>3000)throw new IOException("Unsupported slide size");
            Node list=root.tree.n("sldIdLst");if(list==null)throw new IOException("No slides");
            for(Node id:list.all("sldId")){if(deck.slides.size()>=500){deck.unsupported++;break;}String path=root.rels.get(id.a("relId").isEmpty()?id.a("id"):id.a("relId"));if(path==null){deck.unsupported++;continue;}Part s=part(path),l=part(s.type("slideLayout")),m=l==null?null:part(l.type("slideMaster")),t=m==null?null:part(m.type("theme"));
                Theme theme=Theme.from(t==null?null:t.tree);theme.colorMap(m==null?null:m.tree.n("clrMap"));theme.colorMap(n(l==null?null:l.tree.n("clrMapOvr"),"overrideClrMapping"));theme.colorMap(n(s.tree.n("clrMapOvr"),"overrideClrMapping"));
                Slide slide=new Slide();slide.path=path;Node bg=first(n(s.tree.n("cSld"),"bg"),n(l==null?null:l.tree.n("cSld"),"bg"),n(m==null?null:m.tree.n("cSld"),"bg"));Integer c=theme.fill(n(bg,"bgPr"));if(c==null)c=theme.color(n(bg,"bgRef"));if(c!=null)slide.background=c;
                boolean showMaster=!s.tree.a("showMasterSp").equals("0")&&(l==null||!l.tree.a("showMasterSp").equals("0"));
                if(showMaster&&m!=null)shapes(slide,m,m,null,theme,true);if(l!=null)shapes(slide,l,m,null,theme,true);shapes(slide,s,m,l,theme,false);deck.slides.add(slide);cache.remove(path);
            }
            if(deck.slides.isEmpty())throw new IOException("No readable slides");return deck;
        }
        void shapes(Slide slide,Part part,Part master,Part layout,Theme theme,boolean decor){Node tree=n(part.tree.n("cSld"),"spTree");if(tree==null)return;for(Node node:tree.kids){if(decor&&ph(node)!=null)continue;Shape shape=shape(slide,part,master,layout,node,theme,0);if(shape!=null)slide.shapes.add(shape);}}
        Node ph(Node x){Node nv=first(x.n("nvSpPr"),x.n("nvPicPr"),x.n("nvGraphicFramePr"));return n(n(nv,"nvPr"),"ph");}
        Node placeholder(Part part,Node ref){if(part==null||ref==null)return null;Node t=n(part.tree.n("cSld"),"spTree");if(t==null)return null;String idx=ref.a("idx"),type=ref.a("type");Node fallback=null;for(Node x:t.kids){Node ph=ph(x);if(ph==null)continue;if(!idx.isEmpty()&&idx.equals(ph.a("idx")))return x;if(type.equals(ph.a("type")))fallback=x;else if((type.equals("ctrTitle")||type.equals("title"))&&(ph.a("type").equals("title")||ph.a("type").equals("ctrTitle")))fallback=x;}return fallback;}
        void mark(Slide s){s.partial=true;deck.unsupported++;}
        Shape shape(Slide slide,Part owner,Part master,Part layout,Node node,Theme theme,int depth){
            if(depth>16){mark(slide);return null;}String tag=node.tag;if(!Arrays.asList("sp","pic","cxnSp","grpSp","graphicFrame").contains(tag))return null;if(tag.equals("graphicFrame")){Node t=n(n(node.n("graphic"),"graphicData"),"tbl");if(t==null){mark(slide);return null;}Shape table=SlideTable.read(node,t,tableStyles,theme,()->mark(slide));if(table!=null){shapeCount+=table.kids.size()+1;if(shapeCount>50000){mark(slide);return null;}}return table;}
            if(++shapeCount>50000){mark(slide);return null;}Shape s=new Shape();s.group=tag.equals("grpSp");Node ref=ph(node),lp=placeholder(layout,ref),mp=placeholder(master,ref);
            Node sp=first(node.n(s.group?"grpSpPr":"spPr"),n(lp,"spPr"),n(mp,"spPr"));Node xf=first(n(sp,"xfrm"),n(n(lp,"spPr"),"xfrm"),n(n(mp,"spPr"),"xfrm"));if(xf==null){mark(slide);return null;}
            Node off=xf.n("off"),ext=xf.n("ext");s.x=pt(off,"x",0);s.y=pt(off,"y",0);s.w=pt(ext,"cx",0);s.h=pt(ext,"cy",0);s.rot=value(xf.a("rot"),0)/60000;s.flipH=yes(xf.a("flipH"));s.flipV=yes(xf.a("flipV"));
            if(s.group){s.chX=pt(xf.n("chOff"),"x",0);s.chY=pt(xf.n("chOff"),"y",0);s.chW=pt(xf.n("chExt"),"cx",s.w);s.chH=pt(xf.n("chExt"),"cy",s.h);for(Node child:node.kids){Shape c=shape(slide,owner,master,layout,child,theme,depth+1);if(c!=null)s.kids.add(c);}return s;}
            s.geometry=tag.equals("cxnSp")?"line":a(n(sp,"prstGeom"),"prst");if(s.geometry.isEmpty())s.geometry="rect";Node geom=n(sp,"prstGeom"),adjust=n(geom,"avLst");if(adjust!=null)for(Node gd:adjust.all("gd")){String f=gd.a("fmla");if(f.startsWith("val ")){float v=Math.max(0,Math.min(1,value(f.substring(4),50000)/100000));if(gd.a("name").equals("adj"))s.adj=v;else if(gd.a("name").equals("adj1"))s.adj1=v;else if(gd.a("name").equals("adj2"))s.adj2=v;}}if(n(sp,"custGeom")!=null||n(sp,"gradFill")!=null||n(sp,"pattFill")!=null)mark(slide);
            if(!Arrays.asList("rect","roundRect","ellipse","line","straightConnector1","flowChartDelay","downArrow","upArrow","rightArrow","leftArrow","chevron","homePlate","triangle","diamond").contains(s.geometry))mark(slide);
            s.fill=theme.fill(sp);Node line=n(sp,"ln");s.stroke=theme.fill(line);s.strokeWidth=pt(line,"w",.75f);s.headArrow=!a(n(line,"headEnd"),"type").isEmpty()&&!a(n(line,"headEnd"),"type").equals("none");s.tailArrow=!a(n(line,"tailEnd"),"type").isEmpty()&&!a(n(line,"tailEnd"),"type").equals("none");
            Node style=node.n("style");if(n(sp,"noFill")==null&&n(sp,"solidFill")==null&&n(style,"fillRef")!=null)s.fill=theme.color(style.n("fillRef"));if(line==null&&n(style,"lnRef")!=null)s.stroke=theme.color(style.n("lnRef"));
            Node blip=node.n("blipFill");if(blip!=null){String id=a(blip.n("blip"),"embed");String image=owner.rels.get(id);if(image!=null&&Arrays.asList("jpg","jpeg","png","gif","bmp","webp").contains(DocumentEngine.ext(image)))s.image=image;else mark(slide);Node crop=blip.n("srcRect");s.cropL=value(a(crop,"l"),0)/100000;s.cropR=value(a(crop,"r"),0)/100000;s.cropT=value(a(crop,"t"),0)/100000;s.cropB=value(a(crop,"b"),0)/100000;}
            Node tx=node.n("txBody");if(tx!=null){Node ltx=n(lp,"txBody"),mtx=n(mp,"txBody"),body=first(tx.n("bodyPr"),n(ltx,"bodyPr"),n(mtx,"bodyPr"));s.left=pt(body,"lIns",s.left);s.right=pt(body,"rIns",s.right);s.top=pt(body,"tIns",s.top);s.bottom=pt(body,"bIns",s.bottom);s.anchor=a(body,"anchor");s.wrap=!a(body,"wrap").equals("none");Node autofit=n(body,"normAutofit");s.autoFit=autofit!=null&&a(autofit,"fontScale").isEmpty();s.lineReduction=Math.max(0,Math.min(.5f,value(a(autofit,"lnSpcReduction"),0)/100000));s.textScale=Math.max(.2f,Math.min(1,value(a(autofit,"fontScale"),100000)/100000));if(!a(body,"vert").isEmpty()&&!a(body,"vert").equals("horz"))mark(slide);
                String type=a(ref,"type");Node ts=master==null?null:master.tree.n("txStyles");Node masterStyle=n(ts,type.equals("title")||type.equals("ctrTitle")?"titleStyle":type.equals("body")?"bodyStyle":"otherStyle");int num=0;
                for(Node p:tx.all("p")){Para par=new Para();par.style.family=theme.minor;String lvl="lvl"+(Math.max(0,Math.min(8,(int)value(a(p.n("pPr"),"lvl"),0)))+1)+"pPr";par.apply(n(masterStyle,lvl),theme);par.apply(n(n(mtx,"lstStyle"),lvl),theme);par.apply(n(n(ltx,"lstStyle"),lvl),theme);par.apply(n(tx.n("lstStyle"),lvl),theme);par.apply(p.n("pPr"),theme);
                    if(par.bullet.equals("#"))par.bullet=(++num)+".";
                    for(Node r:p.kids){if(r.tag.equals("r")||r.tag.equals("fld")){TextStyle st=par.style.copy();st.apply(r.n("rPr"),theme);Node t=r.n("t");if(t!=null&&!t.text.isEmpty())par.runs.add(new Run(t.text,st));}else if(r.tag.equals("br")){TextStyle st=par.style.copy();st.apply(r.n("rPr"),theme);par.runs.add(new Run("\n",st));}}
                    if(par.runs.isEmpty()||par.text().trim().isEmpty())par.style.apply(p.n("endParaRPr"),theme);s.paras.add(par);
                }
            }
            return s;
        }
    }
    static SlideDeck load(File f)throws Exception{try(ZipFile zip=DocumentEngine.open(f)){return new Reader(zip).go();}}
}
