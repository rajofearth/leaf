package org.leafreader;
public final class ReaderPaletteTest {
 public static void main(String[] args){int checks=0;
 for(Integer seed:new Integer[]{null,0xff000000,0xffffffff,0xffdb2727,0xff215aca,0xfff4d22d,0xff00b62d,0xffa954a5})for(boolean dark:new boolean[]{false,true}){
  ReaderPalette p=ReaderPalette.wallpaper(seed,dark);
  for(int fg:new int[]{p.accent,p.ink,p.muted}){if(ReaderPalette.contrast(fg,p.bg)<4.5)throw new AssertionError("low contrast");checks++;}
  if(ReaderPalette.contrast(p.onAccent,p.accent)<4.5)throw new AssertionError("button text");checks++;
  if(ReaderPalette.contrast(p.ink,p.surface)<4.5)throw new AssertionError("surface text");checks++;
  if(p.same(ReaderPalette.wallpaper(seed,dark))==false)throw new AssertionError("unstable");checks++;
 }
 for(boolean dark:new boolean[]{false,true}){
  ReaderPalette n=ReaderPalette.wallpaper(null,dark);if((n.bg&255)!=((n.bg>>16)&255))throw new AssertionError("not neutral");checks++;
  if(n.same(ReaderPalette.wallpaper(0xfff22a5c,dark)))throw new AssertionError("no seed effect");checks++;
 }
 System.out.println("PASS "+checks+" wallpaper palette and contrast assertions");
 }
}
