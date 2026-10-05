package com.zane.cb360;

/** Display-only rotation. Every touch maps back to the unchanged native 120 × 90 grid. */
public final class DisplayOrientation {
    private final int degrees;
    public DisplayOrientation(int degrees) {
        if(degrees!=0 && degrees!=90 && degrees!=180 && degrees!=270) throw new IllegalArgumentException("方向必须为 0/90/180/270°");
        this.degrees=degrees;
    }
    public int width() { return degrees%180==0?120:90; }
    public int height() { return degrees%180==0?90:120; }
    public int[] toDisplay(int x,int y) {
        check(x,y,120,90);
        int index=displayIndex(x,y);
        return new int[]{index%width(),index/width()};
    }
    private int displayIndex(int x,int y) {
        switch(degrees) {
            case 90: return x*90+89-y;
            case 180: return (89-y)*120+119-x;
            case 270: return (119-x)*90+y;
            default: return y*120+x;
        }
    }
    public int[] toSensor(int x,int y) {
        check(x,y,width(),height());
        switch(degrees) {
            case 90: return new int[]{y,89-x};
            case 180: return new int[]{119-x,89-y};
            case 270: return new int[]{119-y,x};
            default: return new int[]{x,y};
        }
    }
    public int[] rotatePixels(int[] source) {
        if(source==null || source.length!=10800) throw new IllegalArgumentException("显示帧尺寸不符");
        int[] result=new int[10800];
        for(int y=0;y<90;y++) for(int x=0;x<120;x++) {
            result[displayIndex(x,y)]=source[y*120+x];
        }
        return result;
    }
    private static void check(int x,int y,int w,int h) {
        if(x<0 || x>=w || y<0 || y>=h) throw new IllegalArgumentException("触摸坐标超出热图");
    }
}
