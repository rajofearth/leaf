package org.leafreader;
import java.util.*;
/** Pure page-flow geometry: body insets derive from actual source header/footer content. */
final class WordFlow {
 static final int MAX_PAGES=3000;
 interface Insets {float[] forPage(WordSpec.Section s,boolean first,int page);}
 static final class Fragment {final int page,first,end;final float y,height;Fragment(int p,int f,int e,float y,float h){page=p;first=f;end=e;this.y=y;height=h;}}
 final ArrayList<WordSpec.Section> pages=new ArrayList<>();final ArrayList<Boolean> firstPages=new ArrayList<>();final ArrayList<Float> bodyTops=new ArrayList<>(),bodyBottoms=new ArrayList<>();final Insets insets;
 WordSpec.Section section;float y,pendingAfter,bodyTop,bodyBottom;boolean sectionStart,nextFirst=true;
 WordFlow(WordSpec.Section s){this(s,(sec,first,page)->new float[]{sec.top,sec.bottom});}
 WordFlow(WordSpec.Section s,Insets i){section=s;insets=i;newPage();}
 int page(){return pages.size()-1;}float bottom(){return bodyBottom;}float remaining(){return Math.max(0,bottom()-y);}float capacity(){return Math.max(1,bodyBottom-bodyTop);}
 boolean top(){return Math.abs(y-bodyTop)<.001;}
 void configure(boolean first){float[] b=insets.forPage(section,first,page()+1);bodyTop=Math.max(0,Math.min(section.height-36,b[0]));bodyBottom=Math.max(bodyTop+36,Math.min(section.height,section.height-b[1]));y=bodyTop;pendingAfter=0;}
 void newPage(){if(pages.size()>=MAX_PAGES)throw new IllegalStateException("Word page limit");pages.add(section);boolean first=nextFirst;nextFirst=false;firstPages.add(first);configure(first);bodyTops.add(bodyTop);bodyBottoms.add(bodyBottom);sectionStart=false;}
 void section(WordSpec.Section s){if(section==s)return;section=s;nextFirst=true;if(top()){pages.set(page(),s);firstPages.set(page(),true);configure(true);bodyTops.set(page(),bodyTop);bodyBottoms.set(page(),bodyBottom);nextFirst=false;}else newPage();sectionStart=true;}
 void start(float before,boolean explicitBreak){if(explicitBreak&&!top())newPage();if(!top()||sectionStart){float n=Math.max(pendingAfter,Math.max(0,before));if(n>remaining())newPage();else y+=n;}pendingAfter=0;sectionStart=false;}
 void after(float gap){pendingAfter=Math.max(0,gap);}
 float reserve(float height){sectionStart=false;if(pendingAfter>0&&!top()){if(height+pendingAfter>remaining())newPage();else y+=pendingAfter;}pendingAfter=0;if(height>remaining()&&!top())newPage();float start=y;y+=Math.max(0,height);return start;}
 /** Reserve note space on the same page as the first body line/row containing its marker. */
 float reserveNotes(float request,float bodyHeight){if(request<=0)return 0;float need=Math.max(1,Math.min(bodyHeight,capacity()/2));if(!top()&&request+need>remaining())newPage();need=Math.max(1,Math.min(bodyHeight,capacity()/2));float granted=Math.max(0,Math.min(request,remaining()-need));bodyBottom-=granted;bodyBottoms.set(page(),bodyBottom);return granted;}
 List<Fragment> lines(float[] tops,boolean keep){return lines(tops,keep,true);}
 List<Fragment> lines(float[] tops,boolean keep,boolean widow){ArrayList<Fragment> result=new ArrayList<>();if(tops.length<2)return result;int n=tops.length-1,first=0;if(keep&&tops[n]-tops[0]<=capacity()&&tops[n]-tops[0]>remaining()&&!top())newPage();
  while(first<n){if(remaining()<tops[first+1]-tops[first]&&!top())newPage();int end=first+1;while(end<n&&tops[end+1]-tops[first]<=remaining()+.01)end++;if(widow&&end<n){if(end-first==1&&!top()){newPage();continue;}if(n-end==1&&end-first>=3)end--;else if(n-end==1&&n-first<=3&&!top()){newPage();continue;}}float h=tops[end]-tops[first];if(h>remaining()+.01){h=remaining();if(h<=0){newPage();continue;}}result.add(new Fragment(page(),first,end,y,h));y+=h;first=end;if(first<n)newPage();}
  return result;
 }
}
