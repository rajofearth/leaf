package org.leafreader;
import java.io.*;import java.nio.charset.StandardCharsets;import java.util.zip.*;
public class OdtSecurityTest{
 static File zip(String mime,String body)throws Exception{File f=File.createTempFile("leaf-odf-test",".zip");try(ZipOutputStream z=new ZipOutputStream(new FileOutputStream(f))){for(String[] e:new String[][]{{"mimetype",mime},{"content.xml",body}}){z.putNextEntry(new ZipEntry(e[0]));z.write(e[1].getBytes(StandardCharsets.UTF_8));z.closeEntry();}}return f;}
 static final String BEGIN="<office:document-content xmlns:office='urn:oasis:names:tc:opendocument:xmlns:office:1.0' xmlns:text='urn:oasis:names:tc:opendocument:xmlns:text:1.0'><office:body><office:text>";
 static final String END="</office:text></office:body></office:document-content>";
 public static void main(String[] args)throws Exception{
  File odp=zip("application/vnd.oasis.opendocument.presentation",BEGIN+"<text:p>read only</text:p>"+END);try{if(!DocumentEngine.kind(odp,"mystery.zip").equals("odp"))throw new AssertionError("ODP misidentified");}finally{odp.delete();}
  StringBuilder content=new StringBuilder(BEGIN);for(int i=0;i<34000;i++)content.append("<text:p>x</text:p>");content.append(END);File huge=zip("application/vnd.oasis.opendocument.text",content.toString());try{DocumentEngine.TextDoc d=DocumentEngine.paragraphs(huge,"odt");if(d.word!=null||!d.limited||d.blocks.isEmpty()||d.blocks.size()>DocumentEngine.MAX_PARAS)throw new AssertionError("ODF limit fallback");}finally{huge.delete();}
  File dtd=zip("application/vnd.oasis.opendocument.text","<!DOCTYPE x [<!ENTITY a SYSTEM 'file:///no-local-content-allowed'>]>"+BEGIN+"<text:p>&a;</text:p>"+END);boolean rejected=false;try{DocumentEngine.paragraphs(dtd,"odt");}catch(Exception e){rejected=true;}finally{dtd.delete();}if(!rejected)throw new AssertionError("DTD accepted");
  System.out.println("PASS ODP recognition, bounded fallback, hostile DTD rejection");
 }
}
