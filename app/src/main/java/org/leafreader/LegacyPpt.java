package org.leafreader;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static org.leafreader.CompoundFile.*;

/** Bounded MS-PPT/OfficeArt first-pass native geometry model. No embedded object execution. */
final class LegacyPpt {
    final byte[] data,pictures;
    final Map<Integer,Integer> persist=new HashMap<>(),masters=new HashMap<>();
    final Map<Integer,String> fonts=new HashMap<>();
    final List<Record> blips=new ArrayList<>();
    final Map<Integer,byte[]> raster=new HashMap<>();
    final SlideDeck deck=new SlideDeck();
    int records,shapes,imageBytes,textChars,formatted,formatFallback;
    Record activeMaster;
    boolean decor;
    final class Record {
        final int type,instance,version,p,end;
        Record(int offset,int limit)throws IOException{
            if(++records>500000||offset<0||offset>limit-8)throw new IOException("Invalid PPT record");
            int opt=u16(data,offset);type=u16(data,offset+2);instance=opt>>>4;version=opt&15;p=offset+8;
            int len=i32(data,offset+4);if(len<0||len>limit-p)throw new IOException("Truncated PPT record");end=p+len;
        }
        int length(){return end-p;}
        List<Record> children()throws IOException{
            ArrayList<Record> out=new ArrayList<>();
            for(int a=p;a<end;){Record r=new Record(a,end);out.add(r);a=r.end;}
            return out;
        }
        Record get(int t)throws IOException{for(Record r:children())if(r.type==t)return r;return null;}
        int integer(int offset)throws IOException{if(offset<0||offset>length()-4)throw new IOException("PPT atom bounds");return i32(data,p+offset);}
    }
    static SlideDeck load(File file)throws Exception{
        try(CompoundFile c=new CompoundFile(file)){
            if(!c.has("PowerPoint Document"))throw new IOException("Missing PowerPoint Document stream");
            long budget=c.entries.get("powerpoint document").size+(c.has("Pictures")?c.entries.get("pictures").size:0);
            if(budget>32L*1024*1024)throw new IOException("Legacy PPT stream budget");
            byte[] data=c.stream("PowerPoint Document"), user=c.stream("Current User");
            byte[] pictures=c.has("Pictures")?c.stream("Pictures"):new byte[0];
            return new LegacyPpt(data,pictures).read(user);
        }
    }
    LegacyPpt(byte[] d,byte[] pics){data=d;pictures=pics;}
    SlideDeck read(byte[] user)throws IOException{
        int edit=i32(user,16),docRef=-1;Set<Integer> seen=new HashSet<>();
        while(edit>0){
            if(!seen.add(edit)||seen.size()>256)throw new IOException("Invalid edit history");
            Record r=new Record(edit,data.length);if(r.type!=4085||r.length()<28)throw new IOException("Invalid user-edit atom");
            if(r.length()>=32&&r.integer(28)!=0)throw new IOException("Encrypted PPT unsupported");
            if(docRef<0)docRef=r.integer(16);
            Record dir=new Record(r.integer(12),data.length);
            for(int a=dir.p;a<dir.end;){if(a>dir.end-4)throw new IOException("Persist directory bounds");
                int packed=i32(data,a);a+=4;int id=packed&0xfffff,n=packed>>>20;
                if(n==0||n>(dir.end-a)/4)throw new IOException("Invalid persist directory");
                for(int j=0;j<n;j++,a+=4){int loc=i32(data,a);if(loc>=0&&loc<data.length)persist.putIfAbsent(id+j,loc);}
            }
            edit=r.integer(8);
        }
        Record doc=resolve(docRef);if(doc.type!=1000)throw new IOException("PPT document unavailable");
        Record atom=doc.get(1001);if(atom==null)throw new IOException("Missing slide size");
        deck.width=atom.integer(0)/8f;deck.height=atom.integer(4)/8f;
        if(deck.width<36||deck.height<36||deck.width>3000||deck.height>3000)throw new IOException("Unsupported slide dimensions");
        scan(doc,0);
        for(Record list:doc.children())if(list.type==4080&&list.instance==1)
            for(Record a:list.children())if(a.type==1011&&a.length()>=16)masters.put(a.integer(12),a.integer(0));
        for(Record list:doc.children())if(list.type==4080&&list.instance==0){
            Record selected=null;ArrayList<Record> texts=new ArrayList<>();
            for(Record a:list.children()){
                if(a.type==1011){if(selected!=null)slide(selected,texts);selected=a;texts=new ArrayList<>();}
                else if(selected!=null)texts.add(a);
            }
            if(selected!=null)slide(selected,texts);
        }
        if(deck.slides.isEmpty())throw new IOException("No PPT slides");
        return deck;
    }
    Record resolve(int id)throws IOException{Integer a=persist.get(id);if(a==null)throw new IOException("Missing PPT object");return new Record(a,data.length);}
    void scan(Record r,int depth)throws IOException{
        if(depth>48)throw new IOException("PPT depth");
        if(r.type==0xf007){blips.add(r);return;}
        if(r.type==4023&&r.length()>=64){String f=new String(data,r.p,64,StandardCharsets.UTF_16LE);int n=f.indexOf(0);fonts.put(r.instance,n>=0?f.substring(0,n):f);return;}
        if(r.version==15)for(Record c:r.children())scan(c,depth+1);
    }
    static class Text {
        int type=4; String value=""; Record style;
    }
    List<Text> textBlocks(List<Record> entries)throws IOException{
        ArrayList<Text> blocks=new ArrayList<>();Text t=null;
        for(Record r:entries){
            if(r.type==3999){t=new Text();if(r.length()>=4)t.type=r.integer(0);blocks.add(t);}
            else if(r.type==4000||r.type==4008){
                if(t==null){t=new Text();blocks.add(t);}
                if(r.length()>2_000_000||(r.type==4000&&(r.length()&1)!=0))throw new IOException("PPT text limits");
                t.value=new String(data,r.p,r.length(),r.type==4000?StandardCharsets.UTF_16LE:StandardCharsets.ISO_8859_1);
                if((textChars+=t.value.length())>4_000_000)throw new IOException("PPT text budget");
            }else if(r.type==4001&&t!=null)t.style=r;
        }
        return blocks;
    }
    void slide(Record ref,List<Record> texts)throws IOException{
        if(deck.slides.size()>=500){deck.unsupported++;return;}
        Record s=resolve(ref.integer(0));if(s.type!=1006)throw new IOException("Missing slide record");
        SlideDeck.Slide out=new SlideDeck.Slide();out.path="ppt:"+ref.integer(0);
        // Complex OfficeArt features and placeholder inheritance are not yet fully rendered.
        out.partial=true;deck.unsupported++;
        int[] colors={0xffffffff,0xff000000,0xff808080,0xff000000,0xff000000,0xff000000,0xff000000,0xff000000};
        Record a=s.get(1007);Record m=null;
        if(a!=null&&a.length()>=16){Integer mid=masters.get(a.integer(12));if(mid!=null)m=resolve(mid);}
        int slideFlags=a!=null&&a.length()>=22?u16(data,a.p+20):0;
        activeMaster=m;
        if(m!=null&&(slideFlags&2)!=0)scheme(m,colors);else scheme(s,colors);
        out.background=colors[0];
        // Background shape appears outside the main group. Resolve the selected source background first.
        Record bgOwner=m!=null&&(slideFlags&4)!=0?m:s;
        background(bgOwner,out,colors);
        if(m!=null&&(slideFlags&1)!=0){decor=true;try{drawing(m,out.backgroundShapes,Collections.emptyList(),colors);}finally{decor=false;}}
        drawing(s,out.shapes,textBlocks(texts),colors);
        deck.slides.add(out);
    }
    void drawing(Record slide,List<SlideDeck.Shape> target,List<Text> outline,int[] colors)throws IOException{
        Record drawing=slide.get(1036);if(drawing!=null)for(Record r:drawing.children())if(r.type==0xf002)
            for(Record g:r.children())if(g.type==0xf003)group(g,target,outline,colors,true,0);
    }
    void background(Record src,SlideDeck.Slide out,int[] colors)throws IOException{
        Record drawing=src.get(1036);if(drawing==null)return;
        Record dg=drawing.get(0xf002);if(dg==null)return;
        for(Record r:dg.children())if(r.type==0xf004){
            Record sp=r.get(0xf00a);if(sp==null||sp.length()<8||(sp.integer(4)&1024)==0)continue;
            Map<Integer,Integer> o=options(r.get(0xf00b));int f=o.getOrDefault(0x1bf,0);
            if((f&0x100000)!=0&&(f&16)==0)continue;
            if(o.containsKey(0x181))out.background=color(o.get(0x181),colors);
            int type=o.getOrDefault(0x180,0);Integer img=o.get(0x186);
            if(type==3&&img!=null){
                byte[] bytes=image(img);if(bytes!=null){SlideDeck.Shape shape=new SlideDeck.Shape();shape.w=deck.width;shape.h=deck.height;shape.image="ppt-blip:"+img;shape.imageBytes=bytes;out.backgroundShapes.add(shape);}
            }
        }
    }
    void scheme(Record r,int[] colors)throws IOException{
        for(Record c:r.children())if(c.type==2032&&c.instance==1&&c.length()>=32)
            for(int j=0;j<8;j++)colors[j]=rgb(c.integer(j*4));
    }
    static int rgb(int v){return 0xff000000|((v&255)<<16)|(v&0xff00)|((v>>>16)&255);}
    static int color(int v,int[] scheme){return (v&0x08000000)!=0&&(v&255)<8?scheme[v&255]:rgb(v);}
    static int textColor(int v,int[] scheme){int index=v>>>24;return index<8?scheme[index]:rgb(v);}
    void group(Record g,List<SlideDeck.Shape> target,List<Text> outline,int[] colors,boolean root,int depth)throws IOException{
        if(depth>20)throw new IOException("OfficeArt group depth");
        List<Record> children=g.children();if(children.isEmpty())return;
        List<SlideDeck.Shape> dest=target;
        if(!root){
            Record head=children.get(0);SlideDeck.Shape frame=shape(head,outline,colors);
            Record coords=head.get(0xf009);
            if(frame==null||coords==null||coords.length()<16)return;
            frame.group=true;frame.chX=coords.integer(0)/8f;frame.chY=coords.integer(4)/8f;
            frame.chW=coords.integer(8)/8f-frame.chX;frame.chH=coords.integer(12)/8f-frame.chY;
            if(frame.chW==0||frame.chH==0)return;
            target.add(frame);dest=frame.kids;
        }
        for(int j=1;j<children.size();j++){
            Record r=children.get(j);
            if(r.type==0xf003)group(r,dest,outline,colors,false,depth+1);
            else if(r.type==0xf004){SlideDeck.Shape s=shape(r,outline,colors);if(s!=null)dest.add(s);}
        }
    }
    Map<Integer,Integer> options(Record r)throws IOException{
        Map<Integer,Integer> result=new HashMap<>();
        if(r!=null){if(r.instance>r.length()/6)throw new IOException("OfficeArt property table bounds");
            for(int j=0;j<r.instance;j++){int a=r.p+j*6;result.put(u16(data,a)&0x3fff,i32(data,a+2));}}
        return result;
    }
    SlideDeck.Shape shape(Record r,List<Text> outline,int[] colors)throws IOException{
        if(++shapes>50000)throw new IOException("PPT shape limit");
        if(decor){Record cd=r.get(0xf011);if(cd!=null&&cd.get(3011)!=null)return null;}
        Record sp=r.get(0xf00a);if(sp==null||sp.length()<8)return null;
        int flags=sp.integer(4);if((flags&(4|8|1024))!=0)return null;
        Record anchor=r.get(0xf010);boolean child=false;if(anchor==null){anchor=r.get(0xf00f);child=true;}if(anchor==null)return null;
        int x,y,x2,y2;
        if(child&&anchor.length()>=16){x=anchor.integer(0);y=anchor.integer(4);x2=anchor.integer(8);y2=anchor.integer(12);}
        else if(anchor.length()==8){y=(short)u16(data,anchor.p);x=(short)u16(data,anchor.p+2);x2=(short)u16(data,anchor.p+4);y2=(short)u16(data,anchor.p+6);}
        else if(anchor.length()==16){y=anchor.integer(0);x=anchor.integer(4);x2=anchor.integer(8);y2=anchor.integer(12);}
        else return null;
        SlideDeck.Shape s=new SlideDeck.Shape();s.x=Math.min(x,x2)/8f;s.y=Math.min(y,y2)/8f;s.w=Math.abs((long)x2-x)/8f;s.h=Math.abs((long)y2-y)/8f;
        if(s.w>100000||s.h>100000)return null;
        s.flipH=(flags&64)!=0;s.flipV=(flags&128)!=0;
        int type=sp.instance;s.geometry=type==3?"ellipse":type==20?"line":type==2?"roundRect":type==4?"diamond":type==5?"triangle":"rect";
        Map<Integer,Integer> o=options(r.get(0xf00b));
        s.rot=o.getOrDefault(4,0)/65536f;s.left=o.getOrDefault(0x81,91440)/12700f;s.top=o.getOrDefault(0x82,45720)/12700f;s.right=o.getOrDefault(0x83,91440)/12700f;s.bottom=o.getOrDefault(0x84,45720)/12700f;
        int f=o.getOrDefault(0x1bf,0);if(o.containsKey(0x181)&&((f&0x100000)==0||(f&16)!=0))s.fill=color(o.get(0x181),colors);
        int line=o.getOrDefault(0x1ff,0);if(o.containsKey(0x1c0)&&((line&0x80000)==0||(line&8)!=0))s.stroke=color(o.get(0x1c0),colors);
        s.strokeWidth=Math.max(0,o.getOrDefault(0x1cb,9525)/12700f);
        int align=o.getOrDefault(0x87,0);s.anchor=align==1||align==4?"ctr":align==2||align==5?"b":"t";
        Integer img=o.get(0x104);if(img!=null){s.image="ppt-blip:"+img;s.imageBytes=image(img);
            if(s.imageBytes==null)s.image=null;
            s.signedCrop=true;s.cropT=o.getOrDefault(0x100,0)/65536f;s.cropB=o.getOrDefault(0x101,0)/65536f;s.cropL=o.getOrDefault(0x102,0)/65536f;s.cropR=o.getOrDefault(0x103,0)/65536f;}
        Record box=r.get(0xf00d);if(box!=null){
            List<Record> list=box.children();boolean indirect=false;
            for(Record a:list)if(a.type==3998&&a.length()>=4){int ix=a.integer(0);if(ix>=0&&ix<outline.size())paragraphs(s,outline.get(ix),colors);indirect=true;}
            if(!indirect)for(Text t:textBlocks(list))paragraphs(s,t,colors);
        }
        return s;
    }
    byte[] image(int index)throws IOException{
        if(raster.containsKey(index))return raster.get(index);
        byte[] result=null;
        if(index>0&&index<=blips.size()){
            Record b=blips.get(index-1);int a=b.length()>=32?b.integer(28):-1;
            if(a>=0&&a<=pictures.length-8){int n=i32(pictures,a+4);
                if(n>=0&&n<=pictures.length-a-8&&n<=8*1024*1024&&imageBytes<=12*1024*1024-n){
                    int end=a+8+n;
                    for(int p=a+8;p<Math.min(a+72,end-8);p++){
                        boolean jpg=(pictures[p]&255)==255&&(pictures[p+1]&255)==216&&(pictures[p+2]&255)==255;
                        boolean png=(pictures[p]&255)==137&&pictures[p+1]==80&&pictures[p+2]==78&&pictures[p+3]==71&&pictures[p+4]==13&&pictures[p+5]==10;
                        if(jpg||png){result=Arrays.copyOfRange(pictures,p,end);imageBytes+=result.length;break;}
                    }
                }
            }
        }
        raster.put(index,result);return result;
    }
    final class Cursor {
        int p,end;
        Cursor(Record r){p=r.p;end=r.end;}
        void need(int n)throws IOException{if(n<0||p>end-n)throw new IOException("PPT style bounds");}
        int u()throws IOException{need(2);int v=u16(data,p);p+=2;return v;}
        int i()throws IOException{return (short)u();}
        int l()throws IOException{need(4);int v=i32(data,p);p+=4;return v;}
    }
    static boolean bit(int mask,int bit){return (mask&(1<<bit))!=0;}
    static class PStyle {
        String align="l",bullet="";
        float margin,indent,before,after,beforePct,afterPct,linePct=1,linePt;
        PStyle copy(){PStyle s=new PStyle();s.align=align;s.bullet=bullet;s.margin=margin;s.indent=indent;s.before=before;s.after=after;s.beforePct=beforePct;s.afterPct=afterPct;s.linePct=linePct;s.linePt=linePt;return s;}
        void apply(SlideDeck.Para p){p.align=align;p.bullet=bullet;p.margin=margin;p.indent=indent;p.before=before;p.after=after;p.legacyBeforePct=beforePct;p.legacyAfterPct=afterPct;p.legacyPpt=true;p.linePct=linePct;p.linePt=linePt;}
    }
    void pf(Cursor c,PStyle s)throws IOException{
        int mask=c.l();if((mask&~0x003fffff)!=0)throw new IOException("Unsupported paragraph mask");
        int bulletFlags=-1;if((mask&15)!=0)bulletFlags=c.u();
        if(bit(mask,7))s.bullet=String.valueOf((char)c.u());
        if(bit(mask,4))c.u();if(bit(mask,6))c.u();if(bit(mask,5))c.l();
        if(bit(mask,0)&&bulletFlags>=0&&(bulletFlags&1)==0)s.bullet="";
        if(bit(mask,0)&&bulletFlags>=0&&(bulletFlags&1)!=0&&s.bullet.isEmpty())s.bullet="•";
        if(bit(mask,11)){int a=c.u();s.align=a==1?"ctr":a==2?"r":a==3?"just":"l";}
        if(bit(mask,12)){int n=c.i();if(n>0){s.linePct=n/100f;s.linePt=0;}else if(n<0)s.linePt=-n/8f;}
        if(bit(mask,13)){int n=c.i();s.before=n<0?-n/8f:0;s.beforePct=n>=0?n/100f:0;}
        if(bit(mask,14)){int n=c.i();s.after=n<0?-n/8f:0;s.afterPct=n>=0?n/100f:0;}
        if(bit(mask,8))s.margin=c.i()/8f;
        if(bit(mask,10))s.indent=c.i()/8f-s.margin;
        if(bit(mask,15))c.u();
        if(bit(mask,20)){int n=c.u();if(n>256)throw new IOException("PPT tab count");for(int j=0;j<n;j++){c.u();c.u();}}
        if(bit(mask,16))c.u();
        if((mask&0x000e0000)!=0)c.u();
        if(bit(mask,21))c.u();
    }
    void cf(Cursor c,SlideDeck.TextStyle s,int[] colors)throws IOException{
        int mask=c.l();if((mask&0xff000000)!=0)throw new IOException("Unsupported character mask");
        if((mask&0xffff)!=0){int flags=c.u();if(bit(mask,0))s.bold=bit(flags,0);if(bit(mask,1))s.italic=bit(flags,1);if(bit(mask,2))s.underline=bit(flags,2);if(bit(mask,4))s.shadowColor=bit(flags,4)?colors[2]:null;}
        if(bit(mask,16)){String f=fonts.get(c.u());if(f!=null&&!f.isEmpty())s.family=f;}
        if(bit(mask,21))c.u();if(bit(mask,22))c.u();if(bit(mask,23))c.u();
        if(bit(mask,17)){int n=c.u();if(n>0&&n<=300)s.size=n;}
        if(bit(mask,18))s.color=textColor(c.l(),colors);
        if(bit(mask,19))s.baseline=c.i()/100f;
    }
    static class PRun {int end;PStyle style;PRun(int e,PStyle s){end=e;style=s;}}
    static class CRun {int end;SlideDeck.TextStyle style;CRun(int e,SlideDeck.TextStyle s){end=e;style=s;}}
    void paragraphs(SlideDeck.Shape s,Text t,int[] colors)throws IOException{
        if(t.value.isEmpty())return;
        SlideDeck.TextStyle style=new SlideDeck.TextStyle();style.family="Arial";style.size=t.type==0||t.type==6?36:t.type==1||t.type==5?24:18;style.color=colors[1];
        PStyle p0=new PStyle();
        if(activeMaster!=null){
            try{for(Record r:activeMaster.children())if(r.type==4003&&r.instance==t.type){
                Cursor c=new Cursor(r);if(c.u()>0){if(r.instance>=5)c.u();PStyle ps=p0.copy();SlideDeck.TextStyle cs=style.copy();pf(c,ps);cf(c,cs,colors);p0=ps;style=cs;}break;
            }}catch(IOException ignored){}
        }
        ArrayList<PRun> pr=new ArrayList<>();ArrayList<CRun> cr=new ArrayList<>();int len=t.value.length();
        if(t.style!=null)try{
            Cursor c=new Cursor(t.style);int pos=0;
            while(pos<len+1){int n=c.l();c.u();if(n<1||n>len+1-pos)throw new IOException("PPT paragraph span");PStyle ps=p0.copy();pf(c,ps);pos+=n;pr.add(new PRun(pos,ps));}
            pos=0;
            while(pos<len+1){int n=c.l();if(n<1||n>len+1-pos)throw new IOException("PPT character span");SlideDeck.TextStyle cs=style.copy();cf(c,cs,colors);pos+=n;cr.add(new CRun(pos,cs));}
            if(c.p!=c.end)throw new IOException("Unconsumed PPT style data");
            formatted++;
        }catch(IOException ignored){pr.clear();cr.clear();formatFallback++;}
        if(pr.isEmpty())pr.add(new PRun(len+1,p0));
        if(cr.isEmpty())cr.add(new CRun(len+1,style));
        int start=0,pi=0,ci=0;
        while(start<=len){
            int end=t.value.indexOf('\r',start);if(end<0)end=len;
            while(pi+1<pr.size()&&start>=pr.get(pi).end)pi++;
            while(ci+1<cr.size()&&start>=cr.get(ci).end)ci++;
            SlideDeck.Para p=new SlideDeck.Para();pr.get(pi).style.apply(p);p.style=cr.get(ci).style.copy();
            for(int a=start;a<end;){while(ci+1<cr.size()&&a>=cr.get(ci).end)ci++;CRun run=cr.get(ci);int b=Math.min(end,run.end);p.runs.add(new SlideDeck.Run(t.value.substring(a,b).replace((char)11,'\n'),run.style.copy()));a=b;}
            s.paras.add(p);if(end==len)break;start=end+1;
        }
    }
}
