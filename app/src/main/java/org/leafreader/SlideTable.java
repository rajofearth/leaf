package org.leafreader;
import java.util.*;
import static org.leafreader.SlideDeck.*;

/** Bounded native DrawingML table model; no relationship fetches or object activation. */
final class SlideTable {
    private static final String GRID="{5940675A-B579-460E-94D1-54222C63F5DA}",NO_GRID="{2D5ABB26-0587-4C30-8999-92F81FD0307C}";
    static final String[] DIRECT={"lnL","lnR","lnT","lnB","lnTlToBr","lnBlToTr"};
    static final String[] STYLE={"left","right","top","bottom","tl2br","tr2bl"};
    static final class Cell {
        final Shape shape=new Shape();final TextStyle text=new TextStyle();
        Cell(Theme theme){shape.left=shape.right=7.2f;shape.top=shape.bottom=3.6f;shape.anchor="t";shape.edges=new Integer[6];shape.edgeWidths=new float[6];Arrays.fill(shape.edgeWidths,1);text.family=theme.minor;text.color=theme.colors.getOrDefault(theme.map.getOrDefault("tx1","dk1"),0xff000000);}
    }
    static float[] positions(List<Node> nodes,String key){float[] p=new float[nodes.size()+1];for(int i=0;i<nodes.size();i++){float v=pt(nodes.get(i),key,0);p[i+1]=p[i]+Math.max(0,Math.min(3000,v));}return p;}
    static int span(Node a,String key,int max){return Math.max(1,Math.min(max,DocumentEngine.integer(a.a(key),1)));}
    static void line(Cell c,int i,Node line,Theme theme,Runnable partial){if(line==null)return;
        c.shape.edges[i]=theme.fill(line);c.shape.edgeWidths[i]=Math.max(0,Math.min(50,pt(line,"w",1)));
        Node dash=line.n("prstDash");if(dash!=null&&!dash.a("val").equals("solid"))partial.run();
        if(n(line,"gradFill")!=null||n(line,"pattFill")!=null)partial.run();
    }
    static void fill(Cell c,Node box,Theme theme,Runnable partial){if(box==null)return;if(box.n("noFill")!=null)c.shape.fill=null;else if(box.n("solidFill")!=null)c.shape.fill=theme.fill(box);else if(box.n("gradFill")!=null||box.n("pattFill")!=null||box.n("blipFill")!=null)partial.run();}
    static void apply(Cell c,Node region,Theme theme,boolean leftEdge,boolean rightEdge,boolean topEdge,boolean bottomEdge,Runnable partial){
        if(region==null)return;Node text=region.n("tcTxStyle");if(text!=null){
            if(!text.a("b").isEmpty())c.text.bold=yes(text.a("b"));if(!text.a("i").isEmpty())c.text.italic=yes(text.a("i"));
            Node font=text.n("fontRef");String idx=a(font,"idx");if(idx.equals("major"))c.text.family=theme.major;else if(idx.equals("minor"))c.text.family=theme.minor;
            Integer col=theme.color(text);if(col!=null)c.text.color=col;
        }
        Node cell=region.n("tcStyle");if(cell==null)return;fill(c,cell.n("fill"),theme,partial);Node borders=cell.n("tcBdr");
        for(int i=0;i<6;i++){Node b=n(borders,STYLE[i]);if(b==null&&i<4){boolean outer=i==0?leftEdge:i==1?rightEdge:i==2?topEdge:bottomEdge;if(!outer)b=n(borders,i<2?"insideV":"insideH");}if(b!=null){if(b.n("lnRef")!=null)partial.run();line(c,i,b.n("ln"),theme,partial);}}
    }
    static Node style(Node styles,String id){if(styles==null)return null;for(Node candidate:styles.all("tblStyle"))if(candidate.a("styleId").equalsIgnoreCase(id))return candidate;return null;}
    static void styles(Cell cell,Node style,Node pr,int r,int co,int nr,int nc,int rs,int cs,Theme theme,Runnable partial){
        boolean l=co==0,ri=co+cs==nc,t=r==0,b=r+rs==nr;
        ArrayList<String> list=new ArrayList<>();list.add("wholeTbl");
        boolean firstRow=yes(a(pr,"firstRow")),lastRow=yes(a(pr,"lastRow")),firstCol=yes(a(pr,"firstCol")),lastCol=yes(a(pr,"lastCol"));
        if(yes(a(pr,"bandRow"))&&!(firstRow&&t)&&!(lastRow&&b))list.add((r-(firstRow?1:0))%2==0?"band1H":"band2H");
        if(yes(a(pr,"bandCol"))&&!(firstCol&&l)&&!(lastCol&&ri))list.add((co-(firstCol?1:0))%2==0?"band1V":"band2V");
        if(lastCol&&ri)list.add("lastCol");if(firstCol&&l)list.add("firstCol");
        if(lastRow&&b)list.add("lastRow");if(firstRow&&t)list.add("firstRow");
        if(firstRow&&t&&firstCol&&l)list.add("nwCell");if(firstRow&&t&&lastCol&&ri)list.add("neCell");
        if(lastRow&&b&&firstCol&&l)list.add("swCell");if(lastRow&&b&&lastCol&&ri)list.add("seCell");
        for(String key:list)apply(cell,n(style,key),theme,l,ri,t,b,partial);
    }
    static void text(Cell cell,Node body,Theme theme,Runnable partial){
        if(body==null)return;Node bodyPr=body.n("bodyPr");if(!a(bodyPr,"vert").isEmpty()&&!a(bodyPr,"vert").equals("horz"))partial.run();
        cell.shape.wrap=!a(bodyPr,"wrap").equals("none");Node fit=n(bodyPr,"normAutofit");if(fit!=null){cell.shape.textScale=Math.max(.2f,Math.min(1,value(fit.a("fontScale"),100000)/100000));cell.shape.autoFit=fit.a("fontScale").isEmpty();}
        for(Node p:body.all("p")){Para par=new Para();par.style=cell.text.copy();
            // The terminal paragraph mark may provide the only explicit glyph color when a
            // direct run omits it. Inherit only defined run style, with actual run overrides last.
            par.style.apply(p.n("endParaRPr"),theme);
            String level="lvl"+(Math.max(0,Math.min(8,(int)value(a(p.n("pPr"),"lvl"),0)))+1)+"pPr";
            par.apply(n(body.n("lstStyle"),level),theme);par.apply(p.n("pPr"),theme);
            for(Node run:p.kids){TextStyle st=par.style.copy();if(run.tag.equals("r")||run.tag.equals("fld")){st.apply(run.n("rPr"),theme);Node v=run.n("t");if(v!=null&&!v.text.isEmpty())par.runs.add(new Run(v.text,st));}else if(run.tag.equals("br")){st.apply(run.n("rPr"),theme);par.runs.add(new Run("\n",st));}}
            cell.shape.paras.add(par);
        }
    }
    static Shape read(Node frame,Node table,Node styleList,Theme theme,Runnable partial){
        Node grid=table.n("tblGrid"),xf=frame.n("xfrm"),pr=table.n("tblPr");
        if(grid==null||xf==null){partial.run();return null;}
        List<Node> rows=table.all("tr"),cols=grid.all("gridCol");
        if(rows.isEmpty()||cols.isEmpty()||rows.size()>512||cols.size()>256||(long)rows.size()*cols.size()>16384){partial.run();return null;}
        float[] x=positions(cols,"w"),y=positions(rows,"h");int nr=rows.size(),nc=cols.size();
        Shape group=new Shape();group.table=true;group.group=true;group.x=pt(xf.n("off"),"x",0);group.y=pt(xf.n("off"),"y",0);
        group.w=pt(xf.n("ext"),"cx",x[nc]);group.h=pt(xf.n("ext"),"cy",y[nr]);group.rot=value(xf.a("rot"),0)/60000;group.flipH=yes(xf.a("flipH"));group.flipV=yes(xf.a("flipV"));
        if(group.w<=0||group.h<=0||x[nc]<=0||group.w>3000||group.h>3000){partial.run();return null;}
        // Zero-height rows in actual PowerPoint files still contain text; allocate a
        // small minimum before scaling to the frame, not a hidden zero-height cell.
        group.tableRows=new float[nr];for(int r=0;r<nr;r++)group.tableRows[r]=y[r+1]-y[r];
        for(int r=0;r<nr;r++)if(y[r+1]-y[r]<.01f)for(int i=r+1;i<=nr;i++)y[i]+=18;
        if(y[nr]<=0){partial.run();return null;}
        float sx=group.w/x[nc],sy=group.h/y[nr];for(int i=0;i<=nc;i++)x[i]*=sx;for(int i=0;i<=nr;i++)y[i]*=sy;group.chW=group.w;group.chH=group.h;
        String id="";Node idNode=n(pr,"tableStyleId");if(idNode!=null)id=idNode.text.trim();Node selected=style(styleList,id);
        if(selected==null&&!id.isEmpty()&&!id.equalsIgnoreCase(GRID)&&!id.equalsIgnoreCase(NO_GRID))partial.run();
        if(yes(a(pr,"rtl")))partial.run();
        boolean[][] occupied=new boolean[nr][nc];
        for(int r=0;r<nr;r++){List<Node> cells=rows.get(r).all("tc");if(cells.size()!=nc)partial.run();
            for(int co=0;co<Math.min(cells.size(),nc);co++){Node tc=cells.get(co);boolean continuation=yes(tc.a("hMerge"))||yes(tc.a("vMerge"));if(continuation){if(!occupied[r][co])partial.run();continue;}if(occupied[r][co]){partial.run();continue;}
                int rs=span(tc,"rowSpan",nr-r),cs=span(tc,"gridSpan",nc-co);boolean conflict=false;
                for(int rr=r;rr<r+rs;rr++)for(int cc=co;cc<co+cs;cc++)if(occupied[rr][cc])conflict=true;if(conflict){partial.run();rs=cs=1;}
                for(int rr=r;rr<r+rs;rr++)for(int cc=co;cc<co+cs;cc++)occupied[rr][cc]=true;
                Cell cell=new Cell(theme);Shape s=cell.shape;s.tableRow=r;s.tableRowSpan=rs;s.x=x[co];s.y=y[r];s.w=x[co+cs]-x[co];s.h=y[r+rs]-y[r];
                if(selected==null&&id.equalsIgnoreCase(GRID))for(int i=0;i<4;i++)s.edges[i]=cell.text.color;
                styles(cell,selected,pr,r,co,nr,nc,rs,cs,theme,partial);
                Node prop=tc.n("tcPr");fill(cell,prop,theme,partial);for(int i=0;i<6;i++)line(cell,i,n(prop,DIRECT[i]),theme,partial);
                s.left=pt(prop,"marL",s.left);s.right=pt(prop,"marR",s.right);s.top=pt(prop,"marT",s.top);s.bottom=pt(prop,"marB",s.bottom);if(!a(prop,"anchor").isEmpty())s.anchor=a(prop,"anchor");
                text(cell,tc.n("txBody"),theme,partial);group.kids.add(s);
            }
        }
        return group;
    }
}
