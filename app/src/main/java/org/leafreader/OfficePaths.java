package org.leafreader;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Paths;
final class OfficePaths {
    static String safePath(String base,String href)throws IOException{
        try{URI uri=URI.create(href);if(uri.isAbsolute()||uri.getAuthority()!=null||uri.getPath()==null||uri.getPath().startsWith("/"))throw new IOException("External document resource.");
            String p=Paths.get(base).resolve(uri.getPath()).normalize().toString().replace('\\','/');
            if(p.startsWith("../")||p.equals("..")||p.startsWith("/")||p.indexOf(0)>=0)throw new IOException("Unsafe document path.");return p;
        }catch(IllegalArgumentException e){throw new IOException("Invalid document resource.");}
    }
}
