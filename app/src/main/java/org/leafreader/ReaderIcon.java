package org.leafreader;
import android.graphics.*;
import android.graphics.drawable.Drawable;

/** One restrained 24dp stroke icon system; no font ligatures or third-party pack. */
final class ReaderIcon extends Drawable {
 final String name;final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);final int color;
 ReaderIcon(String n,int c){name=n;color=c;p.setColor(c);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.8f);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);}
 void l(Canvas c,float x,float y,float xx,float yy){c.drawLine(x,y,xx,yy,p);}
 void path(Canvas c,float... v){Path path=new Path();path.moveTo(v[0],v[1]);for(int i=2;i<v.length;i+=2)path.lineTo(v[i],v[i+1]);c.drawPath(path,p);}
 public void draw(Canvas c){Rect b=getBounds();c.save();c.translate(b.left,b.top);c.scale(b.width()/24f,b.height()/24f);
  switch(name){
   case "back":path(c,14,5,7,12,14,19);l(c,7,12,21,12);break;
   case "search":c.drawCircle(10.5f,10.5f,5.8f,p);l(c,15,15,20,20);break;
   case "more":p.setStyle(Paint.Style.FILL);c.drawCircle(12,5,1.7f,p);c.drawCircle(12,12,1.7f,p);c.drawCircle(12,19,1.7f,p);p.setStyle(Paint.Style.STROKE);break;
   case "open":path(c,3,7,9,7,11,9,21,9,19,20,3,20,3,7);path(c,3,7,3,4,10,4,12,6,17,6,17,9);break;
   case "doc":path(c,5,3,14,3,19,8,19,21,5,21,5,3);path(c,14,3,14,8,19,8);l(c,8,12,16,12);l(c,8,16,16,16);break;
   case "prev":path(c,15,5,8,12,15,19);break;
   case "next":path(c,9,5,16,12,9,19);break;
   case "up":path(c,5,15,12,8,19,15);break;
   case "down":path(c,5,9,12,16,19,9);break;
   case "close":l(c,6,6,18,18);l(c,18,6,6,18);break;
   case "plus":l(c,5,12,19,12);l(c,12,5,12,19);break;
   case "minus":l(c,5,12,19,12);break;
   case "fit":path(c,8,3,3,3,3,8);path(c,16,3,21,3,21,8);path(c,21,16,21,21,16,21);path(c,3,16,3,21,8,21);l(c,7,12,17,12);break;
   default:path(c,5,3,14,3,19,8,19,21,5,21,5,3);
  }c.restore();}
 public void setAlpha(int a){p.setAlpha(a);}public void setColorFilter(ColorFilter f){p.setColorFilter(f);}public int getOpacity(){return PixelFormat.TRANSLUCENT;}
 public int getIntrinsicWidth(){return 24;}public int getIntrinsicHeight(){return 24;}
}
