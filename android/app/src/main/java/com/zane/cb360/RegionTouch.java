package com.zane.cb360;

/** Inclusive drag bounds transformed from display pixels back into sensor coordinates. */
final class RegionTouch {
    private RegionTouch() {}
    static int[] sensorBounds(DisplayOrientation orientation,int x1,int y1,int x2,int y2) {
        int left=119,top=89,right=0,bottom=0;
        for(int x:new int[]{x1,x2}) for(int y:new int[]{y1,y2}) {
            int[] sensor=orientation.toSensor(x,y);
            left=Math.min(left,sensor[0]); top=Math.min(top,sensor[1]);
            right=Math.max(right,sensor[0]); bottom=Math.max(bottom,sensor[1]);
        }
        if(right-left<2) { left=Math.max(0,Math.min(117,(left+right)/2-1)); right=left+2; }
        if(bottom-top<2) { top=Math.max(0,Math.min(87,(top+bottom)/2-1)); bottom=top+2; }
        return new int[]{left,top,right,bottom};
    }
}
