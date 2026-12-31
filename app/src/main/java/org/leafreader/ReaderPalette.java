package org.leafreader;

/** Dependency-free tonal fallback for API 28-30, and contrast guard for system roles. */
final class ReaderPalette {
    static final int WHITE=0xffffffff,BLACK=0xff000000;
    final int bg,surface,ink,muted,accent,line,soft,paper,onAccent;
    ReaderPalette(int b,int s,int i,int m,int a,int l,int f,int p){
        bg=b;surface=s;ink=accessible(i,b,4.5);muted=accessible(m,b,4.5);
        accent=accessible(a,b,4.5);line=l;soft=f;paper=p;
        onAccent=contrast(WHITE,accent)>contrast(BLACK,accent)?WHITE:BLACK;
    }
    static ReaderPalette wallpaper(Integer seed,boolean dark){
        int hue=seed==null?0xff707070:seed|0xff000000;
        if(dark)return new ReaderPalette(mix(0xff141414,hue,.04),mix(0xff262626,hue,.07),
            0xffececec,0xffb8b8b8,mix(0xffdfdfdf,hue,.36),mix(0xff444444,hue,.07),mix(0xff3a3a3a,hue,.20),0xff101010);
        return new ReaderPalette(mix(0xfffafafa,hue,.025),mix(0xfff1f1f1,hue,.05),
            0xff202020,0xff595959,mix(0xff333333,hue,.40),mix(0xffd8d8d8,hue,.07),mix(0xffe9e9e9,hue,.17),0xffe2e2e2);
    }
    static int mix(int a,int b,double f){
        return 0xff000000|channel(a,b,16,f)<<16|channel(a,b,8,f)<<8|channel(a,b,0,f);
    }
    private static int channel(int a,int b,int shift,double f){return (int)Math.round(((a>>shift)&255)*(1-f)+((b>>shift)&255)*f);}
    private static double srgb(double c){c/=255;return c<=.04045?c/12.92:Math.pow((c+.055)/1.055,2.4);}
    static double lum(int c){return .2126*srgb((c>>16)&255)+.7152*srgb((c>>8)&255)+.0722*srgb(c&255);}
    static double contrast(int a,int b){double l=lum(a),r=lum(b);return (Math.max(l,r)+.05)/(Math.min(l,r)+.05);}
    static int accessible(int c,int bg,double min){
        if(contrast(c,bg)>=min)return c;
        int end=contrast(WHITE,bg)>contrast(BLACK,bg)?WHITE:BLACK;
        for(int i=1;i<=20;i++){int n=mix(c,end,i/20.0);if(contrast(n,bg)>=min)return n;}
        return end;
    }
    boolean same(ReaderPalette p){return p!=null&&bg==p.bg&&surface==p.surface&&ink==p.ink&&muted==p.muted&&accent==p.accent&&line==p.line&&soft==p.soft&&paper==p.paper;}
}
