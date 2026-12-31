package org.leafreader;
public final class ReaderInputTest{
    static void check(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args){
        String view="android.intent.action.VIEW";
        check(ReaderInput.isLocalView(view,"content"));
        check(ReaderInput.isLocalView(view,"file"));
        check(!ReaderInput.isLocalView("android.intent.action.MAIN","content"));
        check(!ReaderInput.isLocalView("android.intent.action.SEND","content"));
        check(!ReaderInput.isLocalView(view,"https"));
        check(!ReaderInput.isLocalView(view,null));
        check(!ReaderInput.isLocalView(null,"content"));
        System.out.println("Reader input route: 7/7 checks passed");
    }
}
