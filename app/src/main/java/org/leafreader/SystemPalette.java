package org.leafreader;

import android.app.WallpaperColors;
import android.app.WallpaperManager;
import android.content.Context;
import android.content.res.Resources;
import android.os.Build;

/** Only system-generated colors or the wallpaper color metadata; never wallpaper pixels. */
final class SystemPalette {
    static boolean hasSystemColors(){return Build.VERSION.SDK_INT>=31;}
    static Integer wallpaperSeed(Context context){
        try{
            WallpaperColors colors=WallpaperManager.getInstance(context).getWallpaperColors(WallpaperManager.FLAG_SYSTEM);
            return colors!=null&&colors.getPrimaryColor()!=null?colors.getPrimaryColor().toArgb():null;
        }catch(RuntimeException ignored){return null;}
    }
    static ReaderPalette system(Context context,boolean dark){
        ReaderPalette n=ReaderPalette.wallpaper(null,dark);
        if(!hasSystemColors())return n;
        try{
            Resources r=context.getResources();
            return new ReaderPalette(color(r,"system_neutral1_"+(dark?900:10),n.bg),
                color(r,"system_neutral1_"+(dark?800:50),n.surface),
                color(r,"system_neutral1_"+(dark?100:900),n.ink),
                color(r,"system_neutral2_"+(dark?300:700),n.muted),
                color(r,"system_accent1_"+(dark?200:600),n.accent),
                color(r,"system_neutral2_"+(dark?700:100),n.line),
                color(r,"system_accent1_"+(dark?800:100),n.soft),
                color(r,"system_neutral1_"+(dark?1000:100),n.paper));
        }catch(RuntimeException ignored){return n;}
    }
    private static int color(Resources r,String key,int fallback){
        int id=r.getIdentifier(key,"color","android");return id==0?fallback:r.getColor(id,null);
    }
}
