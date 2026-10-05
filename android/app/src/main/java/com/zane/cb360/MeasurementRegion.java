package com.zane.cb360;

/** Inclusive sensor coordinates, independent of display rotation. */
public final class MeasurementRegion {
    public static final MeasurementRegion DEFAULT=new MeasurementRegion(30,22,89,67);
    public static final MeasurementRegion FACE_DEFAULT=new MeasurementRegion(38,29,81,60);
    public final int left,top,right,bottom;

    public MeasurementRegion(int x1,int y1,int x2,int y2) {
        left=Math.min(x1,x2); top=Math.min(y1,y2);
        right=Math.max(x1,x2); bottom=Math.max(y1,y2);
        if(left<0 || top<0 || right>=120 || bottom>=90)
            throw new IllegalArgumentException("测量区域超出 120×90 传感器范围");
        if(right-left<2 || bottom-top<2)
            throw new IllegalArgumentException("测量区域的宽高至少各为 3 个像素");
    }

    /** Returns the rounded midpoint as a native sensor index. */
    public int centerPoint() {
        return Math.round((top+bottom)/2f)*120+Math.round((left+right)/2f);
    }

    @Override public boolean equals(Object other) {
        if(this==other) return true;
        if(!(other instanceof MeasurementRegion)) return false;
        MeasurementRegion region=(MeasurementRegion)other;
        return left==region.left && top==region.top && right==region.right && bottom==region.bottom;
    }

    @Override public int hashCode() {
        int result=left;
        result=31*result+top; result=31*result+right;
        return 31*result+bottom;
    }
}
