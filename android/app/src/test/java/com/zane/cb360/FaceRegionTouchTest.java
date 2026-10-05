package com.zane.cb360;
import org.junit.Test;
import static org.junit.Assert.*;
public class FaceRegionTouchTest {
    static final MeasurementRegion ROI=new MeasurementRegion(30,22,70,62);
    @Test public void insideDragMovesTheSameSensorBoxAtEveryRotation() {
        for(int degrees:new int[]{0,90,180,270}) {
            DisplayOrientation d=new DisplayOrientation(degrees);int[] a=d.toDisplay(50,42),b=d.toDisplay(57,38);
            FaceRegionTouch g=FaceRegionTouch.begin(ROI,d,a[0],a[1],3);
            assertEquals(FaceRegionTouch.Mode.MOVE,g.mode);assertEquals(new MeasurementRegion(37,18,77,58),g.update(b[0],b[1]));
        }
    }
    @Test public void movingAtEdgeClampsWithoutChangingSize() {
        FaceRegionTouch g=FaceRegionTouch.begin(ROI,new DisplayOrientation(0),50,42,3);
        assertEquals(new MeasurementRegion(79,49,119,89),g.update(119,89));assertEquals(new MeasurementRegion(0,0,40,40),g.update(0,0));
    }
    @Test public void everyCornerResizesAgainstItsOppositeAtAllRotations() {
        for(int degrees:new int[]{0,90,180,270})for(int[] corner:new int[][]{{30,22},{70,22},{30,62},{70,62}}) {
            DisplayOrientation d=new DisplayOrientation(degrees);int[] a=d.toDisplay(corner[0],corner[1]);
            int nx=corner[0]==30?25:75,ny=corner[1]==22?17:67;int[] b=d.toDisplay(nx,ny);
            FaceRegionTouch g=FaceRegionTouch.begin(ROI,d,a[0],a[1],3);assertEquals(FaceRegionTouch.Mode.RESIZE,g.mode);
            assertEquals(new MeasurementRegion(corner[0]==30?25:30,corner[1]==22?17:22,corner[0]==30?70:75,corner[1]==22?62:67),g.update(b[0],b[1]));
        }
    }
    @Test public void outsideDragDrawsAReplacementRectangleAtEveryRotation() {
        for(int degrees:new int[]{0,90,180,270}) {
            DisplayOrientation d=new DisplayOrientation(degrees);int[] a=d.toDisplay(5,5),b=d.toDisplay(20,30);
            FaceRegionTouch g=FaceRegionTouch.begin(ROI,d,a[0],a[1],3);assertEquals(FaceRegionTouch.Mode.DRAW,g.mode);
            assertEquals(new MeasurementRegion(5,5,20,30),g.update(b[0],b[1]));
        }
    }
    @Test public void cornerToleranceKeepsInitialOffsetAndZeroMovementDoesNotResize() {
        for(int degrees:new int[]{0,90,180,270})for(int[] corner:new int[][]{{30,22},{70,22},{30,62},{70,62}}) {
            DisplayOrientation d=new DisplayOrientation(degrees);
            int[] start=d.toDisplay(corner[0]+2,corner[1]+2),end=d.toDisplay(corner[0]+5,corner[1]+6);
            FaceRegionTouch g=FaceRegionTouch.begin(ROI,d,start[0],start[1],3);
            assertEquals(FaceRegionTouch.Mode.RESIZE,g.mode);assertEquals(ROI,g.update(start[0],start[1]));
            assertEquals(new MeasurementRegion(corner[0]==30?33:30,corner[1]==22?26:22,
                    corner[0]==30?70:73,corner[1]==22?62:66),g.update(end[0],end[1]));
        }
    }
    @Test public void offsetCornerDraggedToImageBoundaryClampsAtEveryRotation() {
        for(int degrees:new int[]{0,90,180,270})for(int[] corner:new int[][]{{30,22},{70,22},{30,62},{70,62}}) {
            DisplayOrientation d=new DisplayOrientation(degrees);int[] start=d.toDisplay(corner[0]+2,corner[1]+2);
            int ax=corner[0]==30?70:30,ay=corner[1]==22?62:22;
            for(int[] boundary:new int[][]{{0,0},{119,89}}) {
                int[] end=d.toDisplay(boundary[0],boundary[1]);int x=Math.max(0,boundary[0]-2),y=Math.max(0,boundary[1]-2);
                MeasurementRegion expected=new MeasurementRegion(Math.min(ax,x),Math.min(ay,y),Math.max(ax,x),Math.max(ay,y));
                assertEquals(expected,FaceRegionTouch.begin(ROI,d,start[0],start[1],3).update(end[0],end[1]));
            }
        }
    }
    @Test public void crossingCornerKeepsValidInclusiveRectangle() {
        FaceRegionTouch g=FaceRegionTouch.begin(ROI,new DisplayOrientation(0),30,22,3);assertEquals(new MeasurementRegion(70,62,80,70),g.update(80,70));
    }
    @Test public void tapNeverCreatesAnInvalidOnePixelRegion() {
        MeasurementRegion r=FaceRegionTouch.begin(ROI,new DisplayOrientation(0),5,5,3).update(5,5);assertEquals(3,r.right-r.left+1);assertEquals(3,r.bottom-r.top+1);
    }
}
