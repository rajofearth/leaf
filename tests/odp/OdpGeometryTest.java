package org.leafreader;
/** Small hostile/correctness edge tests, not primary real-document evidence. */
public class OdpGeometryTest {
 static OdtReader.N geom(String path){OdtReader.N n=new OdtReader.N("enhanced-geometry");n.attrs.put("viewBox","0 0 100 100");n.attrs.put("enhanced-path",path);return n;}
 static void eq(OdtReader.N n,String name,String formula){OdtReader.N e=new OdtReader.N("equation");e.attrs.put("name",name);e.attrs.put("formula",formula);n.mixed.add(e);}
 static void check(boolean ok,String s){if(!ok)throw new AssertionError(s);System.out.println("PASS "+s);}
 public static void main(String[] a){OdtReader.N n=geom("M ?f0 0 L 100 100 Z N");eq(n,"f0","(10 + 20) * 2");float[][] p=OdpGeometry.path(n);check(p!=null&&Math.abs(p[0][1]-.6)<.001,"bounded arithmetic and normalized path");n=geom("M ?f0 0 L 100 100 Z N");eq(n,"f0","?f1");eq(n,"f1","?f0");check(OdpGeometry.path(n)==null,"cycle rejected");n=geom("M ?f0 0 L 100 100 Z N");eq(n,"f0","1 / 0");check(OdpGeometry.path(n)==null,"nonfinite equation rejected");n=geom("M ?f0 0 L 100 100 Z N");eq(n,"f0","system(123)");check(OdpGeometry.path(n)==null,"unknown functions rejected");n=geom("M 0 0 A 0 0 100 100 100 50 50 100 W 0 0 100 100 50 100 100 50 Z N");p=OdpGeometry.path(n);check(p!=null&&p[1][0]=='A'&&p[2][0]=='W',"arc endpoints retained");n=geom("M 10 0 X 0 10 10 20 Z N");p=OdpGeometry.path(n);check(p!=null&&p[1][0]=='X'&&p[2][0]=='Y',"quarter ellipse alternates tangent axis");}
}
