package org.leafreader;
final class ReaderChromeModelTest{
    static int checks;
    static void check(boolean b){if(!b)throw new AssertionError("reader chrome "+(checks+1));checks++;}
    public static void main(String[]a){
        check(ReaderChromeModel.positionLabel(false,0,356).equals("Page 1 of 356"));
        check(ReaderChromeModel.positionLabel(true,1,2).equals("Slide 2 of 2"));
        check(ReaderChromeModel.positionLabel(false,400,356).equals("Page 356 of 356"));
        check(ReaderChromeModel.positionLabel(false,0,0).isEmpty());
        check(ReaderChromeModel.hideOnScroll(false,false));
        check(!ReaderChromeModel.hideOnScroll(true,false));check(!ReaderChromeModel.hideOnScroll(false,true));
        check(ReaderChromeModel.readPage("179",356)==179);
        check(ReaderChromeModel.readPage(" 2 ",2)==2);
        for(String text:new String[]{"0","-1","357","not a page","","99999999999999999"})check(ReaderChromeModel.readPage(text,356)==-1);
        System.out.println("PASS "+checks+" reader position, accessibility-aware chrome, and page jump checks");
    }
}
