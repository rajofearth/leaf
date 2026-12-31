package org.leafreader;
import java.io.*;

/** Checks the reader used by MainActivity, not a second spreadsheet implementation. */
public final class XlsxSearchTest {
    private static int checks;
    static void check(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
        checks++;
    }
    static int sheet(DocumentEngine.Workbook book, String name) {
        for (int i = 0; i < book.sheets.size(); i++) if (book.sheets.get(i).name.equals(name)) return i;
        throw new AssertionError("Missing " + name);
    }
    static void hit(DocumentEngine.Workbook book, int sheet, String q, int r, int c) throws Exception {
        DocumentEngine.CellResults result=book.find(sheet,q,()->false);
        int hits=0; for(DocumentEngine.CellHit cell: result.hits) if(cell.row==r&&cell.col==c) hits++;
        check(hits==1, "Expected exactly one result for "+q+" at row "+r+" col "+c+", found "+hits);
    }
    static void absent(DocumentEngine.Workbook book, String q) throws Exception {
        check(book.find(0,q,()->false).count==0,"Unexpected result for "+q);
    }
    public static void main(String[] args) throws Exception {
        try (DocumentEngine.Workbook book = new DocumentEngine.Workbook(new File(args[0]),"xlsx")) {
            DocumentEngine.SheetPage p=book.page(0,1);
            check(p.absoluteDisplay(1,0).equals("1,180"),"Accounting display");
            hit(book,0,"1,180",1,0);hit(book,0,"1180",1,0);
            check(p.absoluteDisplay(1,1).equals("Mar-21"),"Date display");hit(book,0,"mar-21",1,1);
            check(p.absoluteDisplay(1,2).equals("12.34%"),"Percentage display");hit(book,0,"12.34%",1,2);
            check(p.value(0,3).equals("東京都"),"Shared rich-text excludes phonetics");hit(book,0,"東京都",1,3);
            check(p.value(0,4).equals("京都府"),"Inline rich-text excludes phonetics");hit(book,0,"京都府",1,4);
            absent(book,"とうきょう");absent(book,"きょうと");
            check(p.value(0,5).equals("TRUE"),"Boolean");hit(book,0,"true",1,5);
            check(p.value(0,6).equals("cached string"),"Cached formula text");hit(book,0,"cached string",1,6);
            check(p.value(0,7).equals("1,180"),"Numeric-looking literal text remains text");hit(book,0,"1,180",1,7);
            check(p.value(0,8).equals("#DIV/0!"),"Cached error");hit(book,0,"#div/0!",1,8);
            check(p.absoluteDisplay(1,9).equals("1,180"),"Cached formula numeric");hit(book,0,"1,180",1,9);
            check(book.find(0,"1,180",()->false).count==3,"No duplicate hits");
            check(book.find(0,"",()->false).count==0,"Empty search");
            boolean canceled=false;try{book.find(0,"true",()->true);}catch(org.xml.sax.SAXException expected){canceled=true;}check(canceled,"Cancellation preserved");
        }
        if (args.length > 1) {
            try (DocumentEngine.Workbook book = new DocumentEngine.Workbook(new File(args[1]),"xlsx")) {
                int s=sheet(book,"Table 3");DocumentEngine.SheetPage p=book.page(s,1);
                check(p.absoluteDisplay(4,3).equals("1,180"),"2021 government Table 3 accounting display");hit(book,s,"1,180",4,3);
                check(p.absoluteDisplay(4,13).equals("16,894"),"2021 government large total");hit(book,s,"16,894",4,13);
                check(p.absoluteDisplay(3,12).equals("Mar-21"),"2021 government month display");hit(book,s,"mar-21",3,12);
            }
            try (DocumentEngine.Workbook book = new DocumentEngine.Workbook(new File(args[2]),"xlsx")) {
                int s=sheet(book,"Table 3");DocumentEngine.SheetPage p=book.page(s,1);
                check(p.absoluteDisplay(7,3).equals("1,480"),"2026 government Table 3 accounting display");hit(book,s,"1,480",7,3);
            }
        }
        System.out.println("PASS: " + checks + " XLSX model/search checks");
    }
}
