package org.leafreader;

import android.graphics.*;
import java.io.File;
import java.util.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=30,manifest=Config.NONE) @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ExcelNativeViewportTest {
    static int sheet(DocumentEngine.Workbook w,String name){for(int i=0;i<w.sheets.size();i++)if(w.sheets.get(i).name.equals(name))return i;throw new AssertionError(name);}
    static void layout(SheetGrid v){v.measure(android.view.View.MeasureSpec.makeMeasureSpec(720,android.view.View.MeasureSpec.EXACTLY),android.view.View.MeasureSpec.makeMeasureSpec(960,android.view.View.MeasureSpec.EXACTLY));v.layout(0,0,720,960);}
    @Test public void fixedRasterAndViewportPreservation()throws Exception{
        MainActivity activity=Robolectric.buildActivity(MainActivity.class).create().get();
        File input=new File("../tests/real-fixtures/planning-jan2026.xlsx");
        try(DocumentEngine.Workbook w=new DocumentEngine.Workbook(input,"xlsx")){
            int n=sheet(w,"Figure 2");DocumentEngine.SheetPage p=w.page(n,1,0);List<WorkbookCharts.Chart> drawings=w.charts(n);assertTrue(MainActivity.figureOnly(p));assertFalse(MainActivity.figureOnly(w.page(sheet(w,"Table 3"),1,0)));
            SheetGrid grid=new SheetGrid(activity);grid.setPage(p);layout(grid);grid.zoom=1.5f;grid.scrollX=35;grid.scrollY=80;grid.selectedRow=2;grid.selectedCol=1;grid.clamp();
            float oldX=grid.scrollX,oldY=grid.scrollY;assertTrue(oldX>0);assertTrue(oldY>0);
            grid.setDrawings(drawings,MainActivity.loadSheetDrawings(input,drawings));
            assertEquals(oldX,grid.scrollX,.001f);assertEquals(oldY,grid.scrollY,.001f);assertEquals(2,grid.selectedRow);assertEquals(1,grid.selectedCol);
            // Real Charts UI adapter must reuse already decoded raster, and the Cells mode remains available.
            activity.grid=grid;activity.chartList=new android.widget.ListView(activity);activity.bottom=new android.widget.LinearLayout(activity);
            activity.sheetModes=null;activity.sheetCharts=drawings;activity.displayedSheet=p;activity.showChartMode(true);
            assertEquals(android.view.View.GONE,grid.getVisibility());assertEquals(android.view.View.VISIBLE,activity.chartList.getVisibility());
            android.widget.ImageView first=(android.widget.ImageView)activity.chartList.getAdapter().getView(0,null,activity.chartList);
            assertSame(grid.drawingImages.get(drawings.get(0).imagePath),((android.graphics.drawable.BitmapDrawable)first.getDrawable()).getBitmap());
            RealWorkbookLayoutTest.render(first,720,520,new File("../build/qa5-chart-focus.png"));
            activity.showChartMode(false);assertEquals(android.view.View.VISIBLE,grid.getVisibility());assertEquals(android.view.View.GONE,activity.chartList.getVisibility());

            for(WorkbookCharts.Chart ch:drawings){RectF r=grid.drawingBounds(ch);assertNotNull(r);assertEquals(ch.extentX/9525f*grid.d*grid.zoom,r.width(),.01f);assertEquals(ch.extentY/9525f*grid.d*grid.zoom,r.height(),.01f);}
            // Actual frozen Table6 metadata. A synthetic marker isolates coordinate translation
            // without adding a drawing to the source workbook itself.
            grid.setDrawings(Collections.emptyList(),Collections.emptyMap());grid.setPage(w.page(sheet(w,"Table 6"),1,0));layout(grid);
            assertEquals(2,grid.freezeCols);grid.scrollX=0;grid.scrollY=0;WorkbookCharts.Chart marker=new WorkbookCharts.Chart();marker.anchor="oneCellAnchor";marker.row=0;marker.col=0;marker.extentX=952500;marker.extentY=952500;
            RectF start=grid.drawingBounds(marker);assertEquals(grid.gutter,start.left,.02f);assertEquals(grid.head,start.top,.02f);
            System.out.println("PASS native API30 real fixed raster dimensions at zoom, asynchronous drawing scroll/selection preservation, frozen Table6 origin (synthetic marker).");
        }finally{activity.finish();}
    }
}
