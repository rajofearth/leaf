package org.leafreader;
final class ReaderInput {
    private ReaderInput(){}
    static boolean isLocalView(String action,String scheme){
        return "android.intent.action.VIEW".equals(action)&&("content".equals(scheme)||"file".equals(scheme));
    }
}
