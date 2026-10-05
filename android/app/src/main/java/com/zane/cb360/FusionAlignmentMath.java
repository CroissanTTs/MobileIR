package com.zane.cb360;

/** Display gestures converted to the existing registration in the phone's natural orientation. */
public final class FusionAlignmentMath {
    private FusionAlignmentMath() {}
    public static double[] screenDelta(double dx,double dy,double imageWidth,double imageHeight,int displayDegrees) {
        if(!finite(dx) || !finite(dy) || !finite(imageWidth) || !finite(imageHeight) || imageWidth<=0 || imageHeight<=0) throw new IllegalArgumentException("对齐画面尺寸无效");
        new DisplayOrientation(displayDegrees); double x=dx/imageWidth,y=dy/imageHeight;
        switch(displayDegrees) {
            case 90:return new double[]{-y,x};
            case 180:return new double[]{-x,-y};
            case 270:return new double[]{y,-x};
            default:return new double[]{x,y};
        }
    }
    public static double[] nudge(int x,int y,int thermalRotation,int displayDegrees) {
        DisplayOrientation orientation=new DisplayOrientation(thermalRotation);
        return screenDelta(x,y,orientation.width(),orientation.height(),displayDegrees);
    }
    public static float[] clampOffsets(double x,double y) {
        if(!finite(x) || !finite(y)) throw new IllegalArgumentException("对齐偏移无效");
        return new float[]{(float)Math.max(-.5,Math.min(.5,x)),(float)Math.max(-.5,Math.min(.5,y))};
    }
    private static boolean finite(double value) { return !Double.isNaN(value) && !Double.isInfinite(value); }
}
