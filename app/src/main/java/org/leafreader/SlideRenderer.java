package org.leafreader;

import android.graphics.*;
import android.text.*;
import android.text.style.*;
import java.util.*;

/** Native canvas drawing from parsed source slide objects, in physical points. */
final class SlideRenderer {
    static final float Q=4;
    static final class Opened {final WordPageLayout.Result layout;final DocumentEngine.TextDoc text;Opened(WordPageLayout.Result r,DocumentEngine.TextDoc t){layout=r;text=t;}}
    static Opened build(SlideDeck deck){
        DocumentEngine.TextDoc text=new DocumentEngine.TextDoc();for(SlideDeck.Slide s:deck.slides)text.addBlock(new DocumentEngine.Block(s.text(),false));
        WordPageLayout.Result result=new WordPageLayout.Result(text.blocks.size());result.partial=deck.unsupported>0||text.limited;
        for(int i=0;i<deck.slides.size();i++){SlideDeck.Slide slide=deck.slides.get(i);WordSpec.Section section=new WordSpec.Section();section.width=deck.width;section.height=deck.height;section.left=section.right=section.top=section.bottom=0;
            WordPageLayout.Page page=new WordPageLayout.Page(section,false,0,deck.height);page.commands.add(new SlideCommand(slide,deck.width,deck.height));result.pages.add(page);if(i<result.blockPage.length)result.blockPage[i]=i;
        }return new Opened(result,text);
    }
    static final class SlideCommand implements WordPageLayout.Command {
        final SlideDeck.Slide slide;final float w,h;final IdentityHashMap<SlideDeck.Shape,TextPlan> plans=new IdentityHashMap<>();
        SlideCommand(SlideDeck.Slide s,float w,float h){slide=s;this.w=w;this.h=h;}
        public void draw(Canvas c,WordPagedView view){Paint p=view.paint;c.save();c.clipRect(0,0,w,h);p.setStyle(Paint.Style.FILL);p.setColor(slide.background);c.drawRect(0,0,w,h,p);for(SlideDeck.Shape s:slide.backgroundShapes)paint(c,view,s,plans);for(SlideDeck.Shape s:slide.shapes)paint(c,view,s,plans);c.restore();}
    }
    static Path polygon(float... p){Path path=new Path();if(p.length>=2){path.moveTo(p[0],p[1]);for(int i=2;i+1<p.length;i+=2)path.lineTo(p[i],p[i+1]);path.close();}return path;}
    static Path geometry(SlideDeck.Shape s){
        float w=s.w,h=s.h,shortSide=Math.min(w,h),head=Math.min(shortSide*s.adj2,shortSide),inset=shortSide*s.adj;Path p=new Path();RectF box=new RectF(0,0,w,h);
        if(s.customPath!=null){float x=0,y=0,startX=0,startY=0;for(float[] a:s.customPath){switch((int)a[0]){case 'M':x=startX=a[1]*w;y=startY=a[2]*h;p.moveTo(x,y);break;case 'L':x=a[1]*w;y=a[2]*h;p.lineTo(x,y);break;case 'C':x=a[5]*w;y=a[6]*h;p.cubicTo(a[1]*w,a[2]*h,a[3]*w,a[4]*h,x,y);break;case 'Q':x=a[3]*w;y=a[4]*h;p.quadTo(a[1]*w,a[2]*h,x,y);break;case 'X':case 'Y':float nx=a[1]*w,ny=a[2]*h,k=.55228475f;if(a[0]=='X')p.cubicTo(x+(nx-x)*k,y,nx,ny-(ny-y)*k,nx,ny);else p.cubicTo(x,y+(ny-y)*k,nx-(nx-x)*k,ny,nx,ny);x=nx;y=ny;break;case 'A':case 'W':case 'B':case 'V':float l=Math.min(a[1],a[3])*w,t=Math.min(a[2],a[4])*h,r=Math.max(a[1],a[3])*w,bot=Math.max(a[2],a[4])*h;float rx=(r-l)/2,ry=(bot-t)/2,cx=l+rx,cy=t+ry;if(rx<.00001f||ry<.00001f)break;double start=Math.atan2((a[6]*h-cy)/ry,(a[5]*w-cx)/rx),end=Math.atan2((a[8]*h-cy)/ry,(a[7]*w-cx)/rx),delta=end-start;boolean cw=a[0]=='W'||a[0]=='V';if(cw&&delta<0)delta+=2*Math.PI;if(!cw&&delta>0)delta-=2*Math.PI;if(Math.abs(delta)<1e-8)break;p.arcTo(l,t,r,bot,(float)Math.toDegrees(start),(float)Math.toDegrees(delta),a[0]=='B'||a[0]=='V');x=cx+rx*(float)Math.cos(end);y=cy+ry*(float)Math.sin(end);break;case 'Z':p.close();x=startX;y=startY;break;default:break;}}return p;}
        switch(s.geometry){
            case "ellipse":p.addOval(box,Path.Direction.CW);break;
            case "roundRect":p.addRoundRect(box,Math.min(w,h)/6,Math.min(w,h)/6,Path.Direction.CW);break;
            case "flowChartDelay":float radius=Math.min(w,h/2);p.moveTo(0,0);p.lineTo(w-radius,0);p.arcTo(new RectF(w-2*radius,0,w,h),-90,180,false);p.lineTo(0,h);p.close();break;
            case "line":case "straightConnector1":p.moveTo(0,0);p.lineTo(w,h);break;
            case "rightArrow":return polygon(0,h*(1-s.adj1)/2,w-head,h*(1-s.adj1)/2,w-head,0,w,h/2,w-head,h,w-head,h*(1+s.adj1)/2,0,h*(1+s.adj1)/2);
            case "leftArrow":return polygon(w,h*(1-s.adj1)/2,head,h*(1-s.adj1)/2,head,0,0,h/2,head,h,head,h*(1+s.adj1)/2,w,h*(1+s.adj1)/2);
            case "downArrow":return polygon(w*(1-s.adj1)/2,0,w*(1+s.adj1)/2,0,w*(1+s.adj1)/2,h-head,w,h-head,w/2,h,0,h-head,w*(1-s.adj1)/2,h-head);
            case "upArrow":return polygon(w*(1-s.adj1)/2,h,w*(1+s.adj1)/2,h,w*(1+s.adj1)/2,head,w,head,w/2,0,0,head,w*(1-s.adj1)/2,head);
            case "chevron":return polygon(0,0,w-inset,0,w,h/2,w-inset,h,0,h,inset,h/2);
            case "homePlate":return polygon(0,0,w-inset,0,w,h/2,w-inset,h,0,h);
            case "diamond":return polygon(w/2,0,w,h/2,w/2,h,0,h/2);
            case "triangle":return polygon(w/2,0,w,h,0,h);
            default:p.addRect(box,Path.Direction.CW);
        }return p;
    }
    static void arrow(Canvas c,Paint p,float sx,float sy,float ex,float ey,float length){
        double theta=Math.atan2(ey-sy,ex-sx);float dx=(float)Math.cos(theta),dy=(float)Math.sin(theta),w=length*.45f;
        p.setStyle(Paint.Style.FILL);c.drawPath(polygon(ex,ey,ex-dx*length+dy*w,ey-dy*length-dx*w,ex-dx*length-dy*w,ey-dy*length+dx*w),p);
    }
    static void paint(Canvas c,WordPagedView view,SlideDeck.Shape s,IdentityHashMap<SlideDeck.Shape,TextPlan> plans){
        if(s.w<0||s.h<0||Math.abs(s.x)>1_000_000||Math.abs(s.y)>1_000_000||s.w>100000||s.h>100000)return;
        c.save();c.translate(s.x,s.y);if(s.rot!=0)c.rotate(s.rot,s.w/2,s.h/2);if(s.flipH||s.flipV)c.scale(s.flipH?-1:1,s.flipV?-1:1,s.w/2,s.h/2);
        if(s.group){if(s.table)resolveTableRows(s);if(s.chW>0&&s.chH>0){c.scale(s.w/s.chW,s.h/s.chH);c.translate(-s.chX,-s.chY);}for(SlideDeck.Shape child:s.kids)paint(c,view,child,plans);if(s.table)for(SlideDeck.Shape child:s.kids)cellEdges(c,view.paint,child);c.restore();return;}
        Paint p=view.paint;Path path=geometry(s);boolean line=s.geometry.equals("line")||s.geometry.equals("straightConnector1");
        if(s.fill!=null&&!line){p.setStyle(Paint.Style.FILL);p.setColor(s.fill);c.drawPath(path,p);}
        if(s.image!=null&&s.w>0&&s.h>0){Bitmap b=view.image(s.image,s.imageBytes);if(b!=null){if(s.signedCrop){drawSignedCrop(c,p,path,b,s);}else{float l=Math.max(0,Math.min(.99f,s.cropL)),r=Math.max(0,Math.min(.99f,s.cropR)),t=Math.max(0,Math.min(.99f,s.cropT)),bot=Math.max(0,Math.min(.99f,s.cropB));if(l+r<.99&&t+bot<.99){Rect source=new Rect(Math.round(l*b.getWidth()),Math.round(t*b.getHeight()),Math.max(1,Math.round((1-r)*b.getWidth())),Math.max(1,Math.round((1-bot)*b.getHeight())));c.save();c.clipPath(path);p.setColor(Color.WHITE);p.setAlpha(255);p.setStyle(Paint.Style.FILL);c.drawBitmap(b,source,new RectF(0,0,s.w,s.h),p);c.restore();}}}}
        if(s.vectors!=null&&s.w>0&&s.h>0){c.save();c.clipPath(path);c.scale(s.w,s.h);for(SlideDeck.Shape vector:s.vectors)paint(c,view,vector,plans);c.restore();}
        if(s.stroke!=null){p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(Math.max(.15f,s.strokeWidth));p.setColor(s.stroke);c.drawPath(path,p);p.setStyle(Paint.Style.FILL);if(line&&s.headArrow)arrow(c,p,s.w,s.h,0,0,Math.max(4,s.strokeWidth*4));if(line&&s.tailArrow)arrow(c,p,0,0,s.w,s.h,Math.max(4,s.strokeWidth*4));}
        if(!s.paras.isEmpty()){TextPlan plan=plans.get(s);if(plan==null){plan=plan(s);plans.put(s,plan);}text(c,s,plan);}c.restore();
    }
    /** OfficeArt signed crop maps the entire original image into its crop frame;
     * negative crop creates blank margins, rather than stretching the image. */
    static void drawSignedCrop(Canvas c,Paint p,Path clip,Bitmap b,SlideDeck.Shape s){
        float l=Math.max(-10,Math.min(.99f,s.cropL)),r=Math.max(-10,Math.min(.99f,s.cropR)),t=Math.max(-10,Math.min(.99f,s.cropT)),bot=Math.max(-10,Math.min(.99f,s.cropB));
        float x=1-l-r,y=1-t-bot;if(x<.01f||y<.01f)return;
        float w=s.w/x,h=s.h/y;RectF dst=new RectF(-l*w,-t*h,(1-l)*w,(1-t)*h);
        c.save();c.clipPath(clip);p.setColor(Color.WHITE);p.setAlpha(255);p.setStyle(Paint.Style.FILL);c.drawBitmap(b,null,dst,p);c.restore();
    }
    /** PowerPoint row h is a floor, not a fixed height: use actual native text
     * metrics to distribute source frame's extra height without stretching glyphs. */
    static void resolveTableRows(SlideDeck.Shape table){
        if(table.tableResolved||table.tableRows==null)return;table.tableResolved=true;
        float[] base=table.tableRows,need=base.clone();float source=0;for(float h:base)source+=h;
        if(table.h-source<.5f)return;
        for(SlideDeck.Shape cell:table.kids){if(cell.paras.isEmpty())continue;
            float measured=height(layout(cell,cell.textScale))+cell.top+cell.bottom;
            int r=cell.tableRow,end=r+cell.tableRowSpan;float current=0;for(int j=r;j<end;j++)current+=need[j];
            if(measured>current){float delta=(measured-current)/(end-r);for(int j=r;j<end;j++)need[j]+=delta;}
        }
        float demand=0;for(int r=0;r<base.length;r++)demand+=need[r]-base[r];
        if(demand<.01f)return;float extra=table.h-source;float[] y=new float[base.length+1];
        for(int r=0;r<base.length;r++)y[r+1]=y[r]+base[r]+extra*(need[r]-base[r])/demand;
        y[base.length]=table.h;
        for(SlideDeck.Shape cell:table.kids){int r=cell.tableRow;cell.y=y[r];cell.h=Math.max(0,y[r+cell.tableRowSpan]-cell.y);}
    }
    static void cellEdges(Canvas c,Paint p,SlideDeck.Shape s){
        if(s.edges==null)return;c.save();c.translate(s.x,s.y);p.setStyle(Paint.Style.STROKE);
        float[][] edge={{0,0,0,s.h},{s.w,0,s.w,s.h},{0,0,s.w,0},{0,s.h,s.w,s.h},{0,0,s.w,s.h},{0,s.h,s.w,0}};
        for(int i=0;i<edge.length;i++)if(s.edges[i]!=null&&s.edgeWidths[i]>0){p.setColor(s.edges[i]);p.setStrokeWidth(s.edgeWidths[i]);float[] e=edge[i];c.drawLine(e[0],e[1],e[2],e[3],p);}
        p.setStyle(Paint.Style.FILL);c.restore();
    }
    static Typeface font(SlideDeck.TextStyle s){return OfficeFonts.face(s.family,(s.bold?Typeface.BOLD:0)|(s.italic?Typeface.ITALIC:0));}
    static final class ParaLayout {final StaticLayout layout;final float left,y;ParaLayout(StaticLayout l,float x,float y){layout=l;left=x;this.y=y;}}
    static List<ParaLayout> layout(SlideDeck.Shape s,float scale){
        ArrayList<ParaLayout> out=new ArrayList<>();float y=0;float available=Math.max(1,s.w-s.left-s.right);
        int count=s.paras.size();while(count>0&&s.paras.get(count-1).text().trim().isEmpty())count--;for(int index=0;index<count;index++){SlideDeck.Para para=s.paras.get(index);String str=para.text();if(str.isEmpty())str=" ";SpannableString styled=new SpannableString(str);int cursor=0;SlideDeck.TextStyle base=para.style;if(!para.runs.isEmpty())base=para.runs.get(0).style;float em=base.size*scale;
            if(!para.bullet.isEmpty())cursor=para.bullet.length()+1;
            for(SlideDeck.Run r:para.runs){int start=cursor,end=Math.min(styled.length(),start+r.text.length());cursor=end;if(start>=end)continue;SlideDeck.TextStyle st=r.style;int flags=Spanned.SPAN_EXCLUSIVE_EXCLUSIVE;styled.setSpan(new TypefaceSpan(font(st)),start,end,flags);styled.setSpan(new RelativeSizeSpan(st.size/base.size*(st.baseline==0?1:.65f)),start,end,flags);styled.setSpan(new ForegroundColorSpan(st.color),start,end,flags);if(st.underline)styled.setSpan(new UnderlineSpan(),start,end,flags);if(st.strike)styled.setSpan(new StrikethroughSpan(),start,end,flags);if(st.shadowColor!=null){final int shade=st.shadowColor;final float offset=Math.max(.25f,st.size*scale*.05f)*Q;styled.setSpan(new CharacterStyle(){public void updateDrawState(TextPaint tp){tp.setShadowLayer(.35f,offset,offset,shade);}},start,end,flags);}if(st.baseline!=0)styled.setSpan(st.baseline>0?new SuperscriptSpan():new SubscriptSpan(),start,end,flags);}
            TextPaint p=new TextPaint(Paint.ANTI_ALIAS_FLAG);p.setTypeface(font(base));p.setTextSize(em*Q*(base.baseline==0?1:.65f));p.setColor(base.color);
            float indent=Math.max(0,para.margin*scale),width=Math.max(1,available-indent);float first=para.indent*scale;if(Math.abs(first)>.1f)styled.setSpan(para.legacyPpt?new LeadingMarginSpan.Standard(Math.round(first*Q),0):new LeadingMarginSpan.Standard(Math.round(Math.max(0,first)*Q),Math.round(Math.max(0,-first)*Q)),0,styled.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            int w=Math.max(1,Math.round(width*Q));if(!s.wrap)w=Math.max(w,Math.min(400000,(int)Math.ceil(Layout.getDesiredWidth(styled,p))));
            Layout.Alignment align=para.align.equals("ctr")?Layout.Alignment.ALIGN_CENTER:para.align.equals("r")?Layout.Alignment.ALIGN_OPPOSITE:Layout.Alignment.ALIGN_NORMAL;
            StaticLayout.Builder builder=StaticLayout.Builder.obtain(styled,0,styled.length(),p,w).setAlignment(align).setIncludePad(false).setBreakStrategy(Layout.BREAK_STRATEGY_SIMPLE).setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE);
            if(para.linePt>0)builder.setLineSpacing(para.linePt*scale*Q-p.getFontSpacing(),1);else builder.setLineSpacing(0,Math.max(.4f,Math.min(3,para.linePct*(1-s.lineReduction))));
            if(para.align.equals("just"))builder.setJustificationMode(Layout.JUSTIFICATION_MODE_INTER_WORD);StaticLayout l=builder.build();float metric=p.getFontSpacing()/Q;if(index>0)y+=para.before*scale+para.legacyBeforePct*metric;out.add(new ParaLayout(l,indent,y));y+=(para.legacyPpt?Math.max(l.getHeight()/Q,metric):l.getHeight()/Q)+para.after*scale+para.legacyAfterPct*metric;
        }return out;
    }
    static float height(List<ParaLayout> lines){if(lines.isEmpty())return 0;ParaLayout last=lines.get(lines.size()-1);return last.y+last.layout.getHeight()/Q;}
    static final class TextPlan {final List<ParaLayout> lines;final float y;TextPlan(List<ParaLayout> l,float y){lines=l;this.y=y;}}
    static TextPlan plan(SlideDeck.Shape s){float h=Math.max(1,s.h-s.top-s.bottom),scale=s.textScale;List<ParaLayout> lines=layout(s,scale);float total=height(lines);
        if(s.autoFit&&total>h+1&&scale>.3){float next=Math.max(.3f,scale*h/total);lines=layout(s,next);total=height(lines);}
        float y=s.top;if(s.anchor.equals("ctr"))y+=(h-total)/2;else if(s.anchor.equals("b"))y+=h-total;return new TextPlan(lines,y);}
    static void text(Canvas c,SlideDeck.Shape s,TextPlan plan){if(s.w<=0||s.h<=0)return;c.save();c.clipRect(0,0,s.w,s.h);
        for(ParaLayout line:plan.lines){c.save();c.translate(s.left+line.left,plan.y+line.y);c.scale(1/Q,1/Q);line.layout.draw(c);c.restore();}c.restore();}
}
