package org.leafreader;
import android.content.Context;
import android.graphics.drawable.Drawable;
final class ReaderIcons{
    private ReaderIcons(){}
    static Drawable of(Context c,String name,int tint){
        int id=c.getResources().getIdentifier("ic_material_"+name,"drawable",c.getPackageName());
        if(id==0)id=c.getResources().getIdentifier("ic_material_doc","drawable",c.getPackageName());
        Drawable d=c.getDrawable(id).mutate();d.setTint(tint);return d;
    }
}
