package org.leafreader;

import android.app.*;
import android.content.*;
import android.content.res.Configuration;
import android.database.Cursor;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.provider.OpenableColumns;
import android.system.Os;
import android.system.OsConstants;
import android.text.*;
import android.text.style.BackgroundColorSpan;
import android.text.style.*;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

public final class MainActivity extends Activity {
    int BG,INK,MUTED,ACCENT,LINE,SURFACE,SOFT,PAPER,ON_ACCENT;boolean dark;
    ReaderPalette palette,pendingPalette;final ExecutorService themeWorker=Executors.newSingleThreadExecutor();final Handler themeHandler=new Handler(Looper.getMainLooper());boolean firstScreen,themeDestroyed;Uri startupUri;
    final ExecutorService worker=Executors.newSingleThreadExecutor(),searchWorker=Executors.newSingleThreadExecutor();
    volatile int serial,searchSerial,sheetRequest;LinearLayout root,toolbar,body,bottom,searchBar,readerChrome;FrameLayout readerFrame;TextView title,status,pageLabel,subtitle,searchCount;
    String filename,kind;Uri currentUri;boolean pdfBackendEnabled;long fileSize=-1;boolean chromeHidden;EditText searchInput;String query="";final ArrayList<Integer> searchHits=new ArrayList<>();int hitPosition=-1,totalHits;
    int pageIndex,pageCount;volatile DocumentEngine.Workbook workbook;volatile LegacyWorkbook legacy;volatile CsvWorkbook csv;
    SheetGrid grid;LinearLayout sheetTabs,sheetModes;TextView chartToggle;ListView chartList;List<WorkbookCharts.Chart> sheetCharts=Collections.emptyList();boolean showingCharts;int sheetIndex,rowStart=1,colStart=0,pendingRow=-1,pendingCol=-1;final ArrayList<DocumentEngine.CellHit> cellHits=new ArrayList<>();boolean sheetMore;DocumentEngine.SheetPage displayedSheet;File temp;ParcelFileDescriptor sourceFd;
    Pdfium.Document pdf;PdfPagedView pdfPager;WordPagedView wordPager;WordPageLayout.Result wordLayout;File textSource;android.util.LruCache<String,Bitmap> wordImages;DocumentEngine.TextDoc textDoc;ListView textList;BaseAdapter blockAdapter;float textScale=1f;
    @Override public void onCreate(Bundle saved){super.onCreate(saved);OfficeFonts.init(getAssets());applyTheme();
        try{android.content.pm.ApplicationInfo app=getPackageManager().getApplicationInfo(getPackageName(),android.content.pm.PackageManager.GET_META_DATA);pdfBackendEnabled=app.metaData!=null&&app.metaData.getBoolean("org.leafreader.PDFIUM_ENABLED",false);}catch(android.content.pm.PackageManager.NameNotFoundException ignored){}
        File[] stale=getCacheDir().listFiles();if(stale!=null)for(File f:stale)if(f.getName().startsWith("leaf-import-"))f.delete();
        Uri uri=saved==null?viewUri(getIntent()):saved.getString("uri")!=null?Uri.parse(saved.getString("uri")):null;
        startupUri=uri;
        if(SystemPalette.hasSystemColors())startScreen();
        else{themeHandler.postDelayed(this::startScreen,220);refreshTheme();}
    }
    void startScreen(){if(firstScreen||themeDestroyed)return;firstScreen=true;if(startupUri!=null)open(startupUri,false);else home();}
    void refreshTheme(){if(themeDestroyed)return;final boolean night=dark;
        if(SystemPalette.hasSystemColors()){receivePalette(SystemPalette.system(this,night));return;}
        themeWorker.execute(()->{Integer seed=SystemPalette.wallpaperSeed(getApplicationContext());ReaderPalette next=ReaderPalette.wallpaper(seed,night);
            themeHandler.post(()->receivePalette(next));});
    }
    void receivePalette(ReaderPalette next){if(themeDestroyed)return;
        if(!firstScreen){palette=next;applyPalette();startScreen();}
        else if(!next.same(palette)){pendingPalette=next;if(currentUri==null)home();}else pendingPalette=null;
    }
    @Override protected void onResume(){super.onResume();if(firstScreen)refreshTheme();}
    void applyTheme(){dark=(getResources().getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES;
        palette=SystemPalette.hasSystemColors()?SystemPalette.system(this,dark):ReaderPalette.wallpaper(null,dark);applyPalette();}
    void applyPalette(){BG=palette.bg;SURFACE=palette.surface;INK=palette.ink;MUTED=palette.muted;ACCENT=palette.accent;LINE=palette.line;SOFT=palette.soft;PAPER=palette.paper;ON_ACCENT=palette.onAccent;
        getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);getWindow().getDecorView().setSystemUiVisibility(dark?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);}
    int rippleTone(){return (dark?0x35:0x18)<<24|(INK&0xffffff);}
    int readerBackdrop(){return PAPER;}int readerMuted(){return MUTED;}
    static Uri viewUri(Intent i){
        if(i==null||!Intent.ACTION_VIEW.equals(i.getAction())||i.getData()==null)return null;
        Uri u=i.getData();
        return ReaderInput.isLocalView(i.getAction(),u.getScheme())?u:null;
    }
    @Override protected void onNewIntent(Intent i){super.onNewIntent(i);setIntent(i);Uri u=viewUri(i);if(u!=null){if(!firstScreen){startupUri=u;startScreen();}else open(u,false);}}
    @Override protected void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);if(currentUri!=null)b.putString("uri",currentUri.toString());b.putInt("page",pageIndex);}
    int dp(float n){return (int)(n*getResources().getDisplayMetrics().density+.5f);}
    TextView text(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setFontFeatureSettings("kern");t.setTypeface(Typeface.create("sans-serif",Typeface.NORMAL));return t;}
    LinearLayout vertical(){LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.VERTICAL);return v;}
    LinearLayout horizontal(){LinearLayout h=new LinearLayout(this);h.setOrientation(LinearLayout.HORIZONTAL);h.setGravity(Gravity.CENTER_VERTICAL);return h;}
    GradientDrawable shape(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    android.graphics.drawable.Drawable ripple(int bg){return new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(rippleTone()),shape(bg,10),null);}
    TextView control(String label,boolean primary,Runnable click){TextView t=text(label,14,primary?ON_ACCENT:ACCENT);t.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));t.setGravity(Gravity.CENTER);t.setMinHeight(dp(48));t.setPadding(dp(12),0,dp(12),0);t.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(rippleTone()),shape(primary?ACCENT:0,24),shape(Color.WHITE,24)));t.setClickable(true);t.setFocusable(true);t.setOnClickListener(v->click.run());return t;}
    ImageButton icon(String n,String desc,Runnable run){ImageButton b=new ImageButton(this);b.setImageDrawable(ReaderIcons.of(this,n,INK));b.setScaleType(ImageView.ScaleType.CENTER_INSIDE);b.setPadding(dp(12),dp(12),dp(12),dp(12));b.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(rippleTone()),shape(0,24),shape(Color.WHITE,24)));b.setContentDescription(desc);b.setTooltipText(desc);b.setFocusable(true);b.setOnClickListener(v->run.run());b.setLayoutParams(new LinearLayout.LayoutParams(dp(48),dp(48)));return b;}
    void line(LinearLayout p){View l=new View(this);l.setBackgroundColor(LINE);p.addView(l,new LinearLayout.LayoutParams(-1,dp(1)));}
    void shell(String name,boolean back){
        if(pendingPalette!=null){palette=pendingPalette;pendingPalette=null;applyPalette();}
        root=vertical();root.setBackgroundColor(BG);setContentView(root);chromeHidden=false;readerFrame=null;readerChrome=null;pageLabel=null;
        toolbar=horizontal();toolbar.setPadding(dp(4),0,dp(4),0);toolbar.setBackgroundColor(BG);root.addView(toolbar,new LinearLayout.LayoutParams(-1,dp(64)));
        if(back)toolbar.addView(icon("back","Back to documents",this::home));
        else toolbar.setPadding(dp(16),0,dp(4),0);
        LinearLayout heading=vertical();heading.setGravity(Gravity.CENTER_VERTICAL);title=text(name,back?18:22,INK);title.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));title.setMaxLines(1);title.setEllipsize(android.text.TextUtils.TruncateAt.END);heading.addView(title);subtitle=text("",12,MUTED);subtitle.setVisibility(back?View.VISIBLE:View.GONE);heading.addView(subtitle);toolbar.addView(heading,new LinearLayout.LayoutParams(0,-1,1));
        if(back){toolbar.addView(icon("search","Find in document",this::toggleSearch));ImageButton more=icon("more","More options",()->{});toolbar.addView(more);more.setOnClickListener(v->overflow(more));}
        else{toolbar.addView(icon("open","Open a document",this::pick));ImageButton more=icon("more","More options",()->{});toolbar.addView(more);more.setOnClickListener(v->homeOverflow(more));}
        searchBar=horizontal();searchBar.setBackgroundColor(BG);searchBar.setVisibility(View.GONE);root.addView(searchBar,new LinearLayout.LayoutParams(-1,dp(54)));
        status=text("",13,MUTED);status.setBackgroundColor(SURFACE);status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);status.setPadding(dp(16),dp(8),dp(16),dp(8));status.setVisibility(View.GONE);root.addView(status);
        body=vertical();root.addView(body,new LinearLayout.LayoutParams(-1,0,1));bottom=horizontal();bottom.setPadding(dp(8),dp(4),dp(8),dp(4));bottom.setVisibility(View.GONE);root.addView(bottom,new LinearLayout.LayoutParams(-1,dp(54)));
    }
    void message(String s){status.setVisibility(s.isEmpty()?View.GONE:View.VISIBLE);status.setText(s);}
    void subtitle(String s){subtitle.setText(s);}
    boolean pdfEnabled(){return pdfBackendEnabled;}
    void pick(){Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("*/*");ArrayList<String> mimeTypes=new ArrayList<>(Arrays.asList("application/msword","application/vnd.openxmlformats-officedocument.wordprocessingml.document","application/vnd.ms-excel","application/vnd.openxmlformats-officedocument.spreadsheetml.sheet","application/vnd.ms-powerpoint","application/vnd.openxmlformats-officedocument.presentationml.presentation","application/vnd.oasis.opendocument.text","application/vnd.oasis.opendocument.spreadsheet","application/vnd.oasis.opendocument.presentation","text/csv","text/tab-separated-values","application/octet-stream"));if(pdfEnabled())mimeTypes.add("application/pdf");i.putExtra(Intent.EXTRA_MIME_TYPES,mimeTypes.toArray(new String[0]));i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);startActivityForResult(i,11);}
    @Override protected void onActivityResult(int request,int result,Intent i){super.onActivityResult(request,result,i);if(result!=RESULT_OK||i==null||i.getData()==null)return;
        if(request==11){boolean saved=false;try{getContentResolver().takePersistableUriPermission(i.getData(),i.getFlags()&Intent.FLAG_GRANT_READ_URI_PERMISSION);saved=true;}catch(SecurityException ignored){}open(i.getData(),saved);}
    }
    static final class Info{String name="Document";long size=-1;}
    Info info(Uri u){Info info=new Info();try(Cursor c=getContentResolver().query(u,new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE},null,null,null)){if(c!=null&&c.moveToFirst()){if(!c.isNull(0))info.name=c.getString(0);if(c.getColumnCount()>1&&!c.isNull(1))info.size=c.getLong(1);}}catch(Exception ignored){if(u.getLastPathSegment()!=null)info.name=u.getLastPathSegment();}return info;}
    String size(long bytes){if(bytes<0)return "Size unavailable";if(bytes<1024)return bytes+" B";if(bytes<1024*1024)return String.format(Locale.ROOT,"%.0f KB",bytes/1024d);return String.format(Locale.ROOT,"%.1f MB",bytes/(1024d*1024));}
    JSONArray recent(){try{return new JSONArray(getPreferences(0).getString("recents","[]"));}catch(Exception e){return new JSONArray();}}
    void remember(Uri uri,Info n){try{JSONArray a=recent(),b=new JSONArray();b.put(new JSONObject().put("uri",uri.toString()).put("name",n.name).put("size",n.size).put("at",System.currentTimeMillis()));for(int k=0;k<a.length()&&b.length()<24;k++){JSONObject o=a.getJSONObject(k);if(!uri.toString().equals(o.optString("uri")))b.put(o);}getPreferences(0).edit().putString("recents",b.toString()).apply();}catch(Exception ignored){}}
    void clearRecents(){JSONArray a=recent();for(int i=0;i<a.length();i++){try{getContentResolver().releasePersistableUriPermission(Uri.parse(a.getJSONObject(i).getString("uri")),Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception ignored){}}getPreferences(0).edit().remove("recents").apply();home();}
    void homeOverflow(View anchor){PopupMenu m=new PopupMenu(this,anchor);m.getMenu().add("Open file");m.getMenu().add("Clear recent documents");m.getMenu().add("About Leaf");m.setOnMenuItemClickListener(item->{String x=item.getTitle().toString();if(x.equals("Open file"))pick();else if(x.startsWith("Clear"))clearRecents();else message(pdfEnabled()?"Leaf · offline, read-only. PDFium 162.0.8244.0; notices bundled with APK.":"Leaf Office · offline, read-only, Java + Blood.");return true;});m.show();}
    void release(){
        serial++;searchSerial++;currentUri=null;kind=null;textDoc=null;wordLayout=null;if(pdfPager!=null){pdfPager.dispose();pdfPager=null;}if(wordPager!=null){wordPager.dispose();wordPager=null;}textSource=null;if(wordImages!=null){wordImages.evictAll();wordImages=null;}textList=null;blockAdapter=null;grid=null;displayedSheet=null;query="";searchHits.clear();cellHits.clear();
        worker.execute(this::closeResources);
    }
    void closeResources(){if(pdf!=null){pdf.close();pdf=null;}if(workbook!=null){try{workbook.close();}catch(Exception ignored){}workbook=null;}csv=null;if(legacy!=null){legacy.close();legacy=null;}if(sourceFd!=null){try{sourceFd.close();}catch(Exception ignored){}sourceFd=null;}if(temp!=null){temp.delete();temp=null;}}
    void home(){release();shell("Leaf",false);JSONArray a=recent();ScrollView scroll=new ScrollView(this);body.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));LinearLayout list=vertical();list.setPadding(dp(16),dp(16),dp(16),dp(12));scroll.addView(list);
        if(a.length()==0){LinearLayout empty=vertical();empty.setGravity(Gravity.CENTER);empty.setPadding(dp(16),dp(72),dp(16),dp(24));ImageView picture=new ImageView(this);picture.setImageDrawable(ReaderIcons.of(this,"doc",ACCENT));picture.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);empty.addView(picture,new LinearLayout.LayoutParams(dp(48),dp(48)));TextView h=text("No documents yet",22,INK);h.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));h.setGravity(Gravity.CENTER);h.setPadding(0,dp(20),0,dp(8));empty.addView(h);TextView detail=text(pdfEnabled()?"Open a PDF, document, spreadsheet or presentation.":"Open a document, spreadsheet or presentation.",14,MUTED);detail.setGravity(Gravity.CENTER);empty.addView(detail);TextView open=control("Open file",true,this::pick);LinearLayout.LayoutParams b=new LinearLayout.LayoutParams(dp(180),dp(48));b.topMargin=dp(24);empty.addView(open,b);list.addView(empty);}
        else{LinearLayout section=horizontal();TextView h=text("Recent",19,INK);h.setTypeface(Typeface.DEFAULT,Typeface.BOLD);section.addView(h,new LinearLayout.LayoutParams(0,-2,1));list.addView(section,new LinearLayout.LayoutParams(-1,dp(42)));
            for(int i=0;i<a.length();i++){JSONObject x=a.optJSONObject(i);if(x==null)continue;String n=x.optString("name","Document");Uri uri=Uri.parse(x.optString("uri"));LinearLayout row=horizontal();row.setMinimumHeight(dp(68));row.setPadding(dp(4),dp(7),dp(4),dp(7));String ext=DocumentEngine.ext(n).toUpperCase(Locale.ROOT);ImageView badge=new ImageView(this);String fileIcon=ext.equals("PDF")?"pdf":Arrays.asList("XLS","XLSX","ODS","CSV","TSV").contains(ext)?"sheet":Arrays.asList("PPT","PPTX","ODP").contains(ext)?"slides":"doc";badge.setImageDrawable(ReaderIcons.of(this,fileIcon,ACCENT));badge.setPadding(dp(11),dp(11),dp(11),dp(11));badge.setBackground(shape(SOFT,12));badge.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);row.addView(badge,new LinearLayout.LayoutParams(dp(46),dp(46)));
                LinearLayout meta=vertical();meta.setPadding(dp(12),0,dp(6),0);TextView label=text(n,15,INK);label.setMaxLines(2);label.setEllipsize(android.text.TextUtils.TruncateAt.END);meta.addView(label);TextView secondary=text(size(x.optLong("size",-1))+" · "+ext,12,MUTED);secondary.setPadding(0,dp(3),0,0);meta.addView(secondary);row.addView(meta,new LinearLayout.LayoutParams(0,-2,1));ImageView next=new ImageView(this);next.setImageDrawable(ReaderIcons.of(this,"next",MUTED));next.setPadding(dp(6),dp(6),dp(6),dp(6));row.addView(next,new LinearLayout.LayoutParams(dp(28),dp(28)));row.setBackground(ripple(0));row.setFocusable(true);row.setOnClickListener(v->open(uri,false));list.addView(row);line(list);}
        }

    }
    void open(Uri uri,boolean retain){release();currentUri=uri;filename="Opening…";fileSize=-1;shell(filename,true);message("Opening document…");final int token=serial;
        worker.execute(()->{if(token!=serial)return;Info inf=info(uri);String n=inf.name;
            try{
                String mime=getContentResolver().getType(uri);
                if(pdfEnabled()){
                    Pdfium.Document opened=tryGrantedPdf(uri);
                    if(opened!=null){
                        pdf=opened;
                        runOnUiThread(()->{if(token==serial){bind(inf,"pdf",retain,uri);showPdf(opened);}});
                        return;
                    }
                }
                File file=source(uri);
                if(pdfEnabled()&&Pdfium.isPdf(file)){Pdfium.Document opened=new Pdfium.Document(file);pdf=opened;
                    runOnUiThread(()->{if(token==serial){bind(inf,"pdf",retain,uri);showPdf(opened);}});return;}
                if("application/pdf".equals(mime)||DocumentEngine.ext(n).equals("pdf"))throw new IOException(pdfEnabled()?"File does not have a readable PDF header.":"This Office-only build does not open PDF files.");
                String k=DocumentEngine.kind(file,n);
                if(Arrays.asList("xlsx","xls","ods","csv","tsv").contains(k)){
                    if(k.equals("csv")||k.equals("tsv"))csv=new CsvWorkbook(file,k.equals("tsv"));else if(k.equals("xls"))legacy=new LegacyWorkbook(file);else workbook=new DocumentEngine.Workbook(file,k);
                    ArrayList<String> names=new ArrayList<>();if(workbook!=null)for(DocumentEngine.Sheet s:workbook.sheets)names.add(s.name);else if(legacy!=null)for(DocumentEngine.Sheet s:legacy.sheets)names.add(s.name);else names.add("Data");
                    runOnUiThread(()->{if(token==serial){bind(inf,k,retain,uri);textSource=file;showSheets(names);}});
                }else if(k.equals("pptx")||k.equals("odp")||k.equals("ppt")){
                    SlideRenderer.Opened slides=SlideRenderer.build(k.equals("odp")?OdpReader.load(file):k.equals("ppt")?LegacyPpt.load(file):SlideDeck.load(file));runOnUiThread(()->{if(token==serial){bind(inf,k,retain,uri);textSource=file;showWord(slides.text,slides.layout);}});
                }else{DocumentEngine.TextDoc d=DocumentEngine.paragraphs(file,k);WordPageLayout.Result layout=null;if((k.equals("docx")||k.equals("odt")||k.equals("doc"))&&d.word!=null)try{layout=WordPageLayout.build(d);}catch(Exception|OutOfMemoryError ignored){}final WordPageLayout.Result ready=layout;runOnUiThread(()->{if(token==serial){bind(inf,k,retain,uri);textSource=file;if(ready!=null)showWord(d,ready);else{showText(d,k);if(k.equals("docx")||k.equals("odt")||k.equals("doc"))message("Page layout unavailable · reflow preview");}}});}
            }catch(Exception|OutOfMemoryError e){closeResources();String err=e.getMessage();runOnUiThread(()->{if(token==serial){title.setText(n);message("");showError(err==null?"The document could not be read.":err);}});}
        });
    }
    void bind(Info n,String k,boolean retain,Uri uri){filename=n.name;fileSize=n.size;kind=k;title.setText(filename);subtitle(k.toUpperCase(Locale.ROOT)+" · "+size(fileSize));if(retain)remember(uri,n);}
    // The provider grants the descriptor, not its filesystem path. PDFium
    // duplicates it and uses positioned reads. Closing this Parcelable FD
    // immediately is safe; the native document owns its duplicate until close.
    // Non-seekable providers or non-PDF headers follow the existing bounded import.
    Pdfium.Document tryGrantedPdf(Uri uri)throws IOException{
        ParcelFileDescriptor fd;
        try{fd=getContentResolver().openFileDescriptor(uri,"r");}
        catch(Exception e){return null;}
        if(fd==null)return null;
        try{
            boolean isPdf;
            try{isPdf=Pdfium.isPdf(fd.getFileDescriptor());}
            catch(Exception e){return null;}
            return isPdf?new Pdfium.Document(fd.getFd()):null;
        }finally{try{fd.close();}catch(IOException ignored){}}
    }
    File source(Uri uri)throws Exception{
        try{ParcelFileDescriptor fd=getContentResolver().openFileDescriptor(uri,"r");if(fd!=null){try{Os.lseek(fd.getFileDescriptor(),0,OsConstants.SEEK_SET);File f=new File("/proc/self/fd/"+fd.getFd());try(InputStream in=new FileInputStream(f)){in.read();}sourceFd=fd;return f;}catch(Exception e){fd.close();}}}catch(Exception ignored){}return importFile(uri);}
    File importFile(Uri u)throws IOException{if(temp!=null)temp.delete();temp=copyTemp(u,"leaf-import-");return temp;}
    File copyTemp(Uri u,String prefix)throws IOException{File f=File.createTempFile(prefix,".bin",getCacheDir());boolean ok=false;try(InputStream in=getContentResolver().openInputStream(u);OutputStream out=new FileOutputStream(f)){if(in==null)throw new IOException("Unable to read this file.");BoundedInputCopy.copy(in,out,DocumentEngine.MAX_COPY);ok=true;return f;}finally{if(!ok)f.delete();}}
    void showError(String e){body.removeAllViews();LinearLayout box=vertical();box.setPadding(dp(24),dp(32),dp(24),dp(20));TextView t=text("Unable to view file",23,INK);t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);box.addView(t);TextView detail=text(e,15,MUTED);detail.setPadding(0,dp(12),0,dp(24));box.addView(detail);box.addView(control("Open another file",true,this::pick));body.addView(box);}
    void pagePosition(int page){
        pageIndex=Math.max(0,Math.min(pageCount-1,page));
        if(readerFrame!=null&&pageCount>0&&(pdfPager!=null||wordPager!=null)){
            String label=ReaderChromeModel.positionLabel(isPresentation(),pageIndex,pageCount);
            if(!label.contentEquals(subtitle.getText()))subtitle(label);((View)title.getParent()).setContentDescription(filename+", "+label+". Go to "+(isPresentation()?"slide":"page"));
        }
    }
    boolean isPresentation(){return "pptx".equals(kind)||"odp".equals(kind)||"ppt".equals(kind);}
    boolean touchExploration(){android.view.accessibility.AccessibilityManager a=(android.view.accessibility.AccessibilityManager)getSystemService(ACCESSIBILITY_SERVICE);return a!=null&&a.isTouchExplorationEnabled();}
    void enterReaderMode(){
        // Reserve space for visible chrome; it must never cover the document's top edge.
        // Hiding chrome on scroll restores the full reader area.
        if(readerFrame==null){
            root.removeAllViews();readerFrame=new FrameLayout(this);readerFrame.setBackgroundColor(PAPER);
            root.addView(readerFrame,new LinearLayout.LayoutParams(-1,-1));
            LinearLayout viewport=vertical();
            readerFrame.addView(viewport,new FrameLayout.LayoutParams(-1,-1));
            readerChrome=vertical();readerChrome.setBackgroundColor(BG);readerChrome.setElevation(dp(2));
            readerChrome.addView(toolbar,new LinearLayout.LayoutParams(-1,dp(64)));
            readerChrome.addView(searchBar,new LinearLayout.LayoutParams(-1,dp(54)));
            readerChrome.addView(status,new LinearLayout.LayoutParams(-1,-2));
            viewport.addView(readerChrome,new LinearLayout.LayoutParams(-1,-2));
            viewport.addView(body,new LinearLayout.LayoutParams(-1,0,1));
        }
        pageLabel=null;bottom.setVisibility(View.GONE);
        showReaderChrome(true);
        if(pdfPager!=null||wordPager!=null){View h=(View)title.getParent();h.setClickable(true);h.setFocusable(true);h.setContentDescription(filename+", Go to "+(isPresentation()?"slide":"page"));h.setOnClickListener(v->jumpReaderPage());}
        else{View h=(View)title.getParent();h.setOnClickListener(null);h.setClickable(false);h.setFocusable(false);h.setContentDescription(null);}
    }
    void showReaderChrome(boolean show){if(readerChrome==null)return;chromeHidden=!show;readerChrome.setVisibility(show?View.VISIBLE:View.GONE);}
    void readerScrolled(){if(readerChrome!=null&&ReaderChromeModel.hideOnScroll(searchBar.getVisibility()==View.VISIBLE,touchExploration()))showReaderChrome(false);}
    void jumpReaderPage(){
        if(pdfPager==null&&wordPager==null)return;
        showReaderChrome(true);String unit=isPresentation()?"slide":"page";
        LinearLayout panel=vertical();panel.setPadding(dp(24),dp(12),dp(24),0);
        EditText edit=new EditText(this);edit.setSingleLine(true);edit.setInputType(InputType.TYPE_CLASS_NUMBER);edit.setHint("1–"+pageCount);edit.setText(String.valueOf(pageIndex+1));edit.selectAll();edit.setContentDescription(unit+" number");panel.addView(edit,new LinearLayout.LayoutParams(-1,-2));
        AlertDialog dialog=new AlertDialog.Builder(this,dark?android.R.style.Theme_Material_Dialog_Alert:android.R.style.Theme_Material_Light_Dialog_Alert).setTitle("Go to "+unit).setView(panel).setNegativeButton("Cancel",null).setPositiveButton("Go",null).create();
        dialog.setOnShowListener(d->{dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{int n=ReaderChromeModel.readPage(edit.getText().toString(),pageCount);if(n<1){edit.setError("Enter 1–"+pageCount);return;}hideKeyboard(edit);dialog.dismiss();if(pdfPager!=null)pdfPager.go(n-1);else if(wordPager!=null)wordPager.go(n-1);});edit.requestFocus();dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);});dialog.show();
    }
    void toggleReaderChrome(){if(readerFrame==null||searchBar.getVisibility()==View.VISIBLE)return;showReaderChrome(chromeHidden);}
    void showPdf(Pdfium.Document document){
        body.removeAllViews();pageIndex=0;pageCount=document.ratios.length;subtitle(pageCount+" pages · "+size(fileSize));message("");
        pdfPager=new PdfPagedView(this,document);body.addView(pdfPager,new LinearLayout.LayoutParams(-1,-1));
        pdfControls();pdfPager.go(0);
    }
    void pdfControls(){enterReaderMode();pagePosition(pageIndex);}
    void jumpPdf(){jumpReaderPage();}
    void pdfFind(Pdfium.Document doc,String q,int token,int req){
        if(q.length()>1024||q.indexOf(0)>=0){message("Enter at most 1024 search characters.");return;}
        // Batches of eight pages let queued tile renders run between search work.
        class Scan implements Runnable{
            final ArrayList<Integer> matches=new ArrayList<>();int next,hits,errors;boolean capped;
            public void run(){
                if(token!=serial||req!=searchSerial)return;
                int until=Math.min(doc.ratios.length,next+8);
                while(next<until){if(token!=serial||req!=searchSerial)return;int i=next++;int count=doc.find(i,q);if(count<0){errors++;continue;}if(count>0){matches.add(i);hits+=count;if(count==10000)capped=true;}}
                if(token!=serial||req!=searchSerial)return;
                if(next<doc.ratios.length){int n=next;runOnUiThread(()->{if(token==serial&&req==searchSerial)message("Searching "+n+" / "+doc.ratios.length+" pages…");});try{worker.execute(this);}catch(RejectedExecutionException ignored){}return;}
                runOnUiThread(()->{if(token!=serial||req!=searchSerial)return;searchHits.addAll(matches);totalHits=hits;pdfSearchPartial=errors>0||capped;if(searchHits.isEmpty())message(errors>0?"No matches on readable pages; some pages unavailable.":"No text-layer matches. Scanned images require OCR.");else stepHit(1);});
            }
        }
        pdfSearchPartial=false;worker.execute(new Scan());
    }
    boolean pdfSearchPartial;
    void showWord(DocumentEngine.TextDoc doc,WordPageLayout.Result layout){body.removeAllViews();bottom.removeAllViews();textList=null;blockAdapter=null;textDoc=doc;wordLayout=layout;pageIndex=0;pageCount=layout.pages.size();subtitle(pageCount+((kind.equals("pptx")||kind.equals("odp")||kind.equals("ppt"))?" slides · ":" layout pages · ")+size(fileSize));message(layout.partial?"Some unsupported layout elements are simplified.":"");wordPager=new WordPagedView(this,layout,textSource);body.addView(wordPager,new LinearLayout.LayoutParams(-1,-1));wordControls();wordPager.go(0);}
    void wordControls(){enterReaderMode();pagePosition(pageIndex);}
    void jumpWord(){jumpReaderPage();}
    void wordReflow(){if(wordPager==null)return;wordPager.dispose();wordPager=null;body.removeAllViews();bottom.removeAllViews();subtitle(kind.toUpperCase(Locale.ROOT)+" · "+size(fileSize));showText(textDoc,kind);message("Reflow preview · original page layout may differ");}
    void showText(DocumentEngine.TextDoc d,String k){textDoc=d;textScale=1;message((k.equals("text")?"":"Reflow preview may differ from original layout.")+(d.limited?" Preview limit reached.":""));
        ListView list=new ListView(this);textList=list;list.setDivider(null);list.setPadding(dp(12),dp(8),dp(12),dp(20));list.setClipToPadding(false);list.setBackgroundColor(Color.WHITE);
        wordImages=new android.util.LruCache<String,Bitmap>(8*1024*1024){protected int sizeOf(String k,Bitmap b){return b.getAllocationByteCount();}};
        blockAdapter=new BaseAdapter(){public int getCount(){return d.blocks.size();}public Object getItem(int i){return d.blocks.get(i);}public long getItemId(int i){return i;}
            public int getViewTypeCount(){return 3;}public int getItemViewType(int i){DocumentEngine.Block b=d.blocks.get(i);return b.imagePath!=null?1:b.cells!=null?2:0;}
            public View getView(int i,View v,android.view.ViewGroup parent){DocumentEngine.Block b=d.blocks.get(i);if(b.imagePath!=null)return wordImage(b,v);if(b.cells!=null)return wordRow(b,v);
                TextView t=v instanceof TextView?(TextView)v:text("",16,INK);t.setLayoutParams(new AbsListView.LayoutParams(-1,-2));t.setTextColor(0xff202124);t.setHorizontallyScrolling(false);t.setSingleLine(false);t.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_HIGH_QUALITY);t.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NORMAL);t.setText(styled(b));t.setTextSize((b.heading?19:14)*textScale);t.setTypeface(Typeface.DEFAULT,b.heading?Typeface.BOLD:Typeface.NORMAL);t.setLineSpacing(dp(3),1.08f);t.setPadding(dp(12),dp(b.heading?12:4),dp(12),dp(4));t.setTextIsSelectable(true);t.setGravity(b.alignment.equals("center")?Gravity.CENTER_HORIZONTAL:b.alignment.equals("right")?Gravity.RIGHT:Gravity.LEFT);t.setJustificationMode(0);return t;}};
        list.setAdapter(blockAdapter);body.addView(list,new LinearLayout.LayoutParams(-1,-1));if(d.blocks.isEmpty())message("No text content found.");
        ScaleGestureDetector scale=new ScaleGestureDetector(this,new ScaleGestureDetector.SimpleOnScaleGestureListener(){public boolean onScale(ScaleGestureDetector g){textZoom(g.getScaleFactor());return true;}});
        GestureDetector tap=new GestureDetector(this,new GestureDetector.SimpleOnGestureListener(){public boolean onDown(MotionEvent e){return true;}public boolean onDoubleTap(MotionEvent e){textZoom(textScale>1.05f?1/textScale:1.4f);return true;}public boolean onSingleTapConfirmed(MotionEvent e){toggleReaderChrome();return true;}});
        list.setOnTouchListener((v,e)->{scale.onTouchEvent(e);tap.onTouchEvent(e);return scale.isInProgress()||e.getPointerCount()>1;});enterReaderMode();subtitle("Text size "+Math.round(textScale*100)+"%");
    }
    CharSequence styled(DocumentEngine.Block b){SpannableString s=new SpannableString(highlight(b.text));for(DocumentEngine.Run r:b.runs){int start=Math.max(0,r.start),end=Math.min(b.text.length(),r.end);if(start>=end)continue;int flags=Spanned.SPAN_EXCLUSIVE_EXCLUSIVE;if(r.bold||r.italic)s.setSpan(new StyleSpan((r.bold?Typeface.BOLD:0)|(r.italic?Typeface.ITALIC:0)),start,end,flags);if(r.underline)s.setSpan(new UnderlineSpan(),start,end,flags);if(r.strike)s.setSpan(new StrikethroughSpan(),start,end,flags);if(r.hasColor)s.setSpan(new ForegroundColorSpan(r.color),start,end,flags);if(r.highlightColor!=null)s.setSpan(new BackgroundColorSpan(r.highlightColor),start,end,flags);if(r.sizeHalfPoints>0)s.setSpan(new RelativeSizeSpan(Math.max(.65f,Math.min(2.5f,r.sizeHalfPoints/(b.heading?30f:22f)))),start,end,flags);if(!r.family.isEmpty())s.setSpan(new TypefaceSpan(OfficeFonts.face(r.family,(r.bold?Typeface.BOLD:0)|(r.italic?Typeface.ITALIC:0))),start,end,flags);}return s;}
    View wordRow(DocumentEngine.Block b,View old){
        HorizontalScrollView scroll=old instanceof HorizontalScrollView?(HorizontalScrollView)old:new HorizontalScrollView(this);scroll.removeAllViews();scroll.setFillViewport(true);LinearLayout cells=horizontal();cells.setGravity(Gravity.TOP);scroll.addView(cells);
        WordSpec.Row row=textDoc!=null&&textDoc.word!=null?textDoc.word.rows.get(b):null;
        int width=Math.max(dp(100),(getResources().getDisplayMetrics().widthPixels-dp(40))/Math.max(1,Math.min(4,b.cells.length)));
        for(int i=0;i<b.cells.length;i++){
            String cell=b.cells[i];int fill=row!=null&&i<row.fills.length?row.fills[i]:-1;int paper=fill==-1?Color.WHITE:fill;
            TextView t=text(cell,13,Color.luminance(paper)<.34f?Color.WHITE:0xff202124);t.setTextSize(14*textScale);t.setPadding(dp(8),dp(7),dp(8),dp(7));t.setMinHeight(dp(40));t.setTextIsSelectable(true);
            if(row!=null&&i<row.runs.size()){String align=i<row.aligns.size()?row.aligns.get(i):"left";DocumentEngine.Block cellBlock=new DocumentEngine.Block(cell,false,row.runs.get(i),align,null,null,false);t.setText(styled(cellBlock));t.setGravity(align.equals("right")?Gravity.RIGHT:align.equals("center")?Gravity.CENTER_HORIZONTAL:Gravity.LEFT);}
            else t.setText(highlight(cell));
            GradientDrawable border=shape(paper,0);if(row==null||row.table.border)border.setStroke(dp(1),0xffbfc8c1);t.setBackground(border);cells.addView(t,new LinearLayout.LayoutParams(width,-1));
        }
        return scroll;
    }
    View wordImage(DocumentEngine.Block block,View old){ImageView image=old instanceof ImageView?(ImageView)old:new ImageView(this);String path=block.imagePath;image.setTag(path);image.setContentDescription(block.text.isEmpty()?"Document image":block.text);image.setAdjustViewBounds(true);image.setScaleType(ImageView.ScaleType.FIT_CENTER);image.setMaxHeight(dp(460));Bitmap cached=wordImages.get(path);if(cached!=null){image.setImageBitmap(cached);image.setMinimumHeight(0);return image;}image.setImageDrawable(null);image.setMinimumHeight(dp(120));final File source=textSource;final int token=serial;worker.execute(()->{if(token!=serial||source==null)return;try(java.util.zip.ZipFile z=DocumentEngine.open(source)){java.util.zip.ZipEntry entry=z.getEntry(path);if(entry==null||entry.getSize()>32L*1024*1024)return;BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;try(InputStream in=z.getInputStream(entry)){BitmapFactory.decodeStream(in,null,o);}if(o.outWidth<1||o.outHeight<1)return;int sample=1;while((long)Math.max(1,o.outWidth/sample)*Math.max(1,o.outHeight/sample)>2000000)sample*=2;o.inSampleSize=sample;o.inJustDecodeBounds=false;Bitmap bitmap;try(InputStream in=z.getInputStream(entry)){bitmap=BitmapFactory.decodeStream(in,null,o);}if(bitmap!=null)runOnUiThread(()->{if(token!=serial)return;wordImages.put(path,bitmap);if(path.equals(image.getTag())){image.setMinimumHeight(0);image.setImageBitmap(bitmap);}});}catch(Exception|OutOfMemoryError ignored){}});return image;}
    CharSequence highlight(String text){if(query.isEmpty())return text;String lower=text.toLowerCase(Locale.ROOT),q=query.toLowerCase(Locale.ROOT);SpannableString s=new SpannableString(text);int start=0,n=0;while((start=lower.indexOf(q,start))>=0&&n++<2000){int end=Math.min(text.length(),start+q.length());if(start<text.length()&&end>start){s.setSpan(new BackgroundColorSpan(0xffffdd77),start,end,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);s.setSpan(new ForegroundColorSpan(0xff202923),start,end,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);}start+=q.length();}return s;}
    void textZoom(float n){if(textList==null)return;float z=Math.max(.75f,Math.min(1.85f,textScale*n));if(Math.abs(z-textScale)<.04f)return;int pos=textList.getFirstVisiblePosition(),top=textList.getChildCount()>0?textList.getChildAt(0).getTop():0;textScale=z;blockAdapter.notifyDataSetChanged();textList.setSelectionFromTop(pos,top);if(pageLabel!=null)pageLabel.setText(Math.round(z*100)+"%");else subtitle("Text size "+Math.round(z*100)+"%");}
    void showSheets(List<String> names){wordImages=new android.util.LruCache<String,Bitmap>(8*1024*1024){protected int sizeOf(String k,Bitmap b){return b.getAllocationByteCount();}};message("");sheetIndex=0;rowStart=1;colStart=0;
        sheetModes=horizontal();sheetModes.setPadding(dp(8),0,dp(8),0);sheetModes.addView(control("Cells",false,()->showChartMode(false)),new LinearLayout.LayoutParams(0,dp(48),1));chartToggle=control("Charts",false,()->showChartMode(true));sheetModes.addView(chartToggle,new LinearLayout.LayoutParams(0,dp(48),1));sheetModes.setVisibility(View.GONE);body.addView(sheetModes);
        grid=new SheetGrid(this);grid.onCell=msg->{message(msg);status.setTextIsSelectable(true);status.setMaxLines(3);};body.addView(grid,new LinearLayout.LayoutParams(-1,0,1));
        chartList=new ListView(this);chartList.setDividerHeight(dp(1));chartList.setBackgroundColor(Color.WHITE);chartList.setVisibility(View.GONE);body.addView(chartList,new LinearLayout.LayoutParams(-1,0,1));
        line(body);HorizontalScrollView scroll=new HorizontalScrollView(this);scroll.setHorizontalScrollBarEnabled(false);sheetTabs=horizontal();scroll.addView(sheetTabs);body.addView(scroll,new LinearLayout.LayoutParams(-1,dp(48)));int first=-1;
        for(int i=0;i<names.size();i++){final int n=i;TextView t=control(names.get(i),false,()->selectSheet(n));t.setMaxLines(1);t.setContentDescription("Sheet "+names.get(i));t.setTextSize(13);t.setTag(i);boolean hidden=workbook!=null&&workbook.sheets.get(i).hidden;if(hidden)t.setVisibility(View.GONE);else if(first<0)first=i;sheetTabs.addView(t,new LinearLayout.LayoutParams(-2,-1));}
        sheetControls();selectSheet(Math.max(0,first));}
    void selectSheet(int index){sheetIndex=index;rowStart=1;colStart=0;displayedSheet=null;for(int i=0;i<sheetTabs.getChildCount();i++){TextView tab=(TextView)sheetTabs.getChildAt(i);tab.setBackground(ripple(i==index?SOFT:0));tab.setSelected(i==index);tab.setTextColor(i==index?ACCENT:MUTED);}sheetCharts=Collections.emptyList();grid.setDrawings(Collections.emptyList(),Collections.emptyMap());sheetModes.setVisibility(View.GONE);chartToggle.setText("Charts");showChartMode(false);sheetLoad();final int token=serial;final DocumentEngine.Workbook book=workbook;final File drawingSource=textSource;if(book!=null&&kind.equals("xlsx"))worker.execute(()->{try{List<WorkbookCharts.Chart> charts=new ArrayList<>(book.charts(index));charts.removeIf(ch->ch.hiddenAnchor());Map<String,Bitmap> images=loadSheetDrawings(drawingSource,charts);runOnUiThread(()->{if(token!=serial||sheetIndex!=index)return;sheetCharts=charts;grid.setDrawings(charts,images);if(displayedSheet!=null&&displayedSheet.rows>0&&displayedSheet.cols>0){String title=displayedSheet.value(0,0);if(!title.isEmpty())for(WorkbookCharts.Chart ch:charts)if(ch.title.isEmpty())ch.title=title;}chartToggle.setText("Charts & images ("+charts.size()+")");sheetModes.setVisibility(charts.isEmpty()?View.GONE:View.VISIBLE);boolean only=book.sheets.get(index).path.startsWith("xl/chartsheets/")||figureOnly(displayedSheet);if((only||showingCharts)&&!charts.isEmpty())showChartMode(true);});}catch(Exception e){runOnUiThread(()->{if(token==serial&&sheetIndex==index)message("Charts could not be read.");});}});}
    // A figure-only worksheet with only title/source/note text has no useful cell table to show first.
    // Cells remains visible as an explicit reversible source-sheet view.
    static boolean figureOnly(DocumentEngine.SheetPage page){if(page==null||page.more||page.moreColumns||page.limited)return false;int count=0;for(int r=0;r<page.rows;r++)for(int c=0;c<page.cols;c++){String value=page.value(r,c);if(value.isEmpty())continue;if(page.cellTypes[r][c]!=1||++count>3)return false;}return true;}
    static Map<String,Bitmap> loadSheetDrawings(File source,List<WorkbookCharts.Chart> charts){HashMap<String,Bitmap> images=new HashMap<>();long bytes=0;if(source==null)return images;try(java.util.zip.ZipFile zip=new java.util.zip.ZipFile(source)){for(WorkbookCharts.Chart c:charts){if(c.imagePath==null||images.containsKey(c.imagePath))continue;java.util.zip.ZipEntry e=zip.getEntry(c.imagePath);if(e==null||e.getSize()>24L*1024*1024)continue;BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;try(InputStream in=zip.getInputStream(e)){BitmapFactory.decodeStream(in,null,o);}if(o.outWidth<=0||o.outHeight<=0)continue;int sample=1;while((long)Math.max(1,o.outWidth/sample)*Math.max(1,o.outHeight/sample)>1500000)sample*=2;o.inJustDecodeBounds=false;o.inSampleSize=sample;try(InputStream in=zip.getInputStream(e)){Bitmap b=BitmapFactory.decodeStream(in,null,o);if(b!=null){if(bytes+b.getAllocationByteCount()>12L*1024*1024){b.recycle();continue;}bytes+=b.getAllocationByteCount();images.put(c.imagePath,b);}}}}catch(Exception ignored){}return images;}
    void showChartMode(boolean chart){showingCharts=chart;grid.setVisibility(chart?View.GONE:View.VISIBLE);chartList.setVisibility(chart?View.VISIBLE:View.GONE);bottom.setVisibility(chart?View.GONE:View.VISIBLE);if(sheetModes!=null){sheetModes.getChildAt(0).setBackground(ripple(chart?0:SOFT));sheetModes.getChildAt(1).setBackground(ripple(chart?SOFT:0));}if(chart){List<WorkbookCharts.Chart> charts=sheetCharts;chartList.setAdapter(new BaseAdapter(){public int getCount(){return charts.size();}public Object getItem(int i){return charts.get(i);}public long getItemId(int i){return i;}public View getView(int i,View v,android.view.ViewGroup parent){WorkbookCharts.Chart model=charts.get(i);if(model.imagePath!=null){Bitmap ready=grid.drawingImages.get(model.imagePath);ImageView img;if(ready!=null){img=v instanceof ImageView?(ImageView)v:new ImageView(MainActivity.this);img.setAdjustViewBounds(true);img.setScaleType(ImageView.ScaleType.FIT_CENTER);img.setMaxHeight(dp(640));img.setMinimumHeight(0);img.setContentDescription(model.title);img.setTag(model.imagePath);img.setImageBitmap(ready);}else img=(ImageView)wordImage(DocumentEngine.Block.image(model.imagePath,model.title),v);img.setLayoutParams(new AbsListView.LayoutParams(-1,-2));return img;}ChartView view=new ChartView(MainActivity.this,model);view.setLayoutParams(new AbsListView.LayoutParams(-1,dp(330)));return view;}});message(charts.isEmpty()?"No stored charts on this sheet.":(displayedSheet!=null&&!displayedSheet.value(0,0).isEmpty()?displayedSheet.value(0,0):"Chart preview")+" · Cells shows original worksheet");}else message("");}
    void sheetControls(){bottom.removeAllViews();bottom.setVisibility(View.VISIBLE);bottom.addView(icon("prev","Previous rows",()->{if(rowStart>1){rowStart=Math.max(1,rowStart-DocumentEngine.PAGE_ROWS);sheetLoad();}}));pageLabel=control("",false,this::jumpRows);bottom.addView(pageLabel,new LinearLayout.LayoutParams(0,-1,1));bottom.addView(icon("next","Next rows",()->{if(sheetMore){rowStart+=DocumentEngine.PAGE_ROWS;sheetLoad();}}));}
    void jumpRows(){bottom.removeAllViews();EditText input=new EditText(this);input.setSingleLine();input.setInputType(InputType.TYPE_CLASS_NUMBER);input.setHint("Row number");input.setText(String.valueOf(rowStart));input.selectAll();bottom.addView(input,new LinearLayout.LayoutParams(0,-1,1));bottom.addView(control("Go",true,()->{int n=Math.max(1,Math.min(1048576,DocumentEngine.integer(input.getText().toString(),rowStart)));hideKeyboard(input);sheetControls();rowStart=n;sheetLoad();}));input.requestFocus();((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).showSoftInput(input,InputMethodManager.SHOW_IMPLICIT);}
    void sheetLoad(){if(grid==null)return;final int token=serial,req=++sheetRequest,index=sheetIndex,start=rowStart,col=colStart;pageLabel.setText("Loading…");sheetMore=false;worker.execute(()->{if(token!=serial||req!=sheetRequest)return;try{DocumentEngine.SheetPage page=workbook!=null?workbook.page(index,start,col):legacy!=null?legacy.page(index,start,col):csv.page(start,col);runOnUiThread(()->{if(token!=serial||req!=sheetRequest)return;displayedSheet=page;grid.setPage(page);if(pendingRow>=start&&pendingRow<start+page.rows&&pendingCol>=col&&pendingCol<col+page.cols){grid.focusCell(pendingRow-start,pendingCol-col);pendingRow=pendingCol=-1;}sheetMore=page.more;pageLabel.setText(page.rows<=0?"No rows":"Rows "+start+"–"+(start+page.rows-1));if(!showingCharts)message(page.limited?"Preview limit reached":"");});}catch(Exception e){runOnUiThread(()->{if(token==serial){message("Sheet could not be loaded.");pageLabel.setText("Unavailable");}});}});}
    void hideKeyboard(View v){((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(v.getWindowToken(),0);}
    void toggleSearch(){
        if(kind==null){message("Text search is unavailable in this format.");return;}
        if(searchBar.getVisibility()==View.VISIBLE){closeSearch();return;}if(readerChrome!=null)showReaderChrome(true);
        searchBar.removeAllViews();searchBar.setVisibility(View.VISIBLE);searchInput=new EditText(this);searchInput.setSingleLine();searchInput.setTextSize(15);searchInput.setTextColor(INK);searchInput.setHint(grid!=null?"Find cells":"Find text");searchInput.setHintTextColor(MUTED);searchInput.setBackground(shape(SURFACE,26));searchInput.setPadding(dp(14),0,dp(8),0);searchInput.setImeOptions(EditorInfo.IME_ACTION_SEARCH);searchInput.setInputType(InputType.TYPE_CLASS_TEXT);LinearLayout.LayoutParams fieldParams=new LinearLayout.LayoutParams(0,dp(48),1);fieldParams.setMargins(dp(4),0,0,0);searchBar.addView(searchInput,fieldParams);searchBar.addView(icon("search","Run search",this::doSearch));searchBar.addView(icon("up","Previous result",()->stepHit(-1)));searchBar.addView(icon("down","Next result",()->stepHit(1)));searchBar.addView(icon("close","Close search",this::closeSearch));searchCount=text("",12,MUTED);searchInput.setOnEditorActionListener((v,id,event)->{doSearch();return true;});searchInput.requestFocus();((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).showSoftInput(searchInput,InputMethodManager.SHOW_IMPLICIT);}
    void closeSearch(){searchSerial++;if(searchInput!=null)hideKeyboard(searchInput);searchBar.setVisibility(View.GONE);query="";searchHits.clear();cellHits.clear();hitPosition=-1;if(blockAdapter!=null)blockAdapter.notifyDataSetChanged();message("");}
    void doSearch(){if(searchInput==null)return;String q=searchInput.getText().toString().trim();hideKeyboard(searchInput);if(q.isEmpty()){message("Enter search text.");return;}query=q;searchHits.clear();cellHits.clear();hitPosition=-1;totalHits=0;final int token=serial,req=++searchSerial;message("Searching…");
        if(pdfPager!=null&&pdf!=null){pdfFind(pdf,q,token,req);return;}
        if(textDoc!=null){DocumentEngine.TextDoc doc=textDoc;searchWorker.execute(()->{String needle=q.toLowerCase(Locale.ROOT);ArrayList<Integer> hits=new ArrayList<>();int occurrences=0;for(int i=0;i<doc.blocks.size();i++){if(token!=serial||req!=searchSerial)return;String lower=doc.blocks.get(i).text.toLowerCase(Locale.ROOT);int p=0,c=0;while((p=lower.indexOf(needle,p))>=0){p+=needle.length();c++;}if(c>0){hits.add(i);occurrences+=c;}}
            int total=occurrences;runOnUiThread(()->{if(token!=serial||req!=searchSerial)return;searchHits.addAll(hits);totalHits=total;if(blockAdapter!=null)blockAdapter.notifyDataSetChanged();if(!searchHits.isEmpty())stepHit(1);else message("No matches.");});});}
        else if(workbook!=null||legacy!=null){int index=sheetIndex;worker.execute(()->{try{DocumentEngine.CellResults found=legacy!=null?legacy.find(index,q,()->token!=serial||req!=searchSerial):workbook.find(index,q,()->token!=serial||req!=searchSerial);runOnUiThread(()->{if(token!=serial||req!=searchSerial)return;cellHits.addAll(found.hits);totalHits=found.count;if(cellHits.isEmpty())message("No matches in current sheet.");else stepHit(1);});}catch(Exception e){runOnUiThread(()->{if(token==serial&&req==searchSerial)message("Sheet search unavailable.");});}});}
        else if(displayedSheet!=null){DocumentEngine.SheetPage p=displayedSheet;String needle=q.toLowerCase(Locale.ROOT);for(int r=0;r<p.rows;r++)for(int c=0;c<p.cols;c++)if(p.value(r,c).toLowerCase(Locale.ROOT).contains(needle)){cellHits.add(new DocumentEngine.CellHit(p.start+r,p.firstCol+c));totalHits++;}if(cellHits.isEmpty())message("No matches in displayed rows.");else stepHit(1);}
    }
    void stepHit(int d){if(grid!=null&&!cellHits.isEmpty()){if(showingCharts)showChartMode(false);hitPosition=(hitPosition+d+cellHits.size())%cellHits.size();DocumentEngine.CellHit h=cellHits.get(hitPosition);pendingRow=h.row;pendingCol=h.col;rowStart=((h.row-1)/DocumentEngine.PAGE_ROWS)*DocumentEngine.PAGE_ROWS+1;colStart=h.col/DocumentEngine.COLS*DocumentEngine.COLS;sheetLoad();message("Cell "+grid.column(h.col)+h.row+" · "+(hitPosition+1)+" / "+totalHits+" matches");return;}if(searchHits.isEmpty())return;hitPosition=(hitPosition+d+searchHits.size())%searchHits.size();int match=searchHits.get(hitPosition);
        if(pdfPager!=null){pdfPager.go(match);message("Matching page "+(match+1)+" · "+(hitPosition+1)+" / "+searchHits.size()+" pages · "+(pdfSearchPartial?"at least ":"")+totalHits+" hits");}
        else if(wordPager!=null&&wordLayout!=null){wordPager.go(wordLayout.blockPage[match]);message("Matching text · page "+(wordLayout.blockPage[match]+1)+" · "+(hitPosition+1)+" / "+searchHits.size());}
        else if(textList!=null){textList.setSelection(match);message("Matching paragraph "+(hitPosition+1)+" / "+searchHits.size()+" · "+totalHits+" hits");}
        else if(grid!=null){int row=match/DocumentEngine.COLS,col=match%DocumentEngine.COLS;grid.focusCell(row,col);message("Displayed row result "+(hitPosition+1)+" / "+searchHits.size()+" · "+displayedSheet.value(row,col));}
    }
    void overflow(View anchor){PopupMenu m=new PopupMenu(this,anchor);m.getMenu().add("Open another file");if(currentUri!=null&&kind!=null){m.getMenu().add("Share original");if(grid!=null)m.getMenu().add("Go to cell");if(pdfPager!=null||wordPager!=null){m.getMenu().add("Go to "+(isPresentation()?"slide":"page"));m.getMenu().add("Zoom in");m.getMenu().add("Zoom out");m.getMenu().add("Fit width");}else if(textList!=null){m.getMenu().add("Smaller text");m.getMenu().add("Larger text");}m.getMenu().add("File information");if(wordPager!=null)m.getMenu().add("Reflow preview");else if(wordLayout!=null)m.getMenu().add("Paginated preview");}
        m.setOnMenuItemClickListener(item->{String a=item.getTitle().toString();switch(a){case "Open another file":pick();break;case "Share original":share();break;case "Go to cell":jumpCell();break;case "Go to page":case "Go to slide":jumpReaderPage();break;case "Zoom in":if(pdfPager!=null)pdfPager.zoomCenter(1.4f);else if(wordPager!=null)wordPager.zoomCenter(1.4f);break;case "Zoom out":if(pdfPager!=null)pdfPager.zoomCenter(1/1.4f);else if(wordPager!=null)wordPager.zoomCenter(1/1.4f);break;case "Fit width":if(pdfPager!=null)pdfPager.fitWidth();else if(wordPager!=null)wordPager.fitWidth();break;case "Smaller text":textZoom(.9f);break;case "Larger text":textZoom(1.12f);break;case "Reflow preview":wordReflow();break;case "Paginated preview":showWord(textDoc,wordLayout);break;case "File information":message(filename+" · "+kind.toUpperCase(Locale.ROOT)+" · "+size(fileSize)+((wordPager!=null||pdfPager!=null)?" · "+pageCount+" pages":""));break;}return true;});m.show();}
    void jumpCell(){bottom.removeAllViews();EditText input=new EditText(this);input.setSingleLine();input.setHint("Cell e.g. AA250");input.setText(grid.column(colStart)+rowStart);input.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);input.selectAll();bottom.addView(input,new LinearLayout.LayoutParams(0,-1,1));bottom.addView(control("Go",true,()->{String s=input.getText().toString().trim().toUpperCase(Locale.ROOT);int i=0,c=0;while(i<s.length()&&s.charAt(i)>='A'&&s.charAt(i)<='Z'&&c<=16384){c=c*26+s.charAt(i++)-'A'+1;}int row=DocumentEngine.integer(s.substring(i),0);if(c<1||c>16384||row<1||row>1048576){message("Enter a valid cell, e.g. B200.");return;}pendingRow=row;pendingCol=c-1;rowStart=((row-1)/DocumentEngine.PAGE_ROWS)*DocumentEngine.PAGE_ROWS+1;colStart=(c-1)/DocumentEngine.COLS*DocumentEngine.COLS;hideKeyboard(input);sheetControls();sheetLoad();}));input.requestFocus();((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).showSoftInput(input,InputMethodManager.SHOW_IMPLICIT);}
    void share(){if(currentUri==null)return;Intent i=new Intent(Intent.ACTION_SEND);i.setType(getContentResolver().getType(currentUri)==null?"application/octet-stream":getContentResolver().getType(currentUri));i.putExtra(Intent.EXTRA_STREAM,currentUri);i.setClipData(ClipData.newRawUri(filename,currentUri));i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivity(Intent.createChooser(i,"Share document"));}
    @Override public void onBackPressed(){if(searchBar!=null&&searchBar.getVisibility()==View.VISIBLE)closeSearch();else if(currentUri!=null)home();else super.onBackPressed();}
    @Override protected void onDestroy(){themeDestroyed=true;themeHandler.removeCallbacksAndMessages(null);themeWorker.shutdownNow();release();worker.shutdown();searchWorker.shutdown();super.onDestroy();}
}
