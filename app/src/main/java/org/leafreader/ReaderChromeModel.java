package org.leafreader;
final class ReaderChromeModel {
    private ReaderChromeModel(){}
    static String positionLabel(boolean slide,int page,int count){
        if(count<1)return "";
        return (slide?"Slide ":"Page ")+(Math.max(0,Math.min(count-1,page))+1)+" of "+count;
    }
    static boolean hideOnScroll(boolean search,boolean touchExploration){return !search&&!touchExploration;}
    static int readPage(String text,int count){
        try{int n=Integer.parseInt(text.trim());return n>=1&&n<=count?n:-1;}catch(Exception e){return -1;}
    }
}
