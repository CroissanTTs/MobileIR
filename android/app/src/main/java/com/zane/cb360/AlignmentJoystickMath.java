package com.zane.cb360;

/** Screen-directed motion in thermal pixels. No temperature or camera data is consumed. */
public final class AlignmentJoystickMath {
    private AlignmentJoystickMath() {}
    private static boolean finite(double n) { return !Double.isNaN(n) && !Double.isInfinite(n); }
    public static double[] step(double x,double y,long elapsedMs) {
        if(!finite(x) || !finite(y) || elapsedMs<=0) return new double[]{0,0};
        double radius=Math.hypot(x,y);
        if(radius<=.12 || !finite(radius)) return new double[]{0,0};
        double push=(Math.min(1,radius)-.12)/.88;
        double distance=45*push*push*Math.min(100,elapsedMs)/1000d;
        return new double[]{x/radius*distance,y/radius*distance};
    }
}
