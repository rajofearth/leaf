package org.leafreader;
import java.io.*;
import java.util.zip.*;
import org.xml.sax.*;
import org.xml.sax.helpers.DefaultHandler;
// XML reader not exercised by the binary-parser host test; fail loudly if called.
class DocumentEngine {
    static final long MAX_COPY=256L*1024*1024;
    static int integer(String s,int d){throw new UnsupportedOperationException();}
    static String at(Attributes a,String b){throw new UnsupportedOperationException();}
    static String ext(String n){throw new UnsupportedOperationException();}
    static ZipFile open(File f){throw new UnsupportedOperationException();}
    static void xml(ZipFile z,String p,DefaultHandler h){throw new UnsupportedOperationException();}
}
class Books {
    static String safePath(String b,String t){throw new UnsupportedOperationException();}
}
