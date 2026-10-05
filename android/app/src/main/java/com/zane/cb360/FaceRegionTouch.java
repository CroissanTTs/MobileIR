package com.zane.cb360;

/** One immutable gesture, mapped back to the native rectangle at every display rotation. */
public final class FaceRegionTouch {
    public enum Mode { MOVE, RESIZE, DRAW }
    public final Mode mode;
    private final MeasurementRegion original;
    private final DisplayOrientation orientation;
    private final int startX,startY,anchorX,anchorY,offsetX,offsetY;
    private FaceRegionTouch(Mode mode,MeasurementRegion region,DisplayOrientation orientation,int x,int y,int ax,int ay,int ox,int oy) {
        this.mode=mode;original=region;this.orientation=orientation;
        int[] sensor=orientation.toSensor(x,y);startX=sensor[0];startY=sensor[1];anchorX=ax;anchorY=ay;offsetX=ox;offsetY=oy;
    }
    public static FaceRegionTouch begin(MeasurementRegion region,DisplayOrientation orientation,int x,int y,int radius) {
        if(region==null||orientation==null||radius<0)throw new IllegalArgumentException("方框手势无效");
        int[] sensor=orientation.toSensor(x,y);int best=Integer.MAX_VALUE,ax=x,ay=y,ox=0,oy=0;boolean corner=false;
        for(int cx:new int[]{region.left,region.right})for(int cy:new int[]{region.top,region.bottom}) {
            int[] displayed=orientation.toDisplay(cx,cy);int dx=Math.abs(x-displayed[0]),dy=Math.abs(y-displayed[1]);
            if(dx<=radius&&dy<=radius&&dx*dx+dy*dy<best) {
                best=dx*dx+dy*dy;corner=true;int[] opposite=orientation.toDisplay(cx==region.left?region.right:region.left,cy==region.top?region.bottom:region.top);
                ax=opposite[0];ay=opposite[1];ox=displayed[0]-x;oy=displayed[1]-y;
            }
        }
        Mode mode=corner?Mode.RESIZE:sensor[0]>=region.left&&sensor[0]<=region.right&&sensor[1]>=region.top&&sensor[1]<=region.bottom?Mode.MOVE:Mode.DRAW;
        return new FaceRegionTouch(mode,region,orientation,x,y,ax,ay,ox,oy);
    }
    public MeasurementRegion update(int x,int y) {
        if(mode==Mode.MOVE) {
            int[] sensor=orientation.toSensor(x,y);int width=original.right-original.left,height=original.bottom-original.top;
            int left=Math.max(0,Math.min(119-width,original.left+sensor[0]-startX));
            int top=Math.max(0,Math.min(89-height,original.top+sensor[1]-startY));
            return new MeasurementRegion(left,top,left+width,top+height);
        }
        int adjustedX=Math.max(0,Math.min(orientation.width()-1,x+offsetX));
        int adjustedY=Math.max(0,Math.min(orientation.height()-1,y+offsetY));
        int[] bounds=RegionTouch.sensorBounds(orientation,anchorX,anchorY,adjustedX,adjustedY);
        return new MeasurementRegion(bounds[0],bounds[1],bounds[2],bounds[3]);
    }
}
