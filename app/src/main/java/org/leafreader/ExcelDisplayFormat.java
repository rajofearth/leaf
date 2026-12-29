package org.leafreader;

import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Bounded display-only subset of ECMA-376 number formats; never evaluates formulas or edits cached data.
 * Unsupported conditional/time/scientific/fraction patterns deliberately return the original value. */
final class ExcelDisplayFormat {
    private ExcelDisplayFormat(){}
    static String builtin(int id){switch(id){
        case 1:return "0";case 2:return "0.00";case 3:return "#,##0";case 4:return "#,##0.00";
        case 9:return "0%";case 10:return "0.00%";
        case 14:return "m/d/yy";case 15:return "d-mmm-yy";case 16:return "d-mmm";case 17:return "mmm-yy";
        case 37:return "#,##0;(#,##0)";case 38:return "#,##0;[Red](#,##0)";
        case 39:return "#,##0.00;(#,##0.00)";case 40:return "#,##0.00;[Red](#,##0.00)";
        case 43:return "_-* #,##0_-;\\-* #,##0_-;_-* \"-\"??_-;_-@_-";
        case 44:return "_-* #,##0.00_-;\\-* #,##0.00_-;_-* \"-\"??_-;_-@_-";
        default:return null;
    }}
    static String format(String raw,String code,boolean date1904){
        if(raw==null||raw.isEmpty()||code==null||code.isEmpty()||code.equalsIgnoreCase("General")||code.length()>512)return raw;
        try{
            double v=Double.parseDouble(raw);if(!Double.isFinite(v))return raw;
            List<String> sections=sections(code);if(sections==null)return raw;
            boolean neg=v<0;int sel=v==0&&sections.size()>=3?2:neg&&sections.size()>=2?1:0;
            String section=sections.get(sel);if(section.isEmpty())return "";
            List<Token> ts=tokens(section);if(ts==null)return raw;
            boolean date=false;for(Token t:ts)if(!t.literal&&"ymd".indexOf(Character.toLowerCase(t.ch))>=0)date=true;
            if(date)return date(raw,ts,v,date1904);
            return numeric(raw,ts,sel==1?Math.abs(v):v);
        }catch(RuntimeException ex){return raw;}
    }
    private static List<String> sections(String code){
        List<String> out=new ArrayList<>();int begin=0;boolean quoted=false;
        for(int i=0;i<code.length();i++){char c=code.charAt(i);if(c=='\\'||(!quoted&&(c=='_'||c=='*'))){if(++i>=code.length())return null;continue;}if(c=='"')quoted=!quoted;else if(c==';'&&!quoted){out.add(code.substring(begin,i));begin=i+1;}}
        if(quoted)return null;out.add(code.substring(begin));return out.size()<=4?out:null;
    }
    private static final class Token{final char ch;final boolean literal;Token(char c,boolean l){ch=c;literal=l;}}
    private static List<Token> tokens(String s){
        List<Token> out=new ArrayList<>();boolean q=false;
        for(int i=0;i<s.length();i++){char c=s.charAt(i);
            if(c=='"'){q=!q;continue;}
            if(q){out.add(new Token(c,true));continue;}
            if(c=='\\'){if(++i>=s.length())return null;out.add(new Token(s.charAt(i),true));continue;}
            if(c=='_'||c=='*'){if(++i>=s.length())return null;continue;} // spacing/alignment only
            if(c=='['){int end=s.indexOf(']',i+1);if(end<0)return null;String b=s.substring(i+1,end);if(!b.matches("(?i)Black|Blue|Cyan|Green|Magenta|Red|White|Yellow|Color[0-9]{1,2}"))return null;i=end;continue;}
            out.add(new Token(c,false));
        }
        return q?null:out;
    }
    private static String date(String raw,List<Token> t,double v,boolean mode1904){
        if(v<0||v>2958465)return raw;
        long day=(long)Math.floor(v);boolean fake=!mode1904&&day==60;
        LocalDate d=mode1904?LocalDate.of(1904,1,1).plusDays(day):LocalDate.of(1899,12,day<60?31:30).plusDays(day);
        StringBuilder out=new StringBuilder();
        for(int i=0;i<t.size();){Token x=t.get(i);char c=Character.toLowerCase(x.ch);
            if(x.literal||"ymd".indexOf(c)<0){if(!x.literal&&Character.isLetterOrDigit(x.ch))return raw;out.append(x.ch);i++;continue;}
            int j=i+1;while(j<t.size()&&!t.get(j).literal&&Character.toLowerCase(t.get(j).ch)==c)j++;
            int n=j-i;
            if(c=='y'){if(n==2)out.append(String.format(Locale.ROOT,"%02d",d.getYear()%100));else if(n==4)out.append(d.getYear());else return raw;}
            else if(c=='m'){if(n==1)out.append(d.getMonthValue());else if(n==2)out.append(String.format(Locale.ROOT,"%02d",d.getMonthValue()));else if(n==3||n==4)out.append(d.format(DateTimeFormatter.ofPattern(n==3?"MMM":"MMMM",Locale.US)));else if(n==5)out.append(d.format(DateTimeFormatter.ofPattern("MMM",Locale.US)).charAt(0));else return raw;}
            else if(n==1||n==2){int m=fake?29:d.getDayOfMonth();out.append(n==1?Integer.toString(m):String.format(Locale.ROOT,"%02d",m));}
            else if(!fake&&(n==3||n==4))out.append(d.format(DateTimeFormatter.ofPattern(n==3?"EEE":"EEEE",Locale.US)));else return raw;
            i=j;
        }
        return out.toString();
    }
    private static String numeric(String raw,List<Token> ts,double value){
        int first=-1,last=-1;for(int i=0;i<ts.size();i++)if(!ts.get(i).literal&&"0#?".indexOf(ts.get(i).ch)>=0){if(first<0)first=i;last=i;}
        if(first<0){StringBuilder lit=new StringBuilder();for(Token t:ts){if(!t.literal&&Character.isLetterOrDigit(t.ch))return raw;lit.append(t.ch);}return lit.toString();}
        StringBuilder pre=new StringBuilder(),pat=new StringBuilder(),post=new StringBuilder();boolean percent=false;
        for(int i=0;i<ts.size();i++){Token t=ts.get(i);char c=t.ch;
            if(i>=first&&i<=last){if(t.literal||"0#?,.".indexOf(c)<0)return raw;pat.append(c=='?'?'#':c);}
            else {if(!t.literal&&c=='%'){if(percent)return raw;percent=true;}else if(!t.literal&&(Character.isLetterOrDigit(c)||"/,._*?@".indexOf(c)>=0))return raw;(i<first?pre:post).append(c);}
        }
        String pattern=pat.toString();if(!pattern.matches("[#0]+(?:,[#0]+)*(?:\\.[#0]+)?")||pattern.length()>48)return raw;
        int dp=pattern.indexOf('.');if(dp>=0&&pattern.length()-dp-1>8)return raw;
        if(value==0&&!pattern.contains("0")&&dp<0)return pre.toString()+post.toString();
        DecimalFormat fmt=new DecimalFormat(pattern,DecimalFormatSymbols.getInstance(Locale.US));fmt.setRoundingMode(RoundingMode.HALF_UP);
        String result=fmt.format(percent?value*100:value);return pre.toString()+result+post.toString();
    }
}
